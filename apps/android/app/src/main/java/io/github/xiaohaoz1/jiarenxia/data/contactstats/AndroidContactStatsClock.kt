package io.github.xiaohaoz1.jiarenxia.data.contactstats

import android.app.Activity
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.xiaohaoz1.jiarenxia.data.TimeSource
import io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsClock
import io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsTime
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Android 侧 [ContactStatsClock] 实现。
 *
 * - 当前时刻来自 [TimeSource]（可注入测试），时区每次实时读取系统默认时区；
 * - 动态监听系统日期/时间/时区变更广播（`ACTION_DATE_CHANGED`、
 *   `ACTION_TIME_CHANGED`、`ACTION_TIMEZONE_CHANGED`），以及 Activity `onResume`
 *   （重新进入前台），收到后发出刷新信号；
 * - 进程存活时按当前时区在下一个本地零点后补发一次刷新信号（跨天刷新）；
 *   收到其他刷新信号时提前结束等待并按最新时区重排下一次零点等待。
 */
@Singleton
class AndroidContactStatsClock @Inject constructor(
    @ApplicationContext context: Context,
    private val timeSource: TimeSource
) : ContactStatsClock {

    private val appContext: Context = context.applicationContext
    private val refresh = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST
    )
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    init {
        installSystemListeners()
        scope.launch { midnightLoop() }
    }

    override fun nowMillis(): Long = timeSource.now()

    override fun zoneId(): ZoneId = ZoneId.systemDefault()

    override fun refreshSignals(): Flow<Unit> = refresh

    private fun notifyRefresh() {
        refresh.tryEmit(Unit)
    }

    /** 注册系统广播与前台回调（单例只注册一次，随进程存活）。 */
    private fun installSystemListeners() {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_DATE_CHANGED,
                    Intent.ACTION_TIME_CHANGED,
                    Intent.ACTION_TIMEZONE_CHANGED -> notifyRefresh()
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(
            appContext, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED
        )
        (appContext as? Application)?.registerActivityLifecycleCallbacks(
            object : Application.ActivityLifecycleCallbacks {
                override fun onActivityResumed(activity: Activity) = notifyRefresh()
                override fun onActivityCreated(
                    activity: Activity, savedInstanceState: Bundle?
                ) = Unit
                override fun onActivityStarted(activity: Activity) = Unit
                override fun onActivityPaused(activity: Activity) = Unit
                override fun onActivityStopped(activity: Activity) = Unit
                override fun onActivitySaveInstanceState(
                    activity: Activity, outState: Bundle
                ) = Unit
                override fun onActivityDestroyed(activity: Activity) = Unit
            }
        )
    }

    /** 本地零点跨天刷新循环；任何刷新信号会唤醒它并按当前时区重排下一次等待。 */
    private suspend fun midnightLoop() {
        while (currentCoroutineContext().isActive) {
            val wait = ContactStatsTime.millisUntilNextLocalMidnight(
                nowMillis(), zoneId()
            )
            val timedOut = withTimeoutOrNull(wait) { refresh.first() } == null
            if (timedOut) notifyRefresh()
        }
    }
}
