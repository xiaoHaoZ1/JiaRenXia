package io.github.xiaohaoz1.jiarenxia.domain.calllog

import io.github.xiaohaoz1.jiarenxia.core.model.ContactLog
import io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@ConscryptMode(ConscryptMode.Mode.OFF)
class CallLogSyncPlannerTest {

    private val now = 1_700_000_000_000L
    private val salt = "unit-test-salt".toByteArray()

    private fun rec(
        id: Long,
        number: String?,
        at: Long = now - 3_600_000,
        duration: Long = 30,
        type: Int = SystemCallRecord.TYPE_INCOMING
    ) = SystemCallRecord(id, number, at, duration, type)

    private fun family(vararg phones: FamilyPhone) = phones.toList()

    private fun log(
        id: String,
        personId: String,
        at: Long,
        eventId: String? = null
    ) = ContactLog(id, personId, at, ContactMethod.CALL, null) // source irrelevant

    @Test
    fun `只匹配家人有效号码_同一人多个号码归同一人`() {
        val phones = family(
            FamilyPhone("mom", "妈妈", "+86 138-0013-8000"),
            FamilyPhone("mom", "妈妈", "13900139000")
        )
        val preview = CallLogSyncPlanner.plan(
            records = listOf(
                rec(1, "138 0013 8000"),
                rec(2, "0086 139 0013 9000")
            ),
            familyPhones = phones,
            existingLogs = emptyList(),
            knownEventKeys = emptySet(),
            salt = salt,
            nowMillis = now,
            rangeDays = 30
        )
        assertEquals(2, preview.newCount)
        assertEquals(setOf("mom"), preview.newEvents.map { it.personId }.toSet())
        assertEquals(0, preview.unmatchedCount)
        assertEquals(0, preview.ambiguousCount)
    }

    @Test
    fun `多人共用号码不擅自归属_计入歧义且不生成候选`() {
        val preview = CallLogSyncPlanner.plan(
            records = listOf(rec(1, "13700137000")),
            familyPhones = family(
                FamilyPhone("mom", "妈妈", "13700137000"),
                FamilyPhone("dad", "爸爸", "137 0013 7000")
            ),
            existingLogs = emptyList(),
            knownEventKeys = emptySet(),
            salt = salt,
            nowMillis = now,
            rangeDays = 30
        )
        assertEquals(1, preview.ambiguousCount)
        assertTrue(preview.newEvents.isEmpty())
    }

    @Test
    fun `未匹配陌生号码只计数不保留_绝不末位模糊匹配`() {
        val preview = CallLogSyncPlanner.plan(
            records = listOf(
                rec(1, "13800138001"), // 只差最后一位，不能匹配 13800138000
                rec(2, "13512345678")
            ),
            familyPhones = family(FamilyPhone("mom", "妈妈", "13800138000")),
            existingLogs = emptyList(),
            knownEventKeys = emptySet(),
            salt = salt,
            nowMillis = now,
            rangeDays = 30
        )
        assertEquals(2, preview.unmatchedCount)
        assertTrue(preview.newEvents.isEmpty())
    }

    @Test
    fun `仅导入已接通呼入呼出_未接拒接取消零时长忽略`() {
        val preview = CallLogSyncPlanner.plan(
            records = listOf(
                rec(1, "13800138000", duration = 10, type = SystemCallRecord.TYPE_INCOMING),
                rec(2, "13800138000", duration = 5, type = SystemCallRecord.TYPE_OUTGOING),
                rec(3, "13800138000", duration = 0, type = SystemCallRecord.TYPE_OUTGOING),
                rec(4, "13800138000", duration = 0, type = 3), // missed
                rec(5, "13800138000", duration = 1, type = 5), // rejected
                rec(6, "13800138000", duration = 4, type = 6), // blocked
                rec(7, "13800138000", duration = 2, type = 4)  // voicemail
            ),
            familyPhones = family(FamilyPhone("mom", "妈妈", "13800138000")),
            existingLogs = emptyList(),
            knownEventKeys = emptySet(),
            salt = salt,
            nowMillis = now,
            rangeDays = 30
        )
        assertEquals(2, preview.newCount)
        assertEquals(5, preview.ignoredCount)
        assertEquals(
            listOf(CallDirection.INCOMING, CallDirection.OUTGOING),
            preview.newEvents.map { it.direction })
    }

