package io.github.xiaohaoz1.jiarenxia.data

import io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod
import io.github.xiaohaoz1.jiarenxia.core.model.Gender
import io.github.xiaohaoz1.jiarenxia.core.model.LivingStatus
import io.github.xiaohaoz1.jiarenxia.core.model.RelationRole
import io.github.xiaohaoz1.jiarenxia.domain.ContactSchedule
import io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsCalculator
import io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsRange
import io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsRequest
import io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsScope
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * 联系记录补记/编辑/删除与撤销的数据层行为（真实内存 Room）：
 * - 补记上个月、上一年：atMillis 按所选时间，createdAt 保留真实创建时间；
 * - 编辑只改时间/方式/备注，保留 id、人物归属、createdAt，不影响总次数；
 * - 修改最近记录影响联系提醒到期状态；
 * - 删除撤销原样恢复，重复撤销/重复恢复不重复创建；
 * - 人物删除后撤销失败且不残留记录；未来时间被拒绝。
 */
class ContactLogRepositoryTest : RepoTestBase() {

    private val zone: ZoneId = ZoneId.systemDefault()
    private var seq = 0
    private lateinit var contacts: ContactRepositoryImpl

    @Before
    fun setUpContact() {
        contacts = ContactRepositoryImpl(
            db = db,
            ids = object : IdGenerator { override fun newId() = "log-" + (++seq) },
            clock = object : TimeSource { override fun now() = now }
        )
    }

    private fun millis(
        date: LocalDate, hour: Int = 10, minute: Int = 0
    ): Long = date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    private suspend fun family(): Triple<String, String, String> {
        val me = createSelf("我")
        val mom = repo.createRelative(
            PersonDraft("妈妈", Gender.FEMALE), me, RelationRole.MOTHER
        ).ok()
        val dad = repo.createRelative(
            PersonDraft("爸爸", Gender.MALE), me, RelationRole.FATHER
        ).ok()
        return Triple(me, mom, dad)
    }

    @Test
    fun 补记上个月与上一年_写入所选时间并保留创建时间() = runBlocking {
        now = millis(LocalDate.of(2026, 3, 15), 10, 0)
        val (_, mom, _) = family()
        val lastMonth = LocalDate.of(2026, 2, 27)
        val lastYear = LocalDate.of(2025, 12, 31)
        contacts.logContact(mom, ContactMethod.CALL, "上个月", millis(lastMonth, 19, 30))
        contacts.logContact(mom, ContactMethod.MESSAGE, "上一年", millis(lastYear, 23, 45))

        val logs = contacts.getLogs().sortedBy { it.atMillis }
        assertEquals(2, logs.size)
        assertEquals(millis(lastYear, 23, 45), logs[0].atMillis)
        assertEquals(millis(lastMonth, 19, 30), logs[1].atMillis)
        val entities = db.contactLogDao().getAll().sortedBy { it.atMillis }
        assertEquals(now, entities[0].createdAt)
        assertEquals(now, entities[1].createdAt)
        assertEquals(ContactMethod.MESSAGE.name, entities[0].method)
        assertEquals(ContactMethod.CALL.name, entities[1].method)
    }

    @Test
    fun 编辑保留id人物归属与createdAt_改方式备注不改变总次数() = runBlocking {
        now = millis(LocalDate.of(2026, 3, 15), 10, 0)
        val (_, mom, _) = family()
        contacts.logContact(mom, ContactMethod.CALL, "原备注", millis(LocalDate.of(2026, 3, 10), 9, 0))
        val original = db.contactLogDao().getAll().single()
        val created = original.createdAt
        assertEquals(now, created)

        val newAt = millis(LocalDate.of(2026, 2, 28), 20, 15)
        val updated = contacts.updateLog(
            original.id, newAt, ContactMethod.VIDEO, "新备注"
        )
        assertTrue(updated is FamilyResult.Success)
        val after = db.contactLogDao().getById(original.id)!!
        assertEquals(original.id, after.id)
        assertEquals(mom, after.personId)
        assertEquals(created, after.createdAt)
        assertEquals(newAt, after.atMillis)
        assertEquals(ContactMethod.VIDEO.name, after.method)
        assertEquals("新备注", after.note)

        val stats = ContactStatsCalculator.calculate(
            logs = contacts.getLogs(),
            people = repo.observeAllPersons().first(),
            request = ContactStatsRequest(
                scope = ContactStatsScope.Person(mom),
                range = ContactStatsRange.All
            ),
            nowMillis = now, zoneId = zone
        )
        assertEquals(1, stats.totalContacts)
        assertEquals(1, stats.personStats.single().contactCount)
        assertEquals(1, stats.methodStats.first { it.method == ContactMethod.VIDEO }.count)
        assertEquals(0, stats.methodStats.first { it.method == ContactMethod.CALL }.count)
    }

