package io.github.xiaohaoz1.jiarenxia.ui.calendar

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import io.github.xiaohaoz1.jiarenxia.core.kinship.KinshipEngine
import io.github.xiaohaoz1.jiarenxia.core.model.BirthdayValue
import io.github.xiaohaoz1.jiarenxia.core.model.Gender
import io.github.xiaohaoz1.jiarenxia.core.model.PartialDate
import io.github.xiaohaoz1.jiarenxia.core.model.TaskKind
import io.github.xiaohaoz1.jiarenxia.core.model.TaskRepeat
import io.github.xiaohaoz1.jiarenxia.data.BabyCelebrationRepositoryImpl
import io.github.xiaohaoz1.jiarenxia.data.ContactRepositoryImpl
import io.github.xiaohaoz1.jiarenxia.data.FakeSettingsRepository
import io.github.xiaohaoz1.jiarenxia.data.FamilyTaskRepositoryImpl
import io.github.xiaohaoz1.jiarenxia.data.HomeVisitRepositoryImpl
import io.github.xiaohaoz1.jiarenxia.data.IdGenerator
import io.github.xiaohaoz1.jiarenxia.data.MedicationRepositoryImpl
import io.github.xiaohaoz1.jiarenxia.data.PersonDraft
import io.github.xiaohaoz1.jiarenxia.data.PregnancyRepositoryImpl
import io.github.xiaohaoz1.jiarenxia.data.RepoTestBase
import io.github.xiaohaoz1.jiarenxia.data.TaskDraft
import io.github.xiaohaoz1.jiarenxia.data.TimeSource
import io.github.xiaohaoz1.jiarenxia.domain.ObserveFamilyOverview
import io.github.xiaohaoz1.jiarenxia.domain.calendar.CalendarFilter
import io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsClock
import io.github.xiaohaoz1.jiarenxia.domain.lunar.TableLunarCalendar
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
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** 家庭日历 ViewModel：视图选择持久化、月份/选中日期重建保留、日期切换不重算月聚合。 */
@OptIn(ExperimentalCoroutinesApi::class)
class CalendarViewModelTest : RepoTestBase() {

    private val zone: ZoneId = ZoneId.systemDefault()
    private val today = LocalDate.of(2026, 12, 20)
    private val nowMillis = today.atTime(19, 0).atZone(zone).toInstant().toEpochMilli()
    private lateinit var settings: FakeSettingsRepository
    private val vms = mutableListOf<CalendarViewModel>()

    private class FakeClock(val now: Long, val zone: ZoneId) : ContactStatsClock {
        override fun nowMillis(): Long = now
        override fun zoneId(): ZoneId = zone
        override fun refreshSignals(): Flow<Unit> = emptyFlow()
    }

