package io.github.xiaohaoz1.jiarenxia.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** 「近期家事」桌面插件的广播入口（沿用原 Provider，已添加的实例升级后原地换新版）。 */
class JrxWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = JrxAppWidget()
}

/** 「相恋天数」2×2 桌面插件的广播入口。 */
class JrxCoupleWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = JrxCoupleWidget()
}

/** 「来到世界的天数」2×2 桌面插件的广播入口。 */
class JrxLifeWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = JrxLifeWidget()
}

/**
 * 跨天 / 改时间 / 改时区以及重启后首次解锁时立即刷新三个小组件；
 * 周期的 updatePeriodMillis 和 [WidgetRefresh] 进程内零点补刷作为兜底。
 */
class WidgetClockReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_USER_UNLOCKED -> Unit
            else -> return
        }
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                WidgetRefresh.refreshAll(context)
            } finally {
                pending.finish()
            }
        }
    }
}
