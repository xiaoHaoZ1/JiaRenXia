package io.github.xiaohaoz1.jiarenxia.ui.calendar

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.xiaohaoz1.jiarenxia.core.kinship.KinshipKind
import io.github.xiaohaoz1.jiarenxia.data.BabyCelebrationRepository
import io.github.xiaohaoz1.jiarenxia.data.ContactRepository
import io.github.xiaohaoz1.jiarenxia.data.FamilyRepository
import io.github.xiaohaoz1.jiarenxia.data.FamilyTaskRepository
import io.github.xiaohaoz1.jiarenxia.data.HomeVisitRepository
import io.github.xiaohaoz1.jiarenxia.data.MedicationRepository
import io.github.xiaohaoz1.jiarenxia.data.PregnancyRepository
import io.github.xiaohaoz1.jiarenxia.data.settings.SettingsRepository
import io.github.xiaohaoz1.jiarenxia.domain.ObserveFamilyOverview
import io.github.xiaohaoz1.jiarenxia.domain.calendar.CalendarAggregator
import io.github.xiaohaoz1.jiarenxia.domain.calendar.CalendarFilter
import io.github.xiaohaoz1.jiarenxia.domain.calendar.CalendarMonth
import io.github.xiaohaoz1.jiarenxia.domain.calendar.CalendarSource
import io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsClock
import io.github.xiaohaoz1.jiarenxia.domain.lunar.LunarCalendar
import io.github.xiaohaoz1.jiarenxia.domain.tomb.TombCalendar
import io.github.xiaohaoz1.jiarenxia.domain.tomb.TombPrefs
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 按家人筛选的候选项。 */
data class CalendarPersonOption(val id: String, val label: String)

/** 家庭日历界面状态。 */
data class CalendarUiState(
    val loading: Boolean = true,
    val month: YearMonth = YearMonth.now(),
    val selectedDate: LocalDate = LocalDate.now(),
    val today: LocalDate = LocalDate.now(),
    val filter: CalendarFilter = CalendarFilter.ALL,
    val personFilter: String? = null,
    val showContactHistory: Boolean = true,
    val calendarMonth: CalendarMonth? = null,
    val persons: List<CalendarPersonOption> = emptyList()
) {
    val selectedEvents get() = calendarMonth?.eventsOn(selectedDate).orEmpty()
}

/**
 * 家庭日历 ViewModel。
 *
 * - 视图选择（时间线/日历）与“显示历史联系记录”保存在本机设置；
 * - 当前月份与选中日期写入 SavedStateHandle，横竖屏/重建后保留；
 * - 只计算当前可视月份，切换日期只过滤内存中的当月结果，不重新查库/聚合；
 * - 数据观察在后台线程完成，聚合走 [Dispatchers.Default]。
 */
