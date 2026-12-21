package io.github.xiaohaoz1.jiarenxia.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.xiaohaoz1.jiarenxia.BuildConfig
import io.github.xiaohaoz1.jiarenxia.data.update.UpdateChecker
import io.github.xiaohaoz1.jiarenxia.domain.ceremony.WeddingWords
import io.github.xiaohaoz1.jiarenxia.domain.tomb.TombDay
import io.github.xiaohaoz1.jiarenxia.domain.tomb.TombPrefs
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * 应用设置（DataStore Preferences “settings”）。
 */
interface SettingsRepository {
    /** 生日提醒总开关，默认开启。 */
    val remindersEnabled: Flow<Boolean>
    suspend fun setRemindersEnabled(enabled: Boolean)

    /** 家庭事项提醒总开关，默认开启（FAMILY_AFFAIRS 5.4）。 */
    val taskRemindersEnabled: Flow<Boolean>
    suspend fun setTaskRemindersEnabled(enabled: Boolean)

    /** 联系提醒总开关，默认开启；只对设了周期的人生效。 */
    val contactRemindersEnabled: Flow<Boolean>
    suspend fun setContactRemindersEnabled(enabled: Boolean)

    /**
     * 每日提醒检查的运行状态：first = 上次运行的日期（epochDay），
     * second = 当天已发出通知的提醒键。同一天再次运行的检查只补发
     * 没通知过的提醒（数据改动后能立刻提醒且不重复打扰）；null = 还没跑过。
     * 接口提供默认实现，不关心提醒的测试假类无需逐个补。
     */
    suspend fun getReminderRunState(): Pair<Long, Set<String>>? = null
    suspend fun setReminderRunState(epochDay: Long, notifiedKeys: Set<String>) {}
    /** 清除运行状态（恢复备份 / 共享导入后重建调度）。 */
    suspend fun clearReminderRunState() {}

    /** 生日与纪念日提醒的检查时间（一天内的分钟数 0..1439），默认 540（09:00）。 */
    val reminderMinuteOfDay: Flow<Int>
    suspend fun setReminderMinuteOfDay(minute: Int)

    /** 家庭事项提醒的检查时间（一天内的分钟数），默认 540（09:00）。 */
    val taskReminderMinuteOfDay: Flow<Int>
    suspend fun setTaskReminderMinuteOfDay(minute: Int)

    /** 联系提醒的检查时间（一天内的分钟数），默认 540（09:00）。 */
    val contactReminderMinuteOfDay: Flow<Int>
    suspend fun setContactReminderMinuteOfDay(minute: Int)

    /** 用药提醒总开关（疗程到期与续药），默认开启（FAMILY_AFFAIRS 23）。 */
    val medRemindersEnabled: Flow<Boolean>
    suspend fun setMedRemindersEnabled(enabled: Boolean)

    /** 用药提醒的检查时间（一天内的分钟数），默认 540（09:00）。 */
    val medReminderMinuteOfDay: Flow<Int>
    suspend fun setMedReminderMinuteOfDay(minute: Int)

    /** 「按时吃提醒」子开关（用药提醒组内），默认开启（FAMILY_AFFAIRS 23）。 */
    val medOnTimeEnabled: Flow<Boolean>
    suspend fun setMedOnTimeEnabled(enabled: Boolean)

    /** 上坟提醒总开关，默认开启（FAMILY_AFFAIRS 19）。 */
    val tombRemindersEnabled: Flow<Boolean>
    suspend fun setTombRemindersEnabled(enabled: Boolean)

    /** 上坟提醒的检查时间（一天内的分钟数），默认 540（09:00）。 */
    val tombReminderMinuteOfDay: Flow<Int>
    suspend fun setTombReminderMinuteOfDay(minute: Int)

    /**
     * 上坟提醒的日子集合（枚举名 string set），
     * 默认 清明/中元/寒衣/忌日/做七（除夕与冬至默认关）。
     */
    val tombDays: Flow<Set<TombDay>>
    suspend fun setTombDays(days: Set<TombDay>)

    /** 中元节按农历七月十五（默认）还是十四；其他取值一律按十五。 */
    val tombZhongyuanDay: Flow<Int>
    suspend fun setTombZhongyuanDay(day: Int)

    /** “给谁上坟”里被手动关掉的人（只影响节日名单；忌日与做七不受影响）。 */
    val tombExcludedPersonIds: Flow<Set<String>>
    suspend fun setTombExcludedPersonIds(ids: Set<String>)

    /** “给谁上坟”里被手动打开的人（默认关的非直系亲属可勾选）。 */
    val tombIncludedPersonIds: Flow<Set<String>>
    suspend fun setTombIncludedPersonIds(ids: Set<String>)

    /** 打开/关掉某位家人的节日上坟：两集合互斥更新。 */
    suspend fun setTombMournerOn(personId: String, on: Boolean)

    /** 回家看看·节前提醒开关（春节/中秋/国庆/成员生日前 7 天），默认开启。 */
    val homeVisitHolidayNudge: Flow<Boolean>
    suspend fun setHomeVisitHolidayNudge(enabled: Boolean)

    /**
     * 长辈模式：只看家人、打电话和最近的日子，字号放大，不能改资料。默认关。
     * 本机偏好，**不进备份**（避免在别的手机恢复时意外进入长辈模式）；
     * 接口提供默认实现，测试假类无需逐个补。
     */
    val elderMode: Flow<Boolean> get() = kotlinx.coroutines.flow.flowOf(false)
    suspend fun setElderMode(enabled: Boolean) {}