    @Test
    fun `同步范围7天30天90天生效`() {
        val records = listOf(
            rec(1, "13800138000", at = now - 5 * CallLogSyncPlanner.DAY_MILLIS),
            rec(2, "13800138000", at = now - 20 * CallLogSyncPlanner.DAY_MILLIS),
            rec(3, "13800138000", at = now - 60 * CallLogSyncPlanner.DAY_MILLIS)
        )
        val phones = family(FamilyPhone("mom", "妈妈", "13800138000"))
        assertEquals(1, planNew(records, phones, 7))
        assertEquals(2, planNew(records, phones, 30))
        assertEquals(3, planNew(records, phones, 90))
        // 超出 90 天不导入
        val old = listOf(rec(4, "13800138000", at = now - 91 * CallLogSyncPlanner.DAY_MILLIS))
        assertEquals(0, planNew(old, phones, 90))
    }

    private fun planNew(
        records: List<SystemCallRecord>,
        phones: List<FamilyPhone>,
        days: Int
    ) = CallLogSyncPlanner.plan(
        records, phones, emptyList(), emptySet(), salt, now, days
    ).newCount

    @Test
    fun `已有记录60秒内判重且一对一不吞同一天多通电话`() {
        val mom = FamilyPhone("mom", "妈妈", "13800138000")
        val existing = listOf(log("l1", "mom", now - 3_600_000))
        val records = listOf(
            // 与 l1 仅差 20 秒：同一次（通知确认/手动记录）
            rec(1, "13800138000", at = now - 3_600_000 + 20_000),
            // 同一天但 2 小时后：另一通真实电话，不能按天合并
            rec(2, "13800138000", at = now - 1_800_000)
        )
        val preview = CallLogSyncPlanner.plan(
            records, listOf(mom), existing, emptySet(), salt, now, 30
        )
        assertEquals(1, preview.newCount)
        assertEquals(1, preview.duplicateCount)
        assertEquals(1, preview.duplicateLinks.size)
        assertEquals("l1", preview.duplicateLinks.single().logId)
    }

    @Test
    fun `一条旧记录只能吸收一条系统记录_第二条仍新增`() {
        val mom = FamilyPhone("mom", "妈妈", "13800138000")
        val existing = listOf(log("l1", "mom", now - 1_000_000))
        val records = listOf(
            rec(1, "13800138000", at = now - 1_000_000 + 10_000),
            rec(2, "13800138000", at = now - 1_000_000 + 40_000)
        )
        val preview = CallLogSyncPlanner.plan(
            records, listOf(mom), existing, emptySet(), salt, now, 30
        )
        assertEquals(1, preview.duplicateCount)
        assertEquals(1, preview.newCount)
    }

    @Test
    fun `已同步事件键再次出现不新增`() {
        val mom = FamilyPhone("mom", "妈妈", "13800138000")
        val record = rec(9, "13800138000")
        val canonical = PhoneNumbers.canonical(record.number)!!
        val key = CallLogEventId.derive(salt, record, canonical)
        val preview = CallLogSyncPlanner.plan(
            listOf(record), listOf(mom), emptyList(), setOf(key), salt, now, 30
        )
        assertEquals(0, preview.newCount)
        assertEquals(1, preview.duplicateCount)
    }

    @Test
    fun `事件标识稳定且不直接等于号码`() {
        val r = rec(7, "13800138000")
        val canonical = PhoneNumbers.canonical(r.number)!!
        val a = CallLogEventId.derive(salt, r, canonical)
        val b = CallLogEventId.derive(salt, r.copy(number = "+86 138 0013 8000"), canonical)
        val c = CallLogEventId.derive("other-salt".toByteArray(), r, canonical)
        assertEquals(32, a.length)
        assertTrue(a.matches(Regex("[0-9a-f]{32}")))
        assertEquals(a, b)
        assertNotEquals(a, c)
        assertTrue("原始号码不应直接出现在事件标识里", !a.contains("13800138000"))
    }

    @Test
    fun `fresh recheck 能识别预览后新增的手动记录且保留其他记录`() {
        val e1 = CallLogSyncCandidate("k1", "mom", "妈妈", 1_000_000, CallDirection.INCOMING, 10)
        val e2 = CallLogSyncCandidate("k2", "mom", "妈妈", 2_000_000, CallDirection.INCOMING, 10)
        val fresh = listOf(log("new-manual", "mom", 1_020_000))
        val result = CallLogSyncPlanner.recheckAgainstFreshLogs(listOf(e1, e2), fresh)
        assertEquals(listOf("k2"), result.toInsert.map { it.eventKey })
        assertEquals("new-manual", result.duplicateLinks.single().logId)
    }
}
