package io.github.xiaohaoz1.jiarenxia.domain.contact

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * 联系记录日期/时间与本地时区的换算（纯 JVM）。
 * 用户选择的日历日 + 时间按设备本地时区转成 epoch 毫秒；跨天/跨年/闰日由 java.time 处理。
 */
object ContactLogTime {

    /** 本地日历日 + 时:分 → 毫秒（遵循 [zone]）。 */
    fun toMillis(date: LocalDate, hour: Int, minute: Int, zone: ZoneId): Long =
        LocalDateTime.of(date, LocalTime.of(hour, minute))
            .atZone(zone).toInstant().toEpochMilli()

    /** 毫秒 → 本地日期时间（遵循 [zone]）。 */
    fun localDateTime(atMillis: Long, zone: ZoneId): LocalDateTime =
        Instant.ofEpochMilli(atMillis).atZone(zone).toLocalDateTime()

    fun localDate(atMillis: Long, zone: ZoneId): LocalDate =
        localDateTime(atMillis, zone).toLocalDate()

    fun localTime(atMillis: Long, zone: ZoneId): LocalTime =
        localDateTime(atMillis, zone).toLocalTime()

    /** 是否晚于当前时刻（不允许选择未来时间）。 */
    fun isFuture(
        date: LocalDate, hour: Int, minute: Int, nowMillis: Long, zone: ZoneId
    ): Boolean = toMillis(date, hour, minute, zone) > nowMillis

    /** 日期行文案：今天 · 12月20日 / 昨天 · 12月19日 / 2025年12月20日。 */
    fun dateLabel(date: LocalDate, today: LocalDate): String = when (date) {
        today -> "今天 · " + date.monthValue + "月" + date.dayOfMonth + "日"
        today.minusDays(1) -> "昨天 · " + date.monthValue + "月" + date.dayOfMonth + "日"
        else -> date.year.toString() + "年" + date.monthValue + "月" + date.dayOfMonth + "日"
    }

    /** 时间行文案：HH:mm（24 小时制）。 */
    fun timeLabel(hour: Int, minute: Int): String =
        hour.toString().padStart(2, '0') + ":" + minute.toString().padStart(2, '0')
}

/** 每位家人的三态联系设置：智能关怀 / 定期提醒 / 不提醒。 */
enum class ContactSettingMode {
    /** 不设固定周期，根据联系习惯在应用内给出轻量建议，不额外推送通知。 */
    SMART_CARE,
    /** 现有固定周期（每周/每两周/每月/每两个月/每季度）与到期提醒。 */
    SCHEDULED,
    /** 明确不提醒：不进入定期提醒、主动关怀与催联建议，历史记录与统计保留。 */
    NO_REMIND
}
