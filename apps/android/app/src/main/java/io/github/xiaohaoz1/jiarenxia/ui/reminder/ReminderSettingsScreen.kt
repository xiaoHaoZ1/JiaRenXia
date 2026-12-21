package io.github.xiaohaoz1.jiarenxia.ui.reminder

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalFlorist
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.xiaohaoz1.jiarenxia.data.HomeIntervals
import io.github.xiaohaoz1.jiarenxia.data.HomeVisitRepository
import io.github.xiaohaoz1.jiarenxia.data.settings.SettingsRepository
import io.github.xiaohaoz1.jiarenxia.domain.HomeVisitSchedule
import io.github.xiaohaoz1.jiarenxia.domain.ObserveFamilyOverview
import io.github.xiaohaoz1.jiarenxia.domain.tomb.TombCalendar
import io.github.xiaohaoz1.jiarenxia.domain.tomb.TombDay
import io.github.xiaohaoz1.jiarenxia.reminder.ChannelAvailability
import io.github.xiaohaoz1.jiarenxia.reminder.NotificationCheckCategory
import io.github.xiaohaoz1.jiarenxia.reminder.NotificationCheckIssue
import io.github.xiaohaoz1.jiarenxia.reminder.NotificationCheckReader
import io.github.xiaohaoz1.jiarenxia.reminder.NotificationCheckSnapshot
import io.github.xiaohaoz1.jiarenxia.reminder.ReminderChannel
import io.github.xiaohaoz1.jiarenxia.reminder.ReminderTestNotificationSender
import io.github.xiaohaoz1.jiarenxia.reminder.ReminderTiming
import io.github.xiaohaoz1.jiarenxia.reminder.appNotificationSettingsIntent
import io.github.xiaohaoz1.jiarenxia.reminder.channelNotificationSettingsIntent
import io.github.xiaohaoz1.jiarenxia.reminder.evaluateCategoryNotification
import io.github.xiaohaoz1.jiarenxia.reminder.statusText
import io.github.xiaohaoz1.jiarenxia.reminder.testNotificationFeedback
import io.github.xiaohaoz1.jiarenxia.ui.common.rememberNotificationPermissionRequester
import io.github.xiaohaoz1.jiarenxia.ui.mine.RowDivider
import io.github.xiaohaoz1.jiarenxia.ui.mine.SettingsGroup
import io.github.xiaohaoz1.jiarenxia.ui.mine.SettingsHint
import io.github.xiaohaoz1.jiarenxia.ui.mine.SettingsNavRow
import io.github.xiaohaoz1.jiarenxia.ui.mine.SettingsScaffold
import io.github.xiaohaoz1.jiarenxia.ui.mine.SettingsSwitchRow
import io.github.xiaohaoz1.jiarenxia.ui.theme.JrxStyle
import io.github.xiaohaoz1.jiarenxia.ui.theme.LocalJrxColors
import io.github.xiaohaoz1.jiarenxia.ui.theme.LocalJrxStyle
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 通知检查页显示的系统总开关与各正式渠道状态。 */
data class NotificationCheckUi(
    val systemEnabled: Boolean = true,
    val channels: Map<ReminderChannel, ChannelAvailability> =
        ReminderChannel.entries.associateWith { ChannelAvailability.ENABLED }
)

/** 五类提醒的开关与每日时刻。 */
data class ReminderSettingsUi(
    val birthdayEnabled: Boolean = true,
    val taskEnabled: Boolean = true,
    val contactEnabled: Boolean = true,
    val tombEnabled: Boolean = true,
    val medEnabled: Boolean = true,
    /** 「按时吃提醒」子开关（用药提醒组内）。 */
    val medOnTimeEnabled: Boolean = true,
    val birthdayMinute: Int = ReminderTiming.DEFAULT_MINUTE_OF_DAY,
    val taskMinute: Int = ReminderTiming.DEFAULT_MINUTE_OF_DAY,
    val contactMinute: Int = ReminderTiming.DEFAULT_MINUTE_OF_DAY,
    val tombMinute: Int = ReminderTiming.DEFAULT_MINUTE_OF_DAY,
    val medMinute: Int = ReminderTiming.DEFAULT_MINUTE_OF_DAY,
    /** 「上坟的日子与家人」行副标题摘要（已开启日子 + 家人数）。 */
    val tombSummary: String = "未选择日子",
    /** 「回家看看」行副标题摘要（每个家 “家名 周期”，“；”连接；无家 “未设置”）。 */
    val homeSummary: String = "未设置",
    /** 通知检查：系统通知总状态与各正式渠道状态。 */
    val notificationCheck: NotificationCheckUi = NotificationCheckUi(),
    /** 最近一次发送测试通知后的反馈（未发送过为 null）。 */
    val testNotificationMessage: String? = null
)

