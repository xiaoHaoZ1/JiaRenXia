package io.github.xiaohaoz1.jiarenxia.reminder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** 通知检查：系统总开关、单个渠道关闭、渠道未创建与测试通知。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NotificationCheckTest {

    private lateinit var context: Context
    private lateinit var nm: NotificationManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        shadowOf(nm).setNotificationsEnabled(true)
    }

    private fun createChannel(
        id: String,
        name: String,
        importance: Int = NotificationManager.IMPORTANCE_DEFAULT
    ) {
        nm.createNotificationChannel(NotificationChannel(id, name, importance))
    }

    private fun posted(): List<Notification> =
        shadowOf(nm).allNotifications.toList()

    private fun textOf(n: Notification): String =
        n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()

    @Test
    fun `渠道还没创建识别为尚未创建而不是关闭`() {
        val snapshot = NotificationCheckReader.read(context)
        assertTrue(snapshot.systemEnabled)
        ReminderChannel.entries.forEach { channel ->
            assertEquals(
                ChannelAvailability.NOT_CREATED,
                snapshot.availabilityOf(channel)
            )
        }
        val result = evaluateCategoryNotification(
            NotificationCheckCategory.BIRTHDAY,
            inAppEnabled = true,
            snapshot = snapshot
        )
        assertEquals(NotificationCheckIssue.CHANNEL_NOT_CREATED, result.issue)
        assertEquals(
            listOf(ReminderChannel.BIRTHDAY, ReminderChannel.ANNIVERSARY),
            result.uncreatedChannels
        )
        assertTrue(result.statusText().contains("渠道尚未创建"))
    }

    @Test
    fun `系统通知总开关关闭优先于渠道状态`() {
        shadowOf(nm).setNotificationsEnabled(false)
        val snapshot = NotificationCheckReader.read(context)
        assertFalse(snapshot.systemEnabled)
        val blocked = evaluateCategoryNotification(
            NotificationCheckCategory.TASK,
            inAppEnabled = true,
            snapshot = snapshot
        )
        assertEquals(NotificationCheckIssue.SYSTEM_OFF, blocked.issue)
        assertEquals("系统通知已关闭", blocked.statusText())
        // App 内开关关闭优先于系统通知关闭
        val appOff = evaluateCategoryNotification(
            NotificationCheckCategory.TASK,
            inAppEnabled = false,
            snapshot = snapshot
        )
        assertEquals(NotificationCheckIssue.APP_SWITCH_OFF, appOff.issue)
        assertEquals("App 内开关已关闭", appOff.statusText())
    }

    @Test
    fun `单个渠道关闭只标出对应渠道`() {
        createChannel(ReminderChannel.BIRTHDAY.id, "生日提醒")
        createChannel(
            ReminderChannel.ANNIVERSARY.id, "纪念日",
            NotificationManager.IMPORTANCE_NONE
        )
        createChannel(ReminderChannel.TASK.id, "家庭事项")
        createChannel(ReminderChannel.CONTACT.id, "联系提醒")
        createChannel(ReminderChannel.HOME_VISIT.id, "回家看看")
        val snapshot = NotificationCheckReader.read(context)
        assertEquals(ChannelAvailability.ENABLED, snapshot.availabilityOf(ReminderChannel.BIRTHDAY))
        assertEquals(
            ChannelAvailability.DISABLED,
            snapshot.availabilityOf(ReminderChannel.ANNIVERSARY)
        )
        val birthday = evaluateCategoryNotification(
            NotificationCheckCategory.BIRTHDAY, true, snapshot
        )
        assertEquals(NotificationCheckIssue.CHANNEL_OFF, birthday.issue)
        assertEquals(listOf(ReminderChannel.ANNIVERSARY), birthday.disabledChannels)
        assertEquals("「纪念日」渠道已关闭", birthday.statusText())
        // 其他两类照常
        assertEquals(
            NotificationCheckIssue.NONE,
            evaluateCategoryNotification(NotificationCheckCategory.TASK, true, snapshot).issue
        )
        assertEquals(
            "正常",
            evaluateCategoryNotification(
                NotificationCheckCategory.TASK, true, snapshot
            ).statusText()
        )
        assertEquals(
            NotificationCheckIssue.NONE,
            evaluateCategoryNotification(NotificationCheckCategory.CONTACT, true, snapshot).issue
        )
    }

    @Test
    fun `部分渠道未创建时提示部分渠道尚未创建`() {
        createChannel(ReminderChannel.CONTACT.id, "联系提醒")
        val snapshot = NotificationCheckReader.read(context)
        val contact = evaluateCategoryNotification(
            NotificationCheckCategory.CONTACT, true, snapshot
        )
        assertEquals(NotificationCheckIssue.CHANNEL_NOT_CREATED, contact.issue)
        assertEquals(listOf(ReminderChannel.HOME_VISIT), contact.uncreatedChannels)
        assertTrue(contact.statusText().contains("部分渠道尚未创建"))
    }

    @Test
    fun `打开系统通知设置与渠道设置Intent`() {
        val app = appNotificationSettingsIntent(context)
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, app.action)
        assertEquals(
            context.packageName,
            app.getStringExtra(Settings.EXTRA_APP_PACKAGE)
        )
        val channel = channelNotificationSettingsIntent(
            context, ReminderChannel.ANNIVERSARY
        )
        assertEquals(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS, channel.action)
        assertEquals(
            context.packageName,
            channel.getStringExtra(Settings.EXTRA_APP_PACKAGE)
        )
        assertEquals(
            ReminderChannel.ANNIVERSARY.id,
            channel.getStringExtra(Settings.EXTRA_CHANNEL_ID)
        )
    }

    @Test
    fun `发送测试通知使用正式渠道并创建未创建渠道`() {
        // 发送前渠道都不存在
        assertTrue(ReminderChannel.entries.all { nm.getNotificationChannel(it.id) == null })
        val result = ReminderTestNotificationSender.send(
            context, NotificationCheckCategory.BIRTHDAY
        )
        assertTrue(result.systemEnabled)
        assertEquals(TestNotificationOutcome.ALL_SUBMITTED, result.outcome)
        assertEquals(
            listOf(ReminderChannel.BIRTHDAY, ReminderChannel.ANNIVERSARY),
            result.submittedChannels
        )
        assertTrue(result.closedChannels.isEmpty())
        assertTrue(result.failedChannels.isEmpty())
        val feedback = testNotificationFeedback(result)
        assertEquals("已全部提交给系统，请查看通知栏", feedback)
        assertTrue(feedback.contains("全部提交"))
        assertTrue(feedback.contains("提交给系统"))
        assertTrue(feedback.contains("查看通知栏"))
        assertFalse(feedback.contains("已发送"))
        // 渠道按正式名称与默认重要级别创建
        val birthday = nm.getNotificationChannel(ReminderChannel.BIRTHDAY.id)
        val anniversary = nm.getNotificationChannel(ReminderChannel.ANNIVERSARY.id)
        assertNotNull(birthday)
        assertNotNull(anniversary)
        assertEquals("生日提醒", birthday.name.toString())
        assertEquals("纪念日", anniversary.name.toString())
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, birthday.importance)
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, anniversary.importance)
        // 两个正式渠道各一条固定示例文案，不带家人资料
        val notifications = posted()
        assertEquals(2, notifications.size)
        assertEquals(
            setOf("birthday", "anniversary"),
            notifications.map { it.channelId }.toSet()
        )
        notifications.forEach { n ->
            assertEquals(
                TEST_NOTIFICATION_TITLE,
                n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            )
            val text = textOf(n)
            assertTrue(text.contains("只验证当前通知渠道能否显示"))
            assertTrue(text.contains("不能保证后台到点调度"))
            // 只有渠道名，没有任何家人姓名/事项示例
            assertFalse(text.contains("妈妈"))
            assertFalse(text.contains("爸爸"))
            assertFalse(text.contains("交电费"))
        }
    }

    @Test
    fun `家庭事项与联系家人测试分别走对应正式渠道`() {
        val task = ReminderTestNotificationSender.send(
            context, NotificationCheckCategory.TASK
        )
        assertEquals(TestNotificationOutcome.ALL_SUBMITTED, task.outcome)
        assertEquals(listOf(ReminderChannel.TASK), task.submittedChannels)
        assertTrue(task.closedChannels.isEmpty())
        assertTrue(task.failedChannels.isEmpty())
        val contact = ReminderTestNotificationSender.send(
            context, NotificationCheckCategory.CONTACT
        )
        assertEquals(TestNotificationOutcome.ALL_SUBMITTED, contact.outcome)
        assertEquals(
            listOf(ReminderChannel.CONTACT, ReminderChannel.HOME_VISIT),
            contact.submittedChannels
        )
        assertTrue(contact.closedChannels.isEmpty())
        assertTrue(contact.failedChannels.isEmpty())
        val channelIds = posted().map { it.channelId }.toSet()
        assertTrue("family_tasks" in channelIds)
        assertTrue("contact" in channelIds)
        assertTrue("home_visit" in channelIds)
        // 测试文案固定：只带渠道名
        assertEquals(
            "测试「家庭事项」通知渠道：只验证当前通知渠道能否显示，不能保证后台到点调度。",
            testNotificationText(ReminderChannel.TASK)
        )
    }

    @Test
    fun `系统通知关闭时不提交测试通知但渠道仍创建`() {
        shadowOf(nm).setNotificationsEnabled(false)
        val result = ReminderTestNotificationSender.send(
            context, NotificationCheckCategory.TASK
        )
        assertFalse(result.systemEnabled)
        assertEquals(TestNotificationOutcome.NONE_SUBMITTED, result.outcome)
        assertTrue(result.submittedChannels.isEmpty())
        assertTrue(result.failedChannels.isEmpty())
        assertTrue(posted().isEmpty())
        assertNotNull(nm.getNotificationChannel(ReminderChannel.TASK.id))
        val feedback = testNotificationFeedback(result)
        assertEquals("没有提交测试通知：系统通知已关闭", feedback)
        assertFalse(feedback.contains("已发送"))
    }

    @Test
    fun `部分渠道关闭时跳过关闭渠道并只提示部分提交`() {
        createChannel(
            ReminderChannel.ANNIVERSARY.id, "纪念日",
            NotificationManager.IMPORTANCE_NONE
        )
        val result = ReminderTestNotificationSender.send(
            context, NotificationCheckCategory.BIRTHDAY
        )
        assertTrue(result.systemEnabled)
        assertEquals(TestNotificationOutcome.PARTIAL_SUBMITTED, result.outcome)
        assertEquals(listOf(ReminderChannel.BIRTHDAY), result.submittedChannels)
        assertEquals(listOf(ReminderChannel.ANNIVERSARY), result.closedChannels)
        assertTrue(result.failedChannels.isEmpty())
        // 关闭渠道被跳过：只提交了生日的测试通知
        val notifications = posted()
        assertEquals(1, notifications.size)
        assertEquals("birthday", notifications.single().channelId)
        val feedback = testNotificationFeedback(result)
        assertEquals(
            "部分提交：已提交给系统 1 条测试通知，请查看通知栏；" +
                "已跳过关闭的渠道「纪念日」",
            feedback
        )
        assertTrue(feedback.contains("部分提交"))
        assertTrue(feedback.contains("查看通知栏"))
        assertFalse(feedback.contains("已发送"))
    }

    @Test
    fun `全部渠道关闭时没有提交且不显示已发送`() {
        createChannel(
            ReminderChannel.BIRTHDAY.id, "生日提醒",
            NotificationManager.IMPORTANCE_NONE
        )
        createChannel(
            ReminderChannel.ANNIVERSARY.id, "纪念日",
            NotificationManager.IMPORTANCE_NONE
        )
        val birthday = ReminderTestNotificationSender.send(
            context, NotificationCheckCategory.BIRTHDAY
        )
        assertEquals(TestNotificationOutcome.NONE_SUBMITTED, birthday.outcome)
        assertTrue(birthday.submittedChannels.isEmpty())
        assertEquals(
            listOf(ReminderChannel.BIRTHDAY, ReminderChannel.ANNIVERSARY),
            birthday.closedChannels
        )
        assertTrue(birthday.failedChannels.isEmpty())
        assertTrue(posted().isEmpty())
        val birthdayFeedback = testNotificationFeedback(birthday)
        assertEquals(
            "没有提交测试通知：已跳过关闭的渠道「生日提醒」「纪念日」",
            birthdayFeedback
        )
        assertFalse(birthdayFeedback.contains("已发送"))

        // 单渠道类别关闭同样没有提交
        createChannel(
            ReminderChannel.TASK.id, "家庭事项",
            NotificationManager.IMPORTANCE_NONE
        )
        val task = ReminderTestNotificationSender.send(
            context, NotificationCheckCategory.TASK
        )
        assertEquals(TestNotificationOutcome.NONE_SUBMITTED, task.outcome)
        assertTrue(task.submittedChannels.isEmpty())
        assertEquals(listOf(ReminderChannel.TASK), task.closedChannels)
        assertTrue(posted().isEmpty())
        val taskFeedback = testNotificationFeedback(task)
        assertEquals(
            "没有提交测试通知：已跳过关闭的渠道「家庭事项」",
            taskFeedback
        )
        assertFalse(taskFeedback.contains("已发送"))
    }

    @Test
    fun `系统调用失败时区分部分提交与没有提交`() {
        // 两个渠道都开着，纪念日调用失败 → 部分提交
        val attempted = mutableListOf<ReminderChannel>()
        val partial = ReminderTestNotificationSender.send(
            context, NotificationCheckCategory.BIRTHDAY
        ) { _, notification ->
            val channel = ReminderChannel.entries.first { it.id == notification.channelId }
            attempted += channel
            if (channel == ReminderChannel.ANNIVERSARY) error("system reject")
        }
        assertEquals(listOf(ReminderChannel.BIRTHDAY, ReminderChannel.ANNIVERSARY), attempted)
        assertEquals(TestNotificationOutcome.PARTIAL_SUBMITTED, partial.outcome)
        assertEquals(listOf(ReminderChannel.BIRTHDAY), partial.submittedChannels)
        assertTrue(partial.closedChannels.isEmpty())
        assertEquals(listOf(ReminderChannel.ANNIVERSARY), partial.failedChannels)
        val partialFeedback = testNotificationFeedback(partial)
        assertEquals(
            "部分提交：已提交给系统 1 条测试通知，请查看通知栏；未能提交「纪念日」",
            partialFeedback
        )
        assertTrue(partialFeedback.contains("查看通知栏"))
        assertFalse(partialFeedback.contains("已发送"))

        // 全部调用失败 → 没有提交
        val none = ReminderTestNotificationSender.send(
            context, NotificationCheckCategory.BIRTHDAY
        ) { _, _ -> error("system down") }
        assertEquals(TestNotificationOutcome.NONE_SUBMITTED, none.outcome)
        assertTrue(none.submittedChannels.isEmpty())
        assertTrue(none.closedChannels.isEmpty())
        assertEquals(
            listOf(ReminderChannel.BIRTHDAY, ReminderChannel.ANNIVERSARY),
            none.failedChannels
        )
        val noneFeedback = testNotificationFeedback(none)
        assertEquals(
            "没有提交测试通知：系统未能接收「生日提醒」「纪念日」",
            noneFeedback
        )
        assertFalse(noneFeedback.contains("已发送"))

        // 关闭 + 失败混合：同样没有提交
        createChannel(
            ReminderChannel.ANNIVERSARY.id, "纪念日",
            NotificationManager.IMPORTANCE_NONE
        )
        val mixed = ReminderTestNotificationSender.send(
            context, NotificationCheckCategory.BIRTHDAY
        ) { _, _ -> error("system down") }
        assertEquals(TestNotificationOutcome.NONE_SUBMITTED, mixed.outcome)
        assertTrue(mixed.submittedChannels.isEmpty())
        assertEquals(listOf(ReminderChannel.ANNIVERSARY), mixed.closedChannels)
        assertEquals(listOf(ReminderChannel.BIRTHDAY), mixed.failedChannels)
        val mixedFeedback = testNotificationFeedback(mixed)
        assertEquals(
            "没有提交测试通知：已跳过关闭的渠道「纪念日」；" +
                "系统未能接收「生日提醒」",
            mixedFeedback
        )
        assertFalse(mixedFeedback.contains("已发送"))
    }

    @Test
    fun `正式渠道定义与Worker保持一致`() {
        val expected = mapOf(
            ReminderChannel.BIRTHDAY to ("birthday" to "生日提醒"),
            ReminderChannel.ANNIVERSARY to ("anniversary" to "纪念日"),
            ReminderChannel.TASK to ("family_tasks" to "家庭事项"),
            ReminderChannel.CONTACT to ("contact" to "联系提醒"),
            ReminderChannel.HOME_VISIT to ("home_visit" to "回家看看"),
            ReminderChannel.TOMB to ("tomb" to "上坟提醒"),
            ReminderChannel.MEDICATION to ("medication" to "用药提醒")
        )
        assertEquals(expected, ReminderChannel.entries.associateWith { it.id to it.displayName })
        ReminderChannel.entries.forEach { channel ->
            ReminderChannels.ensure(context, channel)
            val created = nm.getNotificationChannel(channel.id)
            assertNotNull("缺少渠道 " + channel.id, created)
            assertEquals(channel.displayName, created.name.toString())
            assertEquals(NotificationManager.IMPORTANCE_DEFAULT, created.importance)
        }
    }
}
