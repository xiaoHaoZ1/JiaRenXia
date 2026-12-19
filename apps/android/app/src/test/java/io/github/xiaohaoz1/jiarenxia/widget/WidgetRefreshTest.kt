package io.github.xiaohaoz1.jiarenxia.widget

import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

/** 桌面插件零点跨天补刷的时间计算（纯 JVM）。 */
class WidgetRefreshTest {

    private val zone = ZoneId.of("Asia/Shanghai")

    @Test
    fun millisUntilNextMidnight_countsToNextLocalDayWithBuffer() {
        val now = LocalDateTime.of(2026, 10, 26, 23, 59, 0)
            .atZone(zone).toInstant().toEpochMilli()
        // 23:59:00 → 次日 00:00:00 还差 60s，再加 0.5s 缓冲
        assertEquals(60_500L, WidgetRefresh.millisUntilNextMidnight(now, zone))
    }

    @Test
    fun millisUntilNextMidnight_handlesMiddayAndDstSafeNextDay() {
        val now = LocalDateTime.of(2026, 10, 26, 12, 0, 0)
            .atZone(zone).toInstant().toEpochMilli()
        assertEquals(12 * 60 * 60 * 1000L + 500L, WidgetRefresh.millisUntilNextMidnight(now, zone))
    }
}