/**
 * 提醒设置（家事页顶栏铃铛）。
 *
 * 2026-10-09 改版从「我的」搬到这里：用户想改「生日提醒几点」时想的是「提醒」，
 * 不是「我的 → 设置」。调度仍由 ReminderSync 随设置变化自行重排。
 */
@HiltViewModel
class ReminderSettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val observeOverview: ObserveFamilyOverview,
    private val homeVisitRepository: HomeVisitRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val refreshTick = MutableStateFlow(0)
    private val testMessage = MutableStateFlow<String?>(null)

    init {
        // 进过提醒设置页即算看过家事页的一次性引导条
        viewModelScope.launch { settings.setReminderGuideSeen(true) }
    }

    val ui: StateFlow<ReminderSettingsUi> = combine(
        settings.remindersEnabled,
        settings.taskRemindersEnabled,
        settings.contactRemindersEnabled,
        settings.reminderMinuteOfDay,
        settings.taskReminderMinuteOfDay
    ) { b, t, c, bm, tm ->
        ReminderSettingsUi(
            birthdayEnabled = b, taskEnabled = t, contactEnabled = c,
            birthdayMinute = bm, taskMinute = tm
        )
    }
        .combine(settings.contactReminderMinuteOfDay) { st, cm -> st.copy(contactMinute = cm) }
        .combine(settings.tombRemindersEnabled) { st, te -> st.copy(tombEnabled = te) }
        .combine(settings.tombReminderMinuteOfDay) { st, tm -> st.copy(tombMinute = tm) }
        .combine(settings.medRemindersEnabled) { st, me -> st.copy(medEnabled = me) }
        .combine(settings.medReminderMinuteOfDay) { st, mm -> st.copy(medMinute = mm) }
        .combine(settings.medOnTimeEnabled) { st, v -> st.copy(medOnTimeEnabled = v) }
        .combine(
            combine(settings.tombDays, observeOverview()) { days, ov ->
                days to TombCalendar.mourners(ov).size
            }
        ) { st, (days, count) ->
            st.copy(tombSummary = tombDaysSummary(days, count))
        }
        .combine(
            homeVisitRepository.observeHomes()
                .combine(observeOverview()) { plans, ov -> plans to ov }
        ) { st, (plans, ov) ->
            // 摘要：每个家 “家名 周期label”，无家 “未设置”
            val states = HomeVisitSchedule.homes(
                plans, ov, emptyList(), LocalDate.now()).associateBy { it.planId }
            val summary = plans.joinToString("；") { p ->
                (states[p.id]?.label ?: "这个家") + " " + HomeIntervals.label(p.intervalDays)
            }.ifEmpty { "未设置" }
            st.copy(homeSummary = summary)
        }
        .combine(refreshTick) { st, _ ->
            val snap = NotificationCheckReader.read(context)
            st.copy(
                notificationCheck = NotificationCheckUi(
                    systemEnabled = snap.systemEnabled,
                    channels = snap.channels
                )
            )
        }
        .combine(testMessage) { st, message ->
            st.copy(testNotificationMessage = message)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ReminderSettingsUi())

    /** 从系统设置返回或发送测试后重新读取系统通知与渠道状态。 */
    fun refreshNotificationStatus() {
        refreshTick.value += 1
    }

    /** 发送某类提醒的测试通知（正式渠道 + 固定示例文案）。 */
    fun sendTestNotification(category: NotificationCheckCategory) {
        val result = ReminderTestNotificationSender.send(context, category)
        testMessage.value = testNotificationFeedback(result)
        refreshNotificationStatus()
    }

    fun setBirthdayEnabled(on: Boolean) {
        viewModelScope.launch { settings.setRemindersEnabled(on) }
    }

    fun setTaskEnabled(on: Boolean) {
        viewModelScope.launch { settings.setTaskRemindersEnabled(on) }
    }

    fun setContactEnabled(on: Boolean) {
        viewModelScope.launch { settings.setContactRemindersEnabled(on) }
    }

    fun setBirthdayMinute(m: Int) {
        viewModelScope.launch { settings.setReminderMinuteOfDay(m) }
    }

    fun setTaskMinute(m: Int) {
        viewModelScope.launch { settings.setTaskReminderMinuteOfDay(m) }
    }

    fun setContactMinute(m: Int) {
        viewModelScope.launch { settings.setContactReminderMinuteOfDay(m) }
    }

    fun setTombEnabled(on: Boolean) {
        viewModelScope.launch { settings.setTombRemindersEnabled(on) }
    }

    fun setTombMinute(m: Int) {
        viewModelScope.launch { settings.setTombReminderMinuteOfDay(m) }
    }

    fun setMedEnabled(on: Boolean) {
        viewModelScope.launch { settings.setMedRemindersEnabled(on) }
    }

    fun setMedMinute(m: Int) {
        viewModelScope.launch { settings.setMedReminderMinuteOfDay(m) }
    }

    fun setMedOnTimeEnabled(on: Boolean) {
        viewModelScope.launch { settings.setMedOnTimeEnabled(on) }
    }
}