    @Before
    fun setUpCalendar() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        settings = FakeSettingsRepository()
        now = nowMillis
    }

    @After
    fun tearDownCalendar() {
        runBlocking {
            vms.forEach { it.viewModelScope.coroutineContext[Job]?.cancelAndJoin() }
        }
        Dispatchers.resetMain()
    }

    private fun newVm(state: SavedStateHandle = SavedStateHandle()): CalendarViewModel {
        var seq = 0
        val ids = object : IdGenerator { override fun newId() = "cal-" + (++seq) }
        val clock = object : TimeSource { override fun now() = now }
        val taskRepo = FamilyTaskRepositoryImpl(db, ids, clock)
        val contactRepo = ContactRepositoryImpl(db, ids, clock)
        val homeRepo = HomeVisitRepositoryImpl(db, ids, clock)
        val medRepo = MedicationRepositoryImpl(db, ids, clock)
        val pregRepo = PregnancyRepositoryImpl(db, ids, clock, repo)
        val babyRepo = BabyCelebrationRepositoryImpl(db)
        val overview = ObserveFamilyOverview(repo, KinshipEngine())
        val vm = CalendarViewModel(
            state = state, family = repo, observeOverview = overview,
            tasks = taskRepo, contacts = contactRepo, homeVisits = homeRepo,
            medications = medRepo, pregnancies = pregRepo,
            babyCelebrations = babyRepo, settings = settings,
            clock = FakeClock(nowMillis, zone), lunar = TableLunarCalendar()
        )
        vms += vm
        return vm
    }

    private suspend fun seedFamily() {
        val me = repo.createSelf(PersonDraft("我", Gender.MALE))
            .let { (it as io.github.xiaohaoz1.jiarenxia.data.FamilyResult.Success).value }
        val mom = repo.createRelative(
            PersonDraft(
                "妈妈", Gender.FEMALE,
                birthdays = io.github.xiaohaoz1.jiarenxia.core.model.PersonBirthdays(
                    solar = BirthdayValue(PartialDate(1980, 12, 20))
                )
            ),
            me, io.github.xiaohaoz1.jiarenxia.core.model.RelationRole.MOTHER
        ).let { (it as io.github.xiaohaoz1.jiarenxia.data.FamilyResult.Success).value }
        val tasks = FamilyTaskRepositoryImpl(
            db, object : IdGenerator { override fun newId() = "task-seed" },
            object : TimeSource { override fun now() = now }
        )
        tasks.save(
            TaskDraft(
                personId = mom, kind = TaskKind.CHECKUP, title = "陪妈妈复查",
                anchorDate = LocalDate.of(2026, 12, 25), repeat = TaskRepeat.NONE,
                offsets = setOf(0)
            )
        )
        repo.setReminderEnabled(mom, true,
            io.github.xiaohaoz1.jiarenxia.core.model.ImportantDateType.BIRTHDAY_SOLAR)
        // 生日日期写入：上面 createRelative 只创建人物；通过仓库补生日
        repo.setBirthday(
            mom,
            io.github.xiaohaoz1.jiarenxia.core.model.CalendarType.SOLAR,
            BirthdayValue(PartialDate(1980, 12, 20))
        )
    }

    @Test
    fun `默认时间线并记住日历视图选择`() = runBlocking {
        seedFamily()
        val vm = newVm()
        assertEquals("timeline", vm.viewMode.value)
        vm.setViewMode("calendar")
        val mode = withTimeout(3000) { vm.viewMode.first { it == "calendar" } }
        assertEquals("calendar", mode)
        assertEquals("calendar", settings.affairsViewMode.value)
    }

    @Test
    fun `当前月份与选中日期重建后保留_切换日期不重建月聚合`() = runBlocking {
        seedFamily()
        val state = SavedStateHandle()
        val vm = newVm(state)
        val initial = withTimeout(5000) { vm.ui.first { !it.loading && it.calendarMonth != null } }
        assertEquals(2026, initial.month.year)
        assertEquals(12, initial.month.monthValue)
        assertTrue(
            initial.calendarMonth!!.eventsOn(today).any {
                it.kind == io.github.xiaohaoz1.jiarenxia.domain.calendar.CalendarEventKind.BIRTHDAY &&
                    it.title.endsWith("的生日")
            }
        )

        vm.nextMonth()
        val moved = withTimeout(3000) { vm.ui.first { it.month.monthValue == 1 && it.month.year == 2027 } }
        assertEquals(LocalDate.of(2027, 1, 1), moved.selectedDate)
        vm.selectDate(LocalDate.of(2027, 1, 15))
        val selected = withTimeout(3000) { vm.ui.first { it.selectedDate == LocalDate.of(2027, 1, 15) } }
        // 只切选中日期：月聚合对象引用保持不变（不重新聚合/查询）
        assertSame(moved.calendarMonth, selected.calendarMonth)
        assertEquals("2027-01", state.get<String>("calendarMonth"))
        assertEquals(LocalDate.of(2027, 1, 15).toEpochDay(),
            state.get<Long>("calendarSelectedDay"))

        // 模拟横竖屏/页面重建：同一 SavedStateHandle 新 ViewModel 恢复位置
        val rebuilt = newVm(state)
        val restored = withTimeout(5000) { rebuilt.ui.first { !it.loading && it.calendarMonth != null } }
        assertEquals(2027, restored.month.year)
        assertEquals(1, restored.month.monthValue)
        assertEquals(LocalDate.of(2027, 1, 15), restored.selectedDate)
    }

    @Test
    fun `筛选与关闭历史联系记录」生效`() = runBlocking {
        seedFamily()
        val vm = newVm()
        withTimeout(5000) { vm.ui.first { !it.loading && it.calendarMonth != null } }
        vm.setFilter(CalendarFilter.FAMILY_TASK)
        val filtered = withTimeout(3000) {
            vm.ui.first { it.filter == CalendarFilter.FAMILY_TASK && it.calendarMonth != null }
        }
        val all = filtered.calendarMonth!!.eventsByDay.values.flatten()
        assertTrue(all.isNotEmpty())
        assertTrue(all.all { it.category == io.github.xiaohaoz1.jiarenxia.domain.calendar.CalendarCategory.FAMILY_TASK })
        vm.setShowContactHistory(false)
        withTimeout(3000) {
            vm.ui.first { !it.showContactHistory }
        }
        assertTrue(!settings.calendarShowContactHistory.value)
        vm.clearFilters()
        withTimeout(3000) {
            vm.ui.first { it.filter == CalendarFilter.ALL && it.personFilter == null }
        }
        vm.goToday()
        // 当前机日期不是 2026-12-20 时 goToday 使用真实时钟，这里只验证不崩溃
        assertTrue(vm.ui.value.month.year >= 2026)
    }
}
