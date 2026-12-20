package io.github.xiaohaoz1.jiarenxia.domain.contactstats

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 统计时间工具与日期范围解析（纯 JVM；固定时刻与时区）。 */
class ContactStatsTimeTest {

    private val shanghai = ZoneId.of("Asia/Shanghai")

    private fun millis(
        year: Int,
        month: Int,
        day: Int,
        hour: Int = 12,
        minute: Int = 0,
        second: Int = 0,
        zone: ZoneId = shanghai
    ): Long = LocalDateTime.of(year, month, day, hour, minute, second)
        .atZone(zone).toInstant().toEpochMilli()

    @Test
    fun milliUntilNextLocalMidnight_当天到次日零点加缓冲() {
        val now = millis(2026, 10, 26, 23, 59, 0)
        assertEquals(60_500L, ContactStatsTime.millisUntilNextLocalMidnight(now, shanghai))

        val noon = millis(2026, 10, 26, 12, 0, 0)
        assertEquals(
            12 * 60 * 60 * 1000L + ContactStatsTime.MIDNIGHT_BUFFER_MILLIS,
            ContactStatsTime.millisUntilNextLocalMidnight(noon, shanghai)
        )
    }

    @Test
    fun milliUntilNextLocalMidnight_夏令时切换日按实际时长() {
        val newYork = ZoneId.of("America/New_York")
        // 2026-03-08 02:00 进入夏令时：当天只有 23 小时
        val springStart = LocalDateTime.of(2026, 3, 8, 0, 0)
            .atZone(newYork).toInstant().toEpochMilli()
        assertEquals(
            23 * 60 * 60 * 1000L + ContactStatsTime.MIDNIGHT_BUFFER_MILLIS,
            ContactStatsTime.millisUntilNextLocalMidnight(springStart, newYork)
        )
        // 2026-11-01 02:00 退出夏令时：当天有 25 小时
        val fallStart = LocalDateTime.of(2026, 11, 1, 0, 0)
            .atZone(newYork).toInstant().toEpochMilli()
        assertEquals(
            25 * 60 * 60 * 1000L + ContactStatsTime.MIDNIGHT_BUFFER_MILLIS,
            ContactStatsTime.millisUntilNextLocalMidnight(fallStart, newYork)
        )
    }

    @Test
    fun resolve_本月近30天今年全部与自定义半开区间() {
        val now = millis(2026, 3, 15, 10)

        assertEquals(
            ResolvedContactStatsRange(
                LocalDate.of(2026, 3, 1), LocalDate.of(2026, 4, 1), shanghai
            ),
            ContactStatsRangeResolver.resolve(
                ContactStatsRange.ThisMonth, now, shanghai
            )
        )
        assertEquals(
            ResolvedContactStatsRange(
                LocalDate.of(2026, 2, 14), LocalDate.of(2026, 3, 16), shanghai
            ),
            ContactStatsRangeResolver.resolve(
                ContactStatsRange.Last30Days, now, shanghai
            )
        )
        assertEquals(
            ResolvedContactStatsRange(
                LocalDate.of(2026, 1, 1), LocalDate.of(2027, 1, 1), shanghai
            ),
            ContactStatsRangeResolver.resolve(
                ContactStatsRange.ThisYear, now, shanghai
            )
        )
        val all = ContactStatsRangeResolver.resolve(ContactStatsRange.All, now, shanghai)
        assertNull(all.startInclusive)
        assertEquals(LocalDate.of(2026, 3, 16), all.endExclusive)

        val custom = ContactStatsRangeResolver.resolve(
            ContactStatsRange.Custom(
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 28)
            ),
            now, shanghai
        )
        assertEquals(LocalDate.of(2026, 2, 1), custom.startInclusive)
        assertEquals(LocalDate.of(2026, 3, 1), custom.endExclusive)
        // 开始日零点包含、结束日次日零点不包含
        val startMillis = custom.startMillisInclusive!!
        val endMillis = custom.endMillisExclusive
        assertEquals(millis(2026, 2, 1, 0), startMillis)
        assertEquals(millis(2026, 3, 1, 0), endMillis)
    }

    @Test
    fun resolve_不同时区同一时刻解析出不同日期与边界() {
        // 2025-12-31 16:30 UTC = 上海 2026-01-01 00:30
        val now = java.time.Instant.parse("2025-12-31T16:30:00Z").toEpochMilli()
        val shanghaiRange = ContactStatsRangeResolver.resolve(
            ContactStatsRange.ThisMonth, now, ZoneId.of("Asia/Shanghai")
        )
        val utcRange = ContactStatsRangeResolver.resolve(
            ContactStatsRange.ThisMonth, now, ZoneId.of("UTC")
        )
        assertEquals(LocalDate.of(2026, 1, 1), shanghaiRange.startInclusive)
        assertEquals(LocalDate.of(2026, 2, 1), shanghaiRange.endExclusive)
        assertEquals(LocalDate.of(2025, 12, 1), utcRange.startInclusive)
        assertEquals(LocalDate.of(2026, 1, 1), utcRange.endExclusive)
    }
}
