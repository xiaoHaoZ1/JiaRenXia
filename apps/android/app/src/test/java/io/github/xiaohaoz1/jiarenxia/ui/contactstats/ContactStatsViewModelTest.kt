package io.github.xiaohaoz1.jiarenxia.ui.contactstats

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import io.github.xiaohaoz1.jiarenxia.core.kinship.KinshipEngine
import io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod
import io.github.xiaohaoz1.jiarenxia.core.model.Gender
import io.github.xiaohaoz1.jiarenxia.core.model.RelationRole
import io.github.xiaohaoz1.jiarenxia.data.ContactRepositoryImpl
import io.github.xiaohaoz1.jiarenxia.data.IdGenerator
import io.github.xiaohaoz1.jiarenxia.data.PersonDraft
import io.github.xiaohaoz1.jiarenxia.data.RepoTestBase
import io.github.xiaohaoz1.jiarenxia.data.contactstats.RepositoryContactStatsSource
import io.github.xiaohaoz1.jiarenxia.data.TimeSource
import io.github.xiaohaoz1.jiarenxia.domain.ObserveFamilyOverview
import io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsClock
import io.github.xiaohaoz1.jiarenxia.domain.contactstats.ObserveContactStats
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * 联系统计 ViewModel 交互测试：真实内存数据库 + 真实统计领域入口，
 * 覆盖默认全部家人、连续切换人物、删除人物、日期范围/排序恢复、记录增删刷新。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ContactStatsViewModelTest : RepoTestBase() {

    private lateinit var contactRepo: ContactRepositoryImpl
    private lateinit var fakeClock: FakeStatsClock
    private val fakeSettings = io.github.xiaohaoz1.jiarenxia.data.FakeSettingsRepository()
    private val vms = mutableListOf<ContactStatsViewModel>()
    private var idSeq = 5000

    private val today: LocalDate = LocalDate.of(2026, 10, 20)
    private val zone: ZoneId get() = ZoneId.systemDefault()

    private fun at(date: LocalDate, hour: Int = 10): Long =
        date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    private class FakeStatsClock(
        var now: Long,
        private val zoneId: ZoneId
    ) : ContactStatsClock {
        override fun nowMillis(): Long = now
        override fun zoneId(): ZoneId = zoneId
        override fun refreshSignals(): Flow<Unit> = emptyFlow()
    }

    @Before
    fun setUpMain() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        fakeClock = FakeStatsClock(
            today.atTime(19, 0).atZone(zone).toInstant().toEpochMilli(), zone
        )
        now = fakeClock.now
        contactRepo = ContactRepositoryImpl(
            db = db,
            ids = object : IdGenerator {
                override fun newId() = "cl-" + (++idSeq)
            },
            clock = object : TimeSource { override fun now() = fakeClock.nowMillis() }
        )
    }

    @After
    fun tearDownMain() {
        runBlocking {
            vms.forEach { it.viewModelScope.coroutineContext[Job]?.cancelAndJoin() }
        }
        Dispatchers.resetMain()
    }

    private fun vm(
        handle: SavedStateHandle = SavedStateHandle(mapOf("personId" to ""))
    ): ContactStatsViewModel {
        val source = RepositoryContactStatsSource(contactRepo, repo)
        val stats = ObserveContactStats(source, fakeClock)
        return ContactStatsViewModel(
            savedStateHandle = handle,
            contactRepository = contactRepo,
            observeOverview = ObserveFamilyOverview(repo, KinshipEngine()),
            observeStats = stats,
            clock = fakeClock,
            settings = fakeSettings
        ).also { vms += it }
    }

    private suspend fun createFamily(): Triple<String, String, String> {
        val me = createSelf("林川")
        val mom = repo.createRelative(
            PersonDraft("周婉清", Gender.FEMALE), me, RelationRole.MOTHER
        ).ok()
        val dad = repo.createRelative(
            PersonDraft("林建国", Gender.MALE), me, RelationRole.FATHER
        ).ok()
        return Triple(me, mom, dad)
    }

    @Test
    fun 默认全部家人且周期超期优先展示() = runTest {
        val (_, mom, dad) = createFamily()
        contactRepo.logContact(mom, ContactMethod.CALL, "今天", at(today))
        contactRepo.logContact(mom, ContactMethod.MESSAGE, null, at(today.minusDays(1)))
        contactRepo.logContact(dad, ContactMethod.CALL, null, at(today.minusDays(20)))
        contactRepo.setPlan(dad, 7)
        contactRepo.setPlan(mom, 30)

        val model = vm()
        val st = run {
            model.ui.first { !it.loading && it.people.isNotEmpty() }
        }
        assertNull(st.selectedPersonId)
        assertEquals(ContactStatsRange.THIS_MONTH, st.range)
        assertEquals(2, st.overview.contactCount)
        assertEquals(1, st.overview.contactPeopleCount)
        assertEquals(2, st.familyRows.size)
        assertTrue(st.people.none { it.personId == "me" })
        assertTrue(st.familyRows.none { it.personId == "me" })
        assertEquals("周婉清", st.people.first { it.personId == mom }.name)
        // 爸爸设置每 7 天、20 天未联系 → 超过 13 天，应排在“很久没联系了”最前。
        val firstLong = st.longTimeNoContact.first()
        assertEquals(dad, firstLong.personId)
        assertEquals(13, firstLong.overdueDays)
    }

    @Test
    fun 连续切换人物不会串数据() = runTest {
        val (_, mom, dad) = createFamily()
        val momLog = contactRepo.logContact(mom, ContactMethod.CALL, "妈妈的记录", at(today))
        assertTrue(momLog is io.github.xiaohaoz1.jiarenxia.data.FamilyResult.Success)
        contactRepo.logContact(dad, ContactMethod.VISIT, "爸爸的记录", at(today.minusDays(2)))
        val model = vm()
        run { model.ui.first { !it.loading && it.familyRows.size == 2 } }

        model.selectPerson(mom)
        val momState = run {
            model.ui.first {
                !it.loading && it.selectedPersonId == mom &&
                    it.selectedPerson?.personId == mom
            }
        }
        assertTrue(momState.records.all { it.personId == mom })
        assertEquals(1, momState.records.size)
        assertTrue(momState.familyRows.isEmpty())
        assertEquals("母亲", momState.selectedPerson?.title)

        model.selectPerson(dad)
        val dadState = run {
            model.ui.first {
                !it.loading && it.selectedPersonId == dad &&
                    it.selectedPerson?.personId == dad && it.records.isNotEmpty()
            }
        }
        assertTrue(dadState.records.all { it.personId == dad })
        assertEquals("爸爸的记录", dadState.records.first().note)
        assertNotNull(dadState.selectedPerson)

        model.selectPerson(null)
        val allState = run {
            model.ui.first { !it.loading && it.selectedPersonId == null && !it.isSingle }
        }
        assertEquals(2, allState.familyRows.size)
        assertTrue(allState.records.isEmpty())
    }

    @Test
    fun 日期范围与排序和人物写入保存态可恢复() = runTest {
        val (_, mom, dad) = createFamily()
        contactRepo.logContact(mom, ContactMethod.CALL, null, at(today))
        contactRepo.logContact(dad, ContactMethod.CALL, null, at(today.minusDays(30)))
        val handle = SavedStateHandle(mapOf("personId" to ""))
        val model = vm(handle)
        run { model.ui.first { !it.loading && it.familyRows.size == 2 } }

        model.selectRange(ContactStatsRange.THIS_MONTH)
        model.selectSort(ContactStatsSort.LONGEST)
        model.selectPerson(mom)
        run {
            model.ui.first {
                !it.loading && it.range == ContactStatsRange.THIS_MONTH &&
                    it.sort == ContactStatsSort.LONGEST && it.selectedPersonId == mom
            }
        }
        assertEquals("THIS_MONTH", handle.get<String>("contact_stats_range"))
        assertEquals("LONGEST", handle.get<String>("contact_stats_sort"))
        assertEquals(mom, handle.get<String>("contact_stats_selected_person"))

        // 重建 ViewModel（模拟进程重建/配置变更，同一 SavedStateHandle 恢复筛选）。
        val restored = vm(handle)
        val st = run {
            restored.ui.first {
                !it.loading && it.range == ContactStatsRange.THIS_MONTH &&
                    it.sort == ContactStatsSort.LONGEST &&
                    it.selectedPersonId == mom
            }
        }
        assertEquals(mom, st.selectedPersonId)
        assertEquals(1, st.overview.contactCount)
    }

    @Test
    fun 导航参数人物作为初始筛选() = runTest {
        val (_, mom, _) = createFamily()
        contactRepo.logContact(mom, ContactMethod.CALL, null, at(today))
        val handle = SavedStateHandle(mapOf("personId" to mom))
        val model = vm(handle)
        val st = run {
            model.ui.first {
                !it.loading && it.selectedPersonId == mom &&
                    it.selectedPerson?.personId == mom
            }
        }
        assertEquals(mom, st.selectedPersonId)
        assertEquals(1, st.records.size)
    }

    @Test
    fun 删除已选人物自动回到全部家人() = runTest {
        val (_, mom, dad) = createFamily()
        contactRepo.logContact(dad, ContactMethod.CALL, null, at(today))
        val model = vm()
        run { model.ui.first { !it.loading && it.familyRows.size == 2 } }
        model.selectPerson(dad)
        run { model.ui.first { it.selectedPersonId == dad } }

        repo.deletePerson(dad).ok()
        val st = run {
            model.ui.first {
                !it.loading && it.selectedPersonId == null &&
                    it.people.none { p -> p.personId == dad } &&
                    it.familyRows.none { p -> p.personId == dad }
            }
        }
        assertEquals(listOf(mom), st.familyRows.map { it.personId })
    }

    @Test
    fun 新增与删除联系记录实时刷新() = runTest {
        val (_, mom, _) = createFamily()
        val model = vm()
        run { model.ui.first { !it.loading && it.familyRows.size == 2 } }
        model.selectPerson(mom)
        val empty = run {
            model.ui.first { !it.loading && it.selectedPersonId == mom }
        }
        assertEquals(0, empty.records.size)

        fakeClock.now += 300_000
        model.logContact(mom, ContactMethod.VIDEO, "视频聊了会儿")
        val added = run {
            model.ui.first {
                !it.loading && it.selectedPersonId == mom &&
                    it.records.size == 1 && it.overview.contactCount == 1
            }
        }
        assertEquals("视频聊了会儿", added.records.first().note)
        assertEquals(ContactMethod.VIDEO, added.records.first().method)

        model.deleteLog(added.records.first().id)
        val deleted = run {
            model.ui.first {
                !it.loading && it.selectedPersonId == mom &&
                    it.records.isEmpty() && it.overview.contactCount == 0
            }
        }
        assertEquals(0, deleted.overview.contactCount)
        assertEquals(0, deleted.overview.contactDaysCount)
    }

    @Test
    fun 三种排序按统计范围结果排序() = runTest {
        val (_, mom, dad) = createFamily()
        // mom 三次、最近今天；dad 一次、较早。
        contactRepo.logContact(mom, ContactMethod.CALL, null, at(today))
        contactRepo.logContact(mom, ContactMethod.CALL, null, at(today.minusDays(1)))
        contactRepo.logContact(mom, ContactMethod.CALL, null, at(today.minusDays(2)))
        contactRepo.logContact(dad, ContactMethod.CALL, null, at(today.minusDays(10)))
        val model = vm()
        run { model.ui.first { !it.loading && it.familyRows.size == 2 } }

        val byCount = model.ui.value.familyRows.map { it.personId }
        assertEquals(listOf(mom, dad), byCount)

        model.selectSort(ContactStatsSort.RECENT)
        val byRecent = run {
            model.ui.first { it.sort == ContactStatsSort.RECENT }.familyRows.map { it.personId }
        }
        assertEquals(listOf(mom, dad), byRecent)

        model.selectSort(ContactStatsSort.LONGEST)
        val byLongest = run {
            model.ui.first { it.sort == ContactStatsSort.LONGEST }.familyRows.map { it.personId }
        }
        assertEquals(listOf(dad, mom), byLongest)
    }

    @Test
    fun 全部入口包括上月记录() = runTest {
        val (_, mom, _) = createFamily()
        contactRepo.logContact(mom, ContactMethod.CALL, null, at(today.minusMonths(1)))
        val model = vm(SavedStateHandle(mapOf("personId" to mom, "history" to true)))
        val st = model.ui.first { !it.loading && it.isSingle && it.records.size == 1 }
        assertEquals(ContactStatsRange.ALL, st.range)
        assertEquals(1, st.overview.contactCount)
    }

    @Test
    fun 编辑已有记录保留id与创建时间_改方式备注不改变总次数_删除撤销不重复() = runTest {
        val (_, mom, _) = createFamily()
        val originalAt = at(today.minusDays(3), 9)
        contactRepo.logContact(mom, ContactMethod.CALL, "原始备注", originalAt)
        val original = db.contactLogDao().getAll().single()
        val model = vm(SavedStateHandle(mapOf("personId" to mom)))
        run { model.ui.first { !it.loading && it.isSingle && it.records.size == 1 } }

        val editedAt = at(today.minusDays(5), 15)
        model.updateLog(original.id, editedAt, ContactMethod.VIDEO, "修改后备注")
        val edited = model.ui.first { st ->
            !st.loading && st.records.size == 1 &&
                st.records.single().method == ContactMethod.VIDEO &&
                st.records.single().note == "修改后备注"
        }
        assertEquals(1, edited.overview.contactCount)
        assertEquals(1, edited.records.size)
        assertEquals(original.id, edited.records.single().id)
        assertEquals(editedAt, edited.records.single().atMillis)
        val entity = db.contactLogDao().getById(original.id)!!
        assertEquals(original.createdAt, entity.createdAt)
        assertEquals(mom, entity.personId)

        model.deleteLog(original.id)
        val deleted = model.ui.first { st ->
            !st.loading && st.isSingle && st.records.isEmpty() &&
                st.overview.contactCount == 0
        }
        assertEquals(0, deleted.overview.contactCount)
        // 撤销恢复原始完整记录（id/时间/方式/备注一致）
        model.undoDeleteLog(original.id)
        val restored = model.ui.first { st ->
            !st.loading && st.isSingle && st.records.size == 1
        }
        assertEquals(original.id, restored.records.single().id)
        assertEquals(editedAt, restored.records.single().atMillis)
        assertEquals(ContactMethod.VIDEO, restored.records.single().method)
        assertEquals("修改后备注", restored.records.single().note)
        assertEquals(1, restored.overview.contactCount)
        // 多次点撤销不重复创建
        model.undoDeleteLog(original.id)
        assertEquals(1, model.ui.value.records.size)
        assertEquals(1, db.contactLogDao().getAll().size)
    }

    @Test
    fun 不提醒人物不进入待联系建议但保留普通统计() = runTest {
        val (_, mom, dad) = createFamily()
        contactRepo.logContact(mom, ContactMethod.CALL, null, at(today.minusDays(60)))
        val model = vm()
        val before = model.ui.first { st ->
            !st.loading && st.familyRows.size == 2 &&
                st.longTimeNoContact.any { it.personId == mom }
        }
        assertEquals(mom, before.longTimeNoContact.first().personId)

        fakeSettings.setCareExcluded(mom, true)
        val excluded = model.ui.first { st ->
            !st.loading && st.familyRows.size == 2 &&
                st.longTimeNoContact.none { it.personId == mom }
        }
        // 普通联系统计与家人行仍保留
        assertTrue(excluded.familyRows.any { it.personId == mom })
        assertTrue(excluded.people.any { it.personId == mom })
        // 重新设为智能关怀后恢复进入待联系建议
        fakeSettings.setCareExcluded(mom, false)
        model.ui.first { st ->
            !st.loading && st.longTimeNoContact.any { it.personId == mom }
        }
    }
}
