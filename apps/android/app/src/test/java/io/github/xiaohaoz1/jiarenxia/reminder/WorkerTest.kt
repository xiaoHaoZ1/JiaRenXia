package io.github.xiaohaoz1.jiarenxia.reminder

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import io.github.xiaohaoz1.jiarenxia.core.kinship.FamilyGraph
import io.github.xiaohaoz1.jiarenxia.core.kinship.KinshipEngine
import io.github.xiaohaoz1.jiarenxia.core.model.BirthdayValue
import io.github.xiaohaoz1.jiarenxia.core.model.Gender
import io.github.xiaohaoz1.jiarenxia.core.model.PartialDate
import io.github.xiaohaoz1.jiarenxia.core.model.Person
import io.github.xiaohaoz1.jiarenxia.core.model.RelationRole
import io.github.xiaohaoz1.jiarenxia.core.model.RelativeAgeOrder
import io.github.xiaohaoz1.jiarenxia.data.BirthdayEntry
import io.github.xiaohaoz1.jiarenxia.data.FamilyRepository
import io.github.xiaohaoz1.jiarenxia.data.FamilyResult
import io.github.xiaohaoz1.jiarenxia.data.PersonDraft
import io.github.xiaohaoz1.jiarenxia.data.TimeSource
import io.github.xiaohaoz1.jiarenxia.data.settings.SettingsRepository
import io.github.xiaohaoz1.jiarenxia.domain.ObserveFamilyOverview
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 仅实现 Worker 需要的最小仓储 fake。 */
private class FakeRepo(
    private val self: Person,
    private val entries: List<BirthdayEntry>,
    private val dateEntries: List<io.github.xiaohaoz1.jiarenxia.data.DateEntry> = emptyList(),
    extraPersons: List<Person> = emptyList(),
    private val rels: List<io.github.xiaohaoz1.jiarenxia.core.model.Relationship> =
        emptyList(),
    private val numbers: Map<String, String> = emptyMap(),
    private val graphBirthdays: Map<String, PartialDate> = emptyMap()
) : FamilyRepository {
    private val graph = FamilyGraph(
        listOf(self) + extraPersons, rels, graphBirthdays,
        birthdayValues = entries.groupBy({ it.person.id }, { it.birthday })
    )
    override fun observeSelf() = flowOf<Person?>(self)
    override fun observeFamilyGraph() = flowOf(graph)
    override fun observePersonDetail(personId: String) = flowOf(null)
    override fun observeBirthdayEntries() = flowOf(entries)
    override fun observeDefaultNumbers() = flowOf(numbers)
    override suspend fun getBirthdayEntries() = entries
    override suspend fun createSelf(draft: PersonDraft) = FamilyResult.Success("x")
    override suspend fun createRelative(d: PersonDraft, a: String, r: RelationRole) = FamilyResult.Success("x")
    override suspend fun createRelative(
        d: PersonDraft,
        specs: List<io.github.xiaohaoz1.jiarenxia.core.model.RelationshipSpec>,
        customTitle: String?
    ) = FamilyResult.Success("x")
    override suspend fun addRelationships(
        specs: List<io.github.xiaohaoz1.jiarenxia.core.model.RelationshipSpec>,
        customTitleFor: String?,
        customTitle: String?
    ) = FamilyResult.Success(Unit)
    override suspend fun updatePerson(personId: String, draft: PersonDraft) = FamilyResult.Success(Unit)
    override suspend fun deletePerson(personId: String) = FamilyResult.Success(Unit)
    override suspend fun addRelationship(p: String, o: String, r: RelationRole) = FamilyResult.Success("x")
    override suspend fun removeRelationship(id: String) = FamilyResult.Success(Unit)
    override suspend fun setSiblingAgeOrder(r: String, s: String, o: RelativeAgeOrder?) = FamilyResult.Success(Unit)
    override fun observeCustomTitles() = kotlinx.coroutines.flow.flowOf(emptyMap<String, String>())
    override suspend fun setCustomTitle(t: String, title: String?) = FamilyResult.Success(Unit)
    override suspend fun setBirthday(

        personId: String,

        calendar: io.github.xiaohaoz1.jiarenxia.core.model.CalendarType,

        value: io.github.xiaohaoz1.jiarenxia.core.model.BirthdayValue?

    ) = FamilyResult.Success(Unit)

    override suspend fun setReminderEnabled(
        personId: String, enabled: Boolean,
        type: io.github.xiaohaoz1.jiarenxia.core.model.ImportantDateType
    ) = FamilyResult.Success(Unit)
    override suspend fun setReminderOffsets(
        personId: String, offsets: Set<Int>,
        type: io.github.xiaohaoz1.jiarenxia.core.model.ImportantDateType
    ) = FamilyResult.Success(Unit)
    override suspend fun setDeathAnniversary(
        personId: String,
        value: io.github.xiaohaoz1.jiarenxia.core.model.BirthdayValue?
    ) = FamilyResult.Success(Unit)
    override suspend fun setWeddingAnniversary(
        personId: String,
        value: io.github.xiaohaoz1.jiarenxia.core.model.BirthdayValue?
    ) = FamilyResult.Success(Unit)
    override suspend fun getDateEntries() = dateEntries
    override suspend fun coParentCandidate(personId: String) = null
    override suspend fun commonChildCandidates(a: String, b: String) =
        emptyList<io.github.xiaohaoz1.jiarenxia.data.CommonChildCandidate>()
    override suspend fun linkSpouseAndSetWeddingAnniversary(
        personId: String, spouseId: String,
        value: io.github.xiaohaoz1.jiarenxia.core.model.BirthdayValue
    ) = FamilyResult.Success(Unit)
    override fun observeDateEntries() =
        kotlinx.coroutines.flow.flowOf(
            emptyList<io.github.xiaohaoz1.jiarenxia.data.DateEntry>())

    override suspend fun setAvatar(p: String, s: Uri) = FamilyResult.Success(Unit)
    override suspend fun removeAvatar(p: String) = FamilyResult.Success(Unit)
    override suspend fun clearAllData() {}
}

/** 内存版设置仓储。 */
private class FakeSettings : SettingsRepository {
    private val _reminders = MutableStateFlow(true)
    var runState: Pair<Long, Set<String>>? = null
    var notifRequested = false
    override val remindersEnabled: Flow<Boolean> get() = _reminders
    override val notificationPermissionRequested: Flow<Boolean> get() = MutableStateFlow(notifRequested)
    override suspend fun setRemindersEnabled(enabled: Boolean) { _reminders.value = enabled }
        override val taskRemindersEnabled = MutableStateFlow(true)
    override val contactRemindersEnabled = MutableStateFlow(true)
        override suspend fun setTaskRemindersEnabled(enabled: Boolean) {
            taskRemindersEnabled.value = enabled
        }
    override suspend fun setContactRemindersEnabled(enabled: Boolean) {
        contactRemindersEnabled.value = enabled
    }


