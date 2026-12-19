package io.github.xiaohaoz1.jiarenxia.reminder

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import io.github.xiaohaoz1.jiarenxia.MainActivity
import io.github.xiaohaoz1.jiarenxia.R

/** 提醒使用的正式通知渠道（ID / 显示名）。Worker、通知检查与测试通知共用。 */
enum class ReminderChannel(val id: String, val displayName: String) {
    BIRTHDAY(BirthdayReminderWorker.CHANNEL_ID, "生日提醒"),
    ANNIVERSARY(BirthdayReminderWorker.ANNIV_CHANNEL_ID, "纪念日"),
    TASK(BirthdayReminderWorker.TASK_CHANNEL_ID, "家庭事项"),
    CONTACT(BirthdayReminderWorker.CONTACT_CHANNEL_ID, "联系提醒"),
    HOME_VISIT(BirthdayReminderWorker.HOME_CHANNEL_ID, "回家看看"),
    TOMB(BirthdayReminderWorker.TOMB_CHANNEL_ID, "上坟提醒"),
    MEDICATION(BirthdayReminderWorker.MED_CHANNEL_ID, "用药提醒")
}

/** 通知检查里单类提醒对应的开关与正式渠道。 */
enum class NotificationCheckCategory(
    val title: String,
    val channels: List<ReminderChannel>
) {
    BIRTHDAY("生日与纪念日", listOf(ReminderChannel.BIRTHDAY, ReminderChannel.ANNIVERSARY)),
    TASK("家庭事项", listOf(ReminderChannel.TASK)),
    CONTACT("联系家人", listOf(ReminderChannel.CONTACT, ReminderChannel.HOME_VISIT))
}

/** Android 8+ 通知渠道的三种可见状态。 */
enum class ChannelAvailability { ENABLED, DISABLED, NOT_CREATED }

/** 某一类提醒收不到通知的首要原因（按 App 内 → 系统 → 渠道的顺序判断）。 */
enum class NotificationCheckIssue {
    APP_SWITCH_OFF,
    SYSTEM_OFF,
    CHANNEL_OFF,
    CHANNEL_NOT_CREATED,
    NONE
}

/** 通知检查读取到的系统总开关与各渠道状态。 */
data class NotificationCheckSnapshot(
    val systemEnabled: Boolean,
    val channels: Map<ReminderChannel, ChannelAvailability>
) {
    fun availabilityOf(channel: ReminderChannel): ChannelAvailability =
        channels[channel] ?: ChannelAvailability.NOT_CREATED
}

/** 某类提醒的通知检查结果：区分 App 内开关、系统通知与对应渠道。 */
data class CategoryNotificationCheck(
    val category: NotificationCheckCategory,
    val issue: NotificationCheckIssue,
    val disabledChannels: List<ReminderChannel> = emptyList(),
    val uncreatedChannels: List<ReminderChannel> = emptyList()
)

/** 按“App 内开关 → 系统通知 → 渠道关闭 → 渠道未创建”的优先级归类。 */
fun evaluateCategoryNotification(
    category: NotificationCheckCategory,
    inAppEnabled: Boolean,
    snapshot: NotificationCheckSnapshot
): CategoryNotificationCheck {
    val disabled = category.channels.filter {
        snapshot.availabilityOf(it) == ChannelAvailability.DISABLED
    }
    val uncreated = category.channels.filter {
        snapshot.availabilityOf(it) == ChannelAvailability.NOT_CREATED
    }
    val issue = when {
        !inAppEnabled -> NotificationCheckIssue.APP_SWITCH_OFF
        !snapshot.systemEnabled -> NotificationCheckIssue.SYSTEM_OFF
        disabled.isNotEmpty() -> NotificationCheckIssue.CHANNEL_OFF
        uncreated.isNotEmpty() -> NotificationCheckIssue.CHANNEL_NOT_CREATED
        else -> NotificationCheckIssue.NONE
    }
    return CategoryNotificationCheck(category, issue, disabled, uncreated)
}

