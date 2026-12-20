package io.github.xiaohaoz1.jiarenxia.domain.contactstats

import io.github.xiaohaoz1.jiarenxia.core.model.ContactLog
import io.github.xiaohaoz1.jiarenxia.core.model.Person
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

/**
 * 联系统计的响应式观察入口（Hilt 单例）。
 *
 * - 全部家人范围只订阅一次 [ContactStatsSource.observeAllLogs] 与一次
 *   [ContactStatsSource.observeAllPersons]；指定人物范围只订阅该人的
 *   [ContactStatsSource.observeLogs] 与 [ContactStatsSource.observePerson]，
 *   避免 N+1 查询；
 * - 联系记录、人物信息（姓名/在世状态/本人标记）或时钟刷新信号
 *   （跨天、改时区、回到前台）变化时重新计算；
 * - 计算在 [Dispatchers.Default] 上执行，不占用主线程；结果相同时去重。
 *
 * 调用示例（ViewModel 直接注入 [ObserveContactStats]）：
 * ```
 * val familyStats: StateFlow<ContactStatsSnapshot?> = observeContactStats
 *     .observeAllFamily(ContactStatsRange.ThisMonth)
 *     .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
 *
 * val personStats: StateFlow<ContactStatsSnapshot?> = observeContactStats
 *     .observePerson(personId, ContactStatsRange.Last30Days)
 *     .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
 * ```
 */
@Singleton
class ObserveContactStats @Inject constructor(
    private val source: ContactStatsSource,
    private val clock: ContactStatsClock
) {

    /**
     * 按完整请求观察联系统计快照。
     *
     * 首次收集立即基于当前数据与 [ContactStatsClock] 发出一次结果；
     * 之后每次数据或刷新信号变化都重新计算。
     */
    fun observe(
        request: ContactStatsRequest = ContactStatsRequest()
    ): Flow<ContactStatsSnapshot> {
        val logs: Flow<List<ContactLog>>
        val people: Flow<List<Person>>
        when (val scope = request.scope) {
            ContactStatsScope.AllFamily -> {
                logs = source.observeAllLogs()
                people = source.observeAllPersons()
            }
            is ContactStatsScope.Person -> {
                logs = source.observeLogs(scope.personId)
                people = source.observePerson(scope.personId)
                    .map { listOfNotNull(it) }
            }
        }
        return combine(
            logs,
            people,
            clockSnapshotFlow()
        ) { allLogs, allPeople, now ->
            ContactStatsCalculator.calculate(
                logs = allLogs,
                people = allPeople,
                request = request,
                nowMillis = now.nowMillis,
                zoneId = now.zoneId
            )
        }.distinctUntilChanged()
            .flowOn(Dispatchers.Default)
    }

    /** 全部家人的联系统计（默认全部历史、按联系次数从多到少）。 */
    fun observeAllFamily(
        range: ContactStatsRange = ContactStatsRange.All,
        sort: ContactStatsSort = ContactStatsSort.CONTACT_COUNT_DESC
    ): Flow<ContactStatsSnapshot> = observe(
        ContactStatsRequest(
            scope = ContactStatsScope.AllFamily,
            range = range,
            sort = sort
        )
    )

    /** 指定人物的联系统计（默认全部历史、按联系次数从多到少）。 */
    fun observePerson(
        personId: String,
        range: ContactStatsRange = ContactStatsRange.All,
        sort: ContactStatsSort = ContactStatsSort.CONTACT_COUNT_DESC
    ): Flow<ContactStatsSnapshot> = observe(
        ContactStatsRequest(
            scope = ContactStatsScope.Person(personId),
            range = range,
            sort = sort
        )
    )

    /** 时钟快照流：订阅时立即取一次，之后每次刷新信号重新读取时刻与时区。 */
    private fun clockSnapshotFlow(): Flow<ContactStatsNow> =
        clock.refreshSignals()
            .onStart { emit(Unit) }
            .map { ContactStatsNow(clock.nowMillis(), clock.zoneId()) }
}
