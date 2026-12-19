package io.github.xiaohaoz1.jiarenxia.screenshots

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.xiaohaoz1.jiarenxia.core.model.FamilyTask
import io.github.xiaohaoz1.jiarenxia.core.model.TaskKind
import io.github.xiaohaoz1.jiarenxia.core.model.TaskRepeat
import io.github.xiaohaoz1.jiarenxia.data.settings.ThemeMode
import io.github.xiaohaoz1.jiarenxia.reminder.BirthdayRow
import io.github.xiaohaoz1.jiarenxia.ui.main.MainBottomBar
import io.github.xiaohaoz1.jiarenxia.ui.person.PersonDetailContent
import io.github.xiaohaoz1.jiarenxia.ui.reminder.AffairsHeader
import io.github.xiaohaoz1.jiarenxia.ui.reminder.ContactDueRow
import io.github.xiaohaoz1.jiarenxia.ui.reminder.ReminderContent
import io.github.xiaohaoz1.jiarenxia.ui.reminder.ReminderUiState
import io.github.xiaohaoz1.jiarenxia.ui.reminder.TaskRow
import io.github.xiaohaoz1.jiarenxia.ui.task.SharedTaskSource
import io.github.xiaohaoz1.jiarenxia.ui.task.TaskEditCallbacks
import io.github.xiaohaoz1.jiarenxia.ui.task.TaskEditContent
import io.github.xiaohaoz1.jiarenxia.ui.task.TaskEditUiState
import io.github.xiaohaoz1.jiarenxia.ui.theme.JiaRenXiaTheme
import org.junit.Assume
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/**
 * 小米应用商店首发截图草稿（opt-in）：仅在 `-PstoreShots=true` 时生成。
 *
 * 输出到 `docs/store/xiaomi/screenshots/`，固定 1080×1920（w360dp-h640dp-xxhdpi）
 * PNG，使用当前版本界面与 [Demo] 合成家庭，不含真实家庭数据。
 * 普通测试运行全部跳过，不会触碰送审截图目录。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xxhdpi")
class StoreShotsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun assume() =
        Assume.assumeTrue(
            "商店截图仅在 -PstoreShots=true 时生成",
            System.getProperty("jrx.storeShots") == "true"
        )

    private fun render(content: @Composable () -> Unit) {
        composeRule.setContent {
            JiaRenXiaTheme(mode = ThemeMode.LIGHT) {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onBackground
                ) { content() }
            }
        }
    }

    private fun save(name: String) {
        val out = File("../../../docs/store/xiaomi/screenshots/$name")
        out.parentFile?.mkdirs()
        composeRule.onRoot().captureRoboImage(out.absolutePath)
        println("store shot " + out.absolutePath + " size=" + out.length() / 1024 + "KB")
    }

    /** 与演示家庭一致的合成事项行。 */
    private fun taskRow(
        id: String,
        title: String,
        daysUntil: Int,
        personLabel: String?,
        amountFen: Long? = null,
        kind: TaskKind = TaskKind.CUSTOM
    ) = TaskRow(
        task = FamilyTask(
            id = id, personId = null, kind = kind, title = title,
            anchorDate = LocalDate.of(2026, 9, 22).plusDays(daysUntil.toLong()),
            repeat = TaskRepeat.YEARLY, done = false, amountFen = amountFen,
            enabled = true, offsets = setOf(0, 3)
        ),
        dueDate = LocalDate.of(2026, 9, 22).plusDays(daysUntil.toLong()),
        daysUntil = daysUntil,
        personLabel = personLabel
    )

    @Test
    fun contactReminder() {
        assume()
        render {
            val ov = Demo.demoOverview(aliveChinese = true)
            val gmd = ov.byId.getValue("gmd")
            val mil = ov.byId.getValue("mil")
            val st = ReminderUiState(
                loading = false,
                upcoming = listOf(
                    BirthdayRow(
                        gmd.person, listOf(gmd.birthday!!), gmd.displayTitle, 3, true,
                        nextSolar = LocalDate.of(2026, 9, 25)
                    ),
                    BirthdayRow(
                        mil.person, listOf(mil.birthday!!), mil.displayTitle, 18, true,
                        nextSolar = LocalDate.of(2026, 10, 10)
                    )
                ),
                defaultNumbers = mapOf("gmd" to "13912345679"),
                contactDue = listOf(
                    ContactDueRow("gmd", "奶奶李桂英", 23, 9)
                ),
                tasksToday = listOf(
                    taskRow(
                        "t-medical", "妈妈的居民医保缴费", 0, "妈妈", 38000,
                        TaskKind.MEDICAL_INSURANCE
                    )
                )
            )
            Scaffold(
                bottomBar = { MainBottomBar("reminder") {} }
            ) { padding ->
                Column(Modifier.fillMaxSize().padding(padding)) {
                    AffairsHeader(
                        subtitle = "未来 30 天有 2 个生日、1 件事、1 位该联系了",
                        onExport = {},
                        onNewTask = {}
                    )
                    Box(Modifier.weight(1f)) {
                        ReminderContent(
                            st = st,
                            notifEnabled = true,
                            onOpenPerson = {},
                            onDial = {},
                            onNotifSettings = {}
                        )
                    }
                }
            }
        }
        save("01-contact-reminder.png")
    }

    @Test
    fun lunarBirthday() {
        assume()
        render {
            PersonDetailContent(
                st = Demo.detailOf("gmd", aliveChinese = true),
                today = LocalDate.of(2026, 9, 22),
                lunar = Demo.lunar,
                snackbar = SnackbarHostState(),
                onBack = {}, onEdit = {}, onRelate = {}, onOpenPerson = {},
                onDial = {}, onSetReminder = { _, _ -> },
                onSetReminderOffsets = { _, _ -> },
                onSetCustomTitle = {}, onDeletePerson = {},
                onSetSiblingOrder = { _, _, _ -> }, onRemoveRelation = {}
            )
        }
        // 滚动到农历生日提醒的提前天数胶囊，保证提醒开关与时机在 1080×1920 内完整可见。
        composeRule.onNodeWithText("当天").performScrollTo()
        composeRule.waitForIdle()
        save("02-lunar-birthday.png")
    }

    @Test
    fun wechatMessageToTask() {
        assume()
        render {
            TaskEditContent(
                st = TaskEditUiState(
                    title = "陪姥姥去复查",
                    anchorDate = LocalDate.of(2026, 9, 26),
                    remindMinutes = 9 * 60,
                    sharedSource = SharedTaskSource(
                        text = "周六早上 9 点陪姥姥去复查",
                        needsDateReview = false
                    )
                ),
                cb = TaskEditCallbacks(),
                onDone = {}
            )
        }
        composeRule.onNodeWithText("查看原消息").performClick()
        composeRule.waitForIdle()
        save("03-wechat-to-task.png")
    }
}