    override suspend fun getReminderRunState() = runState
    override suspend fun setReminderRunState(epochDay: Long, notifiedKeys: Set<String>) {
        runState = epochDay to notifiedKeys
    }
    override suspend fun clearReminderRunState() { runState = null }
    override suspend fun setNotificationPermissionRequested(requested: Boolean) { notifRequested = requested }
    private val _themeMode = MutableStateFlow(io.github.xiaohaoz1.jiarenxia.data.settings.ThemeMode.LIGHT)
    override val themeMode: Flow<io.github.xiaohaoz1.jiarenxia.data.settings.ThemeMode> get() = _themeMode
    override val fontScaleFactor = kotlinx.coroutines.flow.MutableStateFlow(1.0f)
    override suspend fun setFontScaleFactor(f: Float) {
        fontScaleFactor.value = f
    }
    override suspend fun setThemeMode(mode: io.github.xiaohaoz1.jiarenxia.data.settings.ThemeMode) { _themeMode.value = mode }
    override val reminderMinuteOfDay = MutableStateFlow(540)
    override suspend fun setReminderMinuteOfDay(minute: Int) { reminderMinuteOfDay.value = minute }
    override val taskReminderMinuteOfDay = MutableStateFlow(540)
    override suspend fun setTaskReminderMinuteOfDay(minute: Int) {
        taskReminderMinuteOfDay.value = minute
    }
    override val contactReminderMinuteOfDay = MutableStateFlow(540)
    override suspend fun setContactReminderMinuteOfDay(minute: Int) {
        contactReminderMinuteOfDay.value = minute
    }
    override val medRemindersEnabled = MutableStateFlow(true)
    override suspend fun setMedRemindersEnabled(enabled: Boolean) {
        medRemindersEnabled.value = enabled
    }
    override val medReminderMinuteOfDay = MutableStateFlow(540)
    override suspend fun setMedReminderMinuteOfDay(minute: Int) {
        medReminderMinuteOfDay.value = minute
    }
    override val medOnTimeEnabled = MutableStateFlow(true)
    override suspend fun setMedOnTimeEnabled(enabled: Boolean) {
        medOnTimeEnabled.value = enabled
    }
    override val tombRemindersEnabled = MutableStateFlow(true)
    override suspend fun setTombRemindersEnabled(enabled: Boolean) {
        tombRemindersEnabled.value = enabled
    }
    override val tombReminderMinuteOfDay = MutableStateFlow(540)
    override suspend fun setTombReminderMinuteOfDay(minute: Int) {
        tombReminderMinuteOfDay.value = minute
    }
    override val tombDays = MutableStateFlow(
        io.github.xiaohaoz1.jiarenxia.domain.tomb.TombPrefs.DEFAULT_DAYS)
    override suspend fun setTombDays(
        days: Set<io.github.xiaohaoz1.jiarenxia.domain.tomb.TombDay>
    ) {
        tombDays.value = days
    }
    override val tombZhongyuanDay = MutableStateFlow(15)
    override suspend fun setTombZhongyuanDay(day: Int) { tombZhongyuanDay.value = day }
    override val tombExcludedPersonIds = MutableStateFlow(emptySet<String>())
    override suspend fun setTombExcludedPersonIds(ids: Set<String>) {
        tombExcludedPersonIds.value = ids
    }
    override val tombIncludedPersonIds = MutableStateFlow(emptySet<String>())
    override suspend fun setTombIncludedPersonIds(ids: Set<String>) {
        tombIncludedPersonIds.value = ids
    }
    override suspend fun setTombMournerOn(personId: String, on: Boolean) {
        if (on) {
            tombIncludedPersonIds.value += personId
            tombExcludedPersonIds.value -= personId
        } else {
            tombExcludedPersonIds.value += personId
            tombIncludedPersonIds.value -= personId
        }
    }
    override val homeVisitHolidayNudge = MutableStateFlow(true)
    override suspend fun setHomeVisitHolidayNudge(enabled: Boolean) {
        homeVisitHolidayNudge.value = enabled
    }
    override val lastBackupAt = MutableStateFlow<Long?>(null)
    override suspend fun setLastBackupAt(atMillis: Long) { lastBackupAt.value = atMillis }
    override suspend fun clear() {}
}

/** 固定到指定时刻的时钟（毫秒→本地时刻）。 */
private class FakeClock(private val at: java.time.LocalDateTime) : TimeSource {
    override fun now(): Long =
        at.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
}