@Composable
fun ReminderSettingsScreen(
    onBack: () -> Unit,
    onOpenTombSettings: () -> Unit = {},
    onOpenHomeSettings: () -> Unit = {},
    viewModel: ReminderSettingsViewModel = hiltViewModel()
) {
    val st by viewModel.ui.collectAsStateWithLifecycle()
    val requester = rememberNotificationPermissionRequester()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    // 从系统通知/渠道设置返回后重新读取状态
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshNotificationStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    ReminderSettingsContent(
        state = st,
        onBack = onBack,
        onBirthdayEnabled = { on ->
            viewModel.setBirthdayEnabled(on)
            if (on) requester.request()
        },
        onTaskEnabled = viewModel::setTaskEnabled,
        onContactEnabled = viewModel::setContactEnabled,
        onTombEnabled = { on ->
            viewModel.setTombEnabled(on)
            if (on) requester.request()
        },
        onMedEnabled = { on ->
            viewModel.setMedEnabled(on)
            if (on) requester.request()
        },
        onMedOnTimeEnabled = { on ->
            viewModel.setMedOnTimeEnabled(on)
            if (on) requester.request()
        },
        onBirthdayMinute = viewModel::setBirthdayMinute,
        onTaskMinute = viewModel::setTaskMinute,
        onContactMinute = viewModel::setContactMinute,
        onTombMinute = viewModel::setTombMinute,
        onMedMinute = viewModel::setMedMinute,
        onOpenTombSettings = onOpenTombSettings,
        onOpenHomeSettings = onOpenHomeSettings,
        onOpenSystemNotificationSettings = {
            runCatching {
                context.startActivity(appNotificationSettingsIntent(context))
            }
        },
        onOpenChannelNotificationSettings = { channel ->
            runCatching {
                context.startActivity(
                    channelNotificationSettingsIntent(context, channel)
                )
            }
        },
        onSendTestNotification = viewModel::sendTestNotification
    )
}

