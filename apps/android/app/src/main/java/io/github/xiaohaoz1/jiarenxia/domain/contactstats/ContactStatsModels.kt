package io.github.xiaohaoz1.jiarenxia.domain.contactstats

import io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod
import io.github.xiaohaoz1.jiarenxia.core.model.LivingStatus
import java.time.LocalDate
import java.time.ZoneId

/**
 * 联系统计的日期范围选项。
 *
 * 所有范围都按本地时区的自然日边界计算，使用半开区间
 * `[开始日 00:00:00, 结束日次日 00:00:00)`；记录按
 * [io.github.xiaohaoz1.jiarenxia.core.model.ContactLog.atMillis] 落在区间内
 * 且不晚于当前时刻（始终排除未来记录）。
 */
sealed interface ContactStatsRange {
    /** 本月（自然月）：本月 1 日零点起，至下月 1 日零点止（不含）。 */
    data object ThisMonth : ContactStatsRange

    /** 近 30 天：今天及之前 29 个本地自然日，共 30 天。 */
    data object Last30Days : ContactStatsRange

    /** 今年（自然年）：今年 1 月 1 日零点起，至明年 1 月 1 日零点止（不含）。 */
    data object ThisYear : ContactStatsRange

    /** 全部历史：不设起始日，仍排除未来记录。 */
    data object All : ContactStatsRange

    /**
     * 自定义日期范围：开始日与结束日都包含。
     *
     * 内部按 `[startInclusive 00:00, endInclusive 次日 00:00)` 过滤；
     * [endInclusive] 早于 [startInclusive] 时视为空范围（不报错）。
     */
    data class Custom(
        val startInclusive: LocalDate,
        val endInclusive: LocalDate
    ) : ContactStatsRange
}

/** 统计对象范围：全部家人或指定人物。 */
sealed interface ContactStatsScope {
    /** 全部家人的汇总；人物明细包含名册中的每个人，无记录也展示为 0 次。 */
    data object AllFamily : ContactStatsScope

    /** 仅指定人物的汇总。 */
    data class Person(val personId: String) : ContactStatsScope
}

/**
 * 人物统计行的排序方式。
 *
 * 排序只使用统计范围内的字段；同一排序值下按姓名、人物 id 升序保证结果稳定。
 */
enum class ContactStatsSort {
    /** 统计范围内联系次数从多到少；次数相同按范围内最近联系从新到旧。 */
    CONTACT_COUNT_DESC,

    /** 统计范围内最近联系从新到旧；范围内无记录者排在最后。 */
    LATEST_CONTACT_DESC,

    /**
     * 统计范围内最久未联系排在最前：范围内无记录者在最前，
     * 其余按范围内最近联系时间从早到晚（距今天数从大到小）。
     */
    LONGEST_UNCONTACTED_FIRST
}

/** 一次联系统计请求：统计范围 + 日期范围 + 人物排序方式。 */
data class ContactStatsRequest(
    val scope: ContactStatsScope = ContactStatsScope.AllFamily,
    val range: ContactStatsRange = ContactStatsRange.All,
    val sort: ContactStatsSort = ContactStatsSort.CONTACT_COUNT_DESC
)

/**
 * 解析后的本地半开日期区间 `[startInclusive, endExclusive)`。
 *
 * 实际过滤使用 [startMillisInclusive] 与 [endMillisExclusive]：
 * 开始日零点（含）到结束日次日零点（不含），并额外要求记录不晚于当前时刻。
 *
 * @property startInclusive 起始自然日（含）；[ContactStatsRange.All] 时为 null
 * @property endExclusive 结束自然日的次日（不含），即半开区间右端
 * @property zoneId 解析区间所用时区
 */
data class ResolvedContactStatsRange(
    val startInclusive: LocalDate?,
    val endExclusive: LocalDate,
    val zoneId: ZoneId
) {
    /** 开始日零点毫秒（含）；[startInclusive] 为 null 时返回 null。 */
    val startMillisInclusive: Long?
        get() = startInclusive?.atStartOfDay(zoneId)?.toInstant()?.toEpochMilli()

    /** 结束日次日零点毫秒（不含）。 */
    val endMillisExclusive: Long
        get() = endExclusive.atStartOfDay(zoneId).toInstant().toEpochMilli()
}

/**
 * 单个联系方式在统计范围内的次数与占比。
 *
 * @property method 联系方式
 * @property count 该方式有效联系次数
 * @property share 占比（0.0–1.0）；总次数为 0 时为 0.0
 */
data class ContactMethodStat(
    val method: ContactMethod,
    val count: Int,
    val share: Double
) {
    /** 占比百分数（0.0–100.0），便于直接展示。 */
    val sharePercent: Double get() = share * 100.0
}

/**
 * 趋势中的单个时间桶。
 *
 * @property periodStart 按日趋势为该自然日；按月趋势为该月 1 日
 * @property count 该时间桶内有效联系次数（同一天多条分别计数）
 */
data class ContactTrendPoint(
    val periodStart: LocalDate,
    val count: Int
)

/**
 * 单个人物在统计范围内的联系统计。
 *
 * 不带前缀的字段只统计落在请求日期范围内的有效记录；
 * `allTime*` 字段使用该人物全部不晚于当前时刻的记录（不受日期范围影响），
 * 用于展示“最近一次联系/距今天数”或判断待联系建议。
 */
