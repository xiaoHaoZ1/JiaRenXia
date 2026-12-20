package io.github.xiaohaoz1.jiarenxia.ui.contactstats

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** 毫秒时间戳 → 本地日期（与联系人日志/提醒口径一致）。 */
fun contactLocalDate(atMillis: Long): LocalDate =
    Instant.ofEpochMilli(atMillis).atZone(ZoneId.systemDefault()).toLocalDate()

/**
 * 联系统计里的温和相对时间：今天 / 昨天 / N 天前 / N 个月前 / N 年前。
 * 例：“3 天前”。
 */
fun relativeContactDay(day: LocalDate, today: LocalDate): String {
    val days = ChronoUnit.DAYS.between(day, today)
    return when {
        days <= 0L -> "今天"
        days == 1L -> "昨天"
        days < 30L -> days.toString() + " 天前"
        days < 365L -> (days / 30L).coerceAtLeast(1L).toString() + " 个月前"
        else -> (days / 365L).toString() + " 年前"
    }
}

fun relativeContactDay(atMillis: Long, today: LocalDate): String =
    relativeContactDay(contactLocalDate(atMillis), today)

/** 完整联系记录日期：“2026年10月2日”。 */
fun fullContactDate(atMillis: Long): String {
    val day = contactLocalDate(atMillis)
    return day.year.toString() + "年" + day.monthValue + "月" + day.dayOfMonth + "日"
}

/** 完整联系记录日期（LocalDate 版本）。 */
fun fullContactDate(day: LocalDate): String =
    day.year.toString() + "年" + day.monthValue + "月" + day.dayOfMonth + "日"

/** 联系方式占比文案（四舍五入的整数百分比）。 */
fun contactPercent(count: Int, total: Int): Int =
    if (total <= 0) 0 else kotlin.math.round(count * 100f / total).toInt()

/** 趋势月份的短标签：“10月”。 */
fun contactMonthLabel(point: ContactMonthPoint): String = point.month.toString() + "月"

/** 趋势范围说明：“2026年5月 — 2026年10月”。 */
fun contactTrendRangeText(points: List<ContactMonthPoint>): String {
    if (points.isEmpty()) return ""
    val first = points.first()
    val last = points.last()
    fun part(year: Int, month: Int) = year.toString() + "年" + month + "月"
    return part(first.year, first.month) + " — " + part(last.year, last.month)
}
