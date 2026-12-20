package io.github.xiaohaoz1.jiarenxia.domain

import io.github.xiaohaoz1.jiarenxia.core.model.*
import io.github.xiaohaoz1.jiarenxia.data.BirthdayEntry
import io.github.xiaohaoz1.jiarenxia.domain.lunar.TableLunarCalendar
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

/** 用跨年、多人见面和同日重复联系验证回顾边界。 */
class FamilyReviewTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val today = LocalDate.of(2026, 1, 12)
    private val now = today.atStartOfDay(zone).toInstant().toEpochMilli()
    private val mom = Person("mom", "林安", Gender.FEMALE)
    private val dad = Person("dad", "李明", Gender.MALE)
    private fun log(days: Int, p: Person = mom) =
        ContactLog("$days-${p.id}", p.id, now - days * 86400000L, ContactMethod.VISIT, "合成备注")
    private val logs = listOf(log(0), log(0, dad), log(11), log(12), log(-1))
    private val task = FamilyTask("t", mom.id, TaskKind.CUSTOM, "复查", today.plusDays(2),
        TaskRepeat.MONTHLY, lastDoneDate = today.minusDays(2))
    private val source = ReviewSource(listOf(mom, dad), logs, listOf(task),
        listOf(BirthdayEntry(mom, BirthdayValue(PartialDate(1980, 1, 10)), true)), emptyList())

    @Test fun 月份边界与见面去重() {
        val r = buildReview(source, null, false, 0, now, zone, TableLunarCalendar())
        assertEquals(3, r.contacts)
        assertEquals(2, r.people)
        assertEquals(2, r.visitDays)
        assertEquals(1, r.completed)
        assertTrue(r.upcoming.single().text.contains("复查"))
        assertTrue(r.highlights.any { it.text.contains("生日") })
        assertTrue(r.history.none { it.text.contains("合成备注") })
    }

    @Test fun 上年不混入当前待办且空月补零() {
        val r = buildReview(source, null, true, 1, now, zone, TableLunarCalendar())
        assertEquals(List(11) { 0 } + 1, r.months)
        assertEquals(1, r.contacts)
        assertTrue(r.upcoming.isEmpty())
        assertEquals(0, r.completed)
    }

    @Test fun 近况仅含本人九十天内的记录() {
        val r = buildReview(source.copy(logs = logs + log(90)), mom.id, false, 0, now, zone, TableLunarCalendar())
        assertEquals(3, r.contacts)
        assertTrue(r.history.first().text.contains("合成备注"))
        assertTrue(r.history.none { it.text.contains(dad.name) })
        assertTrue(buildReview(source, "gone", false, 0, now, zone, TableLunarCalendar()).missing)
    }

    @Test fun 关怀避开计划与不适用的人且不按次数推断() {
        val past = listOf(33, 26, 19, 12, 12).map { log(it) }
        fun pick(person: Person, planned: Set<String> = emptySet()) =
            suggestCare(listOf(person), past, planned, now, zone)
        assertEquals(7L, pick(mom)?.usual)
        assertNull(pick(mom, setOf("mom")))
        assertNull(pick(mom.copy(isSelf = true)))
        assertNull(pick(mom.copy(livingStatus = LivingStatus.DECEASED)))
        assertNull(suggestCare(listOf(mom), past + log(0), emptySet(), now, zone))
        assertNull(suggestCare(listOf(mom), past.drop(1), emptySet(), now, zone))
    }

    @Test fun 月报预览包含下月底但不含再下月() {
        val upcoming = listOf("2026-02-28", "2026-03-01").map {
            task.copy(anchorDate = LocalDate.parse(it), lastDoneDate = null)
        }
        val r = buildReview(source.copy(tasks = upcoming), null, false, 0, now, zone, TableLunarCalendar())
        assertEquals(LocalDate.of(2026, 2, 28), r.upcoming.single().date)
        assertTrue(buildReview(source.copy(tasks = upcoming), null, true, 0, now, zone, TableLunarCalendar()).upcoming.isEmpty())
    }
}