    @Test
    fun 修改最近一条记录影响联系提醒到期状态() = runBlocking {
        now = millis(LocalDate.of(2026, 3, 1), 9, 0)
        val (_, mom, _) = family()
        contacts.setPlan(mom, 7)
        val plan = contacts.getPlanList().single()
        val logDate = LocalDate.of(2026, 3, 10)
        now = millis(LocalDate.of(2026, 3, 20), 10, 0)
        contacts.logContact(mom, ContactMethod.CALL, null, millis(logDate, 9, 0))
        val id = contacts.getLogs().single().id

        val today = LocalDate.of(2026, 3, 20)
        val due = ContactSchedule.status(
            contacts.getLogs(), plan.intervalDays, plan.createdAt, today
        )
        assertTrue(due.due)
        assertEquals(3, due.overdueDays)

        // 把最近联系改到 3/18：重新计算后不再到期
        contacts.updateLog(id, millis(LocalDate.of(2026, 3, 18), 12, 0), ContactMethod.CALL, null)
        val notDue = ContactSchedule.status(
            contacts.getLogs(), plan.intervalDays, plan.createdAt, today
        )
        assertFalse(notDue.due)
        // 再改回 3/10：到期状态恢复
        contacts.updateLog(id, millis(logDate, 9, 0), ContactMethod.CALL, null)
        assertTrue(ContactSchedule.status(
            contacts.getLogs(), plan.intervalDays, plan.createdAt, today
        ).due)
    }

    @Test
    fun 同日多次真实联系并删除最近一条后撤销不重复() = runBlocking {
        now = millis(LocalDate.of(2026, 3, 20), 22, 0)
        val (_, mom, _) = family()
        contacts.logContact(mom, ContactMethod.CALL, "第一次", millis(LocalDate.of(2026, 3, 20), 9, 0))
        contacts.logContact(mom, ContactMethod.MESSAGE, "第二次", millis(LocalDate.of(2026, 3, 20), 18, 0))
        val logs = contacts.getLogs()
        assertEquals(2, logs.size)
        val statsBefore = ContactStatsCalculator.calculate(
            logs = logs,
            people = repo.observeAllPersons().first(),
            request = ContactStatsRequest(scope = ContactStatsScope.Person(mom)),
            nowMillis = now,
            zoneId = zone
        )
        assertEquals(2, statsBefore.totalContacts)
        assertEquals(1, statsBefore.contactDayCount)

        val latest = logs.maxBy { it.atMillis }
        val snapshot = contacts.deleteLogForUndo(latest.id)
        assertNotNull(snapshot)
        assertEquals(latest.id, snapshot!!.record.id)
        assertEquals(millis(LocalDate.of(2026, 3, 20), 18, 0), snapshot.record.atMillis)
        assertEquals(now, snapshot.record.createdAt)
        assertEquals(1, contacts.getLogs().size)

        assertTrue(contacts.restoreLog(snapshot) is FamilyResult.Success)
        // 多次撤销/恢复同一快照：幂等，不重复创建
        assertTrue(contacts.restoreLog(snapshot) is FamilyResult.Success)
        assertTrue(contacts.restoreLog(snapshot) is FamilyResult.Success)
        val restored = db.contactLogDao().getAll()
        assertEquals(2, restored.size)
        assertEquals(1, restored.count { it.id == latest.id })
        assertEquals(now, restored.first { it.id == latest.id }.createdAt)
        val statsAfter = ContactStatsCalculator.calculate(
            contacts.getLogs(), repo.observeAllPersons().first(),
            ContactStatsRequest(scope = ContactStatsScope.Person(mom)), now, zone
        )
        assertEquals(2, statsAfter.totalContacts)
        assertEquals(1, statsAfter.contactDayCount)
    }

