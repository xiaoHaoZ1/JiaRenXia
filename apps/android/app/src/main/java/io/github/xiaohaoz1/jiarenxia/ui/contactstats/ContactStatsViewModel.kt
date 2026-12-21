package io.github.xiaohaoz1.jiarenxia.ui.contactstats

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.xiaohaoz1.jiarenxia.core.kinship.KinshipKind
import io.github.xiaohaoz1.jiarenxia.core.model.ContactLog
import io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod
import io.github.xiaohaoz1.jiarenxia.core.model.LivingStatus
import io.github.xiaohaoz1.jiarenxia.data.ContactPlan
import io.github.xiaohaoz1.jiarenxia.data.ContactRepository
import io.github.xiaohaoz1.jiarenxia.domain.FamilyOverview
import io.github.xiaohaoz1.jiarenxia.domain.ObserveFamilyOverview
import io.github.xiaohaoz1.jiarenxia.domain.PersonOverview
import io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsClock
import io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsRequest
import io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsScope
import io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsSnapshot
import io.github.xiaohaoz1.jiarenxia.domain.contactstats.ObserveContactStats
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 联系统计页 ViewModel：只负责筛选状态、保存态恢复与把统计领域层快照映射为 UI 状态。
 * 统计口径全部来自 [ObserveContactStats]（ContactStatsCalculator），这里不重复实现公式。
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ContactStatsViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val contactRepository: ContactRepository,
    observeOverview: ObserveFamilyOverview,
    private val observeStats: ObserveContactStats,
    private val clock: ContactStatsClock,
    private val settings: io.github.xiaohaoz1.jiarenxia.data.settings.SettingsRepository
) : ViewModel() {

    private val excludedFlow: Flow<Set<String>> =
        settings.careExcludedPersonIds.onStart { emit(emptySet()) }

    private val initialPersonId: String =
        savedStateHandle.get<String>("personId").orEmpty()

    private val overviewFlow: StateFlow<FamilyOverview?> = observeOverview()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /**
     * 已选人物：导航参数 personId 作为初始值；之后切换保存到 SavedStateHandle。
     * 人物被删除或为“我”时自动退回全部家人（不保留失效筛选）。
     */
    private val selectionFlow: Flow<String?> = combine(
        savedStateHandle.getStateFlow(KEY_PERSON, initialPersonId),
        overviewFlow
    ) { raw, overview ->
        val id = raw.ifBlank { null }
        if (id == null) {
            null
        } else if (overview == null) {
            id
        } else {
            val person = overview.byId[id]?.person
            id.takeIf {
                person != null && !person.isSelf
            }
        }
    }.distinctUntilChanged()

    private val rangeFlow: Flow<ContactStatsRange> =
        savedStateHandle.getStateFlow(KEY_RANGE, if (savedStateHandle.get<Boolean>("history") == true) {
            ContactStatsRange.ALL.name
        } else ContactStatsRange.THIS_MONTH.name)
            .map { ContactStatsRange.fromName(it) }
            .distinctUntilChanged()

    private val sortFlow: Flow<ContactStatsSort> =
        savedStateHandle.getStateFlow(KEY_SORT, ContactStatsSort.COUNT.name)
            .map { ContactStatsSort.fromName(it) }
            .distinctUntilChanged()

    val ui: StateFlow<ContactStatsUiState> = combine(
        selectionFlow, rangeFlow, sortFlow
    ) { personId, range, sort ->
        StatsSelection(personId, range, sort)
    }.flatMapLatest { selection ->
        val personId = selection.personId
        val request = ContactStatsRequest(
            scope = if (personId == null) {
                ContactStatsScope.AllFamily
            } else {
                ContactStatsScope.Person(personId)
            },
            range = selection.range.toCore(),
            sort = selection.sort.toCore()
        )
        val recordsFlow: Flow<List<ContactLog>> =
            if (personId == null) flowOf(emptyList())
            else contactRepository.observeLogs(personId)
        combine(
            observeStats.observe(request),
            contactRepository.observePlanList(),
            overviewFlow,
            recordsFlow,
            excludedFlow
        ) { snapshot, plans, overview, records, excluded ->
            buildContactStatsUiState(
                selectedPersonId = personId,
                range = selection.range,
                sort = selection.sort,
                snapshot = snapshot,
                plans = plans,
                overview = overview,
                records = records,
                excludedPersonIds = excluded
            )
        }
    }.flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        ContactStatsUiState()
    )

    fun selectPerson(personId: String?) {
        savedStateHandle[KEY_PERSON] = personId.orEmpty()
    }

    fun selectRange(range: ContactStatsRange) {
        savedStateHandle[KEY_RANGE] = range.name
    }

    fun selectSort(sort: ContactStatsSort) {
        savedStateHandle[KEY_SORT] = sort.name
    }

    /** 记一次联系（当前时刻）；联系记录流更新后页面自动刷新。 */
    fun logContact(personId: String, method: ContactMethod, note: String?) =
        logContactAt(personId, clock.nowMillis(), method, note)

    /** 记一次联系（自选联系时间，支持补记历史；本人与已故家人不能新增）。 */
    fun logContactAt(
        personId: String,
        atMillis: Long,
        method: ContactMethod,
        note: String?
    ) {
        if (personId.isBlank()) return
        viewModelScope.launch {
            val person = overviewFlow.value?.byId?.get(personId)?.person ?: return@launch
            if (person.isSelf || person.livingStatus != LivingStatus.ALIVE) return@launch
            contactRepository.logContact(personId, method, note, atMillis)
        }
    }

    /** 编辑已有联系记录（只改时间、方式与备注，保留原始 id/createdAt/人物归属）。 */
    fun updateLog(
        id: String,
        atMillis: Long,
        method: ContactMethod,
        note: String?
    ) {
        viewModelScope.launch { contactRepository.updateLog(id, atMillis, method, note) }
    }

    private val undoNotices = kotlinx.coroutines.channels.Channel<
        io.github.xiaohaoz1.jiarenxia.ui.contact.ContactUndoNotice>(
        kotlinx.coroutines.channels.Channel.BUFFERED
    )
    private val deletedLogs = mutableMapOf<
        String, io.github.xiaohaoz1.jiarenxia.data.DeletedContactLog>()

    /** 删除后可撤销提示（页面逐一展示 Snackbar + 撤销）。 */
    val undoNoticeFlow: Flow<io.github.xiaohaoz1.jiarenxia.ui.contact.ContactUndoNotice> =
        undoNotices.receiveAsFlow()

    /** 删除一条联系记录；统计与记录列表随数据流实时刷新，并保留快照供撤销。 */
    fun deleteLog(id: String) {
        viewModelScope.launch {
            val deleted = contactRepository.deleteLogForUndo(id) ?: return@launch
            synchronized(deletedLogs) { deletedLogs[id] = deleted }
            val label = overviewFlow.value?.byId?.values
                ?.firstOrNull { it.person.id == deleted.record.personId }
                ?.person?.name ?: "家人"
            undoNotices.trySend(
                io.github.xiaohaoz1.jiarenxia.ui.contact.ContactUndoNotice(id, label)
            )
        }
    }

    /** 撤销删除：原样恢复完整记录；重复调用不会重复创建。 */
    fun undoDeleteLog(id: String) {
        val snapshot = synchronized(deletedLogs) { deletedLogs.remove(id) } ?: return
        viewModelScope.launch { contactRepository.restoreLog(snapshot) }
    }

    /** Snackbar 消失/放弃撤销时清理内存快照。 */
    fun discardDeletedLog(id: String) {
        synchronized(deletedLogs) { deletedLogs.remove(id) }
    }

    private data class StatsSelection(
        val personId: String?,
        val range: ContactStatsRange,
        val sort: ContactStatsSort
    )

    private companion object {
        const val KEY_PERSON = "contact_stats_selected_person"
        const val KEY_RANGE = "contact_stats_range"
        const val KEY_SORT = "contact_stats_sort"
    }
}