@Composable
fun ReminderSettingsContent(
    state: ReminderSettingsUi,
    onBack: () -> Unit,
    onBirthdayEnabled: (Boolean) -> Unit = {},
    onTaskEnabled: (Boolean) -> Unit = {},
    onContactEnabled: (Boolean) -> Unit = {},
    onTombEnabled: (Boolean) -> Unit = {},
    onMedEnabled: (Boolean) -> Unit = {},
    onMedOnTimeEnabled: (Boolean) -> Unit = {},
    onBirthdayMinute: (Int) -> Unit = {},
    onTaskMinute: (Int) -> Unit = {},
    onContactMinute: (Int) -> Unit = {},
    onTombMinute: (Int) -> Unit = {},
    onMedMinute: (Int) -> Unit = {},
    onOpenTombSettings: () -> Unit = {},
    onOpenHomeSettings: () -> Unit = {},
    onOpenSystemNotificationSettings: () -> Unit = {},
    onOpenChannelNotificationSettings: (ReminderChannel) -> Unit = {},
    onSendTestNotification: (NotificationCheckCategory) -> Unit = {}
) {
    var timeTarget by remember { mutableStateOf<ReminderTimeTarget?>(null) }

    SettingsScaffold("提醒设置", onBack) {
        NotificationCheckSection(
            state = state,
            onOpenSystemNotificationSettings = onOpenSystemNotificationSettings,
            onOpenChannelNotificationSettings = onOpenChannelNotificationSettings,
            onBirthdayEnabled = onBirthdayEnabled,
            onTaskEnabled = onTaskEnabled,
            onContactEnabled = onContactEnabled,
            onSendTestNotification = onSendTestNotification
        )
        SettingsGroup("每天什么时候提醒") {
            SettingsSwitchRow(
                title = "生日与纪念日",
                icon = Icons.Rounded.NotificationsActive,
                checked = state.birthdayEnabled,
                onCheckedChange = onBirthdayEnabled,
                trailing = {
                    ReminderTimeText(state.birthdayEnabled, state.birthdayMinute) {
                        timeTarget = ReminderTimeTarget.BIRTHDAY
                    }
                }
            )
            RowDivider()
            SettingsSwitchRow(
                title = "家庭事项",
                icon = Icons.Rounded.EventAvailable,
                checked = state.taskEnabled,
                onCheckedChange = onTaskEnabled,
                trailing = {
                    ReminderTimeText(state.taskEnabled, state.taskMinute) {
                        timeTarget = ReminderTimeTarget.TASK
                    }
                }
            )
            RowDivider()
            SettingsSwitchRow(
                title = "联系家人",
                icon = Icons.Rounded.Call,
                checked = state.contactEnabled,
                onCheckedChange = onContactEnabled,
                trailing = {
                    ReminderTimeText(state.contactEnabled, state.contactMinute) {
                        timeTarget = ReminderTimeTarget.CONTACT
                    }
                }
            )
            RowDivider()
            SettingsSwitchRow(
                title = "上坟提醒",
                icon = Icons.Rounded.LocalFlorist,
                checked = state.tombEnabled,
                onCheckedChange = onTombEnabled,
                trailing = {
                    ReminderTimeText(state.tombEnabled, state.tombMinute) {
                        timeTarget = ReminderTimeTarget.TOMB
                    }
                }
            )
            RowDivider()
            SettingsSwitchRow(
                title = "用药提醒",
                subtitle = "我的疗程到期与续药",
                icon = Icons.Rounded.Medication,
                checked = state.medEnabled,
                onCheckedChange = onMedEnabled,
                trailing = {
                    ReminderTimeText(state.medEnabled, state.medMinute) {
                        timeTarget = ReminderTimeTarget.MED
                    }
                }
            )
            RowDivider()
            SettingsSwitchRow(
                title = "按时吃提醒",
                subtitle = "到点提醒吃药，只提醒我自己的药",
                checked = state.medOnTimeEnabled,
                onCheckedChange = onMedOnTimeEnabled,
                enabled = state.medEnabled
            )
        }
        SettingsHint("五类各管各的：关掉一类不影响其他四类。逾期的事项只置顶标红，不再反复发通知。")
        SettingsGroup("上坟提醒") {
            SettingsNavRow(
                icon = Icons.Rounded.LocalFlorist,
                title = "上坟的日子与家人",
                subtitle = state.tombSummary,
                onClick = onOpenTombSettings
            )
        }
        SettingsGroup("回家看看") {
            SettingsNavRow(
                icon = Icons.Rounded.Home,
                title = "回家看看",
                subtitle = state.homeSummary,
                onClick = onOpenHomeSettings
            )
        }
        Spacer(Modifier.height(16.dp))
    }

    timeTarget?.let { target ->
        val title = when (target) {
            ReminderTimeTarget.BIRTHDAY -> "生日与纪念日提醒"
            ReminderTimeTarget.TASK -> "家庭事项提醒"
            ReminderTimeTarget.CONTACT -> "联系提醒"
            ReminderTimeTarget.TOMB -> "上坟提醒"
            ReminderTimeTarget.MED -> "用药提醒"
        }
        val minute = when (target) {
            ReminderTimeTarget.BIRTHDAY -> state.birthdayMinute
            ReminderTimeTarget.TASK -> state.taskMinute
            ReminderTimeTarget.CONTACT -> state.contactMinute
            ReminderTimeTarget.TOMB -> state.tombMinute
            ReminderTimeTarget.MED -> state.medMinute
        }
        ReminderTimeDialog(
            title = title,
            initialMinuteOfDay = minute,
            onConfirm = {
                when (target) {
                    ReminderTimeTarget.BIRTHDAY -> onBirthdayMinute(it)
                    ReminderTimeTarget.TASK -> onTaskMinute(it)
                    ReminderTimeTarget.CONTACT -> onContactMinute(it)
                    ReminderTimeTarget.TOMB -> onTombMinute(it)
                    ReminderTimeTarget.MED -> onMedMinute(it)
                }
                timeTarget = null
            },
            onDismiss = { timeTarget = null }
        )
    }
}

