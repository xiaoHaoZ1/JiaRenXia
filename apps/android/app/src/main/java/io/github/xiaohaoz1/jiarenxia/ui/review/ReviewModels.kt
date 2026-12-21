package io.github.xiaohaoz1.jiarenxia.ui.review

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.xiaohaoz1.jiarenxia.data.ContactRepository
import io.github.xiaohaoz1.jiarenxia.data.FamilyRepository
import io.github.xiaohaoz1.jiarenxia.data.FamilyTaskRepository
import io.github.xiaohaoz1.jiarenxia.domain.*
import io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsClock
import io.github.xiaohaoz1.jiarenxia.domain.lunar.LunarCalendar
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*

/** 只在家事页显示建议，开关与暂缓日期仅保存在本机。 */
@HiltViewModel
class CareViewModel @Inject constructor(
    @ApplicationContext context: Context,
    family: FamilyRepository,
    contacts: ContactRepository,
    private val clock: ContactStatsClock
) : ViewModel() {
    private val prefs = context.getSharedPreferences("care_suggestions", Context.MODE_PRIVATE)
    private val enabled = MutableStateFlow(prefs.getBoolean("enabled", true))
    private val paused = MutableStateFlow(prefs.getLong("skipDay", Long.MIN_VALUE))
    val active = enabled.asStateFlow()
    private fun day() = Instant.ofEpochMilli(clock.nowMillis()).atZone(clock.zoneId()).toLocalDate().toEpochDay()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val suggestion = combine(enabled, paused, clock.refreshSignals().onStart { emit(Unit) }) { on, skip, _ ->
        on && day() > skip
    }.flatMapLatest { show ->
        if (!show) flowOf(null) else combine(
            family.observeAllPersons(), contacts.observeAllLogs(), contacts.observePlanList()
        ) { people, logs, plans ->
            suggestCare(people, logs, plans.mapTo(HashSet()) { it.personId }, clock.nowMillis(), clock.zoneId())
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** 暂缓的是建议卡，不更改家人的提醒计划。 */
    fun skipToday() {
        paused.value = day()
        prefs.edit().putLong("skipDay", paused.value).apply()
    }

    /** 重新开启时允许立刻查看建议。 */
    fun setEnabled(on: Boolean) {
        enabled.value = on
        paused.value = Long.MIN_VALUE
        prefs.edit().putBoolean("enabled", on).remove("skipDay").apply()
    }
}

/** 按导航参数选定月份、年份或家人，页面重建后保留浏览位置。 */
@HiltViewModel
class ReviewViewModel @Inject constructor(
    private val state: SavedStateHandle,
    family: FamilyRepository,
    contacts: ContactRepository,
    tasks: FamilyTaskRepository,
    medication: io.github.xiaohaoz1.jiarenxia.data.MedicationRepository,
    clock: ContactStatsClock,
    lunar: LunarCalendar
) : ViewModel() {
    private val person = state.get<String>("member")
    private val annual = state.get<String>("period") == "year"
    private val offset = state.getStateFlow("offset", 0)
    private val base = combine(
        family.observeAllPersons(),
        if (person == null) contacts.observeAllLogs() else contacts.observeLogs(person),
        if (person == null) tasks.observeTasks() else tasks.observeTasksForPerson(person),
        family.observeBirthdayEntries(), family.observeDateEntries()
    ) { people, logs, entries, birthdays, dates ->
        ReviewSource(people, logs, entries, birthdays, dates)
    }
    private val withCompletions = combine(
        base,
        if (person == null) tasks.observeCompletions() else tasks.observeCompletionsForPerson(person)
    ) { data, completions ->
        data.copy(completions = completions)
    }
    private val source = withCompletions.combine(
        if (person == null) flowOf(emptyList()) else medication.observeForPerson(person)
    ) { data, meds ->
        data.copy(medicines = meds)
    }
    val review = combine(source, offset, clock.refreshSignals().onStart { emit(Unit) }) { data, back, _ ->
        buildReview(data, person, annual, back, clock.nowMillis(), clock.zoneId(), lunar)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** 零代表当前周期，不能切到未来。 */
    fun move(delta: Int) {
        state["offset"] = (offset.value + delta).coerceAtLeast(0)
    }
}
