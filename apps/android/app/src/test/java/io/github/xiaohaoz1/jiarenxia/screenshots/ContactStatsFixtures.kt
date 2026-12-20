package io.github.xiaohaoz1.jiarenxia.screenshots

import io.github.xiaohaoz1.jiarenxia.core.kinship.FamilyGraph
import io.github.xiaohaoz1.jiarenxia.core.kinship.KinshipEngine
import io.github.xiaohaoz1.jiarenxia.core.model.ContactLog
import io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod
import io.github.xiaohaoz1.jiarenxia.core.model.Gender
import io.github.xiaohaoz1.jiarenxia.core.model.LivingStatus
import io.github.xiaohaoz1.jiarenxia.core.model.Person
import io.github.xiaohaoz1.jiarenxia.core.model.Relationship
import io.github.xiaohaoz1.jiarenxia.core.model.RelationshipType
import io.github.xiaohaoz1.jiarenxia.core.model.RelativeAgeOrder
import io.github.xiaohaoz1.jiarenxia.data.ContactPlan
import io.github.xiaohaoz1.jiarenxia.domain.FamilyOrdering
import io.github.xiaohaoz1.jiarenxia.domain.FamilyOverview
import io.github.xiaohaoz1.jiarenxia.domain.PersonOverview
import io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsCalculator
import io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsRange as CoreRange
import io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsRequest
import io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsScope
import io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsSort as CoreSort
import io.github.xiaohaoz1.jiarenxia.ui.contactstats.ContactStatsRange
import io.github.xiaohaoz1.jiarenxia.ui.contactstats.ContactStatsSort
import io.github.xiaohaoz1.jiarenxia.ui.contactstats.ContactStatsUiState
import io.github.xiaohaoz1.jiarenxia.ui.contactstats.buildContactStatsUiState
import java.time.LocalDate
import java.time.ZoneId

/**
 * 联系统计截图与测试用的合成家庭（全部虚构姓名，不含真实用户资料）。
 * 固定日期 2026-10-20，合成联系记录与周期由真实统计引擎计算。
 */
internal object ContactStatsFixtures {

    val today: LocalDate = LocalDate.of(2026, 10, 20)
    val zone: ZoneId get() = ZoneId.systemDefault()

    fun at(date: LocalDate, hour: Int = 10): Long =
        date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    fun nowMillis(atToday: LocalDate = today): Long = at(atToday, 19)

    val me = Person(id = "me", name = "林川", gender = Gender.MALE, isSelf = true)
    val mom = Person(id = "mom", name = "周婉清", gender = Gender.FEMALE)
    val dad = Person(id = "dad", name = "林建国", gender = Gender.MALE)
    val sister = Person(id = "sister", name = "林知夏", gender = Gender.FEMALE)
    val wife = Person(id = "wife", name = "苏念安", gender = Gender.FEMALE)
    val grandma = Person(id = "grandma", name = "沈玉兰", gender = Gender.FEMALE)
    val grandpa = Person(
        id = "grandpa", name = "林福安", gender = Gender.MALE,
        livingStatus = LivingStatus.DECEASED
    )
    val longName = Person(
        id = "long", name = "欧阳夏侯司徒长风", gender = Gender.MALE
    )

    private fun rel(
        s: String, t: String, type: RelationshipType,
        order: RelativeAgeOrder? = null
    ) = Relationship("r-$s-$t-$type", s, t, type, order)

    fun graph(): FamilyGraph = FamilyGraph(
        persons = listOf(me, mom, dad, sister, wife, grandma, grandpa, longName),
        relationships = listOf(
            rel("mom", "me", RelationshipType.PARENT),
            rel("dad", "me", RelationshipType.PARENT),
            rel("grandpa", "dad", RelationshipType.PARENT),
            rel("sister", "me", RelationshipType.SIBLING, RelativeAgeOrder.YOUNGER),
            rel("me", "wife", RelationshipType.SPOUSE),
            rel("long", "wife", RelationshipType.SIBLING, RelativeAgeOrder.OLDER)
        )
    )

    fun overview(): FamilyOverview {
        val g = graph()
        val engine = KinshipEngine()
        val self = g.persons.first { it.isSelf }
        val results = engine.resolveAll(g, self.id)
        val byId = g.persons.associate { p ->
            p.id to PersonOverview(p, results.getValue(p.id))
        }
        val rest = byId.values.filter { it.person.id != self.id }
        return FamilyOverview(
            self = byId.getValue(self.id),
            graph = g,
            byId = byId,
            core = FamilyOrdering.core(rest.filter { it.result.coreGroup != null }, byId),
            others = FamilyOrdering.others(rest.filter { it.result.coreGroup == null })
        )
    }