    /** 是否已申请过通知权限（用于“先说明用途再申请”的引导）。 */
    val notificationPermissionRequested: Flow<Boolean>
    suspend fun setNotificationPermissionRequested(requested: Boolean)

    /** 外观模式，默认浅色（温馨暖色）。 */
    val themeMode: Flow<ThemeMode>
    suspend fun setThemeMode(mode: ThemeMode)

    /**
     * 主题风格：经典 / 家书，默认家书（2.22 改版起新装与升级用户都见家书）。
     * 与 [themeMode] 相互独立——风格定视觉语言，模式管深浅明暗。
     * 本机偏好，不进备份；接口提供默认实现，测试假类无需逐个补。
     */
    val themeStyle: Flow<io.github.xiaohaoz1.jiarenxia.ui.theme.JrxStyle> get() =
        kotlinx.coroutines.flow.flowOf(io.github.xiaohaoz1.jiarenxia.ui.theme.JrxStyle.JIASHU)
    suspend fun setThemeStyle(style: io.github.xiaohaoz1.jiarenxia.ui.theme.JrxStyle) {}

    /**
     * 桌面插件配色：跟随系统 / 浅色 / 深色，默认跟随系统。
     * 与 [themeMode] 相互独立（系统深色时可以只要插件保持浅色）。
     * 本机偏好，不进备份；接口提供默认实现，测试假类无需逐个补。
     */
    val widgetThemeMode: Flow<WidgetThemeMode> get() =
        kotlinx.coroutines.flow.flowOf(WidgetThemeMode.SYSTEM)
    suspend fun setWidgetThemeMode(mode: WidgetThemeMode) {}

    /**
     * 应用内字号系数（叠加在系统字号之上），默认 1.0，
     * 在 [MIN_FONT_SCALE_FACTOR]–[MAX_FONT_SCALE_FACTOR] 内连续可调。
     */
    val fontScaleFactor: Flow<Float>
    suspend fun setFontScaleFactor(factor: Float)

    /**
     * 上次成功导出备份的时刻（epoch 毫秒），从未备份过为 null。
     * 本机记录，不进备份文件；恢复备份不改它。
     */
    val lastBackupAt: Flow<Long?>
    suspend fun setLastBackupAt(atMillis: Long)

    /**
     * “测试工具”（快速存档/读档）入口开关：正式版默认隐藏，
     * 在“关于家人侠”的版本号上连点 7 次切换；debug 构建恒显示。
     * 本机偏好，不进备份。接口提供默认实现，测试假类无需逐个补。
     */
    val testToolsEnabled: Flow<Boolean> get() = kotlinx.coroutines.flow.flowOf(false)
    suspend fun setTestToolsEnabled(enabled: Boolean) {}

    /** 关系图“关系词”开关：每条关系线旁标注父子/夫妻/兄弟等，默认关闭。 */
    val edgeLabelsEnabled: Flow<Boolean> get() = kotlinx.coroutines.flow.flowOf(false)
    suspend fun setEdgeLabelsEnabled(enabled: Boolean) {}

    /**
     * 新手引导（首次启动的四页轮播）是否已看完：默认未看。
     * 只在新用户路径（启动页 → 无“我” → 引导）自动弹出；跳过与“开始使用”都记为已看。
     * 我的页“新手引导”可随时重看。本机偏好，不进备份。
     * 接口默认实现返回“已看”，测试假类不会意外触发引导，无需逐个补。
     */
    val introSeen: Flow<Boolean> get() = kotlinx.coroutines.flow.flowOf(true)
    suspend fun setIntroSeen(seen: Boolean) {}

    /**
     * 婚礼祝词（碰一碰婚礼模式左右两词，“左|右”），默认“喜结|连理”。
     * 碰一碰时随 HELLO 带给对方，两端不一致以读卡端为准。
     * 本机偏好，不进备份；接口提供默认实现，测试假类无需逐个补。
     */
    val weddingWords: Flow<String> get() =
        kotlinx.coroutines.flow.flowOf(WeddingWords.join(WeddingWords.DEFAULT))
    suspend fun setWeddingWords(raw: String) {}

    /**
     * 「联网检查更新」开关：默认关闭，关闭时 App 完全不联网（INTERNET
     * 权限虽随包声明，但所有联网代码都受本开关门控）。开启即表示用户
     * 同意联网——仅用于查询官网版本信息与下载安装包，可随时关闭。
     * 本机偏好，不进备份。
     */
    val updateCheckEnabled: Flow<Boolean> get() = kotlinx.coroutines.flow.flowOf(false)
    suspend fun setUpdateCheckEnabled(enabled: Boolean) {}

    /**
     * 家事页提醒引导条（「生日、忌日、上坟…到点都会提醒你」）：true = 已看过。
     * 进过提醒设置页或点「知道了」置 true。本机偏好，不进备份。
     * 接口默认 true（视为已看过）——测试与截图默认不显示引导条。
     */
    val reminderGuideSeen: Flow<Boolean> get() = kotlinx.coroutines.flow.flowOf(true)
    suspend fun setReminderGuideSeen(seen: Boolean) {}

    /** 上次执行更新检查的时刻（毫秒），0 = 从未查过；自动检查按此节流。 */
    val updateLastCheckAt: Flow<Long> get() = kotlinx.coroutines.flow.flowOf(0L)
    suspend fun setUpdateLastCheckAt(at: Long) {}

