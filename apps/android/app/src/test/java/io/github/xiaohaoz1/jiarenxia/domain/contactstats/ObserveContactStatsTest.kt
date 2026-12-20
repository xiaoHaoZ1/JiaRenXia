package io.github.xiaohaoz1.jiarenxia.domain.contactstats

import io.github.xiaohaoz1.jiarenxia.core.model.ContactLog
import io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod
import io.github.xiaohaoz1.jiarenxia.core.model.Gender
import io.github.xiaohaoz1.jiarenxia.core.model.Person
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 响应式观察入口：数据变化、指定人物订阅、跨天与时区刷新（假数据源，无 Android 依赖）。 */
class ObserveContactStatsTest {

    private val shanghai = ZoneId.of("Asia/Shanghai")

    private fun millis(
        year: Int,
        month: Int,
        day: Int,
        hour: Int = 12,
        minute: Int = 0,
        second: Int = 0,
        zone: ZoneId = shanghai
    ): Long = LocalDateTime.of(year, month, day, hour, minute, second)
        .atZone(zone).toInstant().toEpochMilli()

    private fun person(id: String, name: String = id, isSelf: Boolean = false) =
        Person(id = id, name = name, gender = Gender.MALE, isSelf = isSelf)

    private fun log(
        id: String,
        personId: String,
        atMillis: Long,
        method: ContactMethod = ContactMethod.CALL
    ) = ContactLog(id, personId, atMillis, method, null)

    private class FakeSource : ContactStatsSource {
        val allLogs = MutableStateFlow<List<ContactLog>>(emptyList())
        val allPersons = MutableStateFlow<List<Person>>(emptyList())
        val personLogs = MutableStateFlow<Map<String, List<ContactLog>>>(emptyMap())
        val personById = MutableStateFlow<Map<String, Person>>(emptyMap())
        var observeAllLogsCalls = 0
        var observeLogsCalls = 0
        var observeAllPersonsCalls = 0
        var observePersonCalls = 0

        override fun observeAllLogs(): Flow<List<ContactLog>> {
            observeAllLogsCalls++
            return allLogs
        }

        override fun observeLogs(personId: String): Flow<List<ContactLog>> {
            observeLogsCalls++
            return personLogs.map { it[personId].orEmpty() }
        }

        override fun observeAllPersons(): Flow<List<Person>> {
            observeAllPersonsCalls++
            return allPersons
        }

        override fun observePerson(personId: String): Flow<Person?> {
            observePersonCalls++
            return personById.map { it[personId] }
        }
    }

