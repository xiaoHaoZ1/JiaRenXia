package io.github.xiaohaoz1.jiarenxia.domain.contactstats

import io.github.xiaohaoz1.jiarenxia.core.model.ContactLog
import io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod
import io.github.xiaohaoz1.jiarenxia.core.model.Gender
import io.github.xiaohaoz1.jiarenxia.core.model.LivingStatus
import io.github.xiaohaoz1.jiarenxia.core.model.Person
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 联系统计纯 JVM 计算测试（合成数据；固定时刻与时区）。 */
class ContactStatsCalculatorTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")

    private fun millis(
        year: Int,
        month: Int,
        day: Int,
        hour: Int = 12,
        minute: Int = 0,
        second: Int = 0,
        nano: Int = 0,
        atZone: ZoneId = zone
    ): Long = LocalDateTime.of(year, month, day, hour, minute, second, nano)
        .atZone(atZone).toInstant().toEpochMilli()

    private fun person(
        id: String,
        name: String = id,
        isSelf: Boolean = false,
        livingStatus: LivingStatus = LivingStatus.ALIVE
    ): Person = Person(
        id = id,
        name = name,
        gender = Gender.MALE,
        livingStatus = livingStatus,
        isSelf = isSelf
    )

    private fun log(
        id: String,
        personId: String,
        atMillis: Long,
        method: ContactMethod = ContactMethod.CALL
    ): ContactLog = ContactLog(
        id = id,
        personId = personId,
        atMillis = atMillis,
        method = method,
        note = null
    )

    private fun request(
        range: ContactStatsRange = ContactStatsRange.All,
        scope: ContactStatsScope = ContactStatsScope.AllFamily,
        sort: ContactStatsSort = ContactStatsSort.CONTACT_COUNT_DESC
    ) = ContactStatsRequest(scope = scope, range = range, sort = sort)

    private fun calculate(
        logs: List<ContactLog>,
        people: List<Person>,
        range: ContactStatsRange = ContactStatsRange.All,
        scope: ContactStatsScope = ContactStatsScope.AllFamily,
        sort: ContactStatsSort = ContactStatsSort.CONTACT_COUNT_DESC,
        nowMillis: Long,
        zoneId: ZoneId = zone
    ) = ContactStatsCalculator.calculate(
        logs = logs,
        people = people,
        request = request(range, scope, sort),
        nowMillis = nowMillis,
        zoneId = zoneId
    )

    // ---------- 空记录 / 零占比 ----------

    @Test
    fun 空记录全零_五人方式全列出_占比分母为零安全_近期趋势补零() {
        val now = millis(2026, 3, 15, 10)
        val people = listOf(person("me", "我", isSelf = true), person("mom", "妈妈"))
        val snapshot = calculate(
            logs = emptyList(), people = people,
            range = ContactStatsRange.ThisMonth, nowMillis = now
        )

        assertEquals(0, snapshot.totalContacts)
        assertEquals(0, snapshot.contactedPersonCount)
        assertEquals(0, snapshot.contactDayCount)
        assertNull(snapshot.averageIntervalDays)
        assertNull(snapshot.lastContactAtMillis)
        assertNull(snapshot.daysSinceLastContact)
        assertNull(snapshot.allTimeLastContactAtMillis)
        assertNull(snapshot.allTimeDaysSinceLastContact)
        assertEquals(ContactMethod.entries, snapshot.methodStats.map { it.method })
        assertTrue(snapshot.methodStats.all { it.count == 0 && it.share == 0.0 && it.sharePercent == 0.0 })

        // 本月 3/1..3/15 全部补 0
        assertEquals(15, snapshot.dailyTrend.size)
        assertEquals(LocalDate.of(2026, 3, 1), snapshot.dailyTrend.first().periodStart)
        assertEquals(LocalDate.of(2026, 3, 15), snapshot.dailyTrend.last().periodStart)
        assertTrue(snapshot.dailyTrend.all { it.count == 0 })
        assertEquals(
            listOf(ContactTrendPoint(LocalDate.of(2026, 3, 1), 0)),
            snapshot.monthlyTrend
        )

        // 最近六个月：2025-10 .. 2026-03，缺失月份补 0
        assertEquals(
            listOf(
                LocalDate.of(2025, 10, 1), LocalDate.of(2025, 11, 1),
                LocalDate.of(2025, 12, 1), LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 3, 1)
            ),
            snapshot.recentSixMonthTrend.map { it.periodStart }
        )
        assertTrue(snapshot.recentSixMonthTrend.all { it.count == 0 })

        // 无记录人物也展示为 0 次；待联系建议剔除本人
        assertEquals(1, snapshot.personStats.size)
        assertTrue(snapshot.personStats.all { it.contactCount == 0 })
        assertEquals(listOf("mom"), snapshot.contactSuggestions.map { it.personId })
        assertNull(snapshot.contactSuggestions.single().lastContactAtMillis)

        // 全部历史 + 空记录：日/月趋势为空，六个月趋势仍为 6 个 0
        val allEmpty = calculate(
            logs = emptyList(), people = emptyList(),
            range = ContactStatsRange.All, nowMillis = now
        )
        assertTrue(allEmpty.dailyTrend.isEmpty())
        assertTrue(allEmpty.monthlyTrend.isEmpty())
        assertEquals(6, allEmpty.recentSixMonthTrend.size)
        assertTrue(allEmpty.contactSuggestions.isEmpty())
    }

    // ---------- 同日多条 / 联系天数 / 平均间隔 ----------

    @Test
    fun 同日多条分别计数_联系天数按自然日去重_方法占比正确() {
        val now = millis(2026, 3, 15, 10)
        val momLogs = listOf(
            log("l1", "mom", millis(2026, 3, 10, 9), ContactMethod.CALL),
            log("l2", "mom", millis(2026, 3, 10, 10), ContactMethod.CALL),
            log("l3", "mom", millis(2026, 3, 10, 11), ContactMethod.MESSAGE)
        )
        val logs = momLogs + log("l4", "dad", millis(2026, 3, 10, 12), ContactMethod.VISIT)
        val snapshot = calculate(
            logs = logs,
            people = listOf(person("mom", "妈妈"), person("dad", "爸爸")),
            nowMillis = now
        )

        assertEquals(4, snapshot.totalContacts)
        assertEquals(2, snapshot.contactedPersonCount)
        assertEquals(1, snapshot.contactDayCount)
        // 只有一个联系自然日 → 平均间隔为空
        assertNull(snapshot.averageIntervalDays)

        val methods = snapshot.methodStats.associateBy { it.method }
        assertEquals(2, methods.getValue(ContactMethod.CALL).count)
        assertEquals(0.5, methods.getValue(ContactMethod.CALL).share, 1e-9)
        assertEquals(1, methods.getValue(ContactMethod.VISIT).count)
        assertEquals(0.25, methods.getValue(ContactMethod.VISIT).share, 1e-9)
        assertEquals(1, methods.getValue(ContactMethod.MESSAGE).count)
        assertEquals(0.25, methods.getValue(ContactMethod.MESSAGE).share, 1e-9)
        assertEquals(0, methods.getValue(ContactMethod.VIDEO).count)
        assertEquals(0.0, methods.getValue(ContactMethod.VIDEO).share, 0.0)
        assertEquals(0, methods.getValue(ContactMethod.OTHER).count)
        assertEquals(
            1.0, snapshot.methodStats.sumOf { it.share }, 1e-9
        )

        val mom = snapshot.personStats.first { it.personId == "mom" }
        assertEquals(3, mom.contactCount)
        assertEquals(1, mom.contactDayCount)
        assertNull(mom.averageIntervalDays)
        assertEquals(millis(2026, 3, 10, 11), mom.lastContactAtMillis)
        assertEquals(5, mom.daysSinceLastContact)

        assertEquals(5, snapshot.daysSinceLastContact)
        assertEquals(millis(2026, 3, 10, 12), snapshot.lastContactAtMillis)
    }

    @Test
    fun 不同联系自然日之间的平均间隔_不足两个为空_同日多条不影响() {
        val now = millis(2026, 3, 25, 10)
        val people = listOf(person("p", "甲"))

        val oneDay = calculate(
            logs = listOf(
                log("a", "p", millis(2026, 3, 10, 9)),
                log("b", "p", millis(2026, 3, 10, 20))
            ),
            people = people, nowMillis = now
        )
        assertNull(oneDay.averageIntervalDays)

        val twoDays = calculate(
            logs = listOf(
                log("a", "p", millis(2026, 3, 10, 9)),
                log("b", "p", millis(2026, 3, 10, 20)),
                log("c", "p", millis(2026, 3, 20, 8))
            ),
            people = people, nowMillis = now
        )
        // 3/10 两条只算一个联系日 → 间隔 10 天
        assertEquals(10.0, twoDays.averageIntervalDays!!, 1e-9)

        val threeDays = calculate(
            logs = listOf(
                log("a", "p", millis(2026, 1, 1, 9)),
                log("b", "p", millis(2026, 1, 3, 9)),
                log("c", "p", millis(2026, 1, 1, 20)),
                log("d", "p", millis(2026, 1, 10, 9))
            ),
            people = people, nowMillis = now
        )
        // 日期 1/1、1/3、1/10 → 间隔 2、7 → 平均 4.5
        assertEquals(4.5, threeDays.averageIntervalDays!!, 1e-9)
        assertEquals(3, threeDays.contactDayCount)
        assertEquals(4, threeDays.totalContacts)
    }

    @Test
    fun 平均间隔跨月跨年与闰年() {
        val now = millis(2024, 3, 15, 10)
        val logs = listOf(
            log("a", "p", millis(2023, 12, 30)),
            log("b", "p", millis(2024, 1, 1)),
            log("c", "p", millis(2024, 2, 29)),
            log("d", "p", millis(2024, 3, 1))
        )
        val snapshot = calculate(
            logs = logs, people = listOf(person("p")), nowMillis = now
        )
        // 间隔：2、59、1 → 总和 62 / 3
        assertEquals(62.0 / 3.0, snapshot.averageIntervalDays!!, 1e-9)
        assertEquals(4, snapshot.contactDayCount)
        assertEquals(4, snapshot.totalContacts)
    }

    // ---------- 日期范围：本月 / 近30天 / 今年 / 全部 / 自定义 ----------

    @Test
    fun 本月近30天今年全部的范围口径() {
        val now = millis(2026, 3, 15, 10)
        val logs = listOf(
            log("prevYear", "p", millis(2025, 12, 31, 23, 59, 59, 999_000_000)),
            log("jan1", "p", millis(2026, 1, 1, 0)),
            log("feb13", "p", millis(2026, 2, 13, 23, 59, 59, 999_000_000)),
            log("feb14", "p", millis(2026, 2, 14, 0)),
            log("feb28", "p", millis(2026, 2, 28, 23, 59, 59, 999_000_000)),
            log("mar1", "p", millis(2026, 3, 1, 0)),
            log("mar15", "p", millis(2026, 3, 15, 9)),
            log("future", "p", millis(2026, 3, 16, 0))
        )
        val people = listOf(person("p"))

        val month = calculate(logs, people, ContactStatsRange.ThisMonth, nowMillis = now)
        assertEquals(2, month.totalContacts) // 3/1、3/15
        assertEquals(
            ResolvedContactStatsRange(
                LocalDate.of(2026, 3, 1), LocalDate.of(2026, 4, 1), zone
            ),
            month.resolvedRange
        )

        val last30 = calculate(logs, people, ContactStatsRange.Last30Days, nowMillis = now)
        // 今天及之前 29 天：2/14 00:00 起（包含）到 3/15（3/16 零点不含）
        assertEquals(4, last30.totalContacts) // 2/14、2/28、3/1、3/15
        assertEquals(LocalDate.of(2026, 2, 14), last30.resolvedRange.startInclusive)
        assertEquals(LocalDate.of(2026, 3, 16), last30.resolvedRange.endExclusive)
        assertEquals(30, last30.dailyTrend.size)
        assertEquals(LocalDate.of(2026, 2, 14), last30.dailyTrend.first().periodStart)
        assertEquals(LocalDate.of(2026, 3, 15), last30.dailyTrend.last().periodStart)
        // 2/13 23:59:59.999 不在近 30 天内
        assertTrue(last30.dailyTrend.none { it.periodStart == LocalDate.of(2026, 2, 13) })

        val year = calculate(logs, people, ContactStatsRange.ThisYear, nowMillis = now)
        assertEquals(6, year.totalContacts) // 1/1、2/13、2/14、2/28、3/1、3/15

        val all = calculate(logs, people, ContactStatsRange.All, nowMillis = now)
        assertEquals(7, all.totalContacts) // 加上 2025-12-31；未来 3/16 始终排除
        assertEquals(7, all.contactDayCount)
        assertEquals(7, all.dailyTrend.sumOf { it.count })
        assertEquals(LocalDate.of(2025, 12, 31), all.dailyTrend.first().periodStart)
        assertEquals(LocalDate.of(2026, 3, 15), all.dailyTrend.last().periodStart)
        // 全部历史也排除未来记录
        assertTrue(all.dailyTrend.last().periodStart <= LocalDate.of(2026, 3, 15))
    }

    @Test
    fun 自定义范围开始日包含结束日次日零点不包含_反转范围为空() {
        val now = millis(2026, 3, 15, 10)
        val logs = listOf(
            log("before", "p", millis(2026, 1, 31, 23, 59, 59, 999_000_000)),
            log("start", "p", millis(2026, 2, 1, 0)),
            log("end", "p", millis(2026, 2, 28, 23, 59, 59, 999_000_000)),
            log("after", "p", millis(2026, 3, 1, 0))
        )
        val people = listOf(person("p"))
        val snapshot = calculate(
            logs, people,
            ContactStatsRange.Custom(LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 28)),
            nowMillis = now
        )
        assertEquals(2, snapshot.totalContacts)
        assertEquals(
            ResolvedContactStatsRange(
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 3, 1), zone
            ),
            snapshot.resolvedRange
        )
        assertEquals(28, snapshot.dailyTrend.size)
        assertEquals(
            listOf(ContactTrendPoint(LocalDate.of(2026, 2, 1), 2)),
            snapshot.monthlyTrend
        )
        // 单日自定义同样按 [当日零点, 次日零点) 取
        val singleDay = calculate(
            logs, people,
            ContactStatsRange.Custom(LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 1)),
            nowMillis = now
        )
        assertEquals(1, singleDay.totalContacts)

        val reversed = calculate(
            logs, people,
            ContactStatsRange.Custom(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 2, 1)),
            nowMillis = now
        )
        assertEquals(0, reversed.totalContacts)
        assertTrue(reversed.dailyTrend.isEmpty())
        assertTrue(reversed.monthlyTrend.isEmpty())
    }

    @Test
    fun 跨年与闰年范围() {
        // 闰年 2024：2/29 属于 2 月与 2024 年；近 30 天跨入 2/29
        val leapNow = millis(2024, 3, 1, 10)
        val leapLogs = listOf(
            log("prev", "p", millis(2023, 2, 28)),
            log("feb28", "p", millis(2024, 2, 28)),
            log("feb29", "p", millis(2024, 2, 29)),
            log("mar1", "p", millis(2024, 3, 1, 9))
        )
        val leapYear = calculate(
            leapLogs, listOf(person("p")), ContactStatsRange.ThisYear,
            nowMillis = leapNow
        )
        assertEquals(3, leapYear.totalContacts)
        assertEquals(3, leapYear.contactDayCount)
        assertEquals(1.0, leapYear.averageIntervalDays!!, 1e-9)
        assertEquals(
            2,
            leapYear.recentSixMonthTrend.first {
                it.periodStart == LocalDate.of(2024, 2, 1)
            }.count
        )

        val leapLast30 = calculate(
            leapLogs, listOf(person("p")), ContactStatsRange.Last30Days,
            nowMillis = leapNow
        )
        // 2024-03-01 含今天往前 29 天 = 2024-02-01（闰年）；包含 2/28、2/29、3/1
        assertEquals(3, leapLast30.totalContacts)
        assertEquals(LocalDate.of(2024, 2, 1), leapLast30.resolvedRange.startInclusive)
        assertEquals(30, leapLast30.dailyTrend.size)
        assertEquals(1, leapLast30.dailyTrend.first { it.periodStart == LocalDate.of(2024, 2, 29) }.count)

        // 跨年：1 月 1 日零点后的“今年”只含 2026，“近30天”跨年含 2025-12-31
        val newYearNow = millis(2026, 1, 1, 0, 30)
        val newYearLogs = listOf(
            log("dec31", "p", millis(2025, 12, 31, 23, 30)),
            log("jan1", "p", millis(2026, 1, 1, 0, 10))
        )
        val thisYear = calculate(
            newYearLogs, listOf(person("p")), ContactStatsRange.ThisYear,
            nowMillis = newYearNow
        )
        assertEquals(1, thisYear.totalContacts)
        val last30 = calculate(
            newYearLogs, listOf(person("p")), ContactStatsRange.Last30Days,
            nowMillis = newYearNow
        )
        assertEquals(2, last30.totalContacts)
        // 近 30 天跨年，按月趋势补出 2025-12 与 2026-01
        assertEquals(
            listOf(
                ContactTrendPoint(LocalDate.of(2025, 12, 1), 1),
                ContactTrendPoint(LocalDate.of(2026, 1, 1), 1)
            ),
            last30.monthlyTrend
        )
        // 最近六个月跨年：2025-08 .. 2026-01
        assertEquals(
            listOf(
                LocalDate.of(2025, 8, 1), LocalDate.of(2025, 9, 1),
                LocalDate.of(2025, 10, 1), LocalDate.of(2025, 11, 1),
                LocalDate.of(2025, 12, 1), LocalDate.of(2026, 1, 1)
            ),
            last30.recentSixMonthTrend.map { it.periodStart }
        )
        assertEquals(1, last30.recentSixMonthTrend[4].count)
        assertEquals(1, last30.recentSixMonthTrend[5].count)
    }

    @Test
    fun 当前时刻边界_等于当前时刻计入_晚一毫秒为未来排除() {
        val now = millis(2026, 3, 15, 10, 0, 0)
        val logs = listOf(
            log("now", "p", now),
            log("future1ms", "p", now + 1),
            log("tomorrow", "p", millis(2026, 3, 16, 0))
        )
        val snapshot = calculate(
            logs, listOf(person("p")), ContactStatsRange.All, nowMillis = now
        )
        assertEquals(1, snapshot.totalContacts)
        assertEquals(1, snapshot.contactDayCount)
        assertEquals(now, snapshot.lastContactAtMillis)
        assertEquals(0, snapshot.daysSinceLastContact)
        assertEquals(now, snapshot.allTimeLastContactAtMillis)
        assertEquals(listOf(ContactTrendPoint(LocalDate.of(2026, 3, 15), 1)), snapshot.dailyTrend)
        assertEquals(now, snapshot.contactSuggestions.single().lastContactAtMillis)
        // 未来记录不进入任何方法统计/人物统计
        assertEquals(1, snapshot.methodStats.first { it.method == ContactMethod.CALL }.count)
        assertEquals(1, snapshot.personStats.single().contactCount)
    }

    // ---------- 不同时区 ----------

    @Test
    fun 同一时间戳不同时区切分本地自然日与年份_距今天数随之变化() {
        // 2025-12-31 16:30 UTC = 上海 2026-01-01 00:30
        val at = Instant.parse("2025-12-31T16:30:00Z").toEpochMilli()
        val now = Instant.parse("2026-01-01T02:00:00Z").toEpochMilli()
        val logs = listOf(log("l", "p", at))
        val people = listOf(person("p"))

        val shanghai = calculate(
            logs, people, ContactStatsRange.ThisYear,
            nowMillis = now, zoneId = ZoneId.of("Asia/Shanghai")
        )
        assertEquals(1, shanghai.totalContacts)
        assertEquals(LocalDate.of(2026, 1, 1), shanghai.today)
        assertEquals(LocalDate.of(2026, 1, 1), shanghai.dailyTrend.single().periodStart)
        assertEquals(1, shanghai.dailyTrend.single().count)
        assertEquals(0, shanghai.daysSinceLastContact)
        assertEquals(0, shanghai.allTimeDaysSinceLastContact)

        val utc = calculate(
            logs, people, ContactStatsRange.ThisYear,
            nowMillis = now, zoneId = ZoneId.of("UTC")
        )
        assertEquals(0, utc.totalContacts)
        assertEquals(LocalDate.of(2026, 1, 1), utc.today)
        // UTC 下 2026 年 1 月 1 日的日趋势为 0
        assertEquals(1, utc.dailyTrend.size)
        assertEquals(0, utc.dailyTrend.single().count)
        assertNull(utc.lastContactAtMillis)
        // 截至当前（All）在 UTC 下是 2025-12-31，距 2026-01-01 为 1 天
        val utcAll = calculate(
            logs, people, ContactStatsRange.All,
            nowMillis = now, zoneId = ZoneId.of("UTC")
        )
        assertEquals(1, utcAll.totalContacts)
        assertEquals(LocalDate.of(2025, 12, 31), utcAll.dailyTrend.first().periodStart)
        assertEquals(1, utcAll.daysSinceLastContact)

        // 上海零点整（16:00Z）属于 1 月 1 日；UTC 仍是 12 月 31 日
        val midnightShanghai = Instant.parse("2025-12-31T16:00:00Z").toEpochMilli()
        val shanghaiMidnight = calculate(
            listOf(log("m", "p", midnightShanghai)), people,
            ContactStatsRange.ThisYear, nowMillis = now,
            zoneId = ZoneId.of("Asia/Shanghai")
        )
        val utcMidnight = calculate(
            listOf(log("m", "p", midnightShanghai)), people,
            ContactStatsRange.ThisYear, nowMillis = now, zoneId = ZoneId.of("UTC")
        )
        assertEquals(1, shanghaiMidnight.totalContacts)
        assertEquals(0, utcMidnight.totalContacts)
    }

    // ---------- 删除 / 补记 / 排序 ----------

    @Test
    fun 删除记录与历史补记后重算_同日多条不改变平均间隔() {
        val now = millis(2026, 3, 15, 10)
        val people = listOf(person("p"))
        val jan1 = log("l1", "p", millis(2026, 1, 1))
        val jan10 = log("l2", "p", millis(2026, 1, 10))
        val jan10b = log("l2b", "p", millis(2026, 1, 10, 18))
        val jan20 = log("l3", "p", millis(2026, 1, 20))

        val base = calculate(listOf(jan10, jan20), people, nowMillis = now)
        assertEquals(2, base.totalContacts)
        assertEquals(2, base.contactDayCount)
        assertEquals(10.0, base.averageIntervalDays!!, 1e-9)

        // 删除较早记录：次数、天数减少，平均间隔为空
        val deleted = calculate(listOf(jan20), people, nowMillis = now)
        assertEquals(1, deleted.totalContacts)
        assertEquals(1, deleted.contactDayCount)
        assertNull(deleted.averageIntervalDays)

        // 历史补记到更早一天：次数 +1，平均间隔重算 (9 + 10) / 2 = 9.5
        val backfilled = calculate(listOf(jan1, jan10, jan20), people, nowMillis = now)
        assertEquals(3, backfilled.totalContacts)
        assertEquals(3, backfilled.contactDayCount)
        assertEquals(9.5, backfilled.averageIntervalDays!!, 1e-9)

        // 同一天再补一条：总次数 +1，但联系天数与平均间隔不变
        val sameDay = calculate(listOf(jan1, jan10, jan10b, jan20), people, nowMillis = now)
        assertEquals(4, sameDay.totalContacts)
        assertEquals(3, sameDay.contactDayCount)
        assertEquals(9.5, sameDay.averageIntervalDays!!, 1e-9)
    }

    @Test
    fun 按联系次数最近联系最久未联系排序_包含零次人物() {
        val now = millis(2026, 3, 15, 10)
        val people = listOf(
            person("a", "A"), person("b", "B"), person("c", "C"),
            person("d", "D"), person("e", "E")
        )
        val logs = listOf(
            log("a1", "a", millis(2026, 3, 1)), log("a2", "a", millis(2026, 3, 5)),
            log("a3", "a", millis(2026, 3, 14)),
            log("b1", "b", millis(2026, 3, 10)),
            log("c1", "c", millis(2026, 3, 8)), log("c2", "c", millis(2026, 3, 12)),
            log("e1", "e", millis(2026, 3, 10))
        )

        val byCount = calculate(
            logs, people, sort = ContactStatsSort.CONTACT_COUNT_DESC, nowMillis = now
        )
        assertEquals(listOf("a", "c", "b", "e", "d"), byCount.personStats.map { it.personId })
        assertEquals(mapOf("a" to 3, "b" to 1, "c" to 2, "d" to 0, "e" to 1), byCount.contactCountByPerson)

        val byLatest = calculate(
            logs, people, sort = ContactStatsSort.LATEST_CONTACT_DESC, nowMillis = now
        )
        assertEquals(listOf("a", "c", "b", "e", "d"), byLatest.personStats.map { it.personId })

        val byOldest = calculate(
            logs, people, sort = ContactStatsSort.LONGEST_UNCONTACTED_FIRST, nowMillis = now
        )
        // 从未联系 D 最前；然后 3/10 的 B、E（按姓名），再到 3/12 的 C、3/14 的 A
        assertEquals(listOf("d", "b", "e", "c", "a"), byOldest.personStats.map { it.personId })
    }

    // ---------- 人物过滤 / 已故历史 / 待联系建议 ----------

    @Test
    fun 指定人物过滤与全部家人_已故历史保留但不进待联系建议() {
        val now = millis(2026, 3, 15, 10)
        val people = listOf(
            person("me", "我", isSelf = true),
            person("mom", "妈妈"),
            person("dad", "爸爸"),
            person("grandpa", "爷爷", livingStatus = LivingStatus.DECEASED),
            person("uncle", "叔叔")
        )
        val logs = listOf(
            log("me1", "me", millis(2026, 3, 15, 9)),
            log("mom1", "mom", millis(2026, 3, 10, 9), ContactMethod.CALL),
            log("mom2", "mom", millis(2026, 3, 12, 9), ContactMethod.MESSAGE),
            log("dad1", "dad", millis(2026, 3, 14, 9), ContactMethod.VISIT),
            log("gp1", "grandpa", millis(2025, 12, 1, 9), ContactMethod.VISIT),
            log("gp2", "grandpa", millis(2026, 1, 1, 9), ContactMethod.CALL)
        )

        val all = calculate(
            logs, people, range = ContactStatsRange.ThisYear, nowMillis = now
        )
        // 已故爷爷 1 月 1 日的记录仍计入历史统计
        assertEquals(4, all.totalContacts)
        assertEquals(3, all.contactedPersonCount)
        val grandpa = all.personStats.first { it.personId == "grandpa" }
        assertEquals(1, grandpa.contactCount)
        assertEquals(LivingStatus.DECEASED, grandpa.livingStatus)
        assertFalse(grandpa.eligibleForSuggestion)
        // 无记录人物也展示为 0 次
        val uncle = all.personStats.first { it.personId == "uncle" }
        assertEquals(0, uncle.contactCount)
        assertTrue(uncle.eligibleForSuggestion)
        assertTrue(all.personStats.none { it.personId == "me" })

        // 待联系建议剔除本人与已故，包含从未联系的叔叔且排最前
        assertEquals(listOf("uncle", "mom", "dad"), all.contactSuggestions.map { it.personId })
        assertNull(all.contactSuggestions.first().lastContactAtMillis)
        assertTrue(all.contactSuggestions.none { it.personId == "me" || it.personId == "grandpa" })

        // 指定人物范围只统计妈妈
        val momOnly = calculate(
            logs, people, range = ContactStatsRange.ThisYear,
            scope = ContactStatsScope.Person("mom"), nowMillis = now
        )
        assertEquals(2, momOnly.totalContacts)
        assertEquals(1, momOnly.contactedPersonCount)
        assertEquals(2, momOnly.contactDayCount)
        assertEquals(2.0, momOnly.averageIntervalDays!!, 1e-9)
        assertEquals(listOf("mom"), momOnly.personStats.map { it.personId })
        assertEquals(2, momOnly.personStats.single().contactCount)
        assertTrue(momOnly.contactSuggestions.isEmpty())
        assertEquals(2, momOnly.methodStats.sumOf { it.count })

        // 指定人物无记录：仍展示 0 次
        val uncleOnly = calculate(
            logs, people, range = ContactStatsRange.All,
            scope = ContactStatsScope.Person("uncle"), nowMillis = now
        )
        assertEquals(0, uncleOnly.totalContacts)
        assertEquals(listOf("uncle"), uncleOnly.personStats.map { it.personId })
        assertEquals(0, uncleOnly.personStats.single().contactCount)
        assertNull(uncleOnly.personStats.single().allTimeLastContactAtMillis)
    }

    @Test
    fun 待联系建议不受日期范围影响_始终按截至当前最近联系排序() {
        val now = millis(2026, 3, 15, 10)
        val people = listOf(
            person("me", "我", isSelf = true),
            person("mom", "妈妈"),
            person("dad", "爸爸"),
            person("uncle", "叔叔")
        )
        val logs = listOf(
            log("m", "mom", millis(2026, 3, 5, 9)),
            log("d", "dad", millis(2026, 3, 14, 9))
        )
        // 只看今天，范围内谁都没联系；建议仍按全部历史最近联系（10 天前 / 1 天前 / 从未）
        val todayRange = ContactStatsRange.Custom(
            LocalDate.of(2026, 3, 15), LocalDate.of(2026, 3, 15)
        )
        val snapshot = calculate(logs, people, range = todayRange, nowMillis = now)
        assertEquals(0, snapshot.totalContacts)
        val suggestions = snapshot.contactSuggestions
        assertEquals(listOf("uncle", "mom", "dad"), suggestions.map { it.personId })
        assertNull(suggestions[0].lastContactAtMillis)
        assertEquals(millis(2026, 3, 5, 9), suggestions[1].lastContactAtMillis)
        assertEquals(10, suggestions[1].daysSinceLastContact)
        assertEquals(1, suggestions[2].daysSinceLastContact)
        // 人物明细中妈妈范围内 0 次，但截至当前最近联系仍有值
        val mom = snapshot.personStats.first { it.personId == "mom" }
        assertEquals(0, mom.contactCount)
        assertNull(mom.lastContactAtMillis)
        assertNull(mom.daysSinceLastContact)
        assertEquals(millis(2026, 3, 5, 9), mom.allTimeLastContactAtMillis)
        assertEquals(10, mom.allTimeDaysSinceLastContact)
    }

    // ---------- 趋势：按日 / 按月 / 最近六个月补零 ----------

    @Test
    fun 按日按月趋势补齐空档_最近六个月固定六桶且缺失补零() {
        val now = millis(2026, 2, 15, 10)
        val logs = listOf(
            log("aug", "p", millis(2025, 8, 31, 23, 59)),
            log("sep", "p", millis(2025, 9, 1, 0)),
            log("nov", "p", millis(2025, 11, 10)),
            log("jan1", "p", millis(2026, 1, 5)),
            log("jan2", "p", millis(2026, 1, 20)),
            log("feb", "p", millis(2026, 2, 1)),
            log("future", "p", millis(2026, 2, 16))
        )
        val people = listOf(person("p"))

        val snapshot = calculate(
            logs, people,
            range = ContactStatsRange.Custom(
                LocalDate.of(2025, 12, 20), LocalDate.of(2026, 2, 10)
            ),
            nowMillis = now
        )
        // 范围内 1/5、1/20、2/1 共 3 次；12 月空档补 0
        assertEquals(3, snapshot.totalContacts)
        assertEquals(
            listOf(
                ContactTrendPoint(LocalDate.of(2025, 12, 1), 0),
                ContactTrendPoint(LocalDate.of(2026, 1, 1), 2),
                ContactTrendPoint(LocalDate.of(2026, 2, 1), 1)
            ),
            snapshot.monthlyTrend
        )
        // 最近六个月固定 2025-09 .. 2026-02，不受所选范围影响；缺失月补 0
        assertEquals(
            listOf(
                ContactTrendPoint(LocalDate.of(2025, 9, 1), 1),
                ContactTrendPoint(LocalDate.of(2025, 10, 1), 0),
                ContactTrendPoint(LocalDate.of(2025, 11, 1), 1),
                ContactTrendPoint(LocalDate.of(2025, 12, 1), 0),
                ContactTrendPoint(LocalDate.of(2026, 1, 1), 2),
                ContactTrendPoint(LocalDate.of(2026, 2, 1), 1)
            ),
            snapshot.recentSixMonthTrend
        )
        assertEquals(5, snapshot.recentSixMonthTrend.sumOf { it.count })

        // 全部历史：日趋势从 2025-08-31 补到 2026-02-15，月趋势从 2025-08 补到 2026-02
        val all = calculate(logs, people, range = ContactStatsRange.All, nowMillis = now)
        assertEquals(6, all.totalContacts)
        assertEquals(LocalDate.of(2025, 8, 31), all.dailyTrend.first().periodStart)
        assertEquals(LocalDate.of(2026, 2, 15), all.dailyTrend.last().periodStart)
        assertEquals(6, all.dailyTrend.sumOf { it.count })
        assertEquals(
            listOf(
                LocalDate.of(2025, 8, 1), LocalDate.of(2025, 9, 1),
                LocalDate.of(2025, 10, 1), LocalDate.of(2025, 11, 1),
                LocalDate.of(2025, 12, 1), LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 2, 1)
            ),
            all.monthlyTrend.map { it.periodStart }
        )
        assertEquals(
            listOf(1, 1, 0, 1, 0, 2, 1),
            all.monthlyTrend.map { it.count }
        )
        // 日趋势空档补 0
        assertEquals(0, all.dailyTrend.first { it.periodStart == LocalDate.of(2025, 9, 2) }.count)
        assertEquals(1, all.dailyTrend.first { it.periodStart == LocalDate.of(2025, 9, 1) }.count)
    }

    @Test
    fun 仅本月最后一天联系仍计入本月与今年() {
        val now = millis(2026, 3, 31, 23, 59)
        val logs = listOf(log("l", "p", millis(2026, 3, 31, 23, 58)))
        val month = calculate(
            logs, listOf(person("p")), ContactStatsRange.ThisMonth, nowMillis = now
        )
        assertEquals(1, month.totalContacts)
        assertEquals(31, month.dailyTrend.size)
        assertEquals(1, month.dailyTrend.last().count)
        assertEquals(
            1,
            calculate(
                logs, listOf(person("p")), ContactStatsRange.ThisYear, nowMillis = now
            ).totalContacts
        )
        val nextDay = calculate(
            logs, listOf(person("p")), ContactStatsRange.ThisMonth,
            nowMillis = millis(2026, 4, 1, 0, 1)
        )
        assertEquals(0, nextDay.totalContacts)
    }

    @Test
    fun 万条记录按人聚合并排除未来记录() {
        val now = millis(2026, 3, 15, 10)
        val people = List(100) { person("p$it") }
        val logs = List(10_000) { log("l$it", "p${it % 100}", now - it * 1000L) }
        val result = calculate(logs + log("future", "p0", now + 1), people, nowMillis = now)
        assertEquals(10_000, result.totalContacts)
        assertEquals(100, result.contactedPersonCount)
        assertTrue(result.personStats.all { it.contactCount == 100 })
    }
}