    /** 最近一次检查发现的最新版本号（versionCode）；0 = 没有更新的版本。 */
    val updateKnownCode: Flow<Int> get() = kotlinx.coroutines.flow.flowOf(0)
    suspend fun setUpdateKnownCode(code: Int) {}

    /** 与 [updateKnownCode] 对应的版本名与更新说明。 */
    val updateKnownName: Flow<String> get() = kotlinx.coroutines.flow.flowOf("")
    suspend fun setUpdateKnownName(name: String) {}
    val updateKnownNotes: Flow<String> get() = kotlinx.coroutines.flow.flowOf("")
    suspend fun setUpdateKnownNotes(notes: String) {}

    /**
     * 启动更新提醒里点了「不再提示」的版本（versionCode）；0 = 未跳过任何版本。
     * 只压这一个版本的提醒：之后出现更高的 versionCode 仍会再次弹窗。
     */
    val updateSkippedCode: Flow<Int> get() = kotlinx.coroutines.flow.flowOf(0)
    suspend fun setUpdateSkippedCode(code: Int) {}

    /** “我的”页「守护家人侠」推荐卡是否已被“不再显示”（本机设置，不进备份）。 */
    val guardianPromoDismissed: Flow<Boolean>
        get() = kotlinx.coroutines.flow.flowOf(false)
    suspend fun setGuardianPromoDismissed(dismissed: Boolean) {}

    /**
     * 家庭首页「常用家人」置顶列表（有序 personId）。
     * 本机显示偏好，不进备份、家人共享与快速存档；接口默认实现返回空列表，
     * 测试假类无需逐个补。
     */
    val familyFavoriteIds: Flow<List<String>> get() = kotlinx.coroutines.flow.flowOf(emptyList())
    suspend fun setFamilyFavoriteIds(ids: List<String>) {}

    /** 把一位家人加入常用（已在列表时移到末尾；调用方负责只传健在且非本人）。 */
    suspend fun addFamilyFavorite(personId: String) {
        val current = familyFavoriteIds.first()
        setFamilyFavoriteIds(current.filter { it != personId } + personId)
    }

    /** 取消常用。 */
    suspend fun removeFamilyFavorite(personId: String) {
        setFamilyFavoriteIds(familyFavoriteIds.first().filter { it != personId })
    }

    /**
     * 调整常用家人的位置：[delta] 为 -1 上移、+1 下移，越界时保持不动。
     * 首页与管理页共用同一持久化顺序。
     */
    suspend fun moveFamilyFavorite(personId: String, delta: Int) {
        val list = familyFavoriteIds.first().toMutableList()
        val from = list.indexOf(personId)
        if (from < 0) return
        val to = (from + delta).coerceIn(0, list.lastIndex)
        if (to == from) return
        val id = list.removeAt(from)
        list.add(to, id)
        setFamilyFavoriteIds(list)
    }

    /**
     * 家庭首页各分组的折叠覆盖（key → 是否展开）。只记录用户主动切换过的分组，
     * 未记录的分组继续按健在家人数走默认策略。本机显示偏好，不进备份/共享。
     */
    val familyGroupExpandedOverrides: Flow<Map<String, Boolean>>
        get() = kotlinx.coroutines.flow.flowOf(emptyMap())
    suspend fun setFamilyGroupExpanded(groupKey: String, expanded: Boolean) {}

    /** 30 人以上家庭是否已点击「查看全部至亲」；本机显示偏好，不进备份/共享。 */
    val familyCoreShowAll: Flow<Boolean> get() = kotlinx.coroutines.flow.flowOf(false)
    suspend fun setFamilyCoreShowAll(showAll: Boolean) {}

    /**
     * 主动关怀总开关（本机偏好，不进备份/共享），默认开启。
     * 关闭只影响应用内关怀建议，不影响用户配置的定期联系提醒。
     */
    val careEnabled: Flow<Boolean> get() = kotlinx.coroutines.flow.flowOf(true)
    suspend fun setCareEnabled(enabled: Boolean) {}

    /**
     * 明确选择「不提醒」的家人 id（本机偏好，不进备份/共享）。
     * 与定期提醒周期互斥；不进入主动关怀，也不出现在催促性待联系建议里。
     */
    val careExcludedPersonIds: Flow<Set<String>>
        get() = kotlinx.coroutines.flow.flowOf(emptySet())
    suspend fun setCareExcluded(personId: String, excluded: Boolean) {}

    /**
     * 逐人暂缓主动关怀：personId → 恢复显示的起始本地 epochDay
     * （当天 epochDay 小于该值时不展示）。仅作用于对应人物。
     */
    val careDeferredUntil: Flow<Map<String, Long>>
        get() = kotlinx.coroutines.flow.flowOf(emptyMap())
    suspend fun deferCare(personId: String, untilEpochDay: Long) {}
    suspend fun clearCareDefer(personId: String) {}
    /** 清理该人物相关的全部关怀偏好（删除人物/切换为定期提醒时）。 */
    suspend fun clearCarePreferences(personId: String) {}
    /** 清理已不在名册中的偏好（备份恢复、共享导入或历史残留）。 */
    suspend fun pruneCarePreferences(validPersonIds: Set<String>) {}

    /**
     * 家事页上次选择的视图："timeline"（默认）或 "calendar"。
     * 本机偏好，不进备份；接口提供默认实现，测试假类无需逐个补。
     */
    val affairsViewMode: Flow<String> get() = kotlinx.coroutines.flow.flowOf("timeline")
    suspend fun setAffairsViewMode(mode: String) {}