@HiltViewModel
class CalendarViewModel @Inject constructor(
    private val state: SavedStateHandle,
    private val family: FamilyRepository,
    private val observeOverview: ObserveFamilyOverview,
    private val tasks: FamilyTaskRepository,
    private val contacts: ContactRepository,
    private val homeVisits: HomeVisitRepository,
    private val medications: MedicationRepository,
    private val pregnancies: PregnancyRepository,
    private val babyCelebrations: BabyCelebrationRepository,
    private val settings: SettingsRepository,
    private val clock: ContactStatsClock,
    private val lunar: LunarCalendar
) : ViewModel() {

    private val initialToday: LocalDate = Instant.ofEpochMilli(clock.nowMillis())
        .atZone(clock.zoneId()).toLocalDate()

    private val initialMonth: YearMonth =
        state.get<String>("calendarMonth")?.let {
            runCatching { YearMonth.parse(it) }.getOrNull()
        } ?: YearMonth.from(initialToday)

    private val initialSelected: LocalDate =
        state.get<Long>("calendarSelectedDay")?.let { LocalDate.ofEpochDay(it) }
            ?: initialToday.takeIf { YearMonth.from(it) == initialMonth }
            ?: initialMonth.atDay(1)

    private val monthState = MutableStateFlow(initialMonth)
    private val selectedState = MutableStateFlow(initialSelected)
    private val filterState = MutableStateFlow(CalendarFilter.ALL)
    private val personFilterState = MutableStateFlow<String?>(null)

    val viewMode: StateFlow<String> = settings.affairsViewMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "timeline")

    private data class BaseA(
        val overview: io.github.xiaohaoz1.jiarenxia.domain.FamilyOverview?,
        val people: List<io.github.xiaohaoz1.jiarenxia.core.model.Person>,
        val birthdays: List<io.github.xiaohaoz1.jiarenxia.data.BirthdayEntry>,
        val dates: List<io.github.xiaohaoz1.jiarenxia.data.DateEntry>,
        val tasks: List<io.github.xiaohaoz1.jiarenxia.core.model.FamilyTask>,
        val completions: List<io.github.xiaohaoz1.jiarenxia.core.model.TaskCompletion>
    )

    private data class BaseB(
        val plans: List<io.github.xiaohaoz1.jiarenxia.data.ContactPlan>,
        val logs: List<io.github.xiaohaoz1.jiarenxia.core.model.ContactLog>,
        val homes: List<io.github.xiaohaoz1.jiarenxia.data.HomePlan>,
        val medications: List<io.github.xiaohaoz1.jiarenxia.core.model.Medication>,
        val pregnancies: List<io.github.xiaohaoz1.jiarenxia.core.model.Pregnancy>
    )

    private data class TombState(val enabled: Boolean, val prefs: TombPrefs)

    private data class BaseC(
        val babyCelebrations: List<io.github.xiaohaoz1.jiarenxia.core.model.BabyCelebration>,
        val tomb: TombState
    )

    private data class SourceUi(
        val source: CalendarSource,
        val persons: List<CalendarPersonOption>
    )

    private data class FamilyPart(
        val overview: io.github.xiaohaoz1.jiarenxia.domain.FamilyOverview?,
        val people: List<io.github.xiaohaoz1.jiarenxia.core.model.Person>,
        val birthdays: List<io.github.xiaohaoz1.jiarenxia.data.BirthdayEntry>,
        val dates: List<io.github.xiaohaoz1.jiarenxia.data.DateEntry>
    )

    private val familyPart: Flow<FamilyPart> = combine(
        observeOverview(),
        family.observeAllPersons(),
        family.observeBirthdayEntries(),
        family.observeDateEntries()
    ) { overview, people, birthdays, dates ->
        FamilyPart(overview, people, birthdays, dates)
    }

    private val baseA: Flow<BaseA> = combine(
        familyPart,
        tasks.observeTasks(),
        tasks.observeCompletions()
    ) { part, taskList, completions ->
        BaseA(part.overview, part.people, part.birthdays, part.dates, taskList, completions)
    }

    private val baseB: Flow<BaseB> = combine(
        contacts.observePlanList(),
        contacts.observeAllLogs(),
        homeVisits.observeHomes(),
        medications.observeAll(),
        pregnancies.observeAll()
    ) { plans, logs, homes, meds, preg ->
        BaseB(plans, logs, homes, meds, preg)
    }

    private val tombState: Flow<TombState> = combine(
        settings.tombRemindersEnabled,
        settings.tombDays,
        settings.tombZhongyuanDay,
        settings.tombExcludedPersonIds,
        settings.tombIncludedPersonIds
    ) { enabled, days, zy, ex, inc ->
        TombState(enabled, TombPrefs(days, zy, ex, inc))
    }

    private val baseC: Flow<BaseC> = combine(
        babyCelebrations.observeAll(),
        tombState,
        clock.refreshSignals().onStart { emit(Unit) }
    ) { babies, tomb, _ -> BaseC(babies, tomb) }

    private val sourceUi: Flow<SourceUi> = combine(baseA, baseB, baseC) { a, b, c ->
        val overview = a.overview
        val labels = HashMap<String, String>()
        val ordered = ArrayList<CalendarPersonOption>()
        if (overview != null) {
            fun add(ov: io.github.xiaohaoz1.jiarenxia.domain.PersonOverview) {
                val person = ov.person
                val label = when {
                    person.isSelf -> "我"
                    ov.result.kind == KinshipKind.UNRELATED -> person.name
                    else -> ov.displayTitle.ifEmpty { person.name }
                }
                labels[person.id] = label
                ordered += CalendarPersonOption(person.id, label)
            }
            add(overview.self)
            overview.core.forEach(::add)
            overview.others.forEach(::add)
        }
        a.people.forEach { person ->
            if (person.id !in labels) {
                val label = if (person.isSelf) "我" else person.name
                labels[person.id] = label
                ordered += CalendarPersonOption(person.id, label)
            }
        }
        val now = clock.nowMillis()
        val zone = clock.zoneId()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val source = CalendarSource(
            people = a.people.ifEmpty { overview?.graph?.persons ?: emptyList() },
            labels = labels,
            birthdays = a.birthdays,
            dates = a.dates,
            tasks = a.tasks,
            completions = a.completions,
            contactPlans = b.plans,
            contactLogs = b.logs,
            homePlans = b.homes,
            medications = b.medications,
            pregnancies = b.pregnancies,
            babyCelebrations = c.babyCelebrations,
            tombEnabled = c.tomb.enabled,
            tombMourners = TombCalendar.mourners(overview),
            tombPrefs = c.tomb.prefs,
            today = today,
            zone = zone,
            lunar = lunar
        )
        SourceUi(source, ordered.distinctBy { it.id })
    }.flowOn(Dispatchers.Default)

    private data class MonthConfig(
        val month: YearMonth,
        val filter: CalendarFilter,
        val personFilter: String?,
        val showContactHistory: Boolean
    )

    private val monthConfig: Flow<MonthConfig> = combine(
        monthState, filterState, personFilterState, settings.calendarShowContactHistory
    ) { month, filter, person, showHistory ->
        MonthConfig(month, filter, person, showHistory)
    }

    private data class MonthResult(
        val calendarMonth: CalendarMonth,
        val today: LocalDate,
        val persons: List<CalendarPersonOption>
    )

    private val monthFlow: Flow<MonthResult> = combine(sourceUi, monthConfig) { ui, cfg ->
        MonthResult(
            calendarMonth = CalendarAggregator.month(
                source = ui.source,
                month = cfg.month,
                filter = cfg.filter,
                personFilter = cfg.personFilter,
                showContactHistory = cfg.showContactHistory
            ),
            today = ui.source.today,
            persons = ui.persons
        )
    }.flowOn(Dispatchers.Default)

    private data class Flags(
        val month: YearMonth,
        val selected: LocalDate,
        val filter: CalendarFilter,
        val personFilter: String?,
        val showContactHistory: Boolean
    )

    private val flagsFlow: Flow<Flags> = combine(
        monthState, selectedState, filterState, personFilterState,
        settings.calendarShowContactHistory
    ) { month, selected, filter, person, showHistory ->
        Flags(month, selected, filter, person, showHistory)
    }

    val ui: StateFlow<CalendarUiState> = combine(monthFlow, flagsFlow) { result, flags ->
        CalendarUiState(
            loading = false,
            month = flags.month,
            selectedDate = flags.selected,
            today = result.today,
            filter = flags.filter,
            personFilter = flags.personFilter,
            showContactHistory = flags.showContactHistory,
            calendarMonth = result.calendarMonth,
            persons = result.persons
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CalendarUiState(
            loading = true,
            month = initialMonth,
            selectedDate = initialSelected,
            today = initialToday
        ))

    private fun persistCalendarPosition() {
        state["calendarMonth"] = monthState.value.toString()
        state["calendarSelectedDay"] = selectedState.value.toEpochDay()
    }

    fun setViewMode(mode: String) {
        viewModelScope.launch { settings.setAffairsViewMode(mode) }
    }

    fun previousMonth() = moveMonth(-1)

    fun nextMonth() = moveMonth(1)

    private fun moveMonth(delta: Long) {
        val target = monthState.value.plusMonths(delta)
        monthState.value = target
        selectedState.value = pickSelectedForMonth(target)
        persistCalendarPosition()
    }

    fun goToday() {
        val now = Instant.ofEpochMilli(clock.nowMillis())
            .atZone(clock.zoneId()).toLocalDate()
        val target = YearMonth.from(now)
        monthState.value = target
        selectedState.value = now
        persistCalendarPosition()
    }

    /** 年月选择器选定月份：当月含今天则选今天，否则选 1 日。 */
    fun selectMonth(year: Int, month: Int) {
        val target = YearMonth.of(year, month)
        monthState.value = target
        selectedState.value = pickSelectedForMonth(target)
        persistCalendarPosition()
    }

    private fun pickSelectedForMonth(target: YearMonth): LocalDate {
        val now = Instant.ofEpochMilli(clock.nowMillis())
            .atZone(clock.zoneId()).toLocalDate()
        return if (YearMonth.from(now) == target) now else target.atDay(1)
    }

    fun selectDate(date: LocalDate) {
        selectedState.value = date
        persistCalendarPosition()
    }

    fun setFilter(filter: CalendarFilter) {
        filterState.value = filter
    }

    fun setPersonFilter(personId: String?) {
        personFilterState.value = personId
    }

    fun setShowContactHistory(show: Boolean) {
        viewModelScope.launch { settings.setCalendarShowContactHistory(show) }
    }

    fun clearFilters() {
        filterState.value = CalendarFilter.ALL
        personFilterState.value = null
    }
}