private fun ContactStatsRange.toCore() =
    when (this) {
        ContactStatsRange.THIS_MONTH ->
            io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsRange.ThisMonth
        ContactStatsRange.LAST_30_DAYS ->
            io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsRange.Last30Days
        ContactStatsRange.THIS_YEAR ->
            io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsRange.ThisYear
        ContactStatsRange.ALL ->
            io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsRange.All
    }

private fun ContactStatsSort.toCore() =
    when (this) {
        ContactStatsSort.COUNT ->
            io.github.xiaohaoz1.jiarenxia.domain.contactstats
                .ContactStatsSort.CONTACT_COUNT_DESC
        ContactStatsSort.RECENT ->
            io.github.xiaohaoz1.jiarenxia.domain.contactstats
                .ContactStatsSort.LATEST_CONTACT_DESC
        ContactStatsSort.LONGEST ->
            io.github.xiaohaoz1.jiarenxia.domain.contactstats
                .ContactStatsSort.LONGEST_UNCONTACTED_FIRST
    }

/**
 * 把核心统计快照映射为页面 UI 状态（纯函数，便于单测）。
 * 只做展示字段装配：称谓、头像、联系周期/超期提示、最近联系方式、筛选候选列表。
 */
internal fun buildContactStatsUiState(
    selectedPersonId: String?,
    range: ContactStatsRange,
    sort: ContactStatsSort,
    snapshot: ContactStatsSnapshot,
    plans: List<ContactPlan>,
    overview: FamilyOverview?,
    records: List<ContactLog>,
    excludedPersonIds: Set<String> = emptySet()
): ContactStatsUiState {
    val sortedRecords = snapshot.allTimeLastContactAtMillis?.let { latest ->
        records.filter { it.atMillis <= latest }.sortedByDescending { it.atMillis }
    }.orEmpty()
    val planByPerson = plans.associateBy { it.personId }
    val allMapped = snapshot.personStats
        .filter { selectedPersonId != null || it.eligibleForSuggestion || it.allTimeLastContactAtMillis != null }
        .map { ps ->
            mapPersonStats(
                ps = ps,
                plan = planByPerson[ps.personId],
                overview = overview,
                today = snapshot.today,
                zoneId = snapshot.zoneId
            )
        }
    val selectedPerson = if (selectedPersonId == null) null else {
        allMapped.firstOrNull { it.personId == selectedPersonId }
            ?.copy(lastContactMethod = sortedRecords.firstOrNull()?.method)
    }

    // 人物筛选候选：单人模式下 core 只返回当前人物，候选列表需从家庭总览补齐全部非本人家人。
    val pickerPeople = if (selectedPersonId == null) {
        orderByFamily(allMapped, overview)
    } else {
        val roster = (overview?.core.orEmpty() + overview?.others.orEmpty())
            .filter { o ->
                !o.person.isSelf
            }
            .map { o -> overviewPersonToUi(o) }
        roster.ifEmpty { orderByFamily(allMapped, overview) }
    }

    val familyRows = if (selectedPersonId == null) {
        allMapped
    } else {
        emptyList()
    }

    // 很久没联系了：先排已设置联系周期且超期的（按超过天数多到少）；
    // 其余只放未设置周期且确实很久（≥30 天）没联系的人，按核心建议的
    // “最久未联系”顺序。无周期且从未联系的人不额外提醒；已故/本人已被 core 排除。
    val mappedById = allMapped.associateBy { it.personId }
    val suggestionPeople = if (selectedPersonId == null) {
        snapshot.contactSuggestions
            .filter { it.personId !in excludedPersonIds }
            .mapNotNull { mappedById[it.personId] }
    } else {
        emptyList()
    }
    val overdue = suggestionPeople
        .filter { it.overdueDays != null }
        .sortedByDescending { it.overdueDays ?: 0 }
    val noPlanLongAway = suggestionPeople.filter { p ->
        p.overdueDays == null && p.planIntervalDays == null &&
            (p.daysSinceLastContact ?: -1) >= 30
    }
    val longTimeNoContact = overdue + noPlanLongAway

    val lastMethod = if (selectedPersonId != null) {
        sortedRecords.firstOrNull()?.method
    } else {
        null
    }

    return ContactStatsUiState(
        loading = false,
        selectedPersonId = selectedPersonId,
        range = range,
        sort = sort,
        people = pickerPeople,
        overview = ContactOverview(
            contactCount = snapshot.totalContacts,
            contactPeopleCount = snapshot.contactedPersonCount,
            contactDaysCount = snapshot.contactDayCount,
            lastContactMillis = snapshot.allTimeLastContactAtMillis,
            lastContactMethod = lastMethod
        ),
        trend = snapshot.recentSixMonthTrend.map { point ->
            ContactMonthPoint(
                year = point.periodStart.year,
                month = point.periodStart.monthValue,
                count = point.count
            )
        },
        methods = snapshot.methodStats.map { stat ->
            ContactMethodStat(
                method = stat.method,
                count = stat.count,
                ratio = stat.share.toFloat()
            )
        },
        familyRows = familyRows,
        longTimeNoContact = longTimeNoContact,
        selectedPerson = selectedPerson,
        records = if (selectedPersonId == null) emptyList() else sortedRecords
    )
}

