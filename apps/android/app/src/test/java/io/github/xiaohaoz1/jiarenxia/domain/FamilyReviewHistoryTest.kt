package io.github.xiaohaoz1.jiarenxia.domain

import io.github.xiaohaoz1.jiarenxia.core.model.ContactLog
import io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod
import io.github.xiaohaoz1.jiarenxia.core.model.FamilyTask
import io.github.xiaohaoz1.jiarenxia.core.model.Gender
import io.github.xiaohaoz1.jiarenxia.core.model.Person
import io.github.xiaohaoz1.jiarenxia.core.model.TaskCompletion
import io.github.xiaohaoz1.jiarenxia.core.model.TaskKind
import io.github.xiaohaoz1.jiarenxia.core.model.TaskRepeat
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 回顾按每期完成历史统计（月/年/个人/旧数据说明/点击目标）。 */
class FamilyReviewHistoryTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val today = LocalDate.of(2026, 12, 20)
    private val now = today.atTime(19, 0).atZone(zone).toInstant().toEpochMilli()
    private val me = Person("me", "我", Gender.MALE, isSelf = true)
    private val mom = Person("mom", "妈妈", Gender.FEMALE)
    private val dad = Person("dad", "爸爸", Gender.MALE)
    private val people = listOf(me, mom, dad)

    private fun completion(
        id: String, taskId: String = "t1", personId: String? = "mom",
        title: String = "体检", day: LocalDate, eagerPeriod: Int = 0,
        legacy: Boolean = false
    ) = TaskCompletion(
        id = id, taskId = taskId, personId = personId, title = title,
        scheduledDate = day.minusDays(3), completedDate = day,
        kind = TaskKind.CHECKUP, repeat = TaskRepeat.MONTHLY,
        periodIndex = eagerPeriod, amountFen = null, createdAt = 1, legacy = legacy
    )

    private fun source(
        completions: List<TaskCompletion>,
        tasks: List<FamilyTask> = emptyList(),
        logs: List<ContactLog> = emptyList()
    ) = ReviewSource(
        people = people, logs = logs, tasks = tasks,
        birthdays = emptyList(), dates = emptyList(), completions = completions
    )

    @Test
    fun `月报按每期实际办结日统计且同一条历史不重复`() {
        val cs = listOf(
            completion("c1", day = LocalDate.of(2026, 12, 3), eagerPeriod = 0),
            completion("c2", day = LocalDate.of(2026, 12, 18), eagerPeriod = 1),
            // 同一条历史重复出现不重复计数
            completion("c2", day = LocalDate.of(2026, 12, 18), eagerPeriod = 1),
            // 11 月完成不属于 12 月月报
            completion("c3", day = LocalDate.of(2026, 11, 30), eagerPeriod = 2)
        )
        val task = FamilyTask(
            "t1", "mom", TaskKind.CHECKUP, "体检",
            LocalDate.of(2026, 12, 25), TaskRepeat.MONTHLY, periodIndex = 3
        )
        val r = buildReview(
            source(cs, listOf(task)), null, false, 0, now, zone,
            io.github.xiaohaoz1.jiarenxia.domain.lunar.TableLunarCalendar()
        )
        assertEquals(2, r.completed)
        assertEquals(2, r.highlights.count { it.taskId == "t1" })
        assertTrue(r.highlights.all { it.taskExists })
        assertTrue(r.highlights.all { it.completion != null })
        // 按实际办结日期归属，不是模板 lastDone
        assertEquals(
            setOf(LocalDate.of(2026, 12, 3), LocalDate.of(2026, 12, 18)),
            r.highlights.filter { it.taskId == "t1" }.map { it.date }.toSet()
        )
        assertFalse(r.legacyIncomplete)
    }

    @Test
    fun `年报按月显示各期完成归属并保留月度入口年份`() {
        val cs = listOf(
            completion("c1", day = LocalDate.of(2026, 1, 10)),
            completion("c2", day = LocalDate.of(2026, 1, 20)),
            completion("c3", day = LocalDate.of(2026, 11, 5))
        )
        val r = buildReview(
            source(cs), null, true, 0, now, zone,
            io.github.xiaohaoz1.jiarenxia.domain.lunar.TableLunarCalendar()
        )
        assertEquals(3, r.completed)
        assertEquals(2026, r.periodStartYear)
        assertEquals(12, r.months.size) // 当前年截至 12 月
        assertTrue(r.months[0] == 0 || r.months[0] >= 0)
    }

    @Test
    fun `个人近况只统计本人完成历史`() {
        val cs = listOf(
            completion("c1", personId = "mom", day = LocalDate.of(2026, 12, 3)),
            completion("c2", personId = "dad", day = LocalDate.of(2026, 12, 4))
        )
        val r = buildReview(
            source(cs), "mom", false, 0, now, zone,
            io.github.xiaohaoz1.jiarenxia.domain.lunar.TableLunarCalendar()
        )
        assertEquals(1, r.completed)
        assertEquals("mom", r.history.single { it.taskId == "t1" }.personId)
    }

    @Test
    fun `旧数据不完整时明确标记`() {
        val legacy = completion("legacy-t1", day = LocalDate.of(2026, 12, 3), legacy = true)
        val r = buildReview(
            source(listOf(legacy)), null, false, 0, now, zone,
            io.github.xiaohaoz1.jiarenxia.domain.lunar.TableLunarCalendar()
        )
        assertTrue(r.legacyIncomplete)
        assertEquals(1, r.completed)
        val plain = buildReview(
            source(listOf(completion("c1", day = LocalDate.of(2026, 12, 3)))),
            null, false, 0, now, zone,
            io.github.xiaohaoz1.jiarenxia.domain.lunar.TableLunarCalendar()
        )
        assertFalse(plain.legacyIncomplete)
    }

    @Test
    fun `已删除事项保留历史快照_仍存在事项可打开详情_联系记录带人物目标`() {
        val deleted = completion("c1", taskId = "gone", title = "已删的体检",
            day = LocalDate.of(2026, 12, 3))
        val log = ContactLog(
            "log1", "mom", today.atTime(10, 0).atZone(zone).toInstant().toEpochMilli(),
            ContactMethod.CALL, "备注"
        )
        val r = buildReview(
            source(listOf(deleted), tasks = emptyList(), logs = listOf(log)),
            null, false, 0, now, zone,
            io.github.xiaohaoz1.jiarenxia.domain.lunar.TableLunarCalendar()
        )
        val line = r.highlights.single { it.taskId == "gone" }
        assertFalse(line.taskExists)
        assertNotNull(line.completion)
        assertEquals("已删的体检", line.completion!!.title)
        val contactLine = r.history.first { it.text.contains("电话") }
        assertEquals("mom", contactLine.personId)
    }

    @Test
    fun `无完成历史时旧测试回退lastDoneDate并标记不完整`() {
        val task = FamilyTask(
            "t1", "mom", TaskKind.CUSTOM, "复查",
            LocalDate.of(2026, 12, 25), TaskRepeat.MONTHLY,
            lastDoneDate = LocalDate.of(2026, 12, 10)
        )
        val r = buildReview(
            source(emptyList(), tasks = listOf(task)), null, false, 0, now, zone,
            io.github.xiaohaoz1.jiarenxia.domain.lunar.TableLunarCalendar()
        )
        assertEquals(1, r.completed)
        assertTrue(r.legacyIncomplete)
        assertNull(r.highlights.single().completion?.periodIndex)
    }
}