    /** 家庭日历是否显示历史联系记录（默认显示；本机偏好，不进备份）。 */
    val calendarShowContactHistory: Flow<Boolean>
        get() = kotlinx.coroutines.flow.flowOf(true)
    suspend fun setCalendarShowContactHistory(show: Boolean) {}

    suspend fun clear()
}

/**
 * 常用家人置顶列表的本地编码：personId 按顺序用换行分隔。
 * personId 由 UUID 生成，不含换行；解码时去空白、去空项并去重。
 */
internal fun encodeFamilyFavoriteIds(ids: List<String>): String =
    ids.map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString("\n")

/** 解码 [encodeFamilyFavoriteIds]；缺失或空白返回空列表。 */
internal fun decodeFamilyFavoriteIds(raw: String?): List<String> =
    raw?.split('\n')?.map { it.trim() }?.filter { it.isNotEmpty() }?.distinct().orEmpty()

/** 分组折叠覆盖编码：每个条目为 `groupKey=1`（展开）或 `groupKey=0`（折叠）。 */
internal fun encodeFamilyGroupExpandedOverrides(map: Map<String, Boolean>): Set<String> =
    map.entries.mapTo(HashSet()) { (key, expanded) ->
        key + "=" + if (expanded) "1" else "0"
    }

/** 解码分组折叠覆盖；忽略格式不合法的条目。 */
internal fun decodeFamilyGroupExpandedOverrides(raw: Set<String>?): Map<String, Boolean> {
    if (raw == null) return emptyMap()
    val out = LinkedHashMap<String, Boolean>()
    raw.forEach { entry ->
        val idx = entry.lastIndexOf('=')
        if (idx <= 0) return@forEach
        val key = entry.substring(0, idx)
        val value = when (entry.substring(idx + 1)) {
            "1" -> true
            "0" -> false
            else -> null
        }
        if (value != null) out[key] = value
    }
    return out
}

/** 外观模式：浅色 / 深色 / 跟随系统。默认浅色。 */
enum class ThemeMode { LIGHT, DARK, SYSTEM }

/** 桌面插件配色：跟随系统 / 浅色 / 深色。默认跟随系统。 */
enum class WidgetThemeMode { SYSTEM, LIGHT, DARK }

/** 应用内字号可调范围（相对系统字号的系数）。 */
const val MIN_FONT_SCALE_FACTOR = 0.85f
const val MAX_FONT_SCALE_FACTOR = 1.6f

