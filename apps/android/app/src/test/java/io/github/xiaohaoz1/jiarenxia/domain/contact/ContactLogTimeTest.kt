package io.github.xiaohaoz1.jiarenxia.domain.contact

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 联系记录日期/时间换算：本地时区、跨天、跨年、闰年与未来校验。 */
class ContactLogTimeTest {

    private val shanghai = ZoneId.of("Asia/Shanghai")
    private val utc = ZoneId.of("UTC")

    @Test
    fun 本地时区换算与往返() {
        val date = LocalDate.of(2026, 12, 20)
        val millis = ContactLogTime.toMillis(date, 19, 30, shanghai)
        assertEquals(
            LocalDateTime.of(2026, 12, 20, 19, 30)
                .atZone(shanghai).toInstant().toEpochMilli(),
            millis
        )
        // 同一日历时间在 UTC 是不同毫秒数；回读按对应时区还原
        val utcMillis = ContactLogTime.toMillis(date, 19, 30, utc)
        assertTrue(millis != utcMillis)
        assertEquals(LocalDateTime.of(2026, 12, 20, 19, 30),
            ContactLogTime.localDateTime(millis, shanghai))
        assertEquals(LocalDateTime.of(2026, 12, 20, 19, 30),
            ContactLogTime.localDateTime(utcMillis, utc))
        // 上海本地 12/20 00:30 是 UTC 12/19 16:30
        val cross = ContactLogTime.toMillis(date, 0, 30, shanghai)
        assertEquals(LocalDate.of(2026, 12, 19),
            ContactLogTime.localDate(cross, utc))
        assertEquals(LocalDate.of(2026, 12, 20),
            ContactLogTime.localDate(cross, shanghai))
    }

    @Test
    fun 跨天与昨天今天文案() {
        val today = LocalDate.of(2027, 1, 1)
        assertEquals("今天 · 1月1日",
            ContactLogTime.dateLabel(today, today))
        assertEquals("昨天 · 12月31日",
            ContactLogTime.dateLabel(LocalDate.of(2026, 12, 31), today))
        assertEquals("2026年12月30日",
            ContactLogTime.dateLabel(LocalDate.of(2026, 12, 30), today))
        assertEquals("2024年2月29日",
            ContactLogTime.dateLabel(LocalDate.of(2024, 2, 29), today))
        val prevDay = ContactLogTime.toMillis(
            LocalDate.of(2026, 12, 31), 23, 59, shanghai)
        val nextDay = ContactLogTime.toMillis(
            LocalDate.of(2027, 1, 1), 0, 1, shanghai)
        assertEquals(2L * 60 * 1000, nextDay - prevDay)
    }

    @Test
    fun 闰年二月二十九日往返() {
        val leap = LocalDate.of(2024, 2, 29)
        val millis = ContactLogTime.toMillis(leap, 8, 5, shanghai)
        assertEquals(leap, ContactLogTime.localDate(millis, shanghai))
        assertEquals(8, ContactLogTime.localDateTime(millis, shanghai).hour)
        assertEquals(5, ContactLogTime.localDateTime(millis, shanghai).minute)
        // 平年没有 2/29，LocalDate 本身会拒绝；下一天是 3/1
        assertEquals(LocalDate.of(2024, 3, 1), leap.plusDays(1))
    }

    @Test
    fun 未来时间判定与同日边界() {
        val today = LocalDate.of(2026, 12, 20)
        val now = ContactLogTime.toMillis(today, 19, 30, shanghai)
        assertFalse(ContactLogTime.isFuture(today, 19, 30, now, shanghai))
        assertFalse(ContactLogTime.isFuture(today, 19, 29, now, shanghai))
        assertTrue(ContactLogTime.isFuture(today, 19, 31, now, shanghai))
        assertTrue(ContactLogTime.isFuture(today.plusDays(1), 0, 0, now, shanghai))
        assertFalse(ContactLogTime.isFuture(today.minusDays(1), 23, 59, now, shanghai))
    }

    @Test
    fun 时间文案固定两位() {
        assertEquals("09:05", ContactLogTime.timeLabel(9, 5))
        assertEquals("19:30", ContactLogTime.timeLabel(19, 30))
        assertEquals("00:00", ContactLogTime.timeLabel(0, 0))
    }
}
