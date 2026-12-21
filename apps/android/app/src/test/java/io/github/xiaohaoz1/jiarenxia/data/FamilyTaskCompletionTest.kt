package io.github.xiaohaoz1.jiarenxia.data

import io.github.xiaohaoz1.jiarenxia.core.model.Gender
import io.github.xiaohaoz1.jiarenxia.core.model.RelationRole
import io.github.xiaohaoz1.jiarenxia.core.model.TaskKind
import io.github.xiaohaoz1.jiarenxia.core.model.TaskRepeat
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** 事项完成历史：每期一条、重复点击幂等、撤销准确、跳过期不伪造、删除/清空与背景快照。 */
class FamilyTaskCompletionTest : RepoTestBase() {
    @Test
    fun staleUndoMustNotRewindNewerPeriod() = runTest {
        val id = tasks.save(draft()).ok()
        val first = tasks.getTask(id)!!
        tasks.markDone(id, LocalDate.of(2025, 10, 20), 0).ok()
        tasks.markDone(id, LocalDate.of(2026, 10, 20), 1).ok()
        tasks.restore(first)
        assertEquals(2, tasks.getTask(id)!!.periodIndex)
        assertEquals(2, tasks.getCompletions().size)
    }


    private lateinit var tasks: FamilyTaskRepositoryImpl
    private var seq = 5000

    @Before
    fun setUpTasks() {
        tasks = FamilyTaskRepositoryImpl(
            db = db,
            ids = object : IdGenerator { override fun newId() = "cid-" + (++seq) },
            clock = object : TimeSource { override fun now() = now }
        )
    }

    private fun draft(
        personId: String? = null,
        kind: TaskKind = TaskKind.CHECKUP,
        title: String = "体检",
        anchor: LocalDate = LocalDate.of(2025, 10, 20),
        repeat: TaskRepeat = TaskRepeat.YEARLY,
        amountFen: Long? = 12800
    ) = TaskDraft(
        personId = personId, kind = kind, title = title,
        anchorDate = anchor, repeat = repeat, amountFen = amountFen,
        offsets = setOf(7, 1)
    )

    @Test
    fun `markDone写入一条完整快照历史`() = runTest {
        val id = tasks.save(draft(title = "妈妈的体检", amountFen = 12800)).ok()
        val today = LocalDate.of(2025, 10, 25)
        tasks.markDone(id, today, expectedPeriodIndex = 0).ok()
        val list = tasks.getCompletions()
        assertEquals(1, list.size)
        val c = list.single()
        assertEquals(id, c.taskId)
        assertEquals("妈妈的体检", c.title)
        assertEquals(TaskKind.CHECKUP, c.kind)
        assertEquals(TaskRepeat.YEARLY, c.repeat)
        assertEquals(0, c.periodIndex)
        assertEquals(LocalDate.of(2025, 10, 20), c.scheduledDate)
        assertEquals(today, c.completedDate)
        assertEquals(12800L, c.amountFen)
        assertFalse(c.legacy)
        assertNull(c.personId)
    }

    @Test
    fun `重复点击不重复计数_不重复事项亦幂等`() = runTest {
        val repeatId = tasks.save(draft(anchor = LocalDate.of(2025, 10, 20))).ok()
        val today = LocalDate.of(2025, 10, 25)
        // 同一页面重复点击：第二次仍带旧 periodIndex → 幂等成功
        tasks.markDone(repeatId, today, expectedPeriodIndex = 0).ok()
        tasks.markDone(repeatId, today, expectedPeriodIndex = 0).ok()
        // 即使调用方没带期数，已推进到未来期也不应因重复点击多写历史？这里验证带期数的主路径
        assertEquals(1, tasks.getCompletions().size)
        assertEquals(1, tasks.getTask(repeatId)!!.periodIndex)

        val onceId = tasks.save(
            draft(kind = TaskKind.ID_EXPIRY, repeat = TaskRepeat.NONE)
        ).ok()
        tasks.markDone(onceId, today, expectedPeriodIndex = 0).ok()
        tasks.markDone(onceId, today, expectedPeriodIndex = 0).ok()
        tasks.markDone(onceId, today, expectedPeriodIndex = null).ok()
        assertEquals(1, tasks.getCompletions().count { it.taskId == onceId })
    }

    @Test
    fun `跨年推进只记当前一期_逾期跳期不伪造中间期`() = runTest {
        val id = tasks.save(draft(anchor = LocalDate.of(2025, 10, 20))).ok()
        val today = LocalDate.of(2027, 11, 1)
        tasks.markDone(id, today, expectedPeriodIndex = 0).ok()
        val task = tasks.getTask(id)!!
        // 2025 期办理后，2026/2027 已过期的期数被跳过，下一期是 2028
        assertEquals(3, task.periodIndex)
        assertEquals(LocalDate.of(2028, 10, 20),
            io.github.xiaohaoz1.jiarenxia.reminder.TaskSchedule.dueDate(task))
        val completions = tasks.getCompletions().filter { it.taskId == id }
        assertEquals(1, completions.size)
        val c = completions.single()
        assertEquals(0, c.periodIndex)
        assertEquals(LocalDate.of(2025, 10, 20), c.scheduledDate)
        assertEquals(today, c.completedDate)
    }