/** 旧档位名→系数：兼容旧设置值与旧备份文件（备份里字号是字符串）。 */
fun legacyFontScaleFactor(name: String): Float? = when (name) {
    "STANDARD" -> 1.0f
    "LARGE" -> 1.15f
    "EXTRA_LARGE" -> 1.3f
    else -> null
}

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>
) : SettingsRepository {

    private val keyRemindersEnabled = booleanPreferencesKey("reminders_enabled")
    private val keyTaskReminders = booleanPreferencesKey("task_reminders_enabled")
    private val keyLastRunDay = longPreferencesKey("last_reminder_run_epoch_day")
    private val keyNotifiedKeys = stringSetPreferencesKey("reminder_notified_keys")
    private val keyReminderMinute = intPreferencesKey("reminder_minute_of_day")
    private val keyTaskReminderMinute = intPreferencesKey("task_reminder_minute_of_day")
    private val keyContactReminderMinute = intPreferencesKey("contact_reminder_minute_of_day")
    private val keyMedReminders = booleanPreferencesKey("med_reminders_enabled")
    private val keyMedReminderMinute = intPreferencesKey("med_reminder_minute_of_day")
    private val keyMedOnTime = booleanPreferencesKey("med_on_time_enabled")
    private val keyTombReminders = booleanPreferencesKey("tomb_reminders_enabled")
    private val keyTombReminderMinute = intPreferencesKey("tomb_reminder_minute_of_day")
    private val keyTombDays = stringSetPreferencesKey("tomb_days")
    private val keyTombZhongyuanDay = intPreferencesKey("tomb_zhongyuan_day")
    private val keyTombExcluded = stringSetPreferencesKey("tomb_excluded_person_ids")
    private val keyTombIncluded = stringSetPreferencesKey("tomb_included_person_ids")
    private val keyHomeVisitNudge = booleanPreferencesKey("home_visit_holiday_nudge")
    private val keyElderMode = booleanPreferencesKey("elder_mode")
    private val keyNotifRequested = booleanPreferencesKey("notification_permission_requested")
    private val keyThemeMode = stringPreferencesKey("theme_mode")
    private val keyThemeStyle = stringPreferencesKey("theme_style")
    private val keyWidgetThemeMode = stringPreferencesKey("widget_theme_mode")
    private val keyFontScaleFactor = floatPreferencesKey("font_scale_factor")
    private val keyFontScale = stringPreferencesKey("font_scale_level") // 旧键：档位名
    private val keyContactReminders = booleanPreferencesKey("contact_reminders_enabled")
    private val keyLastBackupAt = longPreferencesKey("last_backup_at")
    private val keyTestTools = booleanPreferencesKey("test_tools_enabled")
    private val keyEdgeLabels = booleanPreferencesKey("edge_labels_enabled")
    private val keyIntroSeen = booleanPreferencesKey("intro_seen")
    private val keyWeddingWords = stringPreferencesKey("wedding_words")
    private val keyUpdateCheckEnabled = booleanPreferencesKey("update_check_enabled")
    private val keyUpdateLastCheckAt = longPreferencesKey("update_last_check_at")
    private val keyUpdateKnownCode = intPreferencesKey("update_known_code")
    private val keyUpdateKnownName = stringPreferencesKey("update_known_name")
    private val keyUpdateKnownNotes = stringPreferencesKey("update_known_notes")
    private val keyUpdateSkippedCode = intPreferencesKey("update_skipped_code")
    private val keyReminderGuideSeen = booleanPreferencesKey("reminder_guide_seen")
    private val keyGuardianPromoDismissed =
        booleanPreferencesKey("guardian_promo_dismissed")
    private val keyFamilyFavoriteIds = stringPreferencesKey("family_favorite_ids")
    private val keyFamilyGroupExpandedOverrides =
        stringSetPreferencesKey("family_group_expanded_overrides")
    private val keyFamilyCoreShowAll = booleanPreferencesKey("family_core_show_all")
    private val keyCareEnabled = booleanPreferencesKey("care_enabled")
    private val keyCareExcluded = stringSetPreferencesKey("care_excluded_person_ids")
    private val keyCareDeferred = stringSetPreferencesKey("care_deferred_until")
    private val keyAffairsViewMode = stringPreferencesKey("affairs_view_mode")
    private val keyCalendarShowContactHistory =
        booleanPreferencesKey("calendar_show_contact_history")

    override val remindersEnabled: Flow<Boolean> =
        dataStore.data.map { it[keyRemindersEnabled] ?: true }

    override suspend fun setRemindersEnabled(enabled: Boolean) {
        dataStore.edit { it[keyRemindersEnabled] = enabled }
    }

    override val taskRemindersEnabled: Flow<Boolean> =
        dataStore.data.map { it[keyTaskReminders] ?: true }

    override suspend fun setTaskRemindersEnabled(enabled: Boolean) {
        dataStore.edit { it[keyTaskReminders] = enabled }
    }

    override val contactRemindersEnabled: Flow<Boolean> =
        dataStore.data.map { it[keyContactReminders] ?: true }

    override suspend fun setContactRemindersEnabled(enabled: Boolean) {
        dataStore.edit { it[keyContactReminders] = enabled }
    }

    override suspend fun getReminderRunState(): Pair<Long, Set<String>>? {
        val p = dataStore.data.first()
        val day = p[keyLastRunDay] ?: return null
        return day to (p[keyNotifiedKeys] ?: emptySet())
    }

    override suspend fun setReminderRunState(epochDay: Long, notifiedKeys: Set<String>) {
        dataStore.edit {
            it[keyLastRunDay] = epochDay
            it[keyNotifiedKeys] = notifiedKeys
        }
    }

    override suspend fun clearReminderRunState() {
        dataStore.edit {
            it.remove(keyLastRunDay)
            it.remove(keyNotifiedKeys)
        }
    }

    override val reminderMinuteOfDay: Flow<Int> =
        dataStore.data.map {
            // 默认 09:00（与 ReminderTiming.DEFAULT_MINUTE_OF_DAY 一致）
            (it[keyReminderMinute] ?: 9 * 60).coerceIn(0, 1439)
        }
            .distinctUntilChanged()

    override suspend fun setReminderMinuteOfDay(minute: Int) {
        dataStore.edit { it[keyReminderMinute] = minute.coerceIn(0, 1439) }
    }

    override val taskReminderMinuteOfDay: Flow<Int> =
        dataStore.data.map { (it[keyTaskReminderMinute] ?: 9 * 60).coerceIn(0, 1439) }
            .distinctUntilChanged()

    override suspend fun setTaskReminderMinuteOfDay(minute: Int) {
        dataStore.edit { it[keyTaskReminderMinute] = minute.coerceIn(0, 1439) }
    }

    override val contactReminderMinuteOfDay: Flow<Int> =
        dataStore.data.map { (it[keyContactReminderMinute] ?: 9 * 60).coerceIn(0, 1439) }
            .distinctUntilChanged()

    override suspend fun setContactReminderMinuteOfDay(minute: Int) {
        dataStore.edit { it[keyContactReminderMinute] = minute.coerceIn(0, 1439) }
    }

    override val medRemindersEnabled: Flow<Boolean> =
        dataStore.data.map { it[keyMedReminders] ?: true }

    override suspend fun setMedRemindersEnabled(enabled: Boolean) {
        dataStore.edit { it[keyMedReminders] = enabled }
    }

    override val medReminderMinuteOfDay: Flow<Int> =
        dataStore.data.map { (it[keyMedReminderMinute] ?: 9 * 60).coerceIn(0, 1439) }
            .distinctUntilChanged()

    override suspend fun setMedReminderMinuteOfDay(minute: Int) {
        dataStore.edit { it[keyMedReminderMinute] = minute.coerceIn(0, 1439) }
    }

    override val medOnTimeEnabled: Flow<Boolean> =
        dataStore.data.map { it[keyMedOnTime] ?: true }

    override suspend fun setMedOnTimeEnabled(enabled: Boolean) {
        dataStore.edit { it[keyMedOnTime] = enabled }
    }

    override val tombRemindersEnabled: Flow<Boolean> =
        dataStore.data.map { it[keyTombReminders] ?: true }

    override suspend fun setTombRemindersEnabled(enabled: Boolean) {
        dataStore.edit { it[keyTombReminders] = enabled }
    }

    override val tombReminderMinuteOfDay: Flow<Int> =
        dataStore.data.map { (it[keyTombReminderMinute] ?: 9 * 60).coerceIn(0, 1439) }
            .distinctUntilChanged()

    override suspend fun setTombReminderMinuteOfDay(minute: Int) {
        dataStore.edit { it[keyTombReminderMinute] = minute.coerceIn(0, 1439) }
    }

    override val tombDays: Flow<Set<TombDay>> =
        dataStore.data.map { p ->
            // 键缺失 → 默认日子；键存在（含空集）→ 按存储值解析，未知枚举名丢弃
            p[keyTombDays]?.mapNotNull { name ->
                TombDay.entries.firstOrNull { it.name == name }
            }?.toSet() ?: TombPrefs.DEFAULT_DAYS
        }.distinctUntilChanged()

    override suspend fun setTombDays(days: Set<TombDay>) {
        dataStore.edit { it[keyTombDays] = days.mapTo(HashSet()) { d -> d.name } }
    }

    override val tombZhongyuanDay: Flow<Int> =
        dataStore.data.map { p -> if (p[keyTombZhongyuanDay] == 14) 14 else 15 }
            .distinctUntilChanged()

    override suspend fun setTombZhongyuanDay(day: Int) {
        dataStore.edit { it[keyTombZhongyuanDay] = if (day == 14) 14 else 15 }
    }

    override val tombExcludedPersonIds: Flow<Set<String>> =
        dataStore.data.map { it[keyTombExcluded] ?: emptySet() }.distinctUntilChanged()

    override suspend fun setTombExcludedPersonIds(ids: Set<String>) {
        dataStore.edit { it[keyTombExcluded] = ids }
    }

    override val tombIncludedPersonIds: Flow<Set<String>> =
        dataStore.data.map { it[keyTombIncluded] ?: emptySet() }.distinctUntilChanged()

    override suspend fun setTombIncludedPersonIds(ids: Set<String>) {
        dataStore.edit { it[keyTombIncluded] = ids }
    }

    override suspend fun setTombMournerOn(personId: String, on: Boolean) {
        dataStore.edit { p ->
            if (on) {
                p[keyTombIncluded] = (p[keyTombIncluded] ?: emptySet()) + personId
                p[keyTombExcluded] = (p[keyTombExcluded] ?: emptySet()) - personId
            } else {
                p[keyTombExcluded] = (p[keyTombExcluded] ?: emptySet()) + personId
                p[keyTombIncluded] = (p[keyTombIncluded] ?: emptySet()) - personId
            }
        }
    }

    override val homeVisitHolidayNudge: Flow<Boolean> =
        dataStore.data.map { it[keyHomeVisitNudge] ?: true }

    override suspend fun setHomeVisitHolidayNudge(enabled: Boolean) {
        dataStore.edit { it[keyHomeVisitNudge] = enabled }
    }

    override val elderMode: Flow<Boolean> =
        dataStore.data.map { it[keyElderMode] ?: false }

    override suspend fun setElderMode(enabled: Boolean) {
        dataStore.edit { it[keyElderMode] = enabled }
    }

    override val notificationPermissionRequested: Flow<Boolean> =
        dataStore.data.map { it[keyNotifRequested] ?: false }

    override suspend fun setNotificationPermissionRequested(requested: Boolean) {
        dataStore.edit { it[keyNotifRequested] = requested }
    }

    override val fontScaleFactor: Flow<Float> =
        dataStore.data.map {
            it[keyFontScaleFactor]
                ?: it[keyFontScale]?.let(::legacyFontScaleFactor)
                ?: 1.0f
        }

    override suspend fun setFontScaleFactor(factor: Float) {
        dataStore.edit {
            it[keyFontScaleFactor] =
                factor.coerceIn(MIN_FONT_SCALE_FACTOR, MAX_FONT_SCALE_FACTOR)
            it.remove(keyFontScale)
        }
    }

    override val themeMode: Flow<ThemeMode> =
        dataStore.data.map {
            it[keyThemeMode]?.let { v -> runCatching { ThemeMode.valueOf(v) }.getOrNull() }
                ?: ThemeMode.LIGHT
        }

    override suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[keyThemeMode] = mode.name }
    }

    override val themeStyle: Flow<io.github.xiaohaoz1.jiarenxia.ui.theme.JrxStyle> =
        dataStore.data.map {
            it[keyThemeStyle]?.let { v ->
                runCatching {
                    io.github.xiaohaoz1.jiarenxia.ui.theme.JrxStyle.valueOf(v)
                }.getOrNull()
            } ?: io.github.xiaohaoz1.jiarenxia.ui.theme.JrxStyle.JIASHU
        }.distinctUntilChanged()

    override suspend fun setThemeStyle(style: io.github.xiaohaoz1.jiarenxia.ui.theme.JrxStyle) {
        dataStore.edit { it[keyThemeStyle] = style.name }
    }

    override val widgetThemeMode: Flow<WidgetThemeMode> =
        dataStore.data.map {
            it[keyWidgetThemeMode]?.let { v ->
                runCatching { WidgetThemeMode.valueOf(v) }.getOrNull()
            } ?: WidgetThemeMode.SYSTEM
        }.distinctUntilChanged()

    override suspend fun setWidgetThemeMode(mode: WidgetThemeMode) {
        dataStore.edit { it[keyWidgetThemeMode] = mode.name }
    }

    override val lastBackupAt: Flow<Long?> =
        dataStore.data.map { it[keyLastBackupAt] }.distinctUntilChanged()

    override suspend fun setLastBackupAt(atMillis: Long) {
        dataStore.edit { it[keyLastBackupAt] = atMillis }
    }

    override val testToolsEnabled: Flow<Boolean> =
        dataStore.data.map { it[keyTestTools] ?: false }.distinctUntilChanged()

    override suspend fun setTestToolsEnabled(enabled: Boolean) {
        dataStore.edit { it[keyTestTools] = enabled }
    }

    // 图谱视觉改版：关系词默认关闭（线上不堆“父子/夫妻”文字），
    // 需要时经关系图更多菜单开启
    override val edgeLabelsEnabled: Flow<Boolean> =
        dataStore.data.map { it[keyEdgeLabels] ?: false }.distinctUntilChanged()

    override suspend fun setEdgeLabelsEnabled(enabled: Boolean) {
        dataStore.edit { it[keyEdgeLabels] = enabled }
    }

    override val introSeen: Flow<Boolean> =
        dataStore.data.map { it[keyIntroSeen] ?: false }

    override suspend fun setIntroSeen(seen: Boolean) {
        dataStore.edit { it[keyIntroSeen] = seen }
    }

    override val weddingWords: Flow<String> =
        dataStore.data.map {
            it[keyWeddingWords] ?: WeddingWords.join(WeddingWords.DEFAULT)
        }.distinctUntilChanged()

    override suspend fun setWeddingWords(raw: String) {
        // 落库前归一化：非法输入回落默认，保证上屏两词非空
        dataStore.edit {
            it[keyWeddingWords] = WeddingWords.join(WeddingWords.split(raw))
        }
    }

    override val updateCheckEnabled: Flow<Boolean> =
        // 测试版/演示版默认开启联网检查更新（内部渠道，靠它推新包）；正式版默认关。
        dataStore.data.map {
            it[keyUpdateCheckEnabled] ?: (UpdateChecker.channelOf(BuildConfig.APPLICATION_ID) != "release")
        }.distinctUntilChanged()

    override suspend fun setUpdateCheckEnabled(enabled: Boolean) {
        dataStore.edit { it[keyUpdateCheckEnabled] = enabled }
    }

    override val reminderGuideSeen: Flow<Boolean> =
        dataStore.data.map { it[keyReminderGuideSeen] ?: false }.distinctUntilChanged()

    override suspend fun setReminderGuideSeen(seen: Boolean) {
        dataStore.edit { it[keyReminderGuideSeen] = seen }
    }

    override val updateLastCheckAt: Flow<Long> =
        dataStore.data.map { it[keyUpdateLastCheckAt] ?: 0L }

    override suspend fun setUpdateLastCheckAt(at: Long) {
        dataStore.edit { it[keyUpdateLastCheckAt] = at }
    }

    override val updateKnownCode: Flow<Int> =
        dataStore.data.map { it[keyUpdateKnownCode] ?: 0 }

    override suspend fun setUpdateKnownCode(code: Int) {
        dataStore.edit { it[keyUpdateKnownCode] = code }
    }

    override val updateKnownName: Flow<String> =
        dataStore.data.map { it[keyUpdateKnownName] ?: "" }

    override suspend fun setUpdateKnownName(name: String) {
        dataStore.edit { it[keyUpdateKnownName] = name }
    }

    override val updateKnownNotes: Flow<String> =
        dataStore.data.map { it[keyUpdateKnownNotes] ?: "" }

    override suspend fun setUpdateKnownNotes(notes: String) {
        dataStore.edit { it[keyUpdateKnownNotes] = notes }
    }

    override val updateSkippedCode: Flow<Int> =
        dataStore.data.map { it[keyUpdateSkippedCode] ?: 0 }

    override suspend fun setUpdateSkippedCode(code: Int) {
        dataStore.edit { it[keyUpdateSkippedCode] = code }
    }

    override val guardianPromoDismissed: Flow<Boolean> =
        dataStore.data.map { it[keyGuardianPromoDismissed] ?: false }
            .distinctUntilChanged()

    override suspend fun setGuardianPromoDismissed(dismissed: Boolean) {
        dataStore.edit { it[keyGuardianPromoDismissed] = dismissed }
    }

    override val familyFavoriteIds: Flow<List<String>> =
        dataStore.data.map { p -> decodeFamilyFavoriteIds(p[keyFamilyFavoriteIds]) }
            .distinctUntilChanged()

    override suspend fun setFamilyFavoriteIds(ids: List<String>) {
        val encoded = encodeFamilyFavoriteIds(ids)
        dataStore.edit { p ->
            if (encoded.isEmpty()) p.remove(keyFamilyFavoriteIds)
            else p[keyFamilyFavoriteIds] = encoded
        }
    }

    override suspend fun addFamilyFavorite(personId: String) {
        val id = personId.trim()
        if (id.isEmpty()) return
        dataStore.edit { p ->
            val current = decodeFamilyFavoriteIds(p[keyFamilyFavoriteIds])
                .filter { it != id } + id
            p[keyFamilyFavoriteIds] = encodeFamilyFavoriteIds(current)
        }
    }

    override suspend fun removeFamilyFavorite(personId: String) {
        dataStore.edit { p ->
            val current = decodeFamilyFavoriteIds(p[keyFamilyFavoriteIds])
                .filter { it != personId }
            if (current.isEmpty()) p.remove(keyFamilyFavoriteIds)
            else p[keyFamilyFavoriteIds] = encodeFamilyFavoriteIds(current)
        }
    }

    override suspend fun moveFamilyFavorite(personId: String, delta: Int) {
        if (delta == 0) return
        dataStore.edit { p ->
            val list = decodeFamilyFavoriteIds(p[keyFamilyFavoriteIds]).toMutableList()
            val from = list.indexOf(personId)
            if (from < 0) return@edit
            var to = from + delta
            // 大步移动时夹在首尾；上下移一步时等价于交换相邻项
            to = to.coerceIn(0, list.lastIndex)
            if (to == from) return@edit
            val id = list.removeAt(from)
            list.add(to, id)
            p[keyFamilyFavoriteIds] = encodeFamilyFavoriteIds(list)
        }
    }

    override val familyGroupExpandedOverrides: Flow<Map<String, Boolean>> =
        dataStore.data.map { p ->
            decodeFamilyGroupExpandedOverrides(p[keyFamilyGroupExpandedOverrides])
        }.distinctUntilChanged()

    override suspend fun setFamilyGroupExpanded(groupKey: String, expanded: Boolean) {
        if (groupKey.isBlank()) return
        dataStore.edit { p ->
            val current = p[keyFamilyGroupExpandedOverrides].orEmpty()
                .filterNot { it.substringBefore('=') == groupKey }.toSet()
            p[keyFamilyGroupExpandedOverrides] =
                current + (groupKey + "=" + if (expanded) "1" else "0")
        }
    }

    override val familyCoreShowAll: Flow<Boolean> =
        dataStore.data.map { p -> p[keyFamilyCoreShowAll] ?: false }
            .distinctUntilChanged()

    override suspend fun setFamilyCoreShowAll(showAll: Boolean) {
        dataStore.edit { it[keyFamilyCoreShowAll] = showAll }
    }
    override val careEnabled: Flow<Boolean> =
        dataStore.data.map { it[keyCareEnabled] ?: true }.distinctUntilChanged()

    override suspend fun setCareEnabled(enabled: Boolean) {
        dataStore.edit { it[keyCareEnabled] = enabled }
    }

    override val careExcludedPersonIds: Flow<Set<String>> =
        dataStore.data.map { it[keyCareExcluded] ?: emptySet() }.distinctUntilChanged()

    override suspend fun setCareExcluded(personId: String, excluded: Boolean) {
        dataStore.edit { p ->
            val cur = p[keyCareExcluded] ?: emptySet()
            p[keyCareExcluded] = if (excluded) cur + personId else cur - personId
        }
    }

    override val careDeferredUntil: Flow<Map<String, Long>> =
        dataStore.data.map { p ->
            (p[keyCareDeferred] ?: emptySet()).mapNotNull { entry ->
                val sep = entry.lastIndexOf('=')
                if (sep <= 0) return@mapNotNull null
                val day = entry.substring(sep + 1).toLongOrNull()
                    ?: return@mapNotNull null
                entry.substring(0, sep) to day
            }.toMap()
        }.distinctUntilChanged()

    override suspend fun deferCare(personId: String, untilEpochDay: Long) {
        dataStore.edit { p ->
            val cur = (p[keyCareDeferred] ?: emptySet()).filterNot {
                it.substringBefore('=') == personId
            }.toSet()
            p[keyCareDeferred] = cur + (personId + "=" + untilEpochDay)
        }
    }

    override suspend fun clearCareDefer(personId: String) {
        dataStore.edit { p ->
            val cur = p[keyCareDeferred] ?: return@edit
            p[keyCareDeferred] = cur.filterNot {
                it.substringBefore('=') == personId
            }.toSet()
        }
    }

    override suspend fun clearCarePreferences(personId: String) {
        dataStore.edit { p ->
            val excluded = p[keyCareExcluded]
            if (excluded != null) p[keyCareExcluded] = excluded - personId
            val deferred = p[keyCareDeferred]
            if (deferred != null) {
                p[keyCareDeferred] = deferred.filterNot {
                    it.substringBefore('=') == personId
                }.toSet()
            }
        }
    }

    override suspend fun pruneCarePreferences(validPersonIds: Set<String>) {
        dataStore.edit { p ->
            p[keyCareExcluded]?.let { excluded ->
                p[keyCareExcluded] = excluded.filterTo(HashSet()) { it in validPersonIds }
            }
            p[keyCareDeferred]?.let { deferred ->
                p[keyCareDeferred] = deferred.filterTo(HashSet()) {
                    it.substringBefore('=') in validPersonIds
                }
            }
        }
    }
    override val affairsViewMode: Flow<String> =
        dataStore.data.map {
            val raw = it[keyAffairsViewMode]
            if (raw == "calendar") "calendar" else "timeline"
        }.distinctUntilChanged()

    override suspend fun setAffairsViewMode(mode: String) {
        dataStore.edit {
            it[keyAffairsViewMode] = if (mode == "calendar") "calendar" else "timeline"
        }
    }

    override val calendarShowContactHistory: Flow<Boolean> =
        dataStore.data.map { it[keyCalendarShowContactHistory] ?: true }
            .distinctUntilChanged()

    override suspend fun setCalendarShowContactHistory(show: Boolean) {
        dataStore.edit { it[keyCalendarShowContactHistory] = show }
    }

    override suspend fun clear() {
        dataStore.edit { it.clear() }
    }
}