/** 提醒设置顶部的「通知检查」与「发送测试通知」。 */
@Composable
private fun NotificationCheckSection(
    state: ReminderSettingsUi,
    onOpenSystemNotificationSettings: () -> Unit,
    onOpenChannelNotificationSettings: (ReminderChannel) -> Unit,
    onBirthdayEnabled: (Boolean) -> Unit,
    onTaskEnabled: (Boolean) -> Unit,
    onContactEnabled: (Boolean) -> Unit,
    onSendTestNotification: (NotificationCheckCategory) -> Unit
) {
    val jiashu = LocalJrxStyle.current == JrxStyle.JIASHU
    val check = state.notificationCheck
    val snapshot = NotificationCheckSnapshot(check.systemEnabled, check.channels)
    SettingsGroup("通知检查") {
        NotificationCheckRow(
            icon = if (check.systemEnabled) Icons.Rounded.NotificationsActive
            else Icons.Rounded.NotificationsOff,
            title = "系统通知",
            status = if (check.systemEnabled) "已开启"
            else "已关闭，所有提醒都收不到",
            statusColor = if (check.systemEnabled) LocalJrxColors.current.success
            else LocalJrxColors.current.warning,
            alert = !check.systemEnabled,
            actionLabel = if (check.systemEnabled) null else "去设置",
            onAction = onOpenSystemNotificationSettings
        )
        RowDivider()
        NotificationCheckCategory.entries.forEachIndexed { index, category ->
            val inAppEnabled = when (category) {
                NotificationCheckCategory.BIRTHDAY -> state.birthdayEnabled
                NotificationCheckCategory.TASK -> state.taskEnabled
                NotificationCheckCategory.CONTACT -> state.contactEnabled
            }
            val result = evaluateCategoryNotification(category, inAppEnabled, snapshot)
            val actionLabel = when (result.issue) {
                NotificationCheckIssue.APP_SWITCH_OFF -> "开启"
                NotificationCheckIssue.SYSTEM_OFF -> "去设置"
                NotificationCheckIssue.CHANNEL_OFF -> "去开启"
                NotificationCheckIssue.CHANNEL_NOT_CREATED,
                NotificationCheckIssue.NONE -> null
            }
            val onAction: (() -> Unit)? = when (result.issue) {
                NotificationCheckIssue.APP_SWITCH_OFF -> when (category) {
                    NotificationCheckCategory.BIRTHDAY -> { { onBirthdayEnabled(true) } }
                    NotificationCheckCategory.TASK -> { { onTaskEnabled(true) } }
                    NotificationCheckCategory.CONTACT -> { { onContactEnabled(true) } }
                }
                NotificationCheckIssue.SYSTEM_OFF -> onOpenSystemNotificationSettings
                NotificationCheckIssue.CHANNEL_OFF -> result.disabledChannels.firstOrNull()
                    ?.let { channel -> { onOpenChannelNotificationSettings(channel) } }
                NotificationCheckIssue.CHANNEL_NOT_CREATED,
                NotificationCheckIssue.NONE -> null
            }
            NotificationCheckRow(
                icon = categoryIcon(category),
                title = category.title,
                status = result.statusText(),
                statusColor = when (result.issue) {
                    NotificationCheckIssue.NONE -> LocalJrxColors.current.success
                    NotificationCheckIssue.CHANNEL_NOT_CREATED ->
                        MaterialTheme.colorScheme.onSurfaceVariant
                    else -> LocalJrxColors.current.warning
                },
                alert = result.issue == NotificationCheckIssue.APP_SWITCH_OFF ||
                    result.issue == NotificationCheckIssue.SYSTEM_OFF ||
                    result.issue == NotificationCheckIssue.CHANNEL_OFF,
                actionLabel = actionLabel,
                onAction = onAction
            )
            if (index != NotificationCheckCategory.entries.lastIndex) RowDivider()
        }
    }
    SettingsHint("App 内开关、系统通知总开关和每类对应渠道都开着，才会收到提醒。")
    SettingsGroup("发送测试通知") {
        NotificationCheckCategory.entries.forEachIndexed { index, category ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
                    .padding(vertical = if (jiashu) 6.dp else 4.dp)
            ) {
                Text(
                    category.title,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = { onSendTestNotification(category) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) { Text("发送测试") }
            }
            if (index != NotificationCheckCategory.entries.lastIndex) RowDivider()
        }
        state.testNotificationMessage?.let { message ->
            RowDivider()
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(vertical = if (jiashu) 10.dp else 6.dp)
            )
        }
    }
    SettingsHint(
        "测试会按该类正式通知渠道各发一条固定示例文案，不带家人资料；" +
            "只能验证当前通知渠道能否显示，不能保证后台到点调度。"
    )
}

