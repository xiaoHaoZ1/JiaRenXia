package io.github.xiaohaoz1.jiarenxia.domain.contactstats

import io.github.xiaohaoz1.jiarenxia.core.model.ContactLog
import io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod
import io.github.xiaohaoz1.jiarenxia.core.model.Person
import io.github.xiaohaoz1.jiarenxia.domain.ContactSchedule
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * 联系统计计算引擎（纯 Kotlin/JVM，不依赖 Compose、Android 与数据库）。
 *
 * 统计口径：
 * - 唯一事实来源是传入的 [ContactLog] 列表；每条不晚于 [nowMillis] 且在日期范围内的记录计一次；
 * - 同一天多条记录分别计数，联系天数按本地自然日去重；
 * - 时间一律取 [ContactLog.atMillis]，不使用创建时间；
 * - 日期范围采用开始日包含、结束日次日零点不包含（半开区间），并排除未来记录；
 * - 以上计算时间、时区均由调用方通过 [nowMillis] 与 [zoneId] 注入。
 */
object ContactStatsCalculator {

    /** “最近六个月”趋势包含的自然月数量（含当前月）。 */
    const val RECENT_MONTHS: Int = 6

    /**
     * 计算一份联系统计快照。
     *
     * @param logs 全部联系记录（任意顺序；可按 scope 包含其他人物，计算时会按 [ContactStatsRequest.scope] 过滤）
     * @param people 家庭人物名册（全部人物范围下每人都会出现在 [ContactStatsSnapshot.personStats]，无记录为 0 次）
     * @param request 统计范围、日期范围与排序方式
     * @param nowMillis 当前时刻（epoch 毫秒）；晚于它的记录一律排除
     * @param zoneId 切分自然日/月/年的时区
     */
    fun calculate(
        logs: List<ContactLog>,
        people: List<Person>,
        request: ContactStatsRequest,
        nowMillis: Long,
        zoneId: ZoneId
    ): ContactStatsSnapshot {
        val today = ContactStatsRangeResolver.today(nowMillis, zoneId)
        val resolvedRange = ContactStatsRangeResolver.resolve(request.range, nowMillis, zoneId)
        val roster = when (val scope = request.scope) {
            ContactStatsScope.AllFamily -> people.distinctBy { it.id }
            is ContactStatsScope.Person ->
                people.filter { it.id == scope.personId }.distinctBy { it.id }
        }

        // 先按统计对象过滤并排除未来记录；rangeLogs 再按日期范围过滤。
        val scopedNonFutureLogs = logs.filter { log ->
            log.atMillis <= nowMillis && when (val scope = request.scope) {
                ContactStatsScope.AllFamily -> true
                is ContactStatsScope.Person -> log.personId == scope.personId
            }
        }
        val rangeLogs = scopedNonFutureLogs.filter { inRange(it.atMillis, resolvedRange) }
        val rangeLogsByPerson = rangeLogs.groupBy { it.personId }
        val allTimeLastByPerson = scopedNonFutureLogs.groupBy { it.personId }
            .mapValues { (_, list) -> list.maxOf { it.atMillis } }

        val distinctDates = rangeLogs.map { ContactStatsTime.localDateOf(it.atMillis, zoneId) }
            .distinct()
            .sorted()
        val lastContactAt = rangeLogs.maxOfOrNull { it.atMillis }
        val lastContactDate = lastContactAt?.let {
            ContactStatsTime.localDateOf(it, zoneId)
        }
        val allTimeLastContactAt = scopedNonFutureLogs.maxOfOrNull { it.atMillis }
        val allTimeLastContactDate = allTimeLastContactAt?.let {
            ContactStatsTime.localDateOf(it, zoneId)
        }

        val personStats = roster.map { person ->
            personStatsOf(
                person = person,
                rangeLogs = rangeLogsByPerson[person.id].orEmpty(),
                allTimeLastAt = allTimeLastByPerson[person.id],
                today = today,
                zoneId = zoneId
            )
        }.sortedWith(comparatorFor(request.sort))

        val suggestions = if (request.scope == ContactStatsScope.AllFamily) {
            roster.asSequence()
                .filter { ContactSchedule.eligible(it) }
                .map { person ->
                    val lastAt = allTimeLastByPerson[person.id]
                    ContactSuggestion(
                        personId = person.id,
                        name = person.name,
                        lastContactAtMillis = lastAt,
                        daysSinceLastContact = lastAt?.let {
                            daysBetweenLocalDates(
                                ContactStatsTime.localDateOf(it, zoneId), today
                            )
                        }
                    )
                }
                .sortedWith(suggestionComparator())
                .toList()
        } else {
            emptyList()
        }

        return ContactStatsSnapshot(
            scope = request.scope,
            range = request.range,
            resolvedRange = resolvedRange,
            today = today,
            zoneId = zoneId,
            totalContacts = rangeLogs.size,
            contactedPersonCount = rangeLogs.mapTo(HashSet()) { it.personId }.size,
            contactDayCount = distinctDates.size,
            methodStats = methodStatsOf(rangeLogs),
            averageIntervalDays = averageIntervalDaysOf(distinctDates),
            lastContactAtMillis = lastContactAt,
            daysSinceLastContact = lastContactDate?.let {
                daysBetweenLocalDates(it, today)
            },
            allTimeLastContactAtMillis = allTimeLastContactAt,
            allTimeDaysSinceLastContact = allTimeLastContactDate?.let {
                daysBetweenLocalDates(it, today)
            },
            personStats = personStats,
            dailyTrend = dailyTrendOf(rangeLogs, resolvedRange, today, zoneId),
            monthlyTrend = monthlyTrendOf(rangeLogs, resolvedRange, today, zoneId),
            recentSixMonthTrend = recentSixMonthTrendOf(
                scopedNonFutureLogs, today, zoneId
            ),
            contactSuggestions = suggestions
        )
    }

