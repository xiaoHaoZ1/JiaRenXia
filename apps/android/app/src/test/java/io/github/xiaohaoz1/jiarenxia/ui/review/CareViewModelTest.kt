package io.github.xiaohaoz1.jiarenxia.ui.review

import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod
import io.github.xiaohaoz1.jiarenxia.core.model.Gender
import io.github.xiaohaoz1.jiarenxia.core.model.RelationRole
import io.github.xiaohaoz1.jiarenxia.data.ContactRepositoryImpl
import io.github.xiaohaoz1.jiarenxia.data.FakeSettingsRepository
import io.github.xiaohaoz1.jiarenxia.data.IdGenerator
import io.github.xiaohaoz1.jiarenxia.data.PersonDraft
import io.github.xiaohaoz1.jiarenxia.data.RepoTestBase
import io.github.xiaohaoz1.jiarenxia.data.TimeSource
import io.github.xiaohaoz1.jiarenxia.domain.CareSuggestion
import io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsClock
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * 主动关怀 ViewModel 集成：逐人暂缓（今天/7 天/30 天）只影响本人；
 * 选择不提醒后绝不进入主动关怀；关闭全局开关不影响其他配置。
 */
class CareViewModelTest : RepoTestBase() {

    private val zone = ZoneId.of("Asia/Shanghai")
    private lateinit var clock: TestClock
    private lateinit var contacts: ContactRepositoryImpl
    private val settings = FakeSettingsRepository()
    private val vms = mutableListOf<CareViewModel>()
    private var seq = 0

    private class TestClock(var now: Long, val zoneId: ZoneId) : ContactStatsClock {
        val refresh = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        override fun nowMillis(): Long = now
        override fun zoneId(): ZoneId = zoneId
        override fun refreshSignals(): Flow<Unit> = refresh
        fun trigger() { refresh.tryEmit(Unit) }
    }

    @Before
    fun setUpMain() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDownMain() {
        runBlocking {
            vms.forEach { it.viewModelScope.coroutineContext[Job]?.cancelAndJoin() }
        }
        Dispatchers.resetMain()
    }

    private fun at(date: LocalDate, hour: Int = 10): Long =
        date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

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
    fun 逐人暂缓今天_七天_三十天与不再提醒() = runBlocking {
        val today = LocalDate.of(2026, 1, 12)
        clock = TestClock(at(today, 10), zone)
        contacts = ContactRepositoryImpl(
            db = db,
            ids = object : IdGenerator { override fun newId() = "cl-" + (++seq) },
            clock = object : TimeSource { override fun now() = clock.now }
        )
        val me = createSelf("我")
        val mom = repo.createRelative(
            PersonDraft("妈妈", Gender.FEMALE), me, RelationRole.MOTHER
        ).ok()
        listOf(33L, 26L, 19L, 12L, 12L).forEachIndexed { index, daysAgo ->
            contacts.logContact(
                mom, ContactMethod.CALL, null,
                at(today.minusDays(daysAgo), 9)
            )
        }
        // 模拟当天已向另外两位家人展示过建议，重建后也不展示第三位。
        val daily = ApplicationProvider.getApplicationContext<android.content.Context>()
            .getSharedPreferences("care_suggestions", android.content.Context.MODE_PRIVATE)
        daily.edit().putLong("day", today.minusDays(1).toEpochDay())
            .putStringSet("shown", setOf("other1", "other2")).apply()
        clock.now = at(today.minusDays(1))
        val vm = CareViewModel(
            ApplicationProvider.getApplicationContext(),
            repo, contacts, settings, clock
        ).also(vms::add)

        val seen = CopyOnWriteArrayList<CareSuggestion?>()
        val scope = CoroutineScope(Dispatchers.Default)
        val job = scope.launch { vm.suggestion.collect { seen += it } }
        try {
            Thread.sleep(200)
            assertTrue(seen.none { it != null })
            clock.now = at(today)
            clock.trigger()
            await("初始出现妈妈建议") {
                seen.any { it?.id == mom }
            }

            // 今天略过：只隐藏妈妈；次日恢复
            vm.skipToday(mom)
            val sawMom = seen.count { it?.id == mom }
            await("今天略过后隐藏") {
                seen.size > sawMom && seen.lastOrNull() == null
            }
            assertTrue(settings.careDeferredUntil.value.getValue(mom) == today.plusDays(1).toEpochDay())
            clock.now = at(today.plusDays(1), 9)
            clock.trigger()
            await("次日恢复建议") { seen.lastOrNull()?.id == mom }

            // 7 天后再提醒：6 天后仍隐藏，第 7 天恢复
            vm.deferDays(mom, 7)
            await("7天暂缓隐藏") { seen.lastOrNull() == null }
            clock.now = at(today.plusDays(7), 9) // today+1 + 6 = 第 7 天，仍不足
            clock.trigger()
            Thread.sleep(120)
            assertNull(seen.lastOrNull())
            clock.now = at(today.plusDays(8), 9)
            clock.trigger()
            await("暂缓7天到期恢复") { seen.lastOrNull()?.id == mom }

            // 30 天后再提醒：第 29 天仍隐藏，第 30 天恢复
            vm.deferDays(mom, 30)
            await("30天暂缓隐藏") { seen.lastOrNull() == null }
            clock.now = at(today.plusDays(8 + 29), 9)
            clock.trigger()
            Thread.sleep(120)
            assertNull(seen.lastOrNull())
            clock.now = at(today.plusDays(8 + 30), 9)
            clock.trigger()
            await("暂缓30天到期恢复") { seen.lastOrNull()?.id == mom }

            // 不再提醒这位家人：写入本机排除；之后即使推进时间也不再出现
            vm.stopForPerson(mom)
            await("不再提醒后隐藏") { seen.lastOrNull() == null }
            assertTrue(mom in settings.careExcludedPersonIds.value)
            clock.now = at(today.plusDays(200), 9)
            clock.trigger()
            Thread.sleep(120)
            assertNull(seen.lastOrNull())

            // 关闭全局主动关怀不影响已保存偏好
            vm.setEnabled(false)
            await("关闭全局主动关怀") { !settings.careEnabled.value }
        } finally {
            job.cancel()
            scope.cancel()
        }
    }
}