    private val methodCycle = listOf(
        ContactMethod.CALL,
        ContactMethod.MESSAGE,
        ContactMethod.CALL,
        ContactMethod.VISIT,
        ContactMethod.MESSAGE,
        ContactMethod.VIDEO,
        ContactMethod.CALL,
        ContactMethod.OTHER
    )

    private fun daysInMonth(
        year: Int, month: Int, count: Int, lastDay: Int = 26
    ): List<LocalDate> {
        if (count <= 0) return emptyList()
        if (count == 1) return listOf(LocalDate.of(year, month, lastDay))
        return (0 until count).map { i ->
            val day = 1 + (i * (lastDay - 1)) / (count - 1)
            LocalDate.of(year, month, day)
        }
    }

    private fun addLogs(
        out: MutableList<ContactLog>,
        personId: String,
        dates: List<LocalDate>,
        offset: Int,
        notes: Map<LocalDate, String> = emptyMap()
    ) {
        dates.forEachIndexed { index, day ->
            out += ContactLog(
                id = "log-$personId-${out.size}-$index",
                personId = personId,
                atMillis = at(day, 9 + (index % 8)),
                method = methodCycle[(index + offset) % methodCycle.size],
                note = notes[day]
            )
        }
    }

    private fun earlierThisYear(
        year: Int, count: Int, months: List<Int>
    ): List<LocalDate> = (0 until count).map { i ->
        val month = months[i % months.size]
        val day = 3 + ((i / months.size) * 5 + (i * 3)) % 23
        LocalDate.of(year, month, day)
    }

    private fun previousYear(year: Int, count: Int): List<LocalDate> =
        (0 until count).map { i ->
            val month = (i % 12) + 1
            val day = 2 + ((i / 12) * 4 + i) % 24
            LocalDate.of(year, month, day)
        }

    /** 全家合成联系记录（mom 126 / dad 21 / sister 15 / wife 60 / grandma 9 / long 3）。 */
    fun familyLogs(): List<ContactLog> {
        val out = mutableListOf<ContactLog>()
        val year = today.year
        val month = today.monthValue
        val momNotes = mapOf(
            LocalDate.of(year, 10, 17) to "打电话问了降压药还有没有",
            LocalDate.of(year, 10, 14) to "说了周末回家吃饭",
            LocalDate.of(year, 10, 10) to "提醒天气转凉加衣服"
        )
        addLogs(
            out, "mom",
            daysInMonth(year, 5, 6) + daysInMonth(year, 6, 8) +
                daysInMonth(year, 8, 10) + daysInMonth(year, 9, 8) +
                daysInMonth(year, month, 6, lastDay = 17) +
                earlierThisYear(year, 10, listOf(1, 2, 3, 4)) +
                previousYear(year - 1, 78),
            offset = 0, notes = momNotes
        )
        addLogs(
            out, "dad",
            daysInMonth(year, 5, 3) + daysInMonth(year, 6, 4) +
                daysInMonth(year, 8, 5) + daysInMonth(year, 9, 4, lastDay = 27) +
                earlierThisYear(year, 5, listOf(1, 2, 3, 4)),
            offset = 2
        )
        addLogs(
            out, "sister",
            daysInMonth(year, 5, 2) + daysInMonth(year, 6, 3) +
                daysInMonth(year, 8, 2) + daysInMonth(year, 9, 3) +
                daysInMonth(year, month, 4, lastDay = 19) +
                earlierThisYear(year, 1, listOf(2)),
            offset = 4
        )
        addLogs(
            out, "wife",
            daysInMonth(year, 5, 10) + daysInMonth(year, 6, 10) +
                daysInMonth(year, 8, 12) + daysInMonth(year, 9, 12) +
                daysInMonth(year, month, 8, lastDay = today.dayOfMonth) +
                earlierThisYear(year, 8, listOf(1, 2, 3, 4)),
            offset = 1
        )
        addLogs(
            out, "grandma",
            daysInMonth(year, 5, 1) + daysInMonth(year, 6, 2) +
                daysInMonth(year, 8, 3, lastDay = 31) +
                earlierThisYear(year, 3, listOf(1, 2, 3)),
            offset = 3
        )
        addLogs(
            out, "long",
            daysInMonth(year, 6, 2) + daysInMonth(year, 8, 1, lastDay = 15),
            offset = 5
        )
        // 让最新一条（10/17）为电话，人物详情卡显示“3 天前 · 电话”。
        val idx = out.indexOfFirst {
            it.personId == "mom" &&
                java.time.Instant.ofEpochMilli(it.atMillis)
                    .atZone(zone).toLocalDate() == LocalDate.of(year, month, 17)
        }
        if (idx >= 0) out[idx] = out[idx].copy(method = ContactMethod.CALL)
        return out
    }