/** BirthdayReminderWorker：执行成功并记录运行状态（work-testing + Robolectric）。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WorkerTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
    }

    private fun buildWorker(
        settings: FakeSettings,
        force: Boolean = false,
        taskRepo: FakeTaskRepo = FakeTaskRepo(),
        homeRepo: io.github.xiaohaoz1.jiarenxia.data.HomeVisitRepository =
            io.github.xiaohaoz1.jiarenxia.data.FakeHomeVisitRepository(),
        pregRepo: io.github.xiaohaoz1.jiarenxia.data.PregnancyRepository =
            FakePregnancyRepo(),
        bagRepo: io.github.xiaohaoz1.jiarenxia.data.ChecklistRepository =
            FakeChecklistRepo(),
        clock: TimeSource = FakeClock(LocalDate.now().atTime(12, 0)),
        dateEntries: List<io.github.xiaohaoz1.jiarenxia.data.DateEntry> = emptyList(),
        spouse: Person? = null,
        extraPersons: List<Person> = emptyList(),
        extraEntries: List<BirthdayEntry> = emptyList(),
        numbers: Map<String, String> = emptyMap(),
        rels: List<io.github.xiaohaoz1.jiarenxia.core.model.Relationship> = emptyList(),
        celebrations: List<io.github.xiaohaoz1.jiarenxia.core.model
            .BabyCelebration> = emptyList(),
        birthdays: Map<String, PartialDate> = emptyMap(),
        medRepo: io.github.xiaohaoz1.jiarenxia.data.MedicationRepository =
            FakeMedicationRepo()
    ): BirthdayReminderWorker {
        val self = Person(id = "me", name = "我", gender = Gender.MALE, isSelf = true)
        val entries = listOf(
            BirthdayEntry(self, BirthdayValue(PartialDate(1990, LocalDate.now().monthValue, LocalDate.now().dayOfMonth)), true)
        ) + extraEntries
        val repo = FakeRepo(self, entries, dateEntries,
            listOfNotNull(spouse) + extraPersons, rels, numbers, birthdays)
        val overview = ObserveFamilyOverview(repo, KinshipEngine())
        return TestListenableWorkerBuilder<BirthdayReminderWorker>(context)
            .setInputData(
                androidx.work.Data.Builder()
                    .putBoolean(BirthdayReminderWorker.KEY_FORCE, force).build()
            )
            .setWorkerFactory(object : WorkerFactory() {
                override fun createWorker(
                    appContext: Context, workerClassName: String, params: WorkerParameters
                ): ListenableWorker =
                    BirthdayReminderWorker(
                        appContext, params, repo, taskRepo,
                        io.github.xiaohaoz1.jiarenxia.data.FakeContactRepository(),
                        homeRepo, pregRepo, bagRepo,
                        FakeCelebrationRepo(celebrations), medRepo, settings, overview,
                        io.github.xiaohaoz1.jiarenxia.domain.lunar.TableLunarCalendar(),
                        clock
                    )
            })
            .build()
    }

    @Test
    fun 执行成功并记录运行状态() = runTest {
        val settings = FakeSettings()
        val result = buildWorker(settings).doWork()
        assertEquals(ListenableWorker.Result.success(), result)
        assertEquals(LocalDate.now().toEpochDay(), settings.runState?.first)
    }

    @Test
    fun 今天已通知过的提醒_补跑不再发() = runTest {
        val settings = FakeSettings()
        // 今天已发过这条生日提醒 → 再跑不再发（“我”今天生日的键）
        settings.runState = LocalDate.now().toEpochDay() to
            setOf("date:BIRTHDAY_SOLAR:me:0")
        val taskRepo = FakeTaskRepo(listOf(newTask("交电费")))
        val result = buildWorker(settings, taskRepo = taskRepo).doWork()
        assertEquals(ListenableWorker.Result.success(), result)
        val texts = postedTexts()
        assertTrue(texts.none { it.contains("生日") })
        // 新增的事项仍正常发出
        assertTrue(texts.any { it.contains("今天要办：交电费") })
    }

    @Test
    fun 时刻未到的类当天不发() = runTest {
        val settings = FakeSettings()
        // 事项提醒设在 21:00，当前（中午 12:00）还没到 → 不发；生日 09:00 已到照发
        settings.taskReminderMinuteOfDay.value = 21 * 60
        val taskRepo = FakeTaskRepo(listOf(newTask("交电费")))
        buildWorker(settings, taskRepo = taskRepo).doWork()
        val texts = postedTexts()
        assertTrue(texts.any { it.contains("生日") })
        assertTrue(texts.none { it.contains("今天要办") })
    }

    @Test
    fun 调试强制运行_不改动运行状态() = runTest {
        val settings = FakeSettings()
        val result = buildWorker(settings, force = true).doWork()
        assertEquals(ListenableWorker.Result.success(), result)
        assertEquals(null, settings.runState)
    }

    // ---------- 家庭事项通知 ----------

    private fun newTask(title: String, daysFromToday: Int = 0) =
        io.github.xiaohaoz1.jiarenxia.core.model.FamilyTask(
            id = "t1", personId = null,
            kind = io.github.xiaohaoz1.jiarenxia.core.model.TaskKind.CUSTOM,
            title = title,
            anchorDate = LocalDate.now().plusDays(daysFromToday.toLong()),
            repeat = io.github.xiaohaoz1.jiarenxia.core.model.TaskRepeat.NONE,
            offsets = setOf(0, 1, 3, 7, 15, 30, 60)
        )

    /** 通知内容文本（锁屏公开版不外泄内容，用私有版断言）。 */
    @Test
    fun 相恋第1000天里程碑当天发通知且不与同日纪念冲突() = runTest {
        val settings = FakeSettings()
        val today = LocalDate.now()
        val wife = Person(id = "w1", name = "李雪", gender = Gender.FEMALE)
        val dating = io.github.xiaohaoz1.jiarenxia.data.DateEntry(
            type = io.github.xiaohaoz1.jiarenxia.core.model.ImportantDateType.DATING_ANNIVERSARY,
            person = Person(id = "me", name = "我", gender = Gender.MALE, isSelf = true),
            date = BirthdayValue(PartialDate(today.minusDays(999).year,
                today.minusDays(999).monthValue, today.minusDays(999).dayOfMonth)),
            reminderEnabled = true, reminderOffsets = setOf(0),
            partnerId = "w1", partnerName = "李雪")
        val wedding = dating.copy(
            type = io.github.xiaohaoz1.jiarenxia.core.model.ImportantDateType.WEDDING_ANNIVERSARY,
            date = BirthdayValue(PartialDate(today.year - 5, today.monthValue, today.dayOfMonth)))
        val result = buildWorker(settings,
            dateEntries = listOf(dating, wedding), spouse = wife).doWork()
        assertEquals(ListenableWorker.Result.success(), result)
        val texts = postedTexts()
        assertTrue(texts.any { it == "今天是你和李雪相恋第 1000 天" })
        // 同日的结婚里程碑也单独发出（通知 id 不冲突）
        // 同日另一类纪念（结婚纪念日，非里程碑）单独发出
        assertTrue(texts.any { it.contains("结婚纪念日") })
    }

    private fun postedTexts(): List<String> {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE)
            as android.app.NotificationManager
        return org.robolectric.Shadows.shadowOf(nm).allNotifications.mapNotNull { n ->
            n.extras.getCharSequence(android.app.Notification.EXTRA_TEXT)?.toString()
        }
    }

    private fun postedNotifications(): List<android.app.Notification> {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE)
            as android.app.NotificationManager
        return org.robolectric.Shadows.shadowOf(nm).allNotifications.toList()
    }

    private fun hasBlessAction(n: android.app.Notification): Boolean =
        n.actions?.any { it.title?.toString() == "发祝福" } == true

    // ---------- 生日祝福动作（FAMILY_AFFAIRS 22） ----------

    /** 妈妈（“我”的母亲）：今天/明天生日的条目与 PARENT 关系。 */
    private val blessingMom = Person(
        id = "mom", name = "王秀兰", gender = Gender.FEMALE)
    private val momIsParent = io.github.xiaohaoz1.jiarenxia.core.model
        .Relationship(
            id = "r-mom", sourcePersonId = "mom", targetPersonId = "me",
            type = io.github.xiaohaoz1.jiarenxia.core.model
                .RelationshipType.PARENT)

    private fun momBirthdayEntry(dayOffset: Int) = BirthdayEntry(
        blessingMom,
        BirthdayValue(PartialDate(
            LocalDate.now().plusDays(dayOffset.toLong()).year,
            LocalDate.now().plusDays(dayOffset.toLong()).monthValue,
            LocalDate.now().plusDays(dayOffset.toLong()).dayOfMonth)),
        true)

    @Test
    fun 生日当天有号码_通知带发祝福动作() = runTest {
        val settings = FakeSettings()
        buildWorker(
            settings,
            extraPersons = listOf(blessingMom),
            extraEntries = listOf(momBirthdayEntry(0)),
            numbers = mapOf("mom" to "13912345678", "me" to "13800000000"),
            rels = listOf(momIsParent)
        ).doWork()
        val notifications = postedNotifications()
        // 妈妈的生日通知带 1 个「发祝福」动作
        val momNotif = notifications.first {
            it.extras.getCharSequence(android.app.Notification.EXTRA_TEXT)
                ?.toString()?.contains("王秀兰") == true
        }
        assertTrue(hasBlessAction(momNotif))
        // 本人（“我”）今天也生日且有号码：通知不带动作
        val selfNotif = notifications.first {
            it.extras.getCharSequence(android.app.Notification.EXTRA_TEXT)
                ?.toString()?.contains("你的生日") == true
        }
        assertTrue(selfNotif.actions.isNullOrEmpty())
    }

    @Test
    fun 生日提前一天_无发祝福动作() = runTest {
        val settings = FakeSettings()
        buildWorker(
            settings,
            extraPersons = listOf(blessingMom),
            extraEntries = listOf(momBirthdayEntry(1)),
            numbers = mapOf("mom" to "13912345678"),
            rels = listOf(momIsParent)
        ).doWork()
        // 明天生日的提前提醒照发，但不带动作
        assertTrue(postedTexts().any { it.contains("明天是") && it.contains("生日") })
        assertTrue(postedNotifications().none(::hasBlessAction))
    }

    @Test
    fun 生日当天无号码_无发祝福动作() = runTest {
        val settings = FakeSettings()
        buildWorker(
            settings,
            extraPersons = listOf(blessingMom),
            extraEntries = listOf(momBirthdayEntry(0)),
            rels = listOf(momIsParent)
        ).doWork()
        assertTrue(postedTexts().any { it.contains("王秀兰") && it.contains("生日") })
        assertTrue(postedNotifications().none(::hasBlessAction))
    }

    @Test
    fun 生日当天本人有号码_仍无发祝福动作() = runTest {
        val settings = FakeSettings()
        // 只有“我”生日（buildWorker 基础夹具）+ 本人号码 → 不加动作
        buildWorker(settings, numbers = mapOf("me" to "13800000000")).doWork()
        assertTrue(postedTexts().any { it.contains("你的生日") })
        assertTrue(postedNotifications().none(::hasBlessAction))
    }

    @Test
    fun 事项到期_发出事项通知() = runTest {
        val settings = FakeSettings()
        val taskRepo = FakeTaskRepo(listOf(newTask("交电费")))
        val result = buildWorker(settings, taskRepo = taskRepo).doWork()
        assertEquals(ListenableWorker.Result.success(), result)
        assertTrue(postedTexts().any { it.contains("今天要办：交电费") })
    }

    @Test
    fun 事项提醒关闭_不发事项通知但生日照发() = runTest {
        val settings = FakeSettings()
        settings.taskRemindersEnabled.value = false
        val taskRepo = FakeTaskRepo(listOf(newTask("交电费")))
        val result = buildWorker(settings, taskRepo = taskRepo).doWork()
        assertEquals(ListenableWorker.Result.success(), result)
        val texts = postedTexts()
        // 生日照发（setUp 里今天过生日的“我”）
        assertTrue(texts.any { it.contains("生日") })
        assertTrue(texts.none { it.contains("今天要办") })
    }

    @Test
    fun 调试强制运行_事项也发() = runTest {
        val settings = FakeSettings()
        val taskRepo = FakeTaskRepo(listOf(newTask("交电费")))
        val result = buildWorker(settings, taskRepo = taskRepo, force = true).doWork()
        assertEquals(ListenableWorker.Result.success(), result)
        assertTrue(postedTexts().any { it.contains("今天要办：交电费") })
        assertEquals(null, settings.runState)
    }

    @Test
    fun 调试强制运行_事项开关关闭不发() = runTest {
        val settings = FakeSettings()
        settings.taskRemindersEnabled.value = false
        val taskRepo = FakeTaskRepo(listOf(newTask("交电费")))
        buildWorker(settings, taskRepo = taskRepo, force = true).doWork()
        assertTrue(postedTexts().none { it.contains("今天要办") })
    }

    @Test
    fun 事项逾期不发通知() = runTest {
        val settings = FakeSettings()
        val taskRepo = FakeTaskRepo(listOf(newTask("过期的事", daysFromToday = -3)))
        buildWorker(settings, taskRepo = taskRepo).doWork()
        assertTrue(postedTexts().none { it.contains("过期的事") })
    }

    // ---------- 36 周待产包提醒（FAMILY_AFFAIRS 26） ----------

    /** 今天正好是预产期 −28 天的 ACTIVE 孕期（孕妈为 extraPersons 里的在世女性）。 */
    private fun birthBagPreg(
        id: String, personId: String, due: LocalDate,
        status: io.github.xiaohaoz1.jiarenxia.core.model.PregnancyStatus =
            io.github.xiaohaoz1.jiarenxia.core.model.PregnancyStatus.ACTIVE
    ) = io.github.xiaohaoz1.jiarenxia.core.model.Pregnancy(
        id = id, personId = personId, dueDate = due, lmpDate = null,
        status = status, endedOn = null, babyIds = emptyList(),
        createdAt = 1, updatedAt = 1)

    private val bagMom = Person(
        id = "bmom", name = "李雪", gender = Gender.FEMALE)

    private fun birthBagPregs(
        vararg pregs: io.github.xiaohaoz1.jiarenxia.core.model.Pregnancy
    ) = FakePregnancyRepo(pregs.filter {
        it.status == io.github.xiaohaoz1.jiarenxia.core.model
            .PregnancyStatus.ACTIVE
    })

    @Test
    fun 孕36周当天_发待产包提醒() = runTest {
        val settings = FakeSettings()
        val today = LocalDate.now()
        val preg = birthBagPreg("g1", "bmom", today.plusDays(28))
        buildWorker(
            settings,
            pregRepo = birthBagPregs(preg),
            extraPersons = listOf(bagMom),
            rels = listOf(io.github.xiaohaoz1.jiarenxia.core.model.Relationship(
                id = "r1", sourcePersonId = "me", targetPersonId = "bmom",
                type = io.github.xiaohaoz1.jiarenxia.core.model
                    .RelationshipType.SPOUSE))
        ).doWork()
        // 配偶的称谓是“妻子”（displayTitle），不是姓名
        assertTrue(postedTexts().any { it == "妻子孕 36 周了，待产包备齐了吗？" })
    }

    @Test
    fun 孕36周前后一天_不发() = runTest {
        val settings = FakeSettings()
        val today = LocalDate.now()
        // due = today+27 → 36 周提醒日是昨天；due = today+29 → 明天
        buildWorker(
            settings,
            pregRepo = birthBagPregs(
                birthBagPreg("g1", "bmom", today.plusDays(27)),
                birthBagPreg("g2", "bmom2", today.plusDays(29))
            ),
            extraPersons = listOf(bagMom,
                Person(id = "bmom2", name = "王芳", gender = Gender.FEMALE))
        ).doWork()
        assertTrue(postedTexts().none { it.contains("待产包") })
    }

    @Test
    fun 待产包全勾完_不发() = runTest {
        val settings = FakeSettings()
        val today = LocalDate.now()
        val preg = birthBagPreg("g1", "bmom", today.plusDays(28))
        buildWorker(
            settings,
            pregRepo = birthBagPregs(preg),
            bagRepo = FakeChecklistRepo(
                io.github.xiaohaoz1.jiarenxia.data.ChecklistProgress(
                    checklist = io.github.xiaohaoz1.jiarenxia.core.model.Checklist(
                        id = "c1", kind = io.github.xiaohaoz1.jiarenxia.core.model
                            .ChecklistKind.BIRTH_BAG, title = "待产包",
                        personId = "bmom", pregnancyId = "g1"),
                    checkedCount = 28, totalCount = 28)),
            extraPersons = listOf(bagMom)
        ).doWork()
        assertTrue(postedTexts().none { it.contains("待产包") })
    }

    @Test
    fun 事项开关关_不发待产包提醒() = runTest {
        val settings = FakeSettings()
        settings.taskRemindersEnabled.value = false
        val today = LocalDate.now()
        val preg = birthBagPreg("g1", "bmom", today.plusDays(28))
        buildWorker(
            settings,
            pregRepo = birthBagPregs(preg),
            extraPersons = listOf(bagMom)
        ).doWork()
        assertTrue(postedTexts().none { it.contains("待产包") })
    }

    @Test
    fun 孕期已结束_不发待产包提醒() = runTest {
        val settings = FakeSettings()
        val today = LocalDate.now()
        val ended = birthBagPreg("g1", "bmom", today.plusDays(28),
            io.github.xiaohaoz1.jiarenxia.core.model.PregnancyStatus.ENDED)
        // FakePregnancyRepo 只回 ACTIVE；ENDED 存在但 observeActive 为空
        buildWorker(
            settings,
            pregRepo = FakePregnancyRepo(listOf(ended)),
            extraPersons = listOf(bagMom)
        ).doWork()
        assertTrue(postedTexts().none { it.contains("待产包") })
    }

    @Test
    fun 孕妈已故_不发待产包提醒() = runTest {
        val settings = FakeSettings()
        val today = LocalDate.now()
        val dead = bagMom.copy(
            livingStatus = io.github.xiaohaoz1.jiarenxia.core.model
                .LivingStatus.DECEASED)
        val preg = birthBagPreg("g1", "bmom", today.plusDays(28))
        buildWorker(
            settings,
            pregRepo = birthBagPregs(preg),
            extraPersons = listOf(dead)
        ).doWork()
        assertTrue(postedTexts().none { it.contains("待产包") })
    }

    @Test
    fun 同日重复运行_不重复发() = runTest {
        val settings = FakeSettings()
        val today = LocalDate.now()
        val preg = birthBagPreg("g1", "bmom", today.plusDays(28))
        val worker = buildWorker(
            settings,
            pregRepo = birthBagPregs(preg),
            extraPersons = listOf(bagMom),
            rels = listOf(io.github.xiaohaoz1.jiarenxia.core.model.Relationship(
                id = "r1", sourcePersonId = "me", targetPersonId = "bmom",
                type = io.github.xiaohaoz1.jiarenxia.core.model
                    .RelationshipType.SPOUSE))
        )
        worker.doWork()
        worker.doWork()
        val count = postedTexts().count {
            it == "妻子孕 36 周了，待产包备齐了吗？" }
        assertEquals(1, count)
    }

    // ---------- 上坟提醒（忌日归属上坟段，FAMILY_AFFAIRS 19） ----------

    /** 今天是忌日的已故家人（阳历，带年份）。 */
    private fun deathTodayEntry(): io.github.xiaohaoz1.jiarenxia.data.DateEntry {
        val today = LocalDate.now()
        val gp = Person(
            id = "gp", name = "爷爷", gender = Gender.MALE,
            livingStatus = io.github.xiaohaoz1.jiarenxia.core.model
                .LivingStatus.DECEASED)
        return io.github.xiaohaoz1.jiarenxia.data.DateEntry(
            type = io.github.xiaohaoz1.jiarenxia.core.model.ImportantDateType
                .DEATH_ANNIVERSARY,
            person = gp,
            date = BirthdayValue(
                PartialDate(today.year - 10, today.monthValue, today.dayOfMonth)),
            reminderEnabled = true,
            reminderOffsets = setOf(0, 3)
        )
    }

    @Test
    fun 忌日_上坟提醒关闭不发() = runTest {
        val settings = FakeSettings()
        settings.tombRemindersEnabled.value = false
        buildWorker(settings, dateEntries = listOf(deathTodayEntry())).doWork()
        val texts = postedTexts()
        // 生日段也不再发忌日；上坟段整体关闭 → 完全没有忌日通知
        assertTrue(texts.none { it.contains("忌日") })
    }

    @Test
    fun 忌日_生日开关关但上坟开时照发() = runTest {
        val settings = FakeSettings()
        settings.setRemindersEnabled(false)
        buildWorker(settings, dateEntries = listOf(deathTodayEntry())).doWork()
        val texts = postedTexts()
        assertTrue(texts.none { it.contains("生日") })
        assertTrue(texts.any { it.contains("忌日") })
    }

    // ---------- 回家看看（FAMILY_AFFAIRS 20） ----------

    /** 回家看看用例共用的“家”：成员为图里的李雪（w1），计划刚好今天到期。 */
    private suspend fun dueHomeRepo(
        settings: FakeSettings
    ): io.github.xiaohaoz1.jiarenxia.data.FakeHomeVisitRepository {
        settings.setHomeVisitHolidayNudge(false)   // 隔离节前候选，避免随日期波动
        val repo = io.github.xiaohaoz1.jiarenxia.data.FakeHomeVisitRepository(
            createdAt = { System.currentTimeMillis() - 30L * 86_400_000 })
        repo.addHome(listOf("w1"), 30)
        return repo
    }

    private val homeSpouse = Person(
        id = "w1", name = "李雪", gender = Gender.FEMALE)

    @Test
    fun 回家到期_发一条回家通知() = runTest {
        val settings = FakeSettings()
        val homeRepo = dueHomeRepo(settings)
        val result = buildWorker(
            settings, homeRepo = homeRepo, spouse = homeSpouse).doWork()
        assertEquals(ListenableWorker.Result.success(), result)
        val texts = postedTexts()
        // 从未见面 → “还没有记录过…” 文案（到期当天 remindToday 命中）
        assertTrue("texts=" + texts,
            texts.any { it == "还没有记录过回家看看李雪，找时间回去吧" })
    }

    @Test
    fun 联系开关关_不发回家提醒() = runTest {
        val settings = FakeSettings()
        settings.contactRemindersEnabled.value = false
        val homeRepo = dueHomeRepo(settings)
        buildWorker(
            settings, homeRepo = homeRepo, spouse = homeSpouse).doWork()
        val texts = postedTexts()
        // 生日等其它段照发（“我”今天生日），但没有任何回家文案
        assertTrue(texts.any { it.contains("生日") })
        assertTrue(texts.none { it.contains("回家看看") })
        assertTrue(texts.none { it.contains("没回家") })
    }

    // ---------- 宝宝满月 / 百天提醒（FAMILY_AFFAIRS 26 第 3 批） ----------

    /** 合成宝宝：出生日期确切、名字“豆豆”、默认提醒开启。 */
    private fun babyFixture(
        birth: java.time.LocalDate,
        id: String = "baby1",
        name: String = "豆豆",
        enabled: Boolean = true,
        deceased: Boolean = false
    ): Pair<Person, BirthdayEntry> {
        val baby = Person(
            id = id, name = name, gender = Gender.FEMALE, isSelf = false,
            livingStatus = if (deceased)
                io.github.xiaohaoz1.jiarenxia.core.model.LivingStatus.DECEASED
            else io.github.xiaohaoz1.jiarenxia.core.model.LivingStatus.ALIVE
        )
        return baby to BirthdayEntry(
            baby,
            BirthdayValue(PartialDate(
                birth.year, birth.monthValue, birth.dayOfMonth)),
            enabled
        )
    }

    /** graph.birthdays（PublicDate 槽位）：worker 的 solarBirthday 取自这里。 */
    private fun babyBirthday(birth: java.time.LocalDate) =
        mapOf("baby1" to PartialDate(
            birth.year, birth.monthValue, birth.dayOfMonth))

    @Test
    fun 宝宝满月_提前7天与当天各发一次_同日不重复() = runTest {
        val birth = java.time.LocalDate.of(2027, 1, 18)
        val full = io.github.xiaohaoz1.jiarenxia.domain.baby.BabyMath
            .fullMonthDate(birth) // 2027-02-18
        val (baby, entry) = babyFixture(birth)

        // 事件日 −7 天：发“7 天后（2月18日）是豆豆的满月”
        buildWorker(
            FakeSettings(),
            clock = FakeClock(full.minusDays(7).atTime(12, 0)),
            extraPersons = listOf(baby), extraEntries = listOf(entry), birthdays = babyBirthday(birth)
        ).doWork()
        var texts = postedTexts()
        assertTrue(texts.toString(),
            texts.any { it == "7 天后（2月18日）是豆豆的满月" })

        // 事件日当天：发“今天是豆豆的满月”
        val settings2 = FakeSettings()
        buildWorker(
            settings2,
            clock = FakeClock(full.atTime(12, 0)),
            extraPersons = listOf(baby), extraEntries = listOf(entry), birthdays = babyBirthday(birth)
        ).doWork()
        texts = postedTexts()
        assertTrue(texts.toString(), texts.any { it == "今天是豆豆的满月" })

        // 同日再跑一次：去重不再发（通知会累积，比较数量不增）
        val before = postedTexts().count { it.contains("满月") }
        buildWorker(
            settings2,
            clock = FakeClock(full.atTime(12, 0)),
            extraPersons = listOf(baby), extraEntries = listOf(entry), birthdays = babyBirthday(birth)
        ).doWork()
        assertEquals(before, postedTexts().count { it.contains("满月") })
    }

    @Test
    fun 宝宝百天_当天发() = runTest {
        val birth = java.time.LocalDate.of(2027, 1, 18)
        val day100 = io.github.xiaohaoz1.jiarenxia.domain.baby.BabyMath
            .hundredDaysDate(birth) // 2027-04-27
        val (baby, entry) = babyFixture(birth)
        buildWorker(
            FakeSettings(),
            clock = FakeClock(day100.atTime(12, 0)),
            extraPersons = listOf(baby), extraEntries = listOf(entry), birthdays = babyBirthday(birth)
        ).doWork()
        assertTrue(postedTexts().toString(),
            postedTexts().any { it == "今天是豆豆的百天" })
    }

    @Test
    fun 宝宝满月_另设庆祝日期覆盖计算值() = runTest {
        val birth = java.time.LocalDate.of(2027, 1, 18)
        val override = java.time.LocalDate.of(2027, 3, 1)
        val (baby, entry) = babyFixture(birth)
        buildWorker(
            FakeSettings(),
            clock = FakeClock(override.atTime(12, 0)),
            extraPersons = listOf(baby), extraEntries = listOf(entry), birthdays = babyBirthday(birth),
            celebrations = listOf(
                io.github.xiaohaoz1.jiarenxia.core.model.BabyCelebration(
                    "baby1",
                    io.github.xiaohaoz1.jiarenxia.core.model
                        .BabyCelebrationKind.FULL_MONTH,
                    override.toEpochDay()
                )
            )
        ).doWork()
        assertTrue(postedTexts().toString(),
            postedTexts().any { it == "今天是豆豆的满月" })
        // 按出生日算的满月日（2-18）当天不再发——当天是 3-01
    }

    @Test
    fun 宝宝满月_非事件窗口不发() = runTest {
        val birth = java.time.LocalDate.of(2027, 1, 18)
        val (baby, entry) = babyFixture(birth)
        buildWorker(
            FakeSettings(),
            clock = FakeClock(java.time.LocalDate.of(2027, 2, 10).atTime(12, 0)),
            extraPersons = listOf(baby), extraEntries = listOf(entry), birthdays = babyBirthday(birth)
        ).doWork()
        assertTrue(postedTexts().none { it.contains("满月") || it.contains("百天") })
    }

    @Test
    fun 宝宝满月_生日提醒全关不发() = runTest {
        val birth = java.time.LocalDate.of(2027, 1, 18)
        val full = io.github.xiaohaoz1.jiarenxia.domain.baby.BabyMath
            .fullMonthDate(birth)
        val (baby, entry) = babyFixture(birth, enabled = false)
        buildWorker(
            FakeSettings(),
            clock = FakeClock(full.atTime(12, 0)),
            extraPersons = listOf(baby), extraEntries = listOf(entry), birthdays = babyBirthday(birth)
        ).doWork()
        assertTrue(postedTexts().none { it.contains("满月") })
    }

    @Test
    fun 宝宝满月_总开关关不发() = runTest {
        val birth = java.time.LocalDate.of(2027, 1, 18)
        val full = io.github.xiaohaoz1.jiarenxia.domain.baby.BabyMath
            .fullMonthDate(birth)
        val settings = FakeSettings()
        settings.setRemindersEnabled(false)
        val (baby, entry) = babyFixture(birth)
        buildWorker(
            settings,
            clock = FakeClock(full.atTime(12, 0)),
            extraPersons = listOf(baby), extraEntries = listOf(entry), birthdays = babyBirthday(birth)
        ).doWork()
        assertTrue(postedTexts().none { it.contains("满月") })
    }

    @Test
    fun 宝宝满月_已故不发() = runTest {
        val birth = java.time.LocalDate.of(2027, 1, 18)
        val full = io.github.xiaohaoz1.jiarenxia.domain.baby.BabyMath
            .fullMonthDate(birth)
        val (baby, entry) = babyFixture(birth, deceased = true)
        buildWorker(
            FakeSettings(),
            clock = FakeClock(full.atTime(12, 0)),
            extraPersons = listOf(baby), extraEntries = listOf(entry), birthdays = babyBirthday(birth)
        ).doWork()
        assertTrue(postedTexts().none { it.contains("满月") })
    }

    // ---------- 用药提醒（FAMILY_AFFAIRS 23） ----------

    private fun med(
        id: String,
        personId: String = "me",
        usage: io.github.xiaohaoz1.jiarenxia.core.model.MedUsage,
        courseDays: Int? = null,
        start: LocalDate,
        refill: LocalDate? = null,
        stopped: LocalDate? = null,
        name: String = "阿莫西林"
    ) = io.github.xiaohaoz1.jiarenxia.core.model.Medication(
        id = id, personId = personId, name = name, dose = null, spec = null,
        meal = null, usage = usage, courseDays = courseDays,
        startEpochDay = start.toEpochDay(), purpose = null, note = null,
        refillEpochDay = refill?.toEpochDay(),
        stoppedEpochDay = stopped?.toEpochDay())

    private fun medRepoOf(
        vararg meds: io.github.xiaohaoz1.jiarenxia.core.model.Medication,
        prefs: List<io.github.xiaohaoz1.jiarenxia.core.model
            .MedicationPersonPrefs> = emptyList()
    ) = FakeMedicationRepo(meds.toList(), prefs)

    @Test
    fun 用药_疗程最后一天_本人文案() = runTest {
        val today = LocalDate.now()
        buildWorker(
            FakeSettings(),
            medRepo = medRepoOf(med(
                "m1", usage = io.github.xiaohaoz1.jiarenxia.core.model
                    .MedUsage.SHORT_COURSE, courseDays = 7,
                start = today.minusDays(6)))   // 最后一天 = 今天
        ).doWork()
        assertTrue(postedTexts().any {
            it == "今天是阿莫西林记录疗程的最后一天，之后怎么吃请按医嘱确认" })
    }

    @Test
    fun 用药_疗程非最后一天不发() = runTest {
        val today = LocalDate.now()
        buildWorker(
            FakeSettings(),
            medRepo = medRepoOf(med(
                "m1", usage = io.github.xiaohaoz1.jiarenxia.core.model
                    .MedUsage.SHORT_COURSE, courseDays = 7,
                start = today.minusDays(2)))   // 还剩 4 天
        ).doWork()
        assertTrue(postedTexts().none { it.contains("阿莫西林") })
    }

    @Test
    fun 用药_续药提前三天与当天_本人文案() = runTest {
        val today = LocalDate.now()
        val refill = today.plusDays(3)
        buildWorker(
            FakeSettings(),
            medRepo = medRepoOf(med(
                "m1", usage = io.github.xiaohaoz1.jiarenxia.core.model
                    .MedUsage.LONG_TERM, start = today.minusDays(30),
                refill = refill))
        ).doWork()
        val date = refill.monthValue.toString() + "月" +
            refill.dayOfMonth + "日"
        assertTrue(postedTexts().any {
            it == "3 天后（" + date + "）该去拿阿莫西林了" })
        // 当天（daysBefore=0）另一条
        val refill0 = today
        buildWorker(
            FakeSettings(),
            medRepo = medRepoOf(med(
                "m2", usage = io.github.xiaohaoz1.jiarenxia.core.model
                    .MedUsage.LONG_TERM, start = today.minusDays(30),
                refill = refill0))
        ).doWork()
        assertTrue(postedTexts().any { it == "今天该去拿阿莫西林了" })
    }

    @Test
    fun 用药_续药其他日子不发() = runTest {
        val today = LocalDate.now()
        buildWorker(
            FakeSettings(),
            medRepo = medRepoOf(med(
                "m1", usage = io.github.xiaohaoz1.jiarenxia.core.model
                    .MedUsage.LONG_TERM, start = today.minusDays(30),
                refill = today.plusDays(5)))
        ).doWork()
        assertTrue(postedTexts().none { it.contains("阿莫西林") })
    }

    @Test
    fun 用药_家人疗程到期不发() = runTest {
        val today = LocalDate.now()
        val mom = Person(id = "mom", name = "王秀兰", gender = Gender.FEMALE)
        val rel = io.github.xiaohaoz1.jiarenxia.core.model.Relationship(
            id = "r-mom", sourcePersonId = "mom", targetPersonId = "me",
            type = io.github.xiaohaoz1.jiarenxia.core.model
                .RelationshipType.PARENT)
        buildWorker(
            FakeSettings(),
            extraPersons = listOf(mom), rels = listOf(rel),
            medRepo = medRepoOf(
                med("m1", personId = "mom",
                    usage = io.github.xiaohaoz1.jiarenxia.core.model
                        .MedUsage.SHORT_COURSE, courseDays = 7,
                    start = today.minusDays(6)))
        ).doWork()
        assertTrue(postedTexts().none { it.contains("阿莫西林") })
    }

    @Test
    fun 用药_总开关关不发() = runTest {
        val today = LocalDate.now()
        val settings = FakeSettings()
        settings.medRemindersEnabled.value = false
        buildWorker(
            settings,
            medRepo = medRepoOf(med(
                "m1", usage = io.github.xiaohaoz1.jiarenxia.core.model
                    .MedUsage.SHORT_COURSE, courseDays = 7,
                start = today.minusDays(6)))
        ).doWork()
        assertTrue(postedTexts().none { it.contains("阿莫西林") })
    }

    @Test
    fun 用药_时刻未到不发() = runTest {
        val today = LocalDate.now()
        val settings = FakeSettings()
        settings.medReminderMinuteOfDay.value = 21 * 60   // 21:00，当前中午
        buildWorker(
            settings,
            medRepo = medRepoOf(med(
                "m1", usage = io.github.xiaohaoz1.jiarenxia.core.model
                    .MedUsage.SHORT_COURSE, courseDays = 7,
                start = today.minusDays(6)))
        ).doWork()
        assertTrue(postedTexts().none { it.contains("阿莫西林") })
    }

    @Test
    fun 用药_个人开关关不发() = runTest {
        val today = LocalDate.now()
        buildWorker(
            FakeSettings(),
            medRepo = medRepoOf(
                med("m1",
                    usage = io.github.xiaohaoz1.jiarenxia.core.model
                        .MedUsage.SHORT_COURSE, courseDays = 7,
                    start = today.minusDays(6)),
                prefs = listOf(
                    io.github.xiaohaoz1.jiarenxia.core.model
                        .MedicationPersonPrefs("me", courseRefillEnabled = false)
                ))
        ).doWork()
        assertTrue(postedTexts().none { it.contains("阿莫西林") })
    }

    @Test
    fun 用药_已故与已停用不发() = runTest {
        val today = LocalDate.now()
        val dead = Person(
            id = "dead", name = "爷爷", gender = Gender.MALE,
            livingStatus = io.github.xiaohaoz1.jiarenxia.core.model
                .LivingStatus.DECEASED)
        buildWorker(
            FakeSettings(),
            extraPersons = listOf(dead),
            medRepo = medRepoOf(
                med("m-dead", personId = "dead",
                    usage = io.github.xiaohaoz1.jiarenxia.core.model
                        .MedUsage.SHORT_COURSE, courseDays = 7,
                    start = today.minusDays(6), name = "降压药"),
                med("m-stop",
                    usage = io.github.xiaohaoz1.jiarenxia.core.model
                        .MedUsage.SHORT_COURSE, courseDays = 7,
                    start = today.minusDays(6), stopped = today,
                    name = "止痛药"))
        ).doWork()
        val texts = postedTexts()
        assertTrue(texts.none { it.contains("降压药") })
        assertTrue(texts.none { it.contains("止痛药") })
    }

    @Test
    fun 用药_短期不产生续药() = runTest {
        val today = LocalDate.now()
        // SHORT_COURSE 即使带拿药日字段也不发续药（duesOn 只看 LONG_TERM）
        buildWorker(
            FakeSettings(),
            medRepo = medRepoOf(med(
                "m1", usage = io.github.xiaohaoz1.jiarenxia.core.model
                    .MedUsage.SHORT_COURSE, courseDays = null,
                start = today.minusDays(2), refill = today.plusDays(3)))
        ).doWork()
        assertTrue(postedTexts().none { it.contains("拿阿莫西林") })
    }

    @Test
    fun 用药_当日已通知不重复发() = runTest {
        val today = LocalDate.now()
        val last = today  // courseDays=7, start=today-6 → 最后一天=今天
        val settings = FakeSettings()
        settings.runState = today.toEpochDay() to
            setOf("medcourse:m1:" + last.toEpochDay())
        buildWorker(
            settings,
            medRepo = medRepoOf(med(
                "m1", usage = io.github.xiaohaoz1.jiarenxia.core.model
                    .MedUsage.SHORT_COURSE, courseDays = 7,
                start = today.minusDays(6)))
        ).doWork()
        assertTrue(postedTexts().none { it.contains("阿莫西林") })
    }
}

