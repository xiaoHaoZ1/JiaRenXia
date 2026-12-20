package io.github.xiaohaoz1.jiarenxia.data.calllog

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import io.github.xiaohaoz1.jiarenxia.core.model.ContactLogSource
import io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod
import io.github.xiaohaoz1.jiarenxia.core.model.Gender
import io.github.xiaohaoz1.jiarenxia.core.model.PhoneLabel
import io.github.xiaohaoz1.jiarenxia.core.model.PhoneStatus
import io.github.xiaohaoz1.jiarenxia.core.model.RelationRole
import io.github.xiaohaoz1.jiarenxia.data.ContactRepositoryImpl
import io.github.xiaohaoz1.jiarenxia.data.IdGenerator
import io.github.xiaohaoz1.jiarenxia.data.PersonDraft
import io.github.xiaohaoz1.jiarenxia.data.PhoneDraft
import io.github.xiaohaoz1.jiarenxia.data.RepoTestBase
import io.github.xiaohaoz1.jiarenxia.data.TimeSource
import io.github.xiaohaoz1.jiarenxia.data.db.CallLogSyncEventEntity
import io.github.xiaohaoz1.jiarenxia.data.db.PhoneNumberEntity
import io.github.xiaohaoz1.jiarenxia.domain.calllog.CallLogSyncPreview
import io.github.xiaohaoz1.jiarenxia.domain.calllog.SystemCallRecord
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.ConscryptMode

@ConscryptMode(ConscryptMode.Mode.OFF)
class CallLogSyncRepositoryTest : RepoTestBase() {

    private class TestDataStore : DataStore<Preferences> {
        private val state = MutableStateFlow<Preferences>(emptyPreferences())
        override val data: Flow<Preferences> = state
        override suspend fun updateData(
            transform: suspend (t: Preferences) -> Preferences
        ): Preferences {
            val next = transform(state.value)
            state.value = next
            return next
        }
    }

    private class FakeSource(
        var granted: Boolean = true,
        val records: MutableList<SystemCallRecord> = mutableListOf()
    ) : CallLogSource {
        override suspend fun hasPermission(): Boolean = granted
        override suspend fun readSince(sinceMillis: Long): List<SystemCallRecord> =
            records.filter { it.dateMillis >= sinceMillis }
    }

    private fun ids() = object : IdGenerator {
        override fun newId(): String = "sync-id-" + UUID.randomUUID()
    }

    private suspend fun seedMomAndDad(): Pair<String, String> {
        val me = repo.createSelf(
            PersonDraft("我", Gender.MALE, phones = listOf(PhoneDraft(number = "13800138000")))
        ).ok()
        val mom = repo.createRelative(
            PersonDraft(
                "妈妈", Gender.FEMALE,
                phones = listOf(
                    PhoneDraft(number = "+86 139-0013-9000"),
                    PhoneDraft(number = "13900139001")
                )
            ),
            me, RelationRole.MOTHER
        ).ok()
        val dad = repo.createRelative(
            PersonDraft("爸爸", Gender.MALE, phones = listOf(PhoneDraft(number = "13700137000"))),
            me, RelationRole.FATHER
        ).ok()
        return mom to dad
    }

    private suspend fun addSharedPhone(personId: String, number: String) {
        db.phoneNumberDao().insert(
            PhoneNumberEntity(
                id = "shared-" + UUID.randomUUID(), personId = personId,
                number = number, label = PhoneLabel.MOBILE, status = PhoneStatus.ACTIVE,
                isPrimary = false, note = null, createdAt = 1, updatedAt = 1
            )
        )
    }

    private fun call(
        id: Long,
        number: String?,
        at: Long,
        duration: Long = 45,
        type: Int = SystemCallRecord.TYPE_INCOMING
    ) = SystemCallRecord(id, number, at, duration, type)

    private suspend fun makeRepo(
        source: FakeSource,
        store: CallLogSyncStore = CallLogSyncStore(TestDataStore())
    ): CallLogSyncRepositoryImpl =
        CallLogSyncRepositoryImpl(db, ids(), object : TimeSource {
            override fun now() = now
        }, source, store)

    @Test
    fun `默认关闭_权限拒绝时返回权限缺失且不写记录`() = runTest {
        seedMomAndDad()
        val store = CallLogSyncStore(TestDataStore())
        assertFalse(store.enabled.first())
        assertTrue(store.autoSync.first())
        assertEquals(30, store.rangeDays.first())
        val source = FakeSource(granted = false, records = mutableListOf(
            call(1, "13800138000", now - 60_000)
        ))
        val repository = makeRepo(source, store)
        assertEquals(CallLogPreviewOutcome.PermissionMissing, repository.preview(30, now))
        assertTrue(db.contactLogDao().getAll().isEmpty())
        assertTrue(db.callLogSyncEventDao().getAll().isEmpty())
    }

