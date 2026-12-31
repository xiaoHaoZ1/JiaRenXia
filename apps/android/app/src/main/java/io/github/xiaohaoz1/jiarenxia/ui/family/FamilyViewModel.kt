package io.github.xiaohaoz1.jiarenxia.ui.family

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.xiaohaoz1.jiarenxia.core.model.ContactLog
import io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod
import io.github.xiaohaoz1.jiarenxia.core.model.FamilyTask
import io.github.xiaohaoz1.jiarenxia.core.model.Medication
import io.github.xiaohaoz1.jiarenxia.core.model.MedicationPersonPrefs
import io.github.xiaohaoz1.jiarenxia.data.ContactPlan
import io.github.xiaohaoz1.jiarenxia.data.ContactRepository
import io.github.xiaohaoz1.jiarenxia.data.DateEntry
import io.github.xiaohaoz1.jiarenxia.data.FamilyRepository
import io.github.xiaohaoz1.jiarenxia.data.FamilyResult
import io.github.xiaohaoz1.jiarenxia.data.FamilyTaskRepository
import io.github.xiaohaoz1.jiarenxia.data.HomePlan
import io.github.xiaohaoz1.jiarenxia.data.HomeVisitRepository
import io.github.xiaohaoz1.jiarenxia.data.MedicationRepository
import io.github.xiaohaoz1.jiarenxia.data.settings.SettingsRepository
import io.github.xiaohaoz1.jiarenxia.domain.ContactSchedule
import io.github.xiaohaoz1.jiarenxia.domain.FamilyHomeModel
import io.github.xiaohaoz1.jiarenxia.domain.FamilyHomeModelData
import io.github.xiaohaoz1.jiarenxia.domain.FamilyOverview
import io.github.xiaohaoz1.jiarenxia.domain.HomeCareDigest
import io.github.xiaohaoz1.jiarenxia.domain.HomeCareItem
import io.github.xiaohaoz1.jiarenxia.domain.HomeCareSource
import io.github.xiaohaoz1.jiarenxia.domain.ObserveFamilyOverview
import io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsClock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 家庭页状态：整体视图 + 每人默认拨出号码 + 今天（用于生日倒计时）+ 首页显示偏好 + 近期关怀。 */
data class FamilyUiState(
    val overview: FamilyOverview? = null,
    val defaultNumbers: Map<String, String> = emptyMap(),
    val today: LocalDate = LocalDate.now(),
    /** personId → 已 N 天未联系（仅逾期者，联系提醒）。 */
    val contactOverdue: Map<String, Int> = emptyMap(),
    /** 在世者覆盖的辈分数（「N 代同堂」；「家书」家庭页摘要用）。 */
    val generationCount: Int = 0,
    /** personId → 进行中的孕期（家庭页孕周状态用）。 */
    val pregnancyByPerson: Map<String, io.github.xiaohaoz1.jiarenxia.core.model
        .Pregnancy> = emptyMap(),
    /** 有效常用家人置顶 ID（有序）。 */
    val favoriteIds: List<String> = emptyList(),
    /** 用户显式设置的分组折叠覆盖。 */
    val groupExpandedOverrides: Map<String, Boolean> = emptyMap(),
    /** 30 人以上家庭是否已展开全部至亲。 */
    val coreShowAll: Boolean = false,
    /** ViewModel 预先算好的首页模型（截图/测试直接构造状态时为空，界面会按同样规则补算）。 */
    val home: FamilyHomeModelData? = null,
    /**
     * 近期关怀：已按优先级排序、去重并限制上限（最多 6 条）。
     * 界面默认显示前 3 条，展开后显示最多 6 条；为空时整块隐藏。
     */
    val careItems: List<HomeCareItem> = emptyList()
)

