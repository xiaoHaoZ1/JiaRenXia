package io.github.xiaohaoz1.jiarenxia.ui.reminder

import android.app.NotificationManager
import android.content.Context
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import io.github.xiaohaoz1.jiarenxia.core.kinship.KinshipEngine
import io.github.xiaohaoz1.jiarenxia.data.FakeHomeVisitRepository
import io.github.xiaohaoz1.jiarenxia.data.FakeSettingsRepository
import io.github.xiaohaoz1.jiarenxia.data.RepoTestBase
import io.github.xiaohaoz1.jiarenxia.domain.ObserveFamilyOverview
import io.github.xiaohaoz1.jiarenxia.reminder.ChannelAvailability
import io.github.xiaohaoz1.jiarenxia.reminder.NotificationCheckCategory
import io.github.xiaohaoz1.jiarenxia.reminder.ReminderChannel
import io.github.xiaohaoz1.jiarenxia.ui.theme.JiaRenXiaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 提醒设置顶部「通知检查」的界面与交互：
 * 系统总开关关闭、单个渠道关闭、渠道未创建、发送测试与返回后刷新。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h1600dp-xxhdpi")
class ReminderSettingsNotificationCheckTest : RepoTestBase() {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun baseState(
        birthdayEnabled: Boolean = true,
        taskEnabled: Boolean = true,
        contactEnabled: Boolean = true,
        check: NotificationCheckUi = NotificationCheckUi()
    ) = ReminderSettingsUi(
        birthdayEnabled = birthdayEnabled,
        taskEnabled = taskEnabled,
        contactEnabled = contactEnabled,
        notificationCheck = check
    )

    @Test
    fun `系统总状态关闭_rows与修复按钮`() {
        var opened = 0
        composeRule.setContent {
            JiaRenXiaTheme {
                ReminderSettingsContent(
                    state = baseState(
                        check = NotificationCheckUi(systemEnabled = false)
                    ),
                    onBack = {},
                    onOpenSystemNotificationSettings = { opened++ }
                )
            }
        }
        composeRule.onAllNodesWithText("系统通知").onFirst().assertExists()
        composeRule.onAllNodesWithText("已关闭，所有提醒都收不到").onFirst().assertExists()
        composeRule.onAllNodesWithText("系统通知已关闭").onFirst().assertExists()
        composeRule.onAllNodesWithText("去设置").onFirst().performClick()
        assertEquals(1, opened)
    }

    @Test
    fun `单个渠道关闭_App开关关闭与渠道未创建互相区分`() {
        var channelOpened: ReminderChannel? = null
        var taskEnabledTo: Boolean? = null
        val check = NotificationCheckUi(
            systemEnabled = true,
            channels = mapOf(
                ReminderChannel.BIRTHDAY to ChannelAvailability.ENABLED,
                ReminderChannel.ANNIVERSARY to ChannelAvailability.DISABLED,
                ReminderChannel.TASK to ChannelAvailability.ENABLED,
                ReminderChannel.CONTACT to ChannelAvailability.ENABLED,
                ReminderChannel.HOME_VISIT to ChannelAvailability.NOT_CREATED
            )
        )
        composeRule.setContent {
            JiaRenXiaTheme {
                ReminderSettingsContent(
                    state = baseState(taskEnabled = false, check = check),
                    onBack = {},
                    onTaskEnabled = { taskEnabledTo = it },
                    onOpenChannelNotificationSettings = { channelOpened = it }
                )
            }
        }
        composeRule.onAllNodesWithText("「纪念日」渠道已关闭").onFirst().assertExists()
        composeRule.onAllNodesWithText("App 内开关已关闭").onFirst().assertExists()
        composeRule.onAllNodesWithText("部分渠道尚未创建（首次提醒时自动创建）")
            .onFirst().assertExists()
        // 渠道关闭 → 去对应渠道设置
        composeRule.onAllNodesWithText("去开启").onFirst().performClick()
        assertEquals(ReminderChannel.ANNIVERSARY, channelOpened)
        // App 内开关关闭 → 直接开启
        composeRule.onAllNodesWithText("开启").onFirst().performClick()
        assertEquals(true, taskEnabledTo)
    }

    @Test
    fun `渠道全部未创建时三类都标尚未创建`() {
        val check = NotificationCheckUi(
            systemEnabled = true,
            channels = mapOf(
                ReminderChannel.BIRTHDAY to ChannelAvailability.NOT_CREATED,
                ReminderChannel.ANNIVERSARY to ChannelAvailability.NOT_CREATED,
                ReminderChannel.TASK to ChannelAvailability.NOT_CREATED,
                ReminderChannel.CONTACT to ChannelAvailability.NOT_CREATED,
                ReminderChannel.HOME_VISIT to ChannelAvailability.NOT_CREATED
            )
        )
        composeRule.setContent {
            JiaRenXiaTheme {
                ReminderSettingsContent(state = baseState(check = check), onBack = {})
            }
        }
        assertEquals(
            3,
            composeRule.onAllNodesWithText("渠道尚未创建（首次提醒时自动创建）")
                .fetchSemanticsNodes().size
        )
        // 未创建不是关闭：不出现去开启
        assertEquals(0, composeRule.onAllNodesWithText("去开启").fetchSemanticsNodes().size)
    }