    @Test
    fun `每期完成均单独计数`() = runTest {
        val id = tasks.save(
            draft(anchor = LocalDate.of(2025, 10, 20), repeat = TaskRepeat.YEARLY)
        ).ok()
        tasks.markDone(id, LocalDate.of(2025, 10, 20), expectedPeriodIndex = 0).ok()
        tasks.markDone(id, LocalDate.of(2026, 10, 20), expectedPeriodIndex = 1).ok()
        tasks.markDone(id, LocalDate.of(2027, 10, 21), expectedPeriodIndex = 2).ok()
        val list = tasks.getCompletions().filter { it.taskId == id }
        assertEquals(3, list.size)
        assertEquals(setOf(0, 1, 2), list.map { it.periodIndex }.toSet())
        assertEquals(
            setOf(
                LocalDate.of(2025, 10, 20),
                LocalDate.of(2026, 10, 20),
                LocalDate.of(2027, 10, 20)
            ),
            list.map { it.scheduledDate }.toSet()
        )
    }

    @Test
    fun `撤销已办准确删除对应历史并保留其它期`() = runTest {
        val id = tasks.save(draft(anchor = LocalDate.of(2025, 10, 20))).ok()
        tasks.markDone(id, LocalDate.of(2025, 10, 20), expectedPeriodIndex = 0).ok()
        val beforeSecond = tasks.getTask(id)!!
        tasks.markDone(id, LocalDate.of(2026, 10, 20), expectedPeriodIndex = 1).ok()
        assertEquals(2, tasks.getCompletions().count { it.taskId == id })
        // 撤销第二次办理：只应删掉 2026 那一条，保留 2025
        tasks.restore(beforeSecond).ok()
        val list = tasks.getCompletions().filter { it.taskId == id }
        assertEquals(1, list.size)
        assertEquals(0, list.single().periodIndex)
        assertEquals(LocalDate.of(2025, 10, 20), list.single().completedDate)
        assertEquals(1, tasks.getTask(id)!!.periodIndex)
    }

    @Test
    fun `修改模板不影响历史标题与金额快照`() = runTest {
        val id = tasks.save(draft(title = "旧标题", amountFen = 12800)).ok()
        tasks.markDone(id, LocalDate.of(2025, 10, 20), expectedPeriodIndex = 0).ok()
        tasks.save(
            draft(title = "新标题", amountFen = 99900)
                .copy(id = id, anchorDate = LocalDate.of(2030, 1, 1))
        ).ok()
        val c = tasks.getCompletions().single()
        assertEquals("旧标题", c.title)
        assertEquals(12800L, c.amountFen)
        assertEquals(LocalDate.of(2025, 10, 20), c.scheduledDate)
    }

    @Test
    fun `删除事项保留历史快照_删除人物与清空数据清除历史`() = runTest {
        val me = createSelf("我")
        val mom = repo.createRelative(
            PersonDraft(name = "妈妈", gender = Gender.FEMALE), me, RelationRole.MOTHER
        ).ok()
        val tid = tasks.save(draft(personId = mom, title = "妈妈的事")).ok()
        val familyTid = tasks.save(draft(title = "全家的事")).ok()
        tasks.markDone(tid, LocalDate.of(2025, 10, 20), expectedPeriodIndex = 0).ok()
        tasks.markDone(familyTid, LocalDate.of(2025, 10, 20), expectedPeriodIndex = 0).ok()
        assertEquals(2, tasks.getCompletions().size)

        // 删除事项：历史仍保留，可查看当时快照
        tasks.delete(tid)
        assertNull(tasks.getTask(tid))
        assertEquals(1, tasks.getCompletions().count { it.taskId == tid })

        // 观察按人筛选
        assertEquals(1, tasks.observeCompletionsForPerson(mom).first().size)

        // 删除人物：其历史随隐私清除
        repo.deletePerson(mom).ok()
        assertEquals(0, tasks.getCompletions().count { it.taskId == tid })
        assertEquals(1, tasks.getCompletions().count { it.taskId == familyTid })

        // 清空所有数据：历史全部清除
        repo.clearAllData()
        assertEquals(0, tasks.getCompletions().size)
        assertEquals(0, db.familyTaskCompletionDao().count())
    }

    @Test
    fun `旧数据迁移口径辅助_仅确认最近一次`() = runTest {
        val id = tasks.save(
            draft(kind = TaskKind.CUSTOM, title = "宽带缴费", anchor = LocalDate.of(2025, 1, 5),
                repeat = TaskRepeat.NONE, amountFen = 9900)
        ).ok()
        tasks.markDone(id, LocalDate.of(2025, 1, 8), expectedPeriodIndex = 0).ok()
        val c = tasks.getCompletions().single()
        assertNotNull(c.scheduledDate)
        assertEquals(0, c.periodIndex)
        assertFalse(c.legacy)
    }
}