/** 家庭页 ViewModel：订阅家庭整体视图、默认号码表、首页显示偏好、近期关怀所需数据。 */
@HiltViewModel
class FamilyViewModel @Inject constructor(
    observeOverview: ObserveFamilyOverview,
    repository: FamilyRepository,
    val lunar: io.github.xiaohaoz1.jiarenxia.domain.lunar.LunarCalendar,
    val postCall: io.github.xiaohaoz1.jiarenxia.reminder.PostCallNotifier,
    private val contactRepository: ContactRepository,
    private val taskRepository: FamilyTaskRepository,
    private val medicationRepository: MedicationRepository,
    private val homeVisitRepository: HomeVisitRepository,
    private val pregnancyRepository: io.github.xiaohaoz1.jiarenxia.data
        .PregnancyRepository,
    private val callQuestionRepository: io.github.xiaohaoz1.jiarenxia.data
        .CallQuestionRepository,
    private val engine: io.github.xiaohaoz1.jiarenxia.core.kinship.KinshipEngine,
    private val settings: SettingsRepository,
    private val clock: ContactStatsClock
) : ViewModel() {

    private data class FamilyCoreSnapshot(
        val overview: FamilyOverview?,
        val numbers: Map<String, String>,
        val plans: List<ContactPlan>,
        val logs: List<ContactLog>
    ) {
        // 两条下游流均在后台使用，避免在主线程分组。
        val logsByPerson by lazy { logs.groupBy { it.personId } }
    }

    /** 首页两条流共用的核心数据：关系图、默认号码、联系计划与记录只订阅一次。 */
    private val coreDataFlow = combine(
        observeOverview(),
        repository.observeDefaultNumbers(),
        contactRepository.observePlanList(),
        contactRepository.observeAllLogs()
    ) { overview, numbers, plans, logs ->
        FamilyCoreSnapshot(overview, numbers, plans, logs)
    }.shareIn(viewModelScope, SharingStarted.WhileSubscribed(5000), replay = 1)

    /** 当前时刻快照：时钟的跨天/改时区/回前台信号触发刷新。 */
    private data class NowSnapshot(val nowMillis: Long, val zoneId: ZoneId) {
        fun today(): LocalDate =
            Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
    }

    private val nowFlow: StateFlow<NowSnapshot> = clock.refreshSignals()
        .onStart { emit(Unit) }
        .map { NowSnapshot(clock.nowMillis(), clock.zoneId()) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            NowSnapshot(clock.nowMillis(), clock.zoneId())
        )

    private data class HomePreferences(
        val favoriteIds: List<String>,
        val overrides: Map<String, Boolean>,
        val showAll: Boolean
    )

    private val homePrefsFlow = combine(
        settings.familyFavoriteIds,
        settings.familyGroupExpandedOverrides,
        settings.familyCoreShowAll
    ) { favorites, overrides, showAll ->
        HomePreferences(favorites, overrides, showAll)
    }

    private data class BaseUi(
        val overview: FamilyOverview?,
        val numbers: Map<String, String>,
        val today: LocalDate,
        val contactOverdue: Map<String, Int>,
        val generationCount: Int,
        val pregnancyByPerson: Map<String, io.github.xiaohaoz1.jiarenxia.core.model.Pregnancy>,
        val favoriteIds: List<String>,
        val overrides: Map<String, Boolean>,
        val showAll: Boolean,
        val home: FamilyHomeModelData?
    )

    private val baseFlow = combine(
        coreDataFlow,
        pregnancyRepository.observeActive(),
        homePrefsFlow,
        nowFlow.map { it.today() }.distinctUntilChanged()
    ) { core, pregnancies, prefs, today ->
        val ov = core.overview
        val nums = core.numbers
        val plans = core.plans
        val logsByPerson = core.logsByPerson
        val overdue = plans.mapNotNull { plan ->
            if (!ContactSchedule.eligible(ov?.byId?.get(plan.personId)?.person)) {
                return@mapNotNull null
            }
            val status = ContactSchedule.status(
                logsByPerson[plan.personId].orEmpty(),
                plan.intervalDays, plan.createdAt, today
            )
            if (status.due) {
                plan.personId to (status.daysSinceLast
                    ?: status.overdueDays + plan.intervalDays)
            } else null
        }.toMap()
        // 在世者覆盖的辈分数（含“我”；engine.generations 以“我”为 0 代标号）
        val genCount = ov?.let { o ->
            engine.generations(o.graph, o.self.person.id)
                .filterKeys { id ->
                    o.byId[id]?.person?.livingStatus ==
                        io.github.xiaohaoz1.jiarenxia.core.model
                            .LivingStatus.ALIVE
                }.values.toSet().size
        } ?: 0
        // 删除家人、切换/恢复家庭后，旧人物 ID 与已故/本人引用自动从置顶表清掉
        val favoriteIds = if (ov != null) {
            FamilyHomeModel.sanitizeFavoriteIds(ov, prefs.favoriteIds)
        } else prefs.favoriteIds
        if (ov != null && favoriteIds != prefs.favoriteIds) {
            viewModelScope.launch { settings.setFamilyFavoriteIds(favoriteIds) }
        }
        val home = ov?.let {
            FamilyHomeModel.build(it, favoriteIds, prefs.overrides, prefs.showAll)
        }
        BaseUi(
            overview = ov,
            numbers = nums,
            today = today,
            contactOverdue = overdue,
            generationCount = genCount,
            pregnancyByPerson = pregnancies.associateBy { it.personId },
            favoriteIds = favoriteIds,
            overrides = prefs.overrides,
            showAll = prefs.showAll,
            home = home
        )
    }.flowOn(Dispatchers.Default)

    private data class CareExtras(
        val dates: List<DateEntry>,
        val tasks: List<FamilyTask>,
        val medications: List<Medication>,
        val medPrefs: List<MedicationPersonPrefs>,
        val homes: List<HomePlan>
    )

    private val careExtrasFlow = combine(
        repository.observeDateEntries(),
        taskRepository.observeTasks(),
        medicationRepository.observeAll(),
        medicationRepository.observePrefs(),
        homeVisitRepository.observeHomes()
    ) { dates, tasks, meds, prefs, homes ->
        CareExtras(dates, tasks, meds, prefs, homes)
    }

    private data class CarePrefs(
        val enabled: Boolean,
        val excluded: Set<String>,
        val deferred: Map<String, Long>,
        val medRemindersEnabled: Boolean,
        val medOnTimeEnabled: Boolean
    )

    private val carePrefsFlow = combine(
        settings.careEnabled,
        settings.careExcludedPersonIds,
        settings.careDeferredUntil,
        settings.medRemindersEnabled,
        settings.medOnTimeEnabled
    ) { enabled, excluded, deferred, medEnabled, onTime ->
        CarePrefs(enabled, excluded, deferred, medEnabled, onTime)
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val careFlow: StateFlow<List<HomeCareItem>> = combine(
        coreDataFlow,
        careExtrasFlow,
        carePrefsFlow,
        nowFlow,
        nowFlow.map { it.today().toEpochDay() }.distinctUntilChanged()
            .flatMapLatest { medicationRepository.observeHandled(it) }
    ) { core, extras, prefs, now, handled ->
        if (core.overview == null) return@combine null
        HomeCareSource(
            overview = core.overview,
            nowMillis = now.nowMillis,
            zoneId = now.zoneId,
            lunar = lunar,
            defaultNumbers = core.numbers,
            dateEntries = extras.dates,
            contactPlans = core.plans,
            contactLogs = core.logs,
            logsByPerson = core.logsByPerson,
            tasks = extras.tasks,
            medications = extras.medications.map { med ->
                med.copy(times = med.times.sorted().filterIndexed { i, _ -> (med.id to i) !in handled })
            },
            medicationPrefs = extras.medPrefs,
            homePlans = extras.homes,
            careEnabled = prefs.enabled,
            careExcludedPersonIds = prefs.excluded,
            careDeferredUntil = prefs.deferred,
            medRemindersEnabled = prefs.medRemindersEnabled,
            medOnTimeEnabled = prefs.medOnTimeEnabled
        )
    }.transformLatest { source ->
        if (source == null) {
            emit(emptyList<HomeCareItem>())
            return@transformLatest
        }
        // 仅在当前用药分钟结束时更新关怀，不驱动关系图与家人名单重算。
        while (true) {
            val items = HomeCareDigest.build(source.copy(nowMillis = clock.nowMillis()))
            emit(items)
            val next = items.firstNotNullOfOrNull { it.refreshAtMillis } ?: break
            delay((next - clock.nowMillis()).coerceAtLeast(1L))
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val ui: StateFlow<FamilyUiState> = combine(baseFlow, careFlow) { base, care ->
        FamilyUiState(
            overview = base.overview,
            defaultNumbers = base.numbers,
            today = base.today,
            contactOverdue = base.contactOverdue,
            generationCount = base.generationCount,
            pregnancyByPerson = base.pregnancyByPerson,
            favoriteIds = base.favoriteIds,
            groupExpandedOverrides = base.overrides,
            coreShowAll = base.showAll,
            home = base.home,
            careItems = care
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FamilyUiState())

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    fun consumeMessage() {
        _message.value = null
    }

    /** 展开/折叠首页分组；用户显式选择会持久化，之后人数变化不覆盖。 */
    fun setGroupExpanded(key: String, expanded: Boolean) {
        viewModelScope.launch { settings.setFamilyGroupExpanded(key, expanded) }
    }

    /** 设为/取消常用家人；仅健在且非本人的家人允许置顶。 */
    fun setFavorite(personId: String, favorite: Boolean) {
        val ov = ui.value.overview ?: return
        if (favorite && !FamilyHomeModel.canBeFavorite(ov, personId)) return
        viewModelScope.launch {
            if (favorite) settings.addFamilyFavorite(personId)
            else settings.removeFamilyFavorite(personId)
        }
    }

    /** 30 人以上家庭点击「查看全部至亲」。 */
    fun showAllCore() {
        viewModelScope.launch { settings.setFamilyCoreShowAll(true) }
    }

    /** 首页近期关怀的「记一次」：写入后由联系记录流自动刷新条目。 */
    fun logContact(
        personId: String,
        atMillis: Long,
        method: ContactMethod,
        note: String?
    ) {
        viewModelScope.launch {
            when (contactRepository.logContact(personId, method, note, atMillis)) {
                is FamilyResult.Success -> _message.value = "已记一次联系"
                is FamilyResult.Failure -> _message.value = "保存失败，请重试"
            }
        }
    }

    /** 首页近期关怀的「回家看看 · 记一次」：给该家有效成员记一次见面。 */
    fun logHomeVisit(planId: String) {
        viewModelScope.launch {
            runCatching {
                homeVisitRepository.logHomeVisit(planId, clock.nowMillis())
            }.onSuccess {
                _message.value = "已记一次回家"
            }.onFailure {
                _message.value = "保存失败，请重试"
            }
        }
    }

    /** 拨号前现取该人要问的事（不等 UI 状态流刷新）。 */
    suspend fun callQuestionsFor(personId: String) =
        callQuestionRepository.getForPerson(personId)

    /**
     * 拨给家人：记下待提示（10 分钟内回 App 弹“联系上了吗”）并发通知。
     * [oneTimeQuestions] 为这次拨号前弹过的「只问一次」条目，
     * “联系上了”时按勾选删除（只在内存里，不持久化）。
     */
    fun onDialMade(
        person: io.github.xiaohaoz1.jiarenxia.core.model.Person,
        label: String,
        oneTimeQuestions: List<io.github.xiaohaoz1.jiarenxia.domain.call
            .CallQuestionPrompt> = emptyList()
    ) {
        postCall.dialMade(
            io.github.xiaohaoz1.jiarenxia.data.ContactPrompt(
                person.id, label, System.currentTimeMillis(), oneTimeQuestions
            )
        )
    }

    /**
     * “联系上了”：按拨号时刻记一条电话类型的联系；
     * 勾选的「只问一次」要问的事一并删除（“每次都问”永不在列）。
     */
    fun logCallContact(
        prompt: io.github.xiaohaoz1.jiarenxia.data.ContactPrompt,
        checkedQuestionIds: Set<String> = emptySet()
    ) {
        viewModelScope.launch { postCall.logConnected(prompt, checkedQuestionIds) }
    }
}