    @Test
    fun `预览不写入_确认后写入并统计新增重复未匹配歧义`() = runTest {
        val (mom, dad) = seedMomAndDad()
        addSharedPhone(dad, "13800138000") // 与“我”共用号码 → 歧义
        val store = CallLogSyncStore(TestDataStore())
        val source = FakeSource(
            records = mutableListOf(
                call(1, "138-0013-8000", now - 3_600_000), // 我与爸爸共用 → 歧义
                call(2, "0086 139 0013 9000", now - 7_200_000, type = SystemCallRecord.TYPE_OUTGOING),
                call(3, "13700137000", now - 1_000_000), // 爸爸，新增
                call(4, "13512345678", now - 900_000), // 陌生号码（未匹配）
                call(5, "13700137000", now - 800_000, duration = 0) // 零时长忽略
            )
        )
        val repository = makeRepo(source, store)

        val preview = (repository.preview(30, now) as CallLogPreviewOutcome.Ready).preview
        assertEquals(2, preview.newCount)
        assertEquals(1, preview.unmatchedCount)
        assertEquals(1, preview.ambiguousCount)
        assertEquals(1, preview.ignoredCount)
        assertEquals(0, preview.duplicateCount)
        assertTrue("预览不能写联系记录", db.contactLogDao().getAll().isEmpty())
        assertTrue("预览不能写同步事件", db.callLogSyncEventDao().getAll().isEmpty())

        val outcome = repository.applyPreview(preview)
        assertEquals(2, outcome.imported)
        assertEquals(0, outcome.duplicate)
        assertEquals(1, outcome.unmatched)
        assertEquals(1, outcome.ambiguous)
        val logs = db.contactLogDao().getAll()
        assertEquals(2, logs.size)
        assertTrue(logs.all { it.source == ContactLogSource.CALL_LOG_SYNC.name })
        assertTrue(logs.all { it.note == null })
        assertTrue(logs.all { it.sourceEventId != null })
        val events = db.callLogSyncEventDao().getAll()
        assertEquals(2, events.size)
        assertTrue(events.all { it.status == CallLogSyncRepositoryImpl.STATUS_IMPORTED })
        assertEquals(now, store.lastSyncAt.first())
        assertTrue(store.firstSyncConfirmed.first())
        // 不存原始号码：事件键是十六进制摘要，不含号码字段
        assertTrue(events.all { e -> e.eventKey.matches(Regex("[0-9a-f]{32}")) })
        assertTrue(db.callLogSyncStateDao().get()!!.salt.isNotBlank())
        // 第二次同步：全部重复，不再新增
        val again = (repository.preview(30, now) as CallLogPreviewOutcome.Ready).preview
        assertEquals(0, again.newCount)
        assertEquals(2, again.duplicateCount)
        val outcome2 = repository.applyPreview(again)
        assertEquals(0, outcome2.imported)
        assertEquals(2, outcome2.duplicate)
        assertEquals(2, db.contactLogDao().getAll().size)
    }

    @Test
    fun `用户删除同步记录后下次同步不自动重现`() = runTest {
        seedMomAndDad()
        val store = CallLogSyncStore(TestDataStore())
        val source = FakeSource(records = mutableListOf(call(1, "13800138000", now - 60_000)))
        val repository = makeRepo(source, store)
        val preview = (repository.preview(30, now) as CallLogPreviewOutcome.Ready).preview
        repository.applyPreview(preview)
        val log = db.contactLogDao().getAll().single()
        val contacts = ContactRepositoryImpl(db, ids(), object : TimeSource {
            override fun now() = now
        })
        contacts.deleteLog(log.id)
        assertTrue(db.contactLogDao().getAll().isEmpty())
        assertEquals(
            CallLogSyncRepositoryImpl.STATUS_USER_DELETED,
            db.callLogSyncEventDao().getAll().single().status
        )
        val next = (repository.preview(30, now) as CallLogPreviewOutcome.Ready).preview
        assertEquals(0, next.newCount)
        assertEquals(1, next.duplicateCount)
        repository.applyPreview(next)
        assertTrue("删除后不能重新导入", db.contactLogDao().getAll().isEmpty())
    }

