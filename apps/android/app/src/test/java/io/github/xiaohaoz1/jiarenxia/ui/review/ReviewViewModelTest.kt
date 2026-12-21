package io.github.xiaohaoz1.jiarenxia.ui.review

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod
import io.github.xiaohaoz1.jiarenxia.core.model.Gender
import io.github.xiaohaoz1.jiarenxia.core.model.RelationRole
import io.github.xiaohaoz1.jiarenxia.data.ContactRepositoryImpl
import io.github.xiaohaoz1.jiarenxia.data.FamilyTaskRepositoryImpl
import io.github.xiaohaoz1.jiarenxia.data.IdGenerator
import io.github.xiaohaoz1.jiarenxia.data.MedicationRepositoryImpl
import io.github.xiaohaoz1.jiarenxia.data.PersonDraft
import io.github.xiaohaoz1.jiarenxia.data.RepoTestBase
import io.github.xiaohaoz1.jiarenxia.data.TimeSource
import io.github.xiaohaoz1.jiarenxia.domain.FamilyReview
import io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsClock
import io.github.xiaohaoz1.jiarenxia.domain.lunar.TableLunarCalendar
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** 历史回顾随补记/编辑/删除/撤销实时刷新。 */
class ReviewViewModelTest : RepoTestBase() {

    private val zone = ZoneId.systemDefault()
    private val today = LocalDate.of(2026, 10, 20)
    private var seq = 0
    private lateinit var clock: TestClock
    private lateinit var contacts: ContactRepositoryImpl
    private lateinit var tasks: FamilyTaskRepositoryImpl
    private lateinit var medications: MedicationRepositoryImpl
    private val vms = mutableListOf<ReviewViewModel>()

    private inner class TestClock : ContactStatsClock {
        var now: Long = today.atTime(19, 0).atZone(zone).toInstant().toEpochMilli()
        override fun nowMillis(): Long = now
        override fun zoneId(): ZoneId = zone
        override fun refreshSignals(): Flow<Unit> = MutableSharedFlow()
    }

    private fun at(date: LocalDate, hour: Int = 9): Long =
        date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    @Before
    fun setUpMain() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDownMain() {
        runBlocking {
            vms.forEach { it.viewModelScope.coroutineContext[Job]?.cancelAndJoin() }
        }
        Dispatchers.resetMain()
    }

    private suspend fun await(
        description: String,
        timeoutMillis: Long = 5_000,
        condition: () -> Boolean
    ) {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (!condition()) {
            if (System.currentTimeMillis() >= deadline) {
                throw AssertionError("等待超时：$description")
            }
            Thread.sleep(10)
        }
    }

    @Test
    fun 补记编辑删除撤销实时刷新历史回顾() = runBlocking {
        clock = TestClock()
        val ids = object : IdGenerator { override fun newId() = "x-" + (++seq) }
        val time = object : TimeSource { override fun now() = clock.now }
        contacts = ContactRepositoryImpl(db, ids, time)
        tasks = FamilyTaskRepositoryImpl(db, ids, time)
        medications = MedicationRepositoryImpl(db, ids, time)

        val me = createSelf("我")
        val mom = repo.createRelative(
            PersonDraft("妈妈", Gender.FEMALE), me, RelationRole.MOTHER
        ).ok()
        contacts.logContact(mom, ContactMethod.CALL, "十月电话", at(LocalDate.of(2026, 10, 8)))
        val logId = contacts.getLogs().single().id

        val model = ReviewViewModel(
            SavedStateHandle(mapOf("period" to "month")),
            repo, contacts, tasks, medications, clock, TableLunarCalendar()
        ).also(vms::add)

        val seen = CopyOnWriteArrayList<FamilyReview?>()
        val scope = CoroutineScope(Dispatchers.Default)
        val job = scope.launch { model.review.collect { seen += it } }
        try {
            await("本月首次计算") {
                seen.lastOrNull()?.let { it.contacts == 1 && it.period.startsWith("2026-10-01") } == true
            }
            // 编辑到上个月：本月次数减少，切到上个月能看到新方式与备注
            contacts.updateLog(
                logId, at(LocalDate.of(2026, 9, 15)), ContactMethod.VISIT, "补记九月见面"
            )
            await("编辑后本月实时刷新") {
                seen.lastOrNull()?.let { it.contacts == 0 } == true
            }
            model.move(1)
            await("切到上个月看到补记") {
                seen.lastOrNull()?.let { r ->
                    r.contacts == 1 && r.history.any { line ->
                        line.text.contains("见面") && line.date == LocalDate.of(2026, 9, 15)
                    }
                } == true
            }
            val sepHistory = seen.lastOrNull()!!
            assertTrue(sepHistory.history.any { it.text.contains("妈妈") })
            assertTrue(sepHistory.history.none { it.text.contains("补记九月见面") })

            // 删除后回顾实时减少，撤销（原样恢复）后恢复
            val snapshot = contacts.deleteLogForUndo(logId)!!
            await("删除后回顾减少") {
                seen.lastOrNull()?.let { it.contacts == 0 } == true
            }
            contacts.restoreLog(snapshot)
            await("撤销后回顾恢复") {
                seen.lastOrNull()?.let { it.contacts == 1 } == true
            }
            assertEquals(logId, contacts.getLogs().single().id)
            assertEquals(at(LocalDate.of(2026, 9, 15)), contacts.getLogs().single().atMillis)
        } finally {
            job.cancel()
            scope.cancel()
        }
    }
}