private fun mapPersonStats(
    ps: io.github.xiaohaoz1.jiarenxia.domain.contactstats.PersonContactStats,
    plan: ContactPlan?,
    overview: FamilyOverview?,
    today: java.time.LocalDate,
    zoneId: java.time.ZoneId
): ContactPersonStats {
    val po = overview?.byId?.get(ps.personId)
    val overdueDays = plan?.let { p ->
        val elapsed = ps.allTimeDaysSinceLastContact ?: run {
            val created = Instant.ofEpochMilli(p.createdAt)
                .atZone(zoneId).toLocalDate()
            ChronoUnit.DAYS.between(created, today).toInt()
        }
        val overdue = elapsed - p.intervalDays
        if (overdue >= 0) overdue else null
    }
    return ContactPersonStats(
        personId = ps.personId,
        name = po?.person?.name ?: ps.name,
        title = displayTitleOf(po),
        avatarPath = po?.person?.avatarPath,
        contactCount = ps.contactCount,
        lastContactMillis = ps.allTimeLastContactAtMillis,
        lastContactMethod = null,
        daysSinceLastContact = ps.allTimeDaysSinceLastContact,
        planIntervalDays = plan?.intervalDays,
        overdueDays = overdueDays,
        overview = po
    )
}

private fun overviewPersonToUi(o: PersonOverview): ContactPersonStats =
    ContactPersonStats(
        personId = o.person.id,
        name = o.person.name,
        title = displayTitleOf(o),
        avatarPath = o.person.avatarPath,
        overview = o
    )

private fun displayTitleOf(o: PersonOverview?): String? {
    if (o == null) return null
    if (o.person.isSelf) return null
    val kind = o.result.kind
    if (kind == KinshipKind.SELF) return null
    o.customTitle?.takeIf { it.isNotBlank() }?.let { return it }
    if (kind == KinshipKind.UNRELATED) return null
    return o.displayTitle.takeIf { it.isNotBlank() }
}

private fun orderByFamily(
    people: List<ContactPersonStats>,
    overview: FamilyOverview?
): List<ContactPersonStats> {
    if (overview == null) return people
    val order = HashMap<String, Int>()
    (overview.core + overview.others).forEachIndexed { index, o ->
        order[o.person.id] = index
    }
    return people.sortedWith(
        compareBy(
            { order[it.personId] ?: Int.MAX_VALUE },
            { it.name }
        )
    )
}