    @Test
    fun `通知确认与同步双向去重`() = runTest {
        val (mom, _) = seedMomAndDad()
        val contacts = ContactRepositoryImpl(db, ids(), object : TimeSource {
            override fun now() = now
        })
        // 通知先确认（拨号时刻比系统通话时间早 15 秒）
        val dialAt = now - 3_600_015
        assertTrue((contacts.logCallIfAbsent(mom, dialAt, ContactLogSource.POST_CALL)
            as io.github.xiaohaoz1.jiarenxia.data.FamilyResult.Success).value)
        val store = CallLogSyncStore(TestDataStore())
        val source = FakeSource(records = mutableListOf(
            call(1, "13900139000", dialAt + 15_000)
        ))
        val repository = makeRepo(source, store)
        val preview = (repository.preview(30, now) as CallLogPreviewOutcome.Ready).preview
        assertEquals(0, preview.newCount)
        assertEquals(1, preview.duplicateCount)
        assertEquals(1, preview.duplicateLinks.size)

        // 反向：同步先写入，通知再确认不能重复
        val mom2 = mom
        val store2 = CallLogSyncStore(TestDataStore())
        val source2 = FakeSource(records = mutableListOf(call(2, "13900139001", now - 120_000)))
        val repository2 = makeRepo(source2, store2)
        val p2 = (repository2.preview(30, now) as CallLogPreviewOutcome.Ready).preview
        repository2.applyPreview(p2)
        val before = db.contactLogDao().getAll().size
        val result = contacts.logCallIfAbsent(mom2, now - 105_000, ContactLogSource.POST_CALL)
        assertTrue(result is io.github.xiaohaoz1.jiarenxia.data.FamilyResult.Success)
        assertFalse((result as io.github.xiaohaoz1.jiarenxia.data.FamilyResult.Success).value)
        assertEquals(before, db.contactLogDao().getAll().size)
    }

    @Test
    fun `同步与手动记录并发和预览后插入都不重复`() = runTest {
        val (mom, _) = seedMomAndDad()
        val store = CallLogSyncStore(TestDataStore())
        val source = FakeSource(records = mutableListOf(call(1, "13900139000", now - 60_000)))
        val repository = makeRepo(source, store)
        val preview = (repository.preview(30, now) as CallLogPreviewOutcome.Ready).preview
        assertEquals(1, preview.newCount)
        val contacts = ContactRepositoryImpl(db, ids(), object : TimeSource {
            override fun now() = now
        })
        // 预览后、确认前手动记了同一通电话
        contacts.logContact(mom, ContactMethod.CALL, null, now - 50_000)
        val outcome = repository.applyPreview(preview)
        assertEquals(0, outcome.imported)
        assertEquals(1, outcome.duplicate)
        assertEquals(1, db.contactLogDao().getAll().size)
        assertEquals(ContactLogSource.LOCAL.name, db.contactLogDao().getAll().single().source)

        // 多个并发预约确认/通知写入只留一条
        val concurrent = (1..8).map {
            async { contacts.logCallIfAbsent(mom, now - 50_000, ContactLogSource.POST_CALL) }
        }.awaitAll()
        assertTrue(concurrent.all { it is io.github.xiaohaoz1.jiarenxia.data.FamilyResult.Success })
        assertEquals(1, db.contactLogDao().getAll().size)
    }

    @Test
    fun `同一天多通真实电话不按日期合并_近距两通都导入`() = runTest {
        val mom = repo.createSelf(
            PersonDraft("我", Gender.MALE, phones = listOf(PhoneDraft(number = "13800138000")))
        ).ok()
        val store = CallLogSyncStore(TestDataStore())
        val source = FakeSource(records = mutableListOf(
            call(1, "13800138000", now - 7_200_000),
            call(2, "13800138000", now - 20_000) // 两通都是真实呼入
        ))
        val repository = makeRepo(source, store)
        val preview = (repository.preview(30, now) as CallLogPreviewOutcome.Ready).preview
        assertEquals(2, preview.newCount)
        val outcome = repository.applyPreview(preview)
        assertEquals(2, outcome.imported)
        assertEquals(2, db.contactLogDao().getAll().size)
        assertTrue(db.contactLogDao().getAll().all { it.personId == mom })
    }

    @Test
    fun `同一旧记录只吸收一条_同一天另一通仍新增`() = runTest {
        seedMomAndDad()
        val mom = db.personDao().getAll().first { it.name == "妈妈" }.id
        val contacts = ContactRepositoryImpl(db, ids(), object : TimeSource {
            override fun now() = now
        })
        contacts.logContact(mom, ContactMethod.CALL, null, now - 3_600_000)
        val store = CallLogSyncStore(TestDataStore())
        val source = FakeSource(records = mutableListOf(
            call(1, "13900139000", now - 3_600_000 + 10_000),
            call(2, "13900139000", now - 3_600_000 + 40_000)
        ))
        val repository = makeRepo(source, store)
        val preview = (repository.preview(30, now) as CallLogPreviewOutcome.Ready).preview
        assertEquals(1, preview.newCount)
        assertEquals(1, preview.duplicateCount)
        val outcome = repository.applyPreview(preview)
        assertEquals(1, outcome.imported)
        assertEquals(1, outcome.duplicate)
        assertEquals(2, db.contactLogDao().getAll().size)
    }