    @Test
    fun 删除最近联系与撤销恢复原始完整记录_连续删除可各自撤销() = runBlocking {
        now = millis(LocalDate.of(2026, 3, 20), 22, 0)
        val (_, mom, _) = family()
        contacts.logContact(mom, ContactMethod.CALL, "较早", millis(LocalDate.of(2026, 3, 10), 9, 0))
        contacts.logContact(mom, ContactMethod.VISIT, "最近", millis(LocalDate.of(2026, 3, 19), 15, 0))
        val logs = contacts.getLogs()
        val older = logs.first { it.note == "较早" }
        val newer = logs.first { it.note == "最近" }

        val snapNew = contacts.deleteLogForUndo(newer.id)!!
        val snapOld = contacts.deleteLogForUndo(older.id)!!
        assertTrue(contacts.getLogs().isEmpty())

        // 先撤销较新，再撤销较早；都保持原 id、createdAt、人物归属
        assertTrue(contacts.restoreLog(snapNew) is FamilyResult.Success)
        assertTrue(contacts.restoreLog(snapOld) is FamilyResult.Success)
        assertEquals(2, contacts.getLogs().size)
        val restored = db.contactLogDao().getAll().associateBy { it.id }
        assertEquals(now, restored.getValue(newer.id).createdAt)
        assertEquals(now, restored.getValue(older.id).createdAt)
        assertEquals(mom, restored.getValue(newer.id).personId)
        assertEquals("最近", restored.getValue(newer.id).note)
        // 撤销最近后最近联系回到 3/19
        assertEquals(
            millis(LocalDate.of(2026, 3, 19), 15, 0),
            contacts.getLogs().maxOf { it.atMillis }
        )
    }

    @Test
    fun 人物删除后撤销失败且不残留记录_不存在删除返回空() = runBlocking {
        now = millis(LocalDate.of(2026, 3, 20), 10, 0)
        val (_, mom, dad) = family()
        contacts.logContact(mom, ContactMethod.CALL, null, millis(LocalDate.of(2026, 3, 19)))
        val snapshot = contacts.deleteLogForUndo(contacts.getLogs().single().id)!!
        assertNull(contacts.deleteLogForUndo("missing"))
        assertEquals(FamilyResult.Success(Unit), repo.deletePerson(mom))
        assertEquals(FamilyResult.Failure(FamilyError.PersonNotFound), contacts.restoreLog(snapshot))
        assertTrue(db.contactLogDao().getAll().isEmpty())

        contacts.logContact(dad, ContactMethod.CALL, null, millis(LocalDate.of(2026, 3, 18)))
        val r = contacts.updateLog("missing", now, ContactMethod.CALL, null)
        assertEquals(FamilyResult.Failure(FamilyError.ContactLogNotFound), r)
    }

    @Test
    fun 未来时间与已故说明_新增编辑拒绝未来时间() = runBlocking {
        now = millis(LocalDate.of(2026, 3, 20), 10, 0)
        val (_, mom, _) = family()
        val future = millis(LocalDate.of(2026, 3, 21), 9, 0)
        assertEquals(
            FamilyResult.Failure(FamilyError.InvalidContactTime),
            contacts.logContact(mom, ContactMethod.CALL, null, future)
        )
        assertTrue(contacts.getLogs().isEmpty())

        contacts.logContact(mom, ContactMethod.CALL, null, millis(LocalDate.of(2026, 3, 19)))
        val id = contacts.getLogs().single().id
        assertEquals(
            FamilyResult.Failure(FamilyError.InvalidContactTime),
            contacts.updateLog(id, future, ContactMethod.CALL, null)
        )
        assertEquals(
            millis(LocalDate.of(2026, 3, 19)),
            db.contactLogDao().getById(id)!!.atMillis
        )
        // 人物不存在时新增失败
        assertEquals(
            FamilyResult.Failure(FamilyError.PersonNotFound),
            contacts.logContact("missing", ContactMethod.CALL, null, now)
        )
    }
}
