package io.github.xiaohaoz1.jiarenxia.data

import io.github.xiaohaoz1.jiarenxia.data.settings.SettingsRepository
import io.github.xiaohaoz1.jiarenxia.data.settings.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** 共享内存设置实现（新测试用；各测试文件里已有的私有假实现保持不动）。 */
class FakeSettingsRepository : SettingsRepository {
    var runState: Pair<Long, Set<String>>? = null
    override val remindersEnabled: Flow<Boolean> = MutableStateFlow(true)
    override suspend fun setRemindersEnabled(enabled: Boolean) {}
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
    override val reminderMinuteOfDay = MutableStateFlow(540)
    override suspend fun setReminderMinuteOfDay(minute: Int) {
        reminderMinuteOfDay.value = minute
    }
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
    override val notificationPermissionRequested: Flow<Boolean> = MutableStateFlow(false)
    override suspend fun setNotificationPermissionRequested(requested: Boolean) {}
    override val themeMode: Flow<ThemeMode> = MutableStateFlow(ThemeMode.LIGHT)
    override suspend fun setThemeMode(mode: ThemeMode) {}
    override val fontScaleFactor = MutableStateFlow(1.0f)
    override suspend fun setFontScaleFactor(factor: Float) { fontScaleFactor.value = factor }
    override val lastBackupAt = MutableStateFlow<Long?>(null)
    override suspend fun setLastBackupAt(atMillis: Long) { lastBackupAt.value = atMillis }
    override val testToolsEnabled = MutableStateFlow(false)
    override suspend fun setTestToolsEnabled(enabled: Boolean) {
        testToolsEnabled.value = enabled
    }
    override val updateCheckEnabled = MutableStateFlow(false)
    override suspend fun setUpdateCheckEnabled(enabled: Boolean) {
        updateCheckEnabled.value = enabled
    }
    override val updateLastCheckAt = MutableStateFlow(0L)
    override suspend fun setUpdateLastCheckAt(at: Long) { updateLastCheckAt.value = at }
    override val updateKnownCode = MutableStateFlow(0)
    override suspend fun setUpdateKnownCode(code: Int) { updateKnownCode.value = code }
    override val updateKnownName = MutableStateFlow("")
    override suspend fun setUpdateKnownName(name: String) { updateKnownName.value = name }
    override val updateKnownNotes = MutableStateFlow("")
    override suspend fun setUpdateKnownNotes(notes: String) { updateKnownNotes.value = notes }
    override val updateSkippedCode = MutableStateFlow(0)
    override suspend fun setUpdateSkippedCode(code: Int) { updateSkippedCode.value = code }
    override val guardianPromoDismissed = MutableStateFlow(false)
    override suspend fun setGuardianPromoDismissed(dismissed: Boolean) {
        guardianPromoDismissed.value = dismissed
    }
    override val familyFavoriteIds = MutableStateFlow(emptyList<String>())
    override suspend fun setFamilyFavoriteIds(ids: List<String>) {
        familyFavoriteIds.value = ids
    }
    override val familyGroupExpandedOverrides = MutableStateFlow(emptyMap<String, Boolean>())
    override suspend fun setFamilyGroupExpanded(groupKey: String, expanded: Boolean) {
        familyGroupExpandedOverrides.value =
            familyGroupExpandedOverrides.value + (groupKey to expanded)
    }
    override val familyCoreShowAll = MutableStateFlow(false)
    override suspend fun setFamilyCoreShowAll(showAll: Boolean) {
        familyCoreShowAll.value = showAll
    }
    override suspend fun clear() {
        familyFavoriteIds.value = emptyList()
        familyGroupExpandedOverrides.value = emptyMap()
        familyCoreShowAll.value = false
    }
    override val careEnabled = MutableStateFlow(true)
    override suspend fun setCareEnabled(enabled: Boolean) {
        careEnabled.value = enabled
    }
    override val careExcludedPersonIds = MutableStateFlow<Set<String>>(emptySet())
    override suspend fun setCareExcluded(personId: String, excluded: Boolean) {
        careExcludedPersonIds.value = if (excluded) {
            careExcludedPersonIds.value + personId
        } else {
            careExcludedPersonIds.value - personId
        }
    }
    override val careDeferredUntil = MutableStateFlow<Map<String, Long>>(emptyMap())
    override suspend fun deferCare(personId: String, untilEpochDay: Long) {
        careDeferredUntil.value = careDeferredUntil.value + (personId to untilEpochDay)
    }
    override suspend fun clearCareDefer(personId: String) {
        careDeferredUntil.value = careDeferredUntil.value - personId
    }
    override suspend fun clearCarePreferences(personId: String) {
        careExcludedPersonIds.value = careExcludedPersonIds.value - personId
        clearCareDefer(personId)
    }
    override suspend fun pruneCarePreferences(validPersonIds: Set<String>) {
        careExcludedPersonIds.value =
            careExcludedPersonIds.value.filterTo(HashSet()) { it in validPersonIds }
        careDeferredUntil.value =
            careDeferredUntil.value.filterKeys { it in validPersonIds }
    }
    override val affairsViewMode = MutableStateFlow("timeline")
    override suspend fun setAffairsViewMode(mode: String) {
        affairsViewMode.value = if (mode == "calendar") "calendar" else "timeline"
    }
    override val calendarShowContactHistory = MutableStateFlow(true)
    override suspend fun setCalendarShowContactHistory(show: Boolean) {
        calendarShowContactHistory.value = show
    }
}
