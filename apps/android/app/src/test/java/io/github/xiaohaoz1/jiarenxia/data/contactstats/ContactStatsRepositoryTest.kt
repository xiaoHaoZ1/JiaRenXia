package io.github.xiaohaoz1.jiarenxia.data.contactstats

import androidx.test.core.app.ApplicationProvider
import io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod
import io.github.xiaohaoz1.jiarenxia.core.model.Gender
import io.github.xiaohaoz1.jiarenxia.core.model.LivingStatus
import io.github.xiaohaoz1.jiarenxia.core.model.RelationRole
import io.github.xiaohaoz1.jiarenxia.data.ContactRepositoryImpl
import io.github.xiaohaoz1.jiarenxia.data.FakeSettingsRepository
import io.github.xiaohaoz1.jiarenxia.data.IdGenerator
import io.github.xiaohaoz1.jiarenxia.data.PersonDraft
import io.github.xiaohaoz1.jiarenxia.data.RepoTestBase
import io.github.xiaohaoz1.jiarenxia.data.TimeSource
import io.github.xiaohaoz1.jiarenxia.data.backup.BackupManager
import io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsClock
import io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsRange
import io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsSnapshot
import io.github.xiaohaoz1.jiarenxia.domain.contactstats.ObserveContactStats
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.annotation.ConscryptMode

/**
 * 联系统计与真实 Room 仓库的集成测试：
 * 复用 ContactRepository.observeAllLogs()/observeLogs(personId) 与
 * FamilyRepository 人物单表流；覆盖新增、删除、补记、跨天/时区刷新与备份恢复不漂移。
 */
@ConscryptMode(ConscryptMode.Mode.OFF)
class ContactStatsRepositoryTest : RepoTestBase() {

    private val zone = ZoneId.of("Asia/Shanghai")
    private var nowMillis = 0L
    private var contactSeq = 0
    private lateinit var contactRepository: ContactRepositoryImpl
    private lateinit var clock: TestClock
    private lateinit var observer: ObserveContactStats

    private fun millis(
        year: Int,
        month: Int,
        day: Int,
        hour: Int = 12,
        minute: Int = 0,
        zoneId: ZoneId = zone
    ): Long = LocalDateTime.of(year, month, day, hour, minute)
        .atZone(zoneId).toInstant().toEpochMilli()