    @Test
    fun `自动同步首次未确认不写_确认后按范围同步_关掉自动同步不跑`() = runTest {
        seedMomAndDad()
        val store = CallLogSyncStore(TestDataStore())
        val source = FakeSource(records = mutableListOf(call(1, "13800138000", now - 60_000)))
        val repository = makeRepo(source, store)
        store.setEnabled(true)
        assertEquals(CallLogAutoSyncOutcome.NotConfirmed, repository.autoSync())
        assertTrue(db.contactLogDao().getAll().isEmpty())

        val preview = (repository.preview(30, now) as CallLogPreviewOutcome.Ready).preview
        repository.applyPreview(preview)
        assertTrue(db.contactLogDao().getAll().size == 1)
        store.setAutoSync(false)
        assertEquals(CallLogAutoSyncOutcome.Disabled, repository.autoSync())
        store.setAutoSync(true)
        source.records += call(2, "13900139000", now - 10_000)
        val auto = repository.autoSync()
        assertTrue(auto is CallLogAutoSyncOutcome.Synced)
        assertEquals(1, (auto as CallLogAutoSyncOutcome.Synced).outcome.imported)
        assertEquals(2, db.contactLogDao().getAll().size)
        // 权限撤回
        source.granted = false
        assertEquals(CallLogAutoSyncOutcome.PermissionMissing, repository.autoSync())
        assertEquals(CallLogPreviewOutcome.PermissionMissing, repository.preview(30, now))
    }

    @Test
    fun `备份恢复保留同步幂等与删除标记_旧备份可兼容`() = runTest {
        val (mom, _) = seedMomAndDad()
        val store = CallLogSyncStore(TestDataStore())
        val source = FakeSource(records = mutableListOf(call(1, "13900139000", now - 60_000)))
        val repository = makeRepo(source, store)
        val p = (repository.preview(30, now) as CallLogPreviewOutcome.Ready).preview
        repository.applyPreview(p)
        val beforeLogs = db.contactLogDao().getAll()
        val beforeEvents = db.callLogSyncEventDao().getAll()
        val beforeState = db.callLogSyncStateDao().get()
        // 直接通过 BackupManager 往返
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val backup = io.github.xiaohaoz1.jiarenxia.data.backup.BackupManager(
            ctx, db, FakeBackupSettings()
        )
        val out = java.io.ByteArrayOutputStream()
        backup.export(out, "test-password-123".toCharArray())
        repo.clearAllData()
        assertTrue(db.contactLogDao().getAll().isEmpty())
        assertTrue(db.callLogSyncEventDao().getAll().isEmpty())
        assertNull(db.callLogSyncStateDao().get())
        val plan = backup.inspect(
            java.io.ByteArrayInputStream(out.toByteArray()),
            "test-password-123".toCharArray()
        ).getOrThrow()
        assertTrue(plan.callLogSyncEvents.isNotEmpty())
        assertNotNull(plan.callLogSyncState)
        backup.restore(plan)
        assertEquals(beforeLogs, db.contactLogDao().getAll())
        assertEquals(beforeEvents, db.callLogSyncEventDao().getAll())
        assertEquals(beforeState, db.callLogSyncStateDao().get())
        // 恢复后再次同步：事件键与盐一致 → 不重复
        val after = (repository.preview(30, now) as CallLogPreviewOutcome.Ready).preview
        assertEquals(0, after.newCount)
        assertEquals(1, after.duplicateCount)
    }
    @Test
    fun `共享文件与碰一碰资料包不携带联系历史及同步元数据`() = runTest {
        val me = repo.createSelf(
            PersonDraft("我", Gender.MALE, phones = listOf(PhoneDraft(number = "13800138000")))
        ).ok()
        db.contactLogDao().insert(
            io.github.xiaohaoz1.jiarenxia.data.db.ContactLogEntity(
                id = "sync-log", personId = me, atMillis = 1000,
                method = "CALL", note = null, createdAt = 2,
                source = "CALL_LOG_SYNC", sourceEventId = "k1"
            )
        )
        db.callLogSyncEventDao().insertIgnore(
            CallLogSyncEventEntity(
                eventKey = "k1", personId = me, status = "IMPORTED",
                logId = "sync-log", atMillis = 1000, createdAt = 2, updatedAt = 2
            )
        )
        db.callLogSyncStateDao().upsert(
            io.github.xiaohaoz1.jiarenxia.data.db.CallLogSyncStateEntity(
                id = 1, salt = "c2FsdA==", updatedAt = 2
            )
        )
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val backup = io.github.xiaohaoz1.jiarenxia.data.backup.BackupManager(
            ctx, db, FakeBackupSettings()
        )
        val pw = "test-password-123".toCharArray()
        val out = java.io.ByteArrayOutputStream()
        backup.exportShare(out, pw, sharedBy = me)
        val share = backup.inspect(
            java.io.ByteArrayInputStream(out.toByteArray()), pw
        ).getOrThrow()
        assertTrue(share.contactLogs.isEmpty())
        assertTrue(share.callLogSyncEvents.isEmpty())
        assertNull(share.callLogSyncState)
        // 碰一碰资料包同样不包含
        val tapZip = backup.inflatePayload(backup.exportTapPayload())
        val tap = io.github.xiaohaoz1.jiarenxia.data.backup.BackupJson.parsePlan(tapZip)
        assertTrue(tap.contactLogs.isEmpty())
        assertTrue(tap.callLogSyncEvents.isEmpty())
        assertNull(tap.callLogSyncState)
    }
}