/** 事项仓储 fake：字段即全部数据。 */
private class FakeTaskRepo(
    var tasks: List<io.github.xiaohaoz1.jiarenxia.core.model.FamilyTask> = emptyList()
) : io.github.xiaohaoz1.jiarenxia.data.FamilyTaskRepository {
    override fun observeTasks() = kotlinx.coroutines.flow.flowOf(tasks)
    override fun observeTasksForPerson(personId: String) =
        kotlinx.coroutines.flow.flowOf(tasks.filter { it.personId == personId })
    override fun observeTasksForPregnancy(pregnancyId: String) =
        kotlinx.coroutines.flow.flowOf(
            tasks.filter { it.pregnancyId == pregnancyId })
    override suspend fun getTasks() = tasks
    override suspend fun getTask(id: String) = tasks.firstOrNull { it.id == id }
    override suspend fun save(draft: io.github.xiaohaoz1.jiarenxia.data.TaskDraft) =
        FamilyResult.Success(draft.id ?: "new-id")
    override suspend fun markDone(id: String, today: LocalDate) = FamilyResult.Success(Unit)
    override suspend fun restore(task: io.github.xiaohaoz1.jiarenxia.core.model.FamilyTask) =
        FamilyResult.Success(Unit)
    override suspend fun delete(id: String) {}
}

