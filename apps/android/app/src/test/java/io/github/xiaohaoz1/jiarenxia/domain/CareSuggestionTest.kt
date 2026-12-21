package io.github.xiaohaoz1.jiarenxia.domain

import io.github.xiaohaoz1.jiarenxia.core.model.ContactLog
import io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod
import io.github.xiaohaoz1.jiarenxia.core.model.Gender
import io.github.xiaohaoz1.jiarenxia.core.model.LivingStatus
import io.github.xiaohaoz1.jiarenxia.core.model.Person
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 主动关怀三态边界：不提醒 / 已设周期绝不进入建议；逐人暂缓仅影响本人；
 * 7 天、30 天后恢复；排除本人、已故与记录不足者。
 */
class CareSuggestionTest {

    private val zone = ZoneId.of("Asia/Shanghai")
    private val today = LocalDate.of(2026, 1, 12)
    private val now = today.atTime(10, 0).atZone(zone).toInstant().toEpochMilli()

    private val mom = Person("mom", "妈妈", Gender.FEMALE)
    private val dad = Person("dad", "爸爸", Gender.MALE)
    private val me = Person("me", "我", Gender.MALE, isSelf = true)
    private val deceased = Person("gp", "爷爷", Gender.MALE, livingStatus = LivingStatus.DECEASED)

    private fun at(daysAgo: Long): Long =
        today.minusDays(daysAgo).atTime(9, 0).atZone(zone).toInstant().toEpochMilli()

    private fun log(person: Person, daysAgo: Long, id: String = "${person.id}-$daysAgo") =
        ContactLog(id, person.id, at(daysAgo), ContactMethod.CALL, null)

    // 间隔 7,7,7,0 天；最后联系 12 天前 -> usual=7，gap=12，满足 7 与 1.5 倍
    private val recentDates = listOf(33L, 26L, 19L, 12L, 12L)
    private val momLogs = recentDates.map { log(mom, it, "mom-$it") }
    private val dadLogs = listOf(40L, 33L, 26L, 20L).map { log(dad, it, "dad-$it") }

    @Test
    fun 明确不提醒与已设周期都不进入主动关怀() {
        assertNotNull(suggestCare(listOf(mom), momLogs, emptySet(), now, zone))
        assertNull(suggestCare(listOf(mom), momLogs, setOf("mom"), now, zone, excluded = setOf("mom")))
        // 已设定期提醒互斥
        assertNull(suggestCare(listOf(mom), momLogs, planned = setOf("mom"), now = now, zone = zone))
        // 已故、本人、无记录不进入
        assertNull(suggestCare(listOf(me, deceased), momLogs, emptySet(), now, zone))
        assertNull(suggestCare(listOf(dad), emptyList(), emptySet(), now, zone))
        // 记录不足 4 个联系日不推断习惯
        assertNull(suggestCare(listOf(mom), momLogs.drop(2), emptySet(), now, zone))
    }

    @Test
    fun 逐人暂缓只影响本人且七天后恢复() {
        val people = listOf(mom, dad)
        val logs = momLogs + dadLogs
        val initial = suggestCare(people, logs, emptySet(), now, zone)
        assertNotNull(initial)
        // 无论选出谁，把选中的那个人暂缓后，另一个人仍可被建议（不是全局关闭）
        val firstId = initial!!.id
        val otherId = if (firstId == "mom") "dad" else "mom"
        val until = today.plusDays(7).toEpochDay()
        val deferred = suggestCare(
            people, logs, emptySet(), now, zone,
            deferredUntil = mapOf(firstId to until)
        )
        assertEquals(otherId, deferred?.id)
        // 7 天后（第 7 个自然日）恢复
        val day7 = today.plusDays(7).atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
        val restored = suggestCare(
            people, logs, emptySet(), day7, zone,
            deferredUntil = mapOf(firstId to until)
        )
        assertEquals(firstId, restored?.id)
        // 第 6 天仍暂缓
        val day6 = today.plusDays(6).atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
        assertNull(suggestCare(
            listOf(mom), momLogs, emptySet(), day6, zone,
            deferredUntil = mapOf("mom" to until)
        ))
    }

    @Test
    fun 暂缓三十天与今天略过() {
        val until30 = today.plusDays(30).toEpochDay()
        val day29 = today.plusDays(29).atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
        val day30 = today.plusDays(30).atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
        assertNull(suggestCare(
            listOf(mom), momLogs, emptySet(), day29, zone,
            deferredUntil = mapOf("mom" to until30)
        ))
        assertEquals("mom", suggestCare(
            listOf(mom), momLogs, emptySet(), day30, zone,
            deferredUntil = mapOf("mom" to until30)
        )?.id)

        // 今天略过：恢复日=明天，今天仍隐藏，明天恢复
        val untilTomorrow = today.plusDays(1).toEpochDay()
        assertNull(suggestCare(
            listOf(mom), momLogs, emptySet(), now, zone,
            deferredUntil = mapOf("mom" to untilTomorrow)
        ))
        val tomorrow = today.plusDays(1).atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
        assertEquals("mom", suggestCare(
            listOf(mom), momLogs, emptySet(), tomorrow, zone,
            deferredUntil = mapOf("mom" to untilTomorrow)
        )?.id)
    }

    @Test
    fun 不提醒后其他家人仍可建议且同一天多次联系不重复计日() {
        val manySameDay = listOf(
            log(mom, 33, "a"), log(mom, 33, "b"), log(mom, 26, "c"),
            log(mom, 19, "d"), log(mom, 12, "e")
        )
        assertNotNull(suggestCare(listOf(mom, dad), manySameDay, emptySet(), now, zone))
        // 妈妈明确不提醒：不再建议妈妈，爸爸仍可建议
        val dadOnly = suggestCare(
            listOf(mom, dad), manySameDay + dadLogs, emptySet(), now, zone,
            excluded = setOf("mom")
        )
        assertEquals("dad", dadOnly?.id)
        // 爸爸也排除后不再编造建议；妈妈即使不提醒也仅从建议消失，记录仍在
        assertNull(suggestCare(
            listOf(mom, dad), manySameDay + dadLogs, emptySet(), now, zone,
            excluded = setOf("mom", "dad")
        ))
    }
}