/** 备份测试用的最小设置实现（仅导出用到的字段默认值即可）。 */
private class FakeBackupSettings : io.github.xiaohaoz1.jiarenxia.data.settings.SettingsRepository {
    private fun <T> flow(v: T) = MutableStateFlow(v)
    override val remindersEnabled = flow(true)
    override suspend fun setRemindersEnabled(enabled: Boolean) {}
    override val taskRemindersEnabled = flow(true)
    override suspend fun setTaskRemindersEnabled(enabled: Boolean) {}
    override val contactRemindersEnabled = flow(true)
    override suspend fun setContactRemindersEnabled(enabled: Boolean) {}
    override val reminderMinuteOfDay = flow(540)
    override suspend fun setReminderMinuteOfDay(minute: Int) {}
    override val taskReminderMinuteOfDay = flow(540)
    override suspend fun setTaskReminderMinuteOfDay(minute: Int) {}
    override val contactReminderMinuteOfDay = flow(540)
    override suspend fun setContactReminderMinuteOfDay(minute: Int) {}
    override val medRemindersEnabled = flow(true)
    override suspend fun setMedRemindersEnabled(enabled: Boolean) {}
    override val medReminderMinuteOfDay = flow(540)
    override suspend fun setMedReminderMinuteOfDay(minute: Int) {}
    override val medOnTimeEnabled = flow(true)
    override suspend fun setMedOnTimeEnabled(enabled: Boolean) {}
    override val tombRemindersEnabled = flow(true)
    override suspend fun setTombRemindersEnabled(enabled: Boolean) {}
    override val tombReminderMinuteOfDay = flow(540)
    override suspend fun setTombReminderMinuteOfDay(minute: Int) {}
    override val tombDays = flow(io.github.xiaohaoz1.jiarenxia.domain.tomb.TombPrefs.DEFAULT_DAYS)
    override suspend fun setTombDays(days: Set<io.github.xiaohaoz1.jiarenxia.domain.tomb.TombDay>) {}
    override val tombZhongyuanDay = flow(15)
    override suspend fun setTombZhongyuanDay(day: Int) {}
    override val tombExcludedPersonIds = flow(emptySet<String>())
    override suspend fun setTombExcludedPersonIds(ids: Set<String>) {}
    override val tombIncludedPersonIds = flow(emptySet<String>())
    override suspend fun setTombIncludedPersonIds(ids: Set<String>) {}
    override suspend fun setTombMournerOn(personId: String, on: Boolean) {}
    override val homeVisitHolidayNudge = flow(true)
    override suspend fun setHomeVisitHolidayNudge(enabled: Boolean) {}
    override val notificationPermissionRequested = flow(false)
    override suspend fun setNotificationPermissionRequested(requested: Boolean) {}
    override val themeMode = flow(io.github.xiaohaoz1.jiarenxia.data.settings.ThemeMode.LIGHT)
    override suspend fun setThemeMode(mode: io.github.xiaohaoz1.jiarenxia.data.settings.ThemeMode) {}
    override val fontScaleFactor = flow(1.0f)
    override suspend fun setFontScaleFactor(factor: Float) {}
    override val lastBackupAt = flow<Long?>(null)
    override suspend fun setLastBackupAt(atMillis: Long) {}
    override suspend fun clear() {}
}