/** 孕期仓储 fake：observeActive 只回传入的 ACTIVE 列表。 */
private class FakePregnancyRepo(
    private val all: List<io.github.xiaohaoz1.jiarenxia.core.model.Pregnancy> = emptyList()
) : io.github.xiaohaoz1.jiarenxia.data.PregnancyRepository {
    private val active get() = all.filter {
        it.status == io.github.xiaohaoz1.jiarenxia.core.model
            .PregnancyStatus.ACTIVE
    }
    override fun observeForPerson(personId: String) =
        kotlinx.coroutines.flow.flowOf(all.filter { it.personId == personId })
    override fun observeActive() = kotlinx.coroutines.flow.flowOf(active)
    override suspend fun get(id: String) = all.firstOrNull { it.id == id }
    override suspend fun create(
        personId: String,
        due: LocalDate, lmp: LocalDate?, today: LocalDate
    ) = FamilyResult.Success("new-preg")
    override suspend fun updateDates(
        id: String, due: LocalDate, lmp: LocalDate?, today: LocalDate
    ) = FamilyResult.Success(Unit)
    override suspend fun end(id: String, today: LocalDate) = FamilyResult.Success(Unit)
    override suspend fun delete(id: String) = FamilyResult.Success(Unit)
    override fun observeLinkedBabyIds() =
        kotlinx.coroutines.flow.flowOf(emptySet<String>())
    override suspend fun recordBirth(
        pregnancyId: String,
        babies: List<io.github.xiaohaoz1.jiarenxia.data.BirthBaby>,
        otherParentId: String?, append: Boolean, today: LocalDate
    ) = FamilyResult.Success(
        io.github.xiaohaoz1.jiarenxia.data.BirthResult("cl", emptyList()))
}