    /** 记录是否落在解析后的半开日期区间 `[start, end)` 内（不含未来由调用方保证）。 */
    private fun inRange(
        atMillis: Long,
        range: ResolvedContactStatsRange
    ): Boolean {
        val start = range.startMillisInclusive
        return (start == null || atMillis >= start) &&
            atMillis < range.endMillisExclusive
    }

    /** 某个人物在统计范围内的明细统计。 */
    private fun personStatsOf(
        person: Person,
        rangeLogs: List<ContactLog>,
        allTimeLastAt: Long?,
        today: LocalDate,
        zoneId: ZoneId
    ): PersonContactStats {
        val distinctDates = rangeLogs
            .map { ContactStatsTime.localDateOf(it.atMillis, zoneId) }
            .distinct()
            .sorted()
        val lastAt = rangeLogs.maxOfOrNull { it.atMillis }
        val lastDate = lastAt?.let { ContactStatsTime.localDateOf(it, zoneId) }
        val allTimeLastDate = allTimeLastAt?.let {
            ContactStatsTime.localDateOf(it, zoneId)
        }
        return PersonContactStats(
            personId = person.id,
            name = person.name,
            isSelf = person.isSelf,
            livingStatus = person.livingStatus,
            contactCount = rangeLogs.size,
            contactDayCount = distinctDates.size,
            methodStats = methodStatsOf(rangeLogs),
            lastContactAtMillis = lastAt,
            daysSinceLastContact = lastDate?.let { daysBetweenLocalDates(it, today) },
            averageIntervalDays = averageIntervalDaysOf(distinctDates),
            allTimeLastContactAtMillis = allTimeLastAt,
            allTimeDaysSinceLastContact = allTimeLastDate?.let {
                daysBetweenLocalDates(it, today)
            },
            eligibleForSuggestion = ContactSchedule.eligible(person)
        )
    }

    /** 五种联系方式全部列出（enum 顺序）；总次数为零时占比均为 0.0。 */
    private fun methodStatsOf(logs: List<ContactLog>): List<ContactMethodStat> {
        val counts = IntArray(ContactMethod.entries.size)
        val indexOf = ContactMethod.entries.withIndex().associate { it.value to it.index }
        logs.forEach { log -> counts[indexOf.getValue(log.method)]++ }
        val total = logs.size
        return ContactMethod.entries.mapIndexed { index, method ->
            val count = counts[index]
            ContactMethodStat(
                method = method,
                count = count,
                share = if (total == 0) 0.0 else count.toDouble() / total
            )
        }
    }

    /**
     * 不同联系自然日之间的平均间隔天数。
     * 输入必须已去重并升序；不足两个自然日返回 null。
     */
    private fun averageIntervalDaysOf(sortedDistinctDates: List<LocalDate>): Double? {
        if (sortedDistinctDates.size < 2) return null
        var totalDays = 0L
        for (i in 1 until sortedDistinctDates.size) {
            totalDays += ChronoUnit.DAYS.between(
                sortedDistinctDates[i - 1], sortedDistinctDates[i]
            )
        }
        return totalDays.toDouble() / (sortedDistinctDates.size - 1)
    }

    /** 两个本地自然日之间相差的天数（end - start）。 */
    private fun daysBetweenLocalDates(start: LocalDate, end: LocalDate): Int =
        ChronoUnit.DAYS.between(start, end).toInt()