    fun familyPlans(): List<ContactPlan> = listOf(
        ContactPlan("mom", 7, at(today.minusDays(90))),
        ContactPlan("dad", 14, at(today.minusDays(120))),
        ContactPlan("grandma", 30, at(today.minusDays(150)))
    )

    private fun ContactStatsRange.toCore(): CoreRange = when (this) {
        ContactStatsRange.THIS_MONTH -> CoreRange.ThisMonth
        ContactStatsRange.LAST_30_DAYS -> CoreRange.Last30Days
        ContactStatsRange.THIS_YEAR -> CoreRange.ThisYear
        ContactStatsRange.ALL -> CoreRange.All
    }

    private fun ContactStatsSort.toCore(): CoreSort = when (this) {
        ContactStatsSort.COUNT -> CoreSort.CONTACT_COUNT_DESC
        ContactStatsSort.RECENT -> CoreSort.LATEST_CONTACT_DESC
        ContactStatsSort.LONGEST -> CoreSort.LONGEST_UNCONTACTED_FIRST
    }

    fun buildUiState(
        selectedPersonId: String? = null,
        range: ContactStatsRange = ContactStatsRange.ALL,
        sort: ContactStatsSort = ContactStatsSort.COUNT,
        logs: List<ContactLog> = familyLogs(),
        plans: List<ContactPlan> = familyPlans(),
        overview: FamilyOverview = overview(),
        atToday: LocalDate = today
    ): ContactStatsUiState {
        val request = ContactStatsRequest(
            scope = if (selectedPersonId == null) ContactStatsScope.AllFamily
            else ContactStatsScope.Person(selectedPersonId),
            range = range.toCore(),
            sort = sort.toCore()
        )
        val snapshot = ContactStatsCalculator.calculate(
            logs = logs,
            people = overview.graph.persons,
            request = request,
            nowMillis = nowMillis(atToday),
            zoneId = zone
        )
        val records = if (selectedPersonId == null) emptyList()
        else logs.filter { it.personId == selectedPersonId }
            .sortedByDescending { it.atMillis }
        return buildContactStatsUiState(
            selectedPersonId = selectedPersonId,
            range = range,
            sort = sort,
            snapshot = snapshot,
            plans = plans,
            overview = overview,
            records = records
        )
    }

    /** 单人短记录（12 条，展示常规单人统计）。 */
    fun singleShortLogs(): List<ContactLog> {
        val out = mutableListOf<ContactLog>()
        val year = today.year
        val month = today.monthValue
        addLogs(
            out, "mom",
            daysInMonth(year, 8, 2) + daysInMonth(year, 9, 4) +
                daysInMonth(year, month, 6, lastDay = 17),
            offset = 0,
            notes = mapOf(
                LocalDate.of(year, 10, 17) to "讲了一下最近的身体情况",
                LocalDate.of(year, 10, 10) to "约好周末回家吃饭"
            )
        )
        return out
    }

    /** 大量联系记录：mom 126 条。 */
    fun manyLogs(): List<ContactLog> = familyLogs()

    /** 长姓名 + 四位数以上次数（长名 1236 次、妈妈 1024 次）。 */
    fun longValueLogs(): List<ContactLog> {
        val out = mutableListOf<ContactLog>()
        val year = today.year
        val month = today.monthValue
        fun bulk(personId: String, total: Int, offset: Int) {
            val recentMonths = listOf(5, 6, 7, 8, 9, 10)
            val perMonth = IntArray(recentMonths.size)
            var remaining = total
            for (i in recentMonths.indices) {
                val n = if (i == recentMonths.lastIndex) {
                    remaining
                } else {
                    (total / recentMonths.size).coerceAtMost(remaining)
                }
                perMonth[i] = n
                remaining -= n
            }
            recentMonths.forEachIndexed { idx, m ->
                val dates = daysInMonth(
                    year, m, perMonth[idx],
                    lastDay = if (m == month) today.dayOfMonth else 26
                )
                dates.forEachIndexed { i, day ->
                    out += ContactLog(
                        id = "long-$personId-$idx-$i",
                        personId = personId,
                        atMillis = at(day, 8 + (i % 10)),
                        method = methodCycle[(i + offset) % methodCycle.size],
                        note = null
                    )
                }
            }
        }
        bulk("long", 1236, 3)
        bulk("mom", 1024, 0)
        return out
    }

    fun longValuePlans(): List<ContactPlan> = emptyList()
}