    private class TestClock(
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

    @Before
    fun setUpStats() {
        nowMillis = millis(2026, 3, 15, 10)
        now = nowMillis
        // createdAt 故意与 atMillis 不同：统计必须只看 atMillis
        val createdAt = millis(2030, 1, 1, 0)
        contactRepository = ContactRepositoryImpl(
            db = db,
            ids = object : IdGenerator {
                override fun newId(): String = "clog-" + (++contactSeq)
            },
            clock = object : TimeSource {
                override fun now(): Long = createdAt
            }
        )
        clock = TestClock(nowMillis, zone)
        observer = ObserveContactStats(
            source = RepositoryContactStatsSource(contactRepository, repo),
            clock = clock
        )
    }

    private suspend fun seedFamily(): Map<String, String> {
        val me = createSelf("我")
        val mom = repo.createRelative(
            PersonDraft("妈妈", Gender.FEMALE), me, RelationRole.MOTHER
        ).ok()
        val dad = repo.createRelative(
            PersonDraft("爸爸", Gender.MALE), me, RelationRole.FATHER
        ).ok()
        val grandpa = repo.createRelative(
            PersonDraft("爷爷", Gender.MALE, livingStatus = LivingStatus.DECEASED),
            dad, RelationRole.FATHER
        ).ok()
        return mapOf("me" to me, "mom" to mom, "dad" to dad, "grandpa" to grandpa)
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
    fun 真实仓库新增删除补记与跨天时区刷新() = runBlocking {
        val ids = seedFamily()
        val mom = ids.getValue("mom")
        val dad = ids.getValue("dad")
        val grandpa = ids.getValue("grandpa")

        contactRepository.logContact(
            mom, ContactMethod.CALL, null, millis(2026, 3, 10, 9)
        )
        contactRepository.logContact(
            mom, ContactMethod.CALL, null, millis(2026, 3, 15, 9)
        )
        contactRepository.logContact(
            dad, ContactMethod.VISIT, null, millis(2026, 3, 12, 9)
        )
        contactRepository.logContact(
            grandpa, ContactMethod.VISIT, null, millis(2026, 1, 1, 9)
        )

        val initial = observer.observeAllFamily(ContactStatsRange.ThisMonth).first()
        // 本月：妈妈 2 次、爸爸 1 次；已故爷爷 1 月记录不计入本月，但仍保留在 allTime
        assertEquals(3, initial.totalContacts)
        assertEquals(2, initial.contactedPersonCount)
        assertEquals(3, initial.contactDayCount)
        assertEquals(2.5, initial.averageIntervalDays!!, 1e-9)
        assertEquals(
            mapOf(
                ids.getValue("me") to 0,
                mom to 2,
                dad to 1,
                grandpa to 0
            ),
            initial.contactCountByPerson
        )
        val grandpaStats = initial.personStats.first { it.personId == grandpa }
        assertEquals(millis(2026, 1, 1, 9), grandpaStats.allTimeLastContactAtMillis)
        // 待联系建议剔除本人与已故
        assertTrue(initial.contactSuggestions.none {
            it.personId == ids.getValue("me") || it.personId == grandpa
        })
        assertEquals(
            listOf(dad, mom),
            initial.contactSuggestions.map { it.personId }
        )

        // 指定人物只统计该人
        val momOnly = observer.observePerson(mom).first()
        assertEquals(2, momOnly.totalContacts)
        assertEquals(listOf(mom), momOnly.personStats.map { it.personId })
        assertEquals(1, momOnly.contactedPersonCount)

        // 响应式收集：打开流后新增、删除、补记
        val seen = CopyOnWriteArrayList<ContactStatsSnapshot>()
        val scope = CoroutineScope(Dispatchers.Default)
        val job = scope.launch {
            observer.observeAllFamily(ContactStatsRange.All).collect { seen += it }
        }
        try {
            await("初始收集") { seen.isNotEmpty() && seen.last().totalContacts == 4 }

            // 新增记录：3/14 微信联系妈妈
            contactRepository.logContact(
                mom, ContactMethod.MESSAGE, "补记", millis(2026, 3, 14, 20)
            )
            await("新增记录后刷新") {
                seen.lastOrNull()?.let { it.totalContacts == 5 } == true
            }
            assertEquals(
                ContactMethod.MESSAGE,
                seen.last().methodStats.first { it.method == ContactMethod.MESSAGE }.method
            )
            assertEquals(1, seen.last().methodStats.first { it.method == ContactMethod.MESSAGE }.count)

            // 删除一条记录：总数回到 4
            val targetId = db.contactLogDao().getAll()
                .first { it.personId == mom && it.atMillis == millis(2026, 3, 14, 20) }.id
            contactRepository.deleteLog(targetId)
            await("删除后刷新") {
                seen.lastOrNull()?.let { it.totalContacts == 4 } == true
            }

            // 历史补记 3/1：总次数 +1，联系日增加
            contactRepository.logContact(
                mom, ContactMethod.CALL, null, millis(2026, 3, 1, 8)
            )
            await("历史补记后刷新") {
                seen.lastOrNull()?.let {
                    it.totalContacts == 5 &&
                        it.personStats.first { p -> p.personId == mom }.contactCount == 3
                } == true
            }

            // 跨天：时钟推进到 3/16，刷新信号后“距今天数”与趋势刷新
            val beforeDays = seen.last().personStats.first { it.personId == mom }.daysSinceLastContact
            assertEquals(0, beforeDays)
            clock.now = millis(2026, 3, 16, 0, 1)
            clock.trigger()
            await("跨天刷新") {
                seen.lastOrNull()?.let {
                    it.today == java.time.LocalDate.of(2026, 3, 16) &&
                        it.personStats.first { p -> p.personId == mom }.daysSinceLastContact == 1 &&
                        it.dailyTrend.last().periodStart == java.time.LocalDate.of(2026, 3, 16)
                } == true
            }

            // 时区变更：同一时刻切到 UTC（上海 3/16 00:01 = UTC 3/15 16:01），今天回到 3/15
            clock.zone = ZoneId.of("UTC")
            clock.trigger()
            await("时区变更刷新") {
                seen.lastOrNull()?.let {
                    it.zoneId == ZoneId.of("UTC") &&
                        it.today == java.time.LocalDate.of(2026, 3, 15) &&
                        it.personStats.first { p -> p.personId == mom }.daysSinceLastContact == 0
                } == true
            }
        } finally {
            job.cancel()
            scope.cancel()
        }
    }

    @Test
    fun 备份导出与恢复后统计次数不漂移() = runBlocking {
        val ids = seedFamily()
        val mom = ids.getValue("mom")
        val dad = ids.getValue("dad")
        val grandpa = ids.getValue("grandpa")
        contactRepository.logContact(
            mom, ContactMethod.CALL, null, millis(2026, 3, 1, 9)
        )
        contactRepository.logContact(
            mom, ContactMethod.MESSAGE, null, millis(2026, 3, 10, 9)
        )
        contactRepository.logContact(
            dad, ContactMethod.VISIT, null, millis(2026, 2, 20, 9)
        )
        contactRepository.logContact(
            grandpa, ContactMethod.VISIT, null, millis(2025, 12, 31, 9)
        )
        assertEquals(4, db.contactLogDao().getAll().size)

        val before = observer.observeAllFamily(ContactStatsRange.All).first()
        assertEquals(4, before.totalContacts)
        assertEquals(4, before.contactDayCount)

        // 导出备份
        val backup = BackupManager(
            ApplicationProvider.getApplicationContext(),
            db, FakeSettingsRepository()
        )
        val out = ByteArrayOutputStream()
        backup.export(out, "pw".toCharArray())
        val bytes = out.toByteArray()

        // 破坏当前数据：删一条 + 新增一条，统计随之变化
        val victim = db.contactLogDao().getAll().first()
        contactRepository.deleteLog(victim.id)
        contactRepository.logContact(
            dad, ContactMethod.OTHER, null, millis(2026, 3, 14, 9)
        )
        val dirty = observer.observeAllFamily(ContactStatsRange.All).first()
        assertEquals(4, dirty.totalContacts)
        assertTrue(dirty != before)

        // 从备份恢复：联系记录逐条写回，不重复不丢失
        val plan = backup.inspect(
            ByteArrayInputStream(bytes), "pw".toCharArray()
        ).getOrThrow()
        backup.restore(plan)
        assertEquals(4, db.contactLogDao().getAll().size)
        val after = observer.observeAllFamily(ContactStatsRange.All).first()
        assertEquals(before, after)

        // 恢复后继续新增/删除不产生累计漂移（仍然只由 contact_logs 行决定）
        contactRepository.logContact(
            mom, ContactMethod.CALL, null, millis(2026, 3, 15, 9)
        )
        val added = observer.observeAllFamily(ContactStatsRange.All).first()
        assertEquals(before.totalContacts + 1, added.totalContacts)
        val addedId = db.contactLogDao().getAll()
            .first { it.atMillis == millis(2026, 3, 15, 9) }.id
        contactRepository.deleteLog(addedId)
        assertEquals(
            before.totalContacts,
            observer.observeAllFamily(ContactStatsRange.All).first().totalContacts
        )
    }
}