/** 状态行文案。 */
internal fun CategoryNotificationCheck.statusText(): String = when (issue) {
    NotificationCheckIssue.APP_SWITCH_OFF -> "App 内开关已关闭"
    NotificationCheckIssue.SYSTEM_OFF -> "系统通知已关闭"
    NotificationCheckIssue.CHANNEL_OFF ->
        disabledChannels.joinToString("") { "「${it.displayName}」" } + "渠道已关闭"
    NotificationCheckIssue.CHANNEL_NOT_CREATED ->
        if (uncreatedChannels.size == category.channels.size) {
            "渠道尚未创建（首次提醒时自动创建）"
        } else {
            "部分渠道尚未创建（首次提醒时自动创建）"
        }
    NotificationCheckIssue.NONE -> "正常"
}

/** 读取系统通知总开关与各正式渠道的状态（Android 8+）。 */
object NotificationCheckReader {
    fun read(context: Context): NotificationCheckSnapshot {
        val compat = NotificationManagerCompat.from(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        val channels = ReminderChannel.entries.associateWith { channel ->
            val existing = manager?.getNotificationChannel(channel.id)
            when {
                existing == null -> ChannelAvailability.NOT_CREATED
                existing.importance == NotificationManager.IMPORTANCE_NONE ->
                    ChannelAvailability.DISABLED
                else -> ChannelAvailability.ENABLED
            }
        }
        return NotificationCheckSnapshot(compat.areNotificationsEnabled(), channels)
    }
}

/** 按正式名称与默认重要级别创建/更新提醒渠道（幂等，不覆盖用户的关闭选择）。 */
object ReminderChannels {
    fun ensure(context: Context, channel: ReminderChannel) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                channel.id,
                channel.displayName,
                NotificationManager.IMPORTANCE_DEFAULT
            )
        )
    }
}

/** 打开「家人侠」应用级系统通知设置页（系统总开关）。 */
fun appNotificationSettingsIntent(context: Context): Intent =
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

/** 打开某个提醒渠道的系统设置页。 */
fun channelNotificationSettingsIntent(context: Context, channel: ReminderChannel): Intent =
    Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        .putExtra(Settings.EXTRA_CHANNEL_ID, channel.id)

/** 测试通知固定标题；正文只带渠道名，不含任何家人资料。 */
const val TEST_NOTIFICATION_TITLE = "家人侠 · 通知测试"

/** 测试通知固定示例文案：说明只验证当前通知渠道，不保证后台到点调度。 */
fun testNotificationText(channel: ReminderChannel): String =
    "测试「${channel.displayName}」通知渠道：只验证当前通知渠道能否显示，" +
        "不能保证后台到点调度。"

/** 测试通知提交结果：全部提交 / 部分提交 / 没有提交。 */
enum class TestNotificationOutcome {
    ALL_SUBMITTED,
    PARTIAL_SUBMITTED,
    NONE_SUBMITTED
}

/**
 * 测试通知提交结果。
 * [submittedChannels] 只表示已交给系统（不代表已显示）；关闭渠道会跳过，调用失败的渠道单列。
 */
data class TestNotificationResult(
    val systemEnabled: Boolean,
    val outcome: TestNotificationOutcome,
    val submittedChannels: List<ReminderChannel>,
    val closedChannels: List<ReminderChannel>,
    val failedChannels: List<ReminderChannel>
)

/** 发送某类提醒的测试通知：确保正式渠道存在后，向未关闭的正式渠道各提交一条固定示例。 */
object ReminderTestNotificationSender {
    /** 与正式提醒相同：先看系统总通知开关（Android 13+ 未授权也返回 false），并用 runCatching 兜底。 */
    @SuppressLint("MissingPermission")
    fun send(
        context: Context,
        category: NotificationCheckCategory
    ): TestNotificationResult = send(context, category) { notificationId, notification ->
        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }

