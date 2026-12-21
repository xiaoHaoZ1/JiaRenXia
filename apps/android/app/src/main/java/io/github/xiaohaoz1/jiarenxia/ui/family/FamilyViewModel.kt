package io.github.xiaohaoz1.jiarenxia.ui.family

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.xiaohaoz1.jiarenxia.data.FamilyRepository
import io.github.xiaohaoz1.jiarenxia.data.settings.SettingsRepository
import io.github.xiaohaoz1.jiarenxia.domain.FamilyHomeModel
import io.github.xiaohaoz1.jiarenxia.domain.FamilyHomeModelData
import io.github.xiaohaoz1.jiarenxia.domain.FamilyOverview
import io.github.xiaohaoz1.jiarenxia.domain.ObserveFamilyOverview
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 家庭页状态：整体视图 + 每人默认拨出号码 + 今天（用于生日倒计时）+ 首页显示偏好。 */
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
    val home: FamilyHomeModelData? = null
)

/** 家庭页 ViewModel：订阅家庭整体视图、默认号码表与首页显示偏好。 */
@HiltViewModel
class FamilyViewModel @Inject constructor(
    observeOverview: ObserveFamilyOverview,
    repository: FamilyRepository,
    val lunar: io.github.xiaohaoz1.jiarenxia.domain.lunar.LunarCalendar,
    val postCall: io.github.xiaohaoz1.jiarenxia.reminder.PostCallNotifier,
    private val contactRepository: io.github.xiaohaoz1.jiarenxia.data
        .ContactRepository,
    private val pregnancyRepository: io.github.xiaohaoz1.jiarenxia.data
        .PregnancyRepository,
    private val callQuestionRepository: io.github.xiaohaoz1.jiarenxia.data
        .CallQuestionRepository,
    private val engine: io.github.xiaohaoz1.jiarenxia.core.kinship
        .KinshipEngine,
    private val settings: SettingsRepository
) : ViewModel() {

    val ui: StateFlow<FamilyUiState> =
        combine(
            combine(
                combine(
                    observeOverview(), repository.observeDefaultNumbers()
                ) { ov, nums -> ov to nums },
                contactRepository.observePlanList(),
                contactRepository.observeAllLogs()
            ) { (ov, nums), plans, logs -> Triple(ov, nums, plans to logs) },
            pregnancyRepository.observeActive(),
            combine(
                settings.familyFavoriteIds,
                settings.familyGroupExpandedOverrides,
                settings.familyCoreShowAll
            ) { favoriteIds, overrides, showAll ->
                Triple(favoriteIds, overrides, showAll)
            }
        ) { (ov, nums, plansAndLogs), pregnancies, (rawFavorites, overrides, showAll) ->
            val (plans, logs) = plansAndLogs
            val today = LocalDate.now()
            val logsByPerson = logs.groupBy { it.personId }
            val overdue = plans.mapNotNull { plan ->
                if (!io.github.xiaohaoz1.jiarenxia.domain.ContactSchedule
                        .eligible(ov?.byId?.get(plan.personId)?.person)
                ) return@mapNotNull null
                val status = io.github.xiaohaoz1.jiarenxia.domain
                    .ContactSchedule.status(
                        logsByPerson[plan.personId].orEmpty(),
                        plan.intervalDays, plan.createdAt, today)
                if (status.due) plan.personId to
                    (status.daysSinceLast ?: status.overdueDays +
                        plan.intervalDays) else null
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
                FamilyHomeModel.sanitizeFavoriteIds(ov, rawFavorites)
            } else rawFavorites
            if (ov != null && favoriteIds != rawFavorites) {
                viewModelScope.launch { settings.setFamilyFavoriteIds(favoriteIds) }
            }
            val home = ov?.let {
                FamilyHomeModel.build(it, favoriteIds, overrides, showAll)
            }
            FamilyUiState(
                ov, nums, today, contactOverdue = overdue,
                generationCount = genCount,
                pregnancyByPerson = pregnancies.associateBy { it.personId },
                favoriteIds = favoriteIds,
                groupExpandedOverrides = overrides,
                coreShowAll = showAll,
                home = home
            )
        }.flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FamilyUiState())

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

    /** 拨号前现取该人要问的事（不等 UI 状态流刷新）。 */
    suspend fun callQuestionsFor(personId: String) =
        callQuestionRepository.getForPerson(personId)

    /**
     * 拨给家人：记下待提示（10 分钟内回 App 弹“联系上了吗”）并发通知。
     * [oneTimeQuestions] 为这次拨号前弹过的「只问一次」条目，
     * “联系上了”时按勾选删除（只在内存里，不持久化）。
     */
    fun onDialMade(person: io.github.xiaohaoz1.jiarenxia.core.model.Person,
        label: String,
        oneTimeQuestions: List<io.github.xiaohaoz1.jiarenxia.domain.call
            .CallQuestionPrompt> = emptyList()) {
        postCall.dialMade(
            io.github.xiaohaoz1.jiarenxia.data.ContactPrompt(
                person.id, label, System.currentTimeMillis(), oneTimeQuestions))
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