/** 清单仓储 fake：observeForPregnancy 按 pregnancyId+kind 返回预置进度。 */
private class FakeChecklistRepo(
    vararg private val progress: io.github.xiaohaoz1.jiarenxia.data
        .ChecklistProgress
) : io.github.xiaohaoz1.jiarenxia.data.ChecklistRepository {
    override fun observe(id: String) = kotlinx.coroutines.flow.flowOf(null)
    override fun observeForPregnancy(
        pregnancyId: String,
        kind: io.github.xiaohaoz1.jiarenxia.core.model.ChecklistKind
    ) = kotlinx.coroutines.flow.flowOf(
        progress.firstOrNull {
            it.checklist.pregnancyId == pregnancyId && it.checklist.kind == kind
        })
    override fun observeAll() =
        kotlinx.coroutines.flow.flowOf(progress.toList())
    override suspend fun get(id: String) = null
    override suspend fun createFromTemplate(
        kind: io.github.xiaohaoz1.jiarenxia.core.model.ChecklistKind,
        pregnancyId: String
    ) = FamilyResult.Success("new-checklist")
    override suspend fun setChecked(itemId: String, checked: Boolean) =
        FamilyResult.Success(Unit)
    override suspend fun addItem(
        checklistId: String, groupName: String, title: String,
        personId: String?
    ) = FamilyResult.Success("new-item")
    override fun observeItemsProgressForPerson(
        personId: String,
        kind: io.github.xiaohaoz1.jiarenxia.core.model.ChecklistKind
    ) = kotlinx.coroutines.flow.flowOf(null)
    override suspend fun setItemTask(
        itemId: String, personId: String?, title: String,
        anchorDate: LocalDate
    ) = FamilyResult.Success("task-1")
    override suspend fun renameItem(itemId: String, title: String) =
        FamilyResult.Success(Unit)
    override suspend fun deleteItem(itemId: String) = FamilyResult.Success(Unit)
    override suspend fun deleteChecklist(id: String) = FamilyResult.Success(Unit)
}