    private class FakeClock(
        var now: Long,
        var zone: ZoneId
    ) : ContactStatsClock {
        private val refresh = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        override fun nowMillis(): Long = now
        override fun zoneId(): ZoneId = zone
        override fun refreshSignals(): Flow<Unit> = refresh
        suspend fun trigger() {
            refresh.emit(Unit)
        }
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
    fun 首次收集立即发射_新增删除与历史补记后响应式更新() = runBlocking {
        val now = millis(2026, 3, 15, 10)
        val source = FakeSource()
        val clock = FakeClock(now, shanghai)
        val observer = ObserveContactStats(source, clock)
        source.allPersons.value = listOf(person("mom", "妈妈"))
        val jan10 = log("l1", "mom", millis(2026, 1, 10))
        source.allLogs.value = listOf(jan10)

        val initial = observer.observeAllFamily(ContactStatsRange.All).first()
        assertEquals(1, initial.totalContacts)
        assertEquals(1, initial.personStats.single().contactCount)
        assertEquals(jan10.atMillis, initial.allTimeLastContactAtMillis)

        val seen = CopyOnWriteArrayList<ContactStatsSnapshot>()
        val scope = CoroutineScope(Dispatchers.Default)
        val job = scope.launch {
            observer.observeAllFamily(ContactStatsRange.All).collect { seen += it }
        }
        try {
            await("初始快照") { seen.isNotEmpty() && seen.last().totalContacts == 1 }

            // 页面持续打开时没有跨天信号，新写入的记录也应立即计入。
            clock.now = now + 300_000
            source.allLogs.value = listOf(jan10, log("later", "mom", clock.now))
            await("时钟推进后新增") { seen.last().allTimeLastContactAtMillis == clock.now }

            // 新增同日第二条记录：次数 +1，联系天数仍 1，平均间隔为空
            val jan10b = log("l2", "mom", millis(2026, 1, 10, 18))
            source.allLogs.value = listOf(jan10, jan10b)
            await("新增记录") {
                seen.lastOrNull()?.let {
                    it.totalContacts == 2 && it.contactDayCount == 1
                } == true
            }

            // 删除一条：次数回到 1
            source.allLogs.value = listOf(jan10)
            await("删除记录") {
                seen.lastOrNull()?.let {
                    it.totalContacts == 1 && it.contactDayCount == 1
                } == true
            }

            // 历史补记更早一天：次数 +1，平均间隔 = 9 天（1/1 → 1/10）
            val jan1 = log("l0", "mom", millis(2026, 1, 1))
            source.allLogs.value = listOf(jan1, jan10)
            await("历史补记") {
                seen.lastOrNull()?.let {
                    it.totalContacts == 2 &&
                        it.contactDayCount == 2 &&
                        it.averageIntervalDays == 9.0
                } == true
            }
        } finally {
            job.cancel()
            scope.cancel()
        }
    }

    @Test
    fun 指定人物范围只订阅该人日志与人物_全部家人只订阅一次全量流() = runBlocking {
        val now = millis(2026, 3, 15, 10)
        val source = FakeSource()
        val clock = FakeClock(now, shanghai)
        val observer = ObserveContactStats(source, clock)
        val mom = person("mom", "妈妈")
        val dad = person("dad", "爸爸")
        source.allPersons.value = listOf(mom, dad)
        source.allLogs.value = listOf(
            log("m1", "mom", millis(2026, 3, 10)),
            log("m2", "mom", millis(2026, 3, 12)),
            log("d1", "dad", millis(2026, 3, 11))
        )
        source.personById.value = mapOf("mom" to mom)
        source.personLogs.value = mapOf(
            "mom" to listOf(
                log("m1", "mom", millis(2026, 3, 10)),
                log("m2", "mom", millis(2026, 3, 12))
            )
        )

        val momStats = observer.observePerson("mom").first()
        assertEquals(2, momStats.totalContacts)
        assertEquals(1, momStats.contactedPersonCount)
        assertEquals(listOf("mom"), momStats.personStats.map { it.personId })
        assertEquals(2, momStats.personStats.single().contactCount)
        assertTrue(momStats.contactSuggestions.isEmpty())
        assertEquals(0, source.observeAllLogsCalls)
        assertEquals(0, source.observeAllPersonsCalls)
        assertEquals(1, source.observeLogsCalls)
        assertEquals(1, source.observePersonCalls)

        source.observeAllLogsCalls = 0
        source.observeAllPersonsCalls = 0
        val allStats = observer.observeAllFamily(
            ContactStatsRange.ThisMonth, ContactStatsSort.LATEST_CONTACT_DESC
        ).first()
        assertEquals(3, allStats.totalContacts)
        assertEquals(2, allStats.contactedPersonCount)
        assertEquals(listOf("mom", "dad"), allStats.personStats.map { it.personId })
        assertEquals(1, source.observeAllLogsCalls)
        assertEquals(1, source.observeAllPersonsCalls)
        assertEquals(1, source.observeLogsCalls)
        assertEquals(1, source.observePersonCalls)
    }

    @Test
    fun 跨天与时区变更刷新信号触发重算() = runBlocking {
        // 上海 3/15 23:59:30；有当天 12:00 的联系记录
        val firstNow = millis(2026, 3, 15, 23, 59, 30)
        val source = FakeSource()
        val clock = FakeClock(firstNow, shanghai)
        val observer = ObserveContactStats(source, clock)
        source.allPersons.value = listOf(person("mom", "妈妈"))
        val contactAt = millis(2026, 3, 15, 12)
        source.allLogs.value = listOf(log("l1", "mom", contactAt))

        val initial = observer.observeAllFamily(ContactStatsRange.ThisMonth).first()
        assertEquals(contactAt, initial.allTimeLastContactAtMillis)
        assertEquals(0, initial.daysSinceLastContact)
        assertEquals(15, initial.dailyTrend.size)

        val seen = CopyOnWriteArrayList<ContactStatsSnapshot>()
        val scope = CoroutineScope(Dispatchers.Default)
        val job = scope.launch {
            observer.observeAllFamily(ContactStatsRange.ThisMonth).collect { seen += it }
        }
        try {
            await("初始快照") { seen.isNotEmpty() && seen.last().today == java.time.LocalDate.of(2026, 3, 15) }

            // 跨天：上海 3/16 00:00:31，距上次联系 1 天，本月日趋势补到 3/16
            clock.now = millis(2026, 3, 16, 0, 0, 31)
            clock.trigger()
            await("跨天刷新") {
                seen.lastOrNull()?.let {
                    it.today == java.time.LocalDate.of(2026, 3, 16) &&
                        it.daysSinceLastContact == 1 &&
                        it.dailyTrend.size == 16 &&
                        it.dailyTrend.last().count == 0
                } == true
            }
            // 最近六个月锚点仍为 2026-03
            assertEquals(
                java.time.LocalDate.of(2025, 10, 1),
                seen.last().recentSixMonthTrend.first().periodStart
            )

            // 时区变更：同一时刻切到 UTC（2026-03-15 16:00:31），今天回到 3/15，距上次联系 0 天
            clock.zone = ZoneId.of("UTC")
            clock.trigger()
            await("时区变更刷新") {
                seen.lastOrNull()?.let {
                    it.zoneId == ZoneId.of("UTC") &&
                        it.today == java.time.LocalDate.of(2026, 3, 15) &&
                        it.daysSinceLastContact == 0 &&
                        it.dailyTrend.size == 15
                } == true
            }
            assertEquals(
                ZoneId.of("UTC"),
                seen.last().resolvedRange.zoneId
            )
            assertEquals(contactAt, seen.last().personStats.single().allTimeLastContactAtMillis)
        } finally {
            job.cancel()
            scope.cancel()
        }
    }
}
