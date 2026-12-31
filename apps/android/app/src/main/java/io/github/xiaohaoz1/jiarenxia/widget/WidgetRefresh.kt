package io.github.xiaohaoz1.jiarenxia.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.updateAll
import androidx.room.InvalidationTracker
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * 三个桌面插件共享的刷新机制：
 * - 数据变更：监听时间线相关表的失效事件（防抖 400ms，一次事务写多张表只刷一次）；
 * - 主题设置：监听桌面插件配色与家书/经典风格；
 * - 跨天：进程内零点后补刷一次，另由系统周期更新与 [WidgetClockReceiver] 兜底；
 * - 重启后首次解锁：Room/DataStore 属凭据保护存储，由 StartupGate 解锁后调用
 *   [install]，立刻 [refreshAll] 覆盖 Direct Boot 时的占位。
 */
object WidgetRefresh {

    private val installed = AtomicBoolean(false)
    private val ticks = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** 安装失效监听并立即刷新一次（覆盖未解锁时画出的占位）。 */
    fun install(context: Context) {
        val app = context.applicationContext
        if (!installed.compareAndSet(false, true)) return
        val ep = WidgetEntryPoint.of(app)
        val db = ep.database()
        db.invalidationTracker.addObserver(
            object : InvalidationTracker.Observer(WATCHED_TABLES) {
                override fun onInvalidated(tables: Set<String>) {
                    ticks.tryEmit(Unit)
                }
            }
        )
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        // 插件配色与主题风格（DataStore，不在表里）变化也要即时重绘；
        // drop(1) 跳过安装时初值——下面本来就先刷一次
        scope.launch {
            ep.settings().widgetThemeMode.drop(1).collect { ticks.tryEmit(Unit) }
        }
        scope.launch {
            ep.settings().elderMode.drop(1).collect { ticks.tryEmit(Unit) }
        }
        scope.launch {
            ep.settings().themeStyle.drop(1).collect { ticks.tryEmit(Unit) }
        }
        scope.launch {
            runCatching { refreshAll(app) }
            ticks.collectLatest {
                delay(400)
                runCatching { refreshAll(app) }
            }
        }
        // 进程存活时过零点补刷（天数 +1）；进程被杀时由 updatePeriodMillis 和
        // WidgetClockReceiver 接住
        scope.launch {
            while (true) {
                delay(millisUntilNextMidnight(System.currentTimeMillis()))
                ticks.tryEmit(Unit)
            }
        }
    }

    /** 同一份刷新入口同时更新所有插件，关闭未添加的插件时 updateAll 自然无操作。 */
    suspend fun refreshAll(context: Context) {
        val app = context.applicationContext
        updateSafely(JrxAppWidget(), app)
        updateSafely(JrxCoupleWidget(), app)
        updateSafely(JrxLifeWidget(), app)
        updateSafely(DiaryWidget(), app)
    }

    private suspend fun updateSafely(widget: GlanceAppWidget, app: Context) {
        try {
            widget.updateAll(app)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // 某个插件更新失败不影响其他两个
        }
    }

    /** 距下一个本地零点（含 0.5s 缓冲）的毫秒数；纯函数便于单测。 */
    internal fun millisUntilNextMidnight(
        nowMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Long {
        val now = Instant.ofEpochMilli(nowMillis).atZone(zone)
        val next = now.toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return (next - nowMillis + 500L).coerceAtLeast(1_000L)
    }

    /** 影响时间线展示的全部表。 */
    private val WATCHED_TABLES = arrayOf(
        "persons", "phone_numbers", "relationships", "custom_titles",
        "person_alias", "important_dates", "reminder_preferences",
        "reminder_offsets", "family_tasks", "family_task_offsets",
        "contact_plans", "contact_logs", "med_plans", "med_entries", "medications",
    )
}