@Composable
private fun NotificationCheckRow(
    icon: ImageVector,
    title: String,
    status: String,
    statusColor: Color,
    alert: Boolean,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val jiashu = LocalJrxStyle.current == JrxStyle.JIASHU
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
            .padding(vertical = if (jiashu) 14.dp else 4.dp)
    ) {
        if (!jiashu) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (alert) LocalJrxColors.current.warning
                else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(status, style = MaterialTheme.typography.bodySmall, color = statusColor)
        }
        if (actionLabel != null && onAction != null) {
            TextButton(
                onClick = onAction,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
            ) { Text(actionLabel) }
        }
    }
}

private fun categoryIcon(category: NotificationCheckCategory): ImageVector =
    when (category) {
        NotificationCheckCategory.BIRTHDAY -> Icons.Rounded.NotificationsActive
        NotificationCheckCategory.TASK -> Icons.Rounded.EventAvailable
        NotificationCheckCategory.CONTACT -> Icons.Rounded.Call
    }

/** 正在改时间的那一类提醒。 */
private enum class ReminderTimeTarget { BIRTHDAY, TASK, CONTACT, TOMB, MED }

/** 「上坟的日子与家人」行副标题：已开启日子短名（固定顺序）+ “ · N 位家人”。 */
internal fun tombDaysSummary(days: Set<TombDay>, personCount: Int): String {
    val names = TombDay.entries.mapNotNull { d ->
        TOMB_DAY_SHORT[d]?.takeIf { d in days }
    }
    if (names.isEmpty()) return "未选择日子"
    return names.joinToString("、") + " · " + personCount + " 位家人"
}

private val TOMB_DAY_SHORT = mapOf(
    TombDay.QINGMING to "清明",
    TombDay.ZHONGYUAN to "中元",
    TombDay.HANYI to "寒衣",
    TombDay.CHUXI to "除夕",
    TombDay.DONGZHI to "冬至",
    TombDay.DEATH_DAY to "忌日",
    TombDay.MOURNING to "做七"
)

/** 行尾的提醒时刻文本：点开选择器；对应开关关闭时置灰不可点。 */
@Composable
private fun ReminderTimeText(enabled: Boolean, minuteOfDay: Int, onClick: () -> Unit) {
    Text(
        ReminderTiming.format(minuteOfDay),
        style = MaterialTheme.typography.titleMedium,
        color = if (enabled) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    )
}

/** 选择某类提醒的每日提醒时间（24 小时制）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderTimeDialog(
    title: String,
    initialMinuteOfDay: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val initial = ReminderTiming.timeOf(initialMinuteOfDay)
    val state = rememberTimePickerState(
        initialHour = initial.hour, initialMinute = initial.minute, is24Hour = true
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "每天这个时间检查并发出该类提醒",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                TimePicker(state = state)
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(state.hour * 60 + state.minute) }) { Text("确定") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