    /** 可替换提交动作的入口：供单测模拟系统调用失败；生产走系统 notify。 */
    @SuppressLint("MissingPermission")
    internal fun send(
        context: Context,
        category: NotificationCheckCategory,
        post: (Int, Notification) -> Unit
    ): TestNotificationResult {
        val compat = NotificationManagerCompat.from(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        // 渠道还没创建时也先按正式名称/级别创建，测试后才能看到渠道状态
        category.channels.forEach { ReminderChannels.ensure(context, it) }
        val closed = category.channels.filter { channel ->
            manager?.getNotificationChannel(channel.id)?.importance ==
                NotificationManager.IMPORTANCE_NONE
        }
        if (!compat.areNotificationsEnabled()) {
            return TestNotificationResult(
                systemEnabled = false,
                outcome = TestNotificationOutcome.NONE_SUBMITTED,
                submittedChannels = emptyList(),
                closedChannels = closed,
                failedChannels = emptyList()
            )
        }
        val submitted = mutableListOf<ReminderChannel>()
        val failed = mutableListOf<ReminderChannel>()
        // 已关闭的渠道直接跳过，不再调用系统
        category.channels.filterNot { it in closed }.forEach { channel ->
            val text = testNotificationText(channel)
            val notificationId = ("jrx-test:" + channel.id).hashCode()
            val pending = PendingIntent.getActivity(
                context,
                notificationId,
                Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val publicVersion = NotificationCompat.Builder(context, channel.id)
                .setSmallIcon(R.drawable.ic_stat_notify)
                .setContentTitle(TEST_NOTIFICATION_TITLE)
                .setContentText("家人侠：通知测试")
                .build()
            val notification = NotificationCompat.Builder(context, channel.id)
                .setSmallIcon(R.drawable.ic_stat_notify)
                .setContentTitle(TEST_NOTIFICATION_TITLE)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicVersion)
                .setContentIntent(pending)
                .build()
            val ok = runCatching { post(notificationId, notification) }.isSuccess
            if (ok) submitted += channel else failed += channel
        }
        val outcome = when {
            submitted.size == category.channels.size -> TestNotificationOutcome.ALL_SUBMITTED
            submitted.isNotEmpty() -> TestNotificationOutcome.PARTIAL_SUBMITTED
            else -> TestNotificationOutcome.NONE_SUBMITTED
        }
        return TestNotificationResult(
            systemEnabled = true,
            outcome = outcome,
            submittedChannels = submitted,
            closedChannels = closed,
            failedChannels = failed
        )
    }
}

/** 发送测试后给界面的一行反馈；只有真正提交给系统的条数才计入，零条时绝不写“已发送”。 */
fun testNotificationFeedback(result: TestNotificationResult): String {
    if (!result.systemEnabled) return "没有提交测试通知：系统通知已关闭"
    return when (result.outcome) {
        TestNotificationOutcome.ALL_SUBMITTED ->
            "已全部提交给系统，请查看通知栏"
        TestNotificationOutcome.PARTIAL_SUBMITTED -> buildString {
            append("部分提交：已提交给系统 ")
            append(result.submittedChannels.size)
            append(" 条测试通知，请查看通知栏")
            if (result.closedChannels.isNotEmpty()) {
                append("；已跳过关闭的渠道")
                append(result.closedChannels.joinToString("") { "「${it.displayName}」" })
            }
            if (result.failedChannels.isNotEmpty()) {
                append("；未能提交")
                append(result.failedChannels.joinToString("") { "「${it.displayName}」" })
            }
        }
        TestNotificationOutcome.NONE_SUBMITTED -> buildString {
            append("没有提交测试通知")
            val reasons = mutableListOf<String>()
            if (result.closedChannels.isNotEmpty()) {
                reasons += "已跳过关闭的渠道" +
                    result.closedChannels.joinToString("") { "「${it.displayName}」" }
            }
            if (result.failedChannels.isNotEmpty()) {
                reasons += "系统未能接收" +
                    result.failedChannels.joinToString("") { "「${it.displayName}」" }
            }
            if (reasons.isEmpty()) append("：没有可用的通知渠道")
            else append("：").append(reasons.joinToString("；"))
        }
    }
}
