package io.github.xiaohaoz1.jiarenxia.ui.review

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.xiaohaoz1.jiarenxia.data.ContactRepository
import io.github.xiaohaoz1.jiarenxia.data.FamilyRepository
import io.github.xiaohaoz1.jiarenxia.data.settings.SettingsRepository
import io.github.xiaohaoz1.jiarenxia.domain.CareSuggestion
import io.github.xiaohaoz1.jiarenxia.domain.suggestCare
import io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsClock
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 主动关怀建议：只在家事页展示，建议卡与逐人暂缓 / 不提醒偏好均只存本机。
 * 偏好保存在 DataStore（不进备份、不随家人共享），不额外创建通知或闹钟。
 * 关闭全局主动关怀只影响应用内建议，不影响用户配置的定期联系提醒。
 */
@HiltViewModel
class CareViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val family: FamilyRepository,
    private val contacts: ContactRepository,
    private val settings: SettingsRepository,
    private val clock: ContactStatsClock
) : ViewModel() {

    private val daily = context.getSharedPreferences("care_suggestions", Context.MODE_PRIVATE)

    private data class CarePrefs(
        val enabled: Boolean,
        val excluded: Set<String>,
        val deferred: Map<String, Long>
    )

    init {
        // 2.6.0 旧版本用 SharedPreferences 保存全局开关与当天略过；
        // 只迁移用户明确的全局开关，不把旧“整天略过”伪造成逐人或「不提醒」。
        viewModelScope.launch {
            val legacy = context.getSharedPreferences("care_suggestions", Context.MODE_PRIVATE)
            if (!legacy.getBoolean("migrated_v2", false)) {
                if (!legacy.getBoolean("enabled", true)) {
                    settings.setCareEnabled(false)
                }
                legacy.edit()
                    .putBoolean("migrated_v2", true)
                    .remove("enabled")
                    .remove("skipDay")
                    .apply()
            }
        }
    }

    private fun today(): LocalDate =
        Instant.ofEpochMilli(clock.nowMillis()).atZone(clock.zoneId()).toLocalDate()

    private val prefs: kotlinx.coroutines.flow.Flow<CarePrefs> = combine(
        settings.careEnabled,
        settings.careExcludedPersonIds,
        settings.careDeferredUntil,
        clock.refreshSignals().onStart { emit(Unit) }
    ) { enabled, excluded, deferred, _ ->
        CarePrefs(enabled, excluded, deferred)
    }

    /** 全局主动关怀开关（开启时建议仍受每人设置与逐人暂缓约束）。 */
    val active: StateFlow<Boolean> = settings.careEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    @OptIn(ExperimentalCoroutinesApi::class)
    val suggestion: StateFlow<CareSuggestion?> = prefs
        .flatMapLatest { p ->
            if (!p.enabled) {
                flowOf(null)
            } else {
                combine(
                    family.observeAllPersons(),
                    contacts.observeAllLogs(),
                    contacts.observePlanList()
                ) { people, logs, plans ->
                    val validIds = people.mapTo(HashSet()) { it.id }
                    val day = today().toEpochDay()
                    synchronized(daily) {
                        val shown = if (daily.getLong("day", -1) == day)
                            daily.getStringSet("shown", emptySet()).orEmpty() else emptySet()
                        val candidate = suggestCare(
                            people = if (shown.size >= 2) people.filter { it.id in shown } else people,
                            logs = logs,
                            planned = plans.mapTo(HashSet()) { it.personId },
                            now = clock.nowMillis(),
                            zone = clock.zoneId(),
                            excluded = p.excluded.filterTo(HashSet()) { it in validIds },
                            deferredUntil = p.deferred.filterKeys { it in validIds }
                        )
                        if (candidate != null && candidate.id !in shown) {
                            daily.edit().putLong("day", day).putStringSet("shown", shown + candidate.id).apply()
                        }
                        candidate
                    }
                }
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** 今天略过：只暂缓当前人物，到明天可再次建议。 */
    fun skipToday(personId: String) {
        if (personId.isBlank()) return
        val until = today().plusDays(1).toEpochDay()
        viewModelScope.launch { settings.deferCare(personId, until) }
    }

    /** 逐人暂缓 N 天（从今天起第 N 天恢复展示）；只作用于当前人物。 */
    fun deferDays(personId: String, days: Int) {
        if (personId.isBlank() || days <= 0) return
        val until = today().plusDays(days.toLong()).toEpochDay()
        viewModelScope.launch { settings.deferCare(personId, until) }
    }

    /** 不再提醒这位家人：等同该家人联系设置选择「不提醒」，不进入关怀与催联建议。 */
    fun stopForPerson(personId: String) {
        if (personId.isBlank()) return
        viewModelScope.launch {
            settings.setCareExcluded(personId, true)
            settings.clearCareDefer(personId)
        }
    }

    /** 重新开启时不改变各人物的周期与逐人「不提醒」设置。 */
    fun setEnabled(on: Boolean) {
        viewModelScope.launch { settings.setCareEnabled(on) }
    }
}