data class PersonContactStats(
    val personId: String,
    val name: String,
    val isSelf: Boolean,
    val livingStatus: LivingStatus,
    /** 统计范围内联系次数（同一天多条分别计数）。 */
    val contactCount: Int,
    /** 统计范围内去重后的联系自然日天数。 */
    val contactDayCount: Int,
    /** 统计范围内按联系方式拆分（五种方式全部列出，未出现为 0 次、0 占比）。 */
    val methodStats: List<ContactMethodStat>,
    /** 统计范围内最近一次有效联系时间（毫秒）；范围内无记录为 null。 */
    val lastContactAtMillis: Long?,
    /** 距统计范围内最近一次联系自然日的天数；范围内无记录为 null。 */
    val daysSinceLastContact: Int?,
    /** 统计范围内不同联系自然日之间的平均间隔天数；不足两个联系日为 null。 */
    val averageIntervalDays: Double?,
    /** 截至当前最近一次有效联系时间（不受统计范围影响）；从未联系为 null。 */
    val allTimeLastContactAtMillis: Long?,
    /** 距截至当前最近一次联系自然日的天数；从未联系为 null。 */
    val allTimeDaysSinceLastContact: Int?,
    /** 是否可列入待联系建议：在世且非“我”本人。 */
    val eligibleForSuggestion: Boolean
)

/**
 * 待联系建议中的一项。
 *
 * 只包含在世且非本人的家人（包含从未联系者），不包含本人和已故人物；
 * 排序为最久未联系在最前（从未联系者最前），其余按最近联系时间从早到晚。
 */
data class ContactSuggestion(
    val personId: String,
    val name: String,
    /** 截至当前最近一次联系时间；从未联系为 null。 */
    val lastContactAtMillis: Long?,
    /** 距最近一次联系自然日的天数；从未联系为 null。 */
    val daysSinceLastContact: Int?
)

/**
 * 联系统计结果快照（纯数据，可直接交给 UI 展示或测试断言）。
 *
 * 统计唯一事实来源是 `contact_logs` 的有效记录（[ContactLog.atMillis] 不晚于当前时刻）；
 * 每条范围内有效记录计一次，同一天多条分别计数；联系天数按本地自然日去重。
 * 自然日/自然月/自然年按 [zoneId] 切分，不依赖机器默认时区。
 */
data class ContactStatsSnapshot(
    val scope: ContactStatsScope,
    val range: ContactStatsRange,
    val resolvedRange: ResolvedContactStatsRange,
    /** 统计所依据的“今天”（由当前时刻与 [zoneId] 换算出）。 */
    val today: LocalDate,
    /** 本次统计使用的时区。 */
    val zoneId: ZoneId,
    /** 统计范围内有效联系总次数（同一天多条分别计数）。 */
    val totalContacts: Int,
    /** 统计范围内去重后的联系家人数（按 personId 去重）。 */
    val contactedPersonCount: Int,
    /** 统计范围内去重后的联系自然日天数（按本地自然日去重）。 */
    val contactDayCount: Int,
    /** 统计范围内各联系方式次数与占比（五种方式全部列出）。 */
    val methodStats: List<ContactMethodStat>,
    /** 统计范围内不同联系自然日之间的平均间隔天数；不足两个联系日为 null。 */
    val averageIntervalDays: Double?,
    /** 统计范围内最近一次有效联系时间（毫秒）；无记录为 null。 */
    val lastContactAtMillis: Long?,
    /** 距统计范围内最近一次联系自然日的天数；无记录为 null。 */
    val daysSinceLastContact: Int?,
    /** 截至当前最近一次有效联系时间（不受统计范围影响）；无记录为 null。 */
    val allTimeLastContactAtMillis: Long?,
    /** 距截至当前最近一次联系自然日的天数；从未联系为 null。 */
    val allTimeDaysSinceLastContact: Int?,
    /** 按请求 scope 与 sort 输出的人物统计；全部家人范围包含无记录人物（0 次）。 */
    val personStats: List<PersonContactStats>,
    /**
     * 统计范围内按本地自然日聚合的趋势，升序并补齐范围内每一天（无记录日为 0）。
     * [ContactStatsRange.All] 且无有效记录时为空列表；全部历史范围从最早有效记录日补齐到今天。
     */
    val dailyTrend: List<ContactTrendPoint>,
    /**
     * 统计范围内按本地自然月聚合的趋势，升序并补齐范围内每个月（无记录月为 0）。
     * [ContactStatsRange.All] 且无有效记录时为空列表；全部历史范围从最早有效记录所在月补齐到本月。
     */
    val monthlyTrend: List<ContactTrendPoint>,
    /**
     * 最近六个自然月（含本月，缺失月份补 0）的月度趋势，固定按当前时刻计算，
     * 不受 [range] 过滤；只按 [scope] 与“不晚于当前时刻”过滤。
     */
    val recentSixMonthTrend: List<ContactTrendPoint>,
    /**
     * 待联系建议：仅“全部家人”范围提供（指定人物范围为空列表）；
     * 只含在世且非本人的家人（含从未联系者），最久未联系排在最前。
     */
    val contactSuggestions: List<ContactSuggestion>
) {
    /** personId → 统计范围内联系次数（便于按人物取数）。 */
    val contactCountByPerson: Map<String, Int>
        get() = personStats.associate { it.personId to it.contactCount }
}