/** 庆祝日期仓储 fake：默认无覆盖；需要时构造时传入列表。 */
private class FakeCelebrationRepo(
    private val all: List<io.github.xiaohaoz1.jiarenxia.core.model
        .BabyCelebration> = emptyList()
) : io.github.xiaohaoz1.jiarenxia.data.BabyCelebrationRepository {
    override fun observeAll() = kotlinx.coroutines.flow.flowOf(all)
    override fun observeOverrides(personId: String) =
        kotlinx.coroutines.flow.flowOf(
            all.filter { it.personId == personId }
                .associate {
                    it.kind to java.time.LocalDate.ofEpochDay(it.epochDay)
                }
        )
    override suspend fun getAll() = all
    override suspend fun set(
        personId: String,
        kind: io.github.xiaohaoz1.jiarenxia.core.model.BabyCelebrationKind,
        date: java.time.LocalDate?
    ) {}
}

/** 用药仓储 fake：getAll/observeAll 回传入列表；prefs 可传。 */
private class FakeMedicationRepo(
    private val all: List<io.github.xiaohaoz1.jiarenxia.core.model
        .Medication> = emptyList(),
    private val prefs: List<io.github.xiaohaoz1.jiarenxia.core.model
        .MedicationPersonPrefs> = emptyList()
) : io.github.xiaohaoz1.jiarenxia.data.MedicationRepository {
    override fun observeForPerson(personId: String) =
        kotlinx.coroutines.flow.flowOf(all.filter { it.personId == personId })
    override fun observeAll() = kotlinx.coroutines.flow.flowOf(all)
    override suspend fun photos(id: String) = emptyList<ByteArray>()
    override suspend fun getAll() = all
    override suspend fun get(id: String) = all.firstOrNull { it.id == id }
    override suspend fun save(draft: io.github.xiaohaoz1.jiarenxia.data
        .MedicationDraft) = FamilyResult.Success(draft.id ?: "new-med")
    override suspend fun markStopped(id: String, today: LocalDate) =
        FamilyResult.Success(Unit)
    override suspend fun clearStopped(id: String) = FamilyResult.Success(Unit)
    override suspend fun delete(id: String) = FamilyResult.Success(Unit)
    override fun observePrefs() = kotlinx.coroutines.flow.flowOf(prefs)
    override suspend fun setCourseRefillEnabled(personId: String, enabled: Boolean) =
        FamilyResult.Success(Unit)
    override suspend fun setOnTimeEnabled(personId: String, enabled: Boolean) =
        FamilyResult.Success(Unit)
}