    /**
     * 按自然日聚合趋势：升序、补齐有效时间范围内的每一天。
     *
     * - 有明确开始日的范围：区间为 `[开始日, min(范围最后一天, 今天)]`，即使无记录也补零；
     * - 全部历史范围：从范围内最早有效记录日补齐到今天；无有效记录返回空列表。
     */
    private fun dailyTrendOf(
        rangeLogs: List<ContactLog>,
        range: ResolvedContactStatsRange,
        today: LocalDate,
        zoneId: ZoneId
    ): List<ContactTrendPoint> {
        val start = range.startInclusive
            ?: rangeLogs.minOfOrNull {
                ContactStatsTime.localDateOf(it.atMillis, zoneId)
            }
            ?: return emptyList()
        val end = minOf(range.endExclusive.minusDays(1), today)
        if (end < start) return emptyList()
        val counts = HashMap<LocalDate, Int>()
        rangeLogs.forEach { log ->
            val date = ContactStatsTime.localDateOf(log.atMillis, zoneId)
            counts[date] = (counts[date] ?: 0) + 1
        }
        val dayCount = ChronoUnit.DAYS.between(start, end).toInt()
        return (0..dayCount).map { offset ->
            val date = start.plusDays(offset.toLong())
            ContactTrendPoint(periodStart = date, count = counts[date] ?: 0)
        }
    }

    /**
     * 按自然月聚合趋势：升序、补齐有效时间范围内的每个月。
     *
     * - 有明确开始日的范围：区间为 `[开始月, min(范围最后一天, 今天) 所在月]`，无记录月补零；
     * - 全部历史范围：从最早有效记录所在月补齐到本月；无有效记录返回空列表。
     */
    private fun monthlyTrendOf(
        rangeLogs: List<ContactLog>,
        range: ResolvedContactStatsRange,
        today: LocalDate,
        zoneId: ZoneId
    ): List<ContactTrendPoint> {
        val startDate = range.startInclusive
            ?: rangeLogs.minOfOrNull {
                ContactStatsTime.localDateOf(it.atMillis, zoneId)
            }
            ?: return emptyList()
        val endDate = minOf(range.endExclusive.minusDays(1), today)
        if (endDate < startDate) return emptyList()
        val startMonth = YearMonth.from(startDate)
        val endMonth = YearMonth.from(endDate)
        val counts = HashMap<YearMonth, Int>()
        rangeLogs.forEach { log ->
            val month = YearMonth.from(
                ContactStatsTime.localDateOf(log.atMillis, zoneId)
            )
            counts[month] = (counts[month] ?: 0) + 1
        }
        val monthCount = ChronoUnit.MONTHS.between(startMonth, endMonth).toInt()
        return (0..monthCount).map { offset ->
            val month = startMonth.plusMonths(offset.toLong())
            ContactTrendPoint(periodStart = month.atDay(1), count = counts[month] ?: 0)
        }
    }

    /**
     * 最近六个自然月（含当前月）的月度趋势：固定 6 个桶，缺失月份补 0。
     * 只使用已按 scope 过滤、且不晚于当前时刻的记录，不受所选日期范围影响。
     */
    private fun recentSixMonthTrendOf(
        scopedNonFutureLogs: List<ContactLog>,
        today: LocalDate,
        zoneId: ZoneId
    ): List<ContactTrendPoint> {
        val currentMonth = YearMonth.from(today)
        val firstMonth = currentMonth.minusMonths((RECENT_MONTHS - 1).toLong())
        val counts = HashMap<YearMonth, Int>()
        scopedNonFutureLogs.forEach { log ->
            val month = YearMonth.from(
                ContactStatsTime.localDateOf(log.atMillis, zoneId)
            )
            if (month >= firstMonth && month <= currentMonth) {
                counts[month] = (counts[month] ?: 0) + 1
            }
        }
        return (0 until RECENT_MONTHS).map { offset ->
            val month = firstMonth.plusMonths(offset.toLong())
            ContactTrendPoint(periodStart = month.atDay(1), count = counts[month] ?: 0)
        }
    }

    /** 人物统计行排序（只用统计范围内字段；相同值按姓名、id 稳定排序）。 */
    private fun comparatorFor(sort: ContactStatsSort): Comparator<PersonContactStats> =
        when (sort) {
            ContactStatsSort.CONTACT_COUNT_DESC ->
                compareByDescending<PersonContactStats> { it.contactCount }
                    .thenByDescending { it.lastContactAtMillis ?: Long.MIN_VALUE }
                    .thenBy { it.name }
                    .thenBy { it.personId }
            ContactStatsSort.LATEST_CONTACT_DESC ->
                compareBy<PersonContactStats> { it.lastContactAtMillis == null }
                    .thenByDescending { it.lastContactAtMillis ?: Long.MIN_VALUE }
                    .thenByDescending { it.contactCount }
                    .thenBy { it.name }
                    .thenBy { it.personId }
            ContactStatsSort.LONGEST_UNCONTACTED_FIRST ->
                compareBy<PersonContactStats> { it.lastContactAtMillis != null }
                    .thenBy { it.lastContactAtMillis ?: Long.MIN_VALUE }
                    .thenBy { it.name }
                    .thenBy { it.personId }
        }

    /** 待联系建议排序：从未联系最前，其余最近联系越早越前。 */
    private fun suggestionComparator(): Comparator<ContactSuggestion> =
        compareBy<ContactSuggestion> { it.lastContactAtMillis != null }
            .thenBy { it.lastContactAtMillis ?: Long.MIN_VALUE }
            .thenBy { it.name }
            .thenBy { it.personId }
}