    @Test
    fun `三类测试按钮主动选择对应类别`() {
        val picked = mutableListOf<NotificationCheckCategory>()
        composeRule.setContent {
            JiaRenXiaTheme {
                ReminderSettingsContent(
                    state = baseState(),
                    onBack = {},
                    onSendTestNotification = { picked += it }
                )
            }
        }
        val buttons = composeRule.onAllNodesWithText("发送测试")
        assertEquals(3, buttons.fetchSemanticsNodes().size)
        buttons[0].performClick()
        buttons[1].performClick()
        buttons[2].performClick()
        assertEquals(
            listOf(
                NotificationCheckCategory.BIRTHDAY,
                NotificationCheckCategory.TASK,
                NotificationCheckCategory.CONTACT
            ),
            picked
        )
    }

    @Test
    fun `发送测试创建渠道并从系统设置返回后刷新状态`() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        shadowOf(nm).setNotificationsEnabled(true)
        val settings = FakeSettingsRepository()
        val vm = ReminderSettingsViewModel(
            settings = settings,
            observeOverview = ObserveFamilyOverview(repo, KinshipEngine()),
            homeVisitRepository = FakeHomeVisitRepository(),
            context = app
        )
        composeRule.setContent {
            JiaRenXiaTheme {
                ReminderSettingsScreen(
                    onBack = {},
                    viewModel = vm
                )
            }
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("通知检查")).fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodes(hasText("渠道尚未创建", substring = true))
                    .fetchSemanticsNodes().isNotEmpty()
        }
        // 发送生日测试：渠道被创建，状态刷新为正常并显示反馈
        composeRule.onAllNodesWithText("发送测试").onFirst().performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("已全部提交给系统，请查看通知栏"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        val notifications = shadowOf(nm).allNotifications.toList()
        assertEquals(
            setOf("birthday", "anniversary"),
            notifications.map { it.channelId }.toSet()
        )
        // 任务与联系渠道仍未创建（只测了生日类）
        composeRule.onAllNodesWithText("渠道尚未创建（首次提醒时自动创建）")
            .onFirst().assertExists()

        // 系统通知关闭 → 返回页面（ON_RESUME）后刷新为关闭
        shadowOf(nm).setNotificationsEnabled(false)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("已关闭，所有提醒都收不到"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        // 点击「去设置」打开应用级通知设置页
        composeRule.onAllNodesWithText("去设置").onFirst().performClick()
        val started = shadowOf(composeRule.activity).nextStartedActivity
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, started.action)
        assertEquals(
            app.packageName,
            started.getStringExtra(Settings.EXTRA_APP_PACKAGE)
        )

        // 重新开启系统通知，再返回后刷新为已开启
        shadowOf(nm).setNotificationsEnabled(true)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("已开启")).fetchSemanticsNodes().isNotEmpty()
        }
        // 生日渠道已创建且正常
        composeRule.onAllNodesWithText("正常").onFirst().assertExists()
        assertTrue(
            nm.getNotificationChannel(ReminderChannel.BIRTHDAY.id) != null &&
                nm.getNotificationChannel(ReminderChannel.ANNIVERSARY.id) != null
        )
    }

    @Test
    fun `渠道关闭时点去开启直接打开对应渠道设置页`() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        shadowOf(nm).setNotificationsEnabled(true)
        nm.createNotificationChannel(
            android.app.NotificationChannel(
                ReminderChannel.BIRTHDAY.id, "生日提醒",
                NotificationManager.IMPORTANCE_DEFAULT
            )
        )
        nm.createNotificationChannel(
            android.app.NotificationChannel(
                ReminderChannel.ANNIVERSARY.id, "纪念日",
                NotificationManager.IMPORTANCE_NONE
            )
        )
        val vm = ReminderSettingsViewModel(
            settings = FakeSettingsRepository(),
            observeOverview = ObserveFamilyOverview(repo, KinshipEngine()),
            homeVisitRepository = FakeHomeVisitRepository(),
            context = app
        )
        composeRule.setContent {
            JiaRenXiaTheme {
                ReminderSettingsScreen(onBack = {}, viewModel = vm)
            }
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("「纪念日」渠道已关闭"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithText("去开启").onFirst().performClick()
        val started = shadowOf(composeRule.activity).nextStartedActivity
        assertEquals(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS, started.action)
        assertEquals(
            app.packageName,
            started.getStringExtra(Settings.EXTRA_APP_PACKAGE)
        )
        assertEquals(
            ReminderChannel.ANNIVERSARY.id,
            started.getStringExtra(Settings.EXTRA_CHANNEL_ID)
        )
    }
}
