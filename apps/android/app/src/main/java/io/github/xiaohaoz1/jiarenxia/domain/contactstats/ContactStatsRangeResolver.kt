package io.github.xiaohaoz1.jiarenxia.domain.contactstats

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** 一次统计计算使用的时刻与时区快照。 */
internal data class ContactStatsNow(
    val nowMillis: Long,
    val zoneId: ZoneId
)

/**
 * 联系统计的时间工具（纯 Kotlin/JVM，可注入当前时刻与时区）。
 */
object ContactStatsTime {

    /** 零点定时唤醒的缓冲毫秒：避免在 23:59:59.999 醒来后仍读到前一天。 */
    const val MIDNIGHT_BUFFER_MILLIS: Long = 500L

    /** 当前时刻在指定时区所属的本地自然日。 */
    fun localDateOf(atMillis: Long, zoneId: ZoneId): LocalDate =
        Instant.ofEpochMilli(atMillis).atZone(zoneId).toLocalDate()

    /**
     * 距下一个本地自然日零点的毫秒数（含 [MIDNIGHT_BUFFER_MILLIS] 缓冲）。
     * 按 [zoneId] 的日界线计算，夏令时切换日为 23/25 小时也能得到正确结果。
     */
    fun millisUntilNextLocalMidnight(nowMillis: Long, zoneId: ZoneId): Long {
        val now = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val nextMidnight = now.toLocalDate().plusDays(1)
            .atStartOfDay(zoneId).toInstant().toEpochMilli()
        return (nextMidnight - nowMillis + MIDNIGHT_BUFFER_MILLIS)
            .coerceAtLeast(1_000L)
    }
}

/**
 * 把 [ContactStatsRange] 解析为指定时刻/时区下的本地半开日期区间。
 *
 * - 本月：本月 1 日至下月 1 日零点（不含）；
 * - 近 30 天：今天及之前 29 天（共 30 个自然日）；
 * - 今年：今年 1 月 1 日至明年 1 月 1 日零点（不含）；
 * - 全部：不设起始日，结束日为今天次日零点（实际仍以“不晚于当前时刻”排除未来）；
 * - 自定义：开始日包含，结束日次日零点不包含。
 */
object ContactStatsRangeResolver {

    /** 当前时刻在 [zoneId] 下的本地自然日（即统计口径的“今天”）。 */
    fun today(nowMillis: Long, zoneId: ZoneId): LocalDate =
        ContactStatsTime.localDateOf(nowMillis, zoneId)

    /** 解析日期范围选项；不依赖机器默认时区。 */
    fun resolve(
        range: ContactStatsRange,
        nowMillis: Long,
        zoneId: ZoneId
    ): ResolvedContactStatsRange {
        val today = today(nowMillis, zoneId)
        return when (range) {
            ContactStatsRange.ThisMonth -> {
                val start = today.withDayOfMonth(1)
                ResolvedContactStatsRange(start, start.plusMonths(1), zoneId)
            }
            ContactStatsRange.Last30Days -> ResolvedContactStatsRange(
                startInclusive = today.minusDays(29),
                endExclusive = today.plusDays(1),
                zoneId = zoneId
            )
            ContactStatsRange.ThisYear -> {
                val start = LocalDate.of(today.year, 1, 1)
                ResolvedContactStatsRange(start, start.plusYears(1), zoneId)
            }
            ContactStatsRange.All -> ResolvedContactStatsRange(
                startInclusive = null,
                endExclusive = today.plusDays(1),
                zoneId = zoneId
            )
            is ContactStatsRange.Custom -> ResolvedContactStatsRange(
                startInclusive = range.startInclusive,
                endExclusive = plusOneDaySafely(range.endInclusive),
                zoneId = zoneId
            )
        }
    }

    /** 结束日次日；仅 [LocalDate.MAX] 做防溢出处理。 */
    private fun plusOneDaySafely(day: LocalDate): LocalDate =
        if (day == LocalDate.MAX) LocalDate.MAX else day.plusDays(1)
}
