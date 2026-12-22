package io.github.xiaohaoz1.jiarenxia.screenshots

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.xiaohaoz1.jiarenxia.core.model.BirthdayValue
import io.github.xiaohaoz1.jiarenxia.core.model.FamilyTask
import io.github.xiaohaoz1.jiarenxia.core.model.PartialDate
import io.github.xiaohaoz1.jiarenxia.core.model.TaskKind
import io.github.xiaohaoz1.jiarenxia.core.model.TaskRepeat
import io.github.xiaohaoz1.jiarenxia.data.settings.ThemeMode
import io.github.xiaohaoz1.jiarenxia.domain.calendar.CalendarFilter
import io.github.xiaohaoz1.jiarenxia.reminder.BirthdayRow
import io.github.xiaohaoz1.jiarenxia.ui.calendar.AffairsViewSwitch
import io.github.xiaohaoz1.jiarenxia.ui.calendar.CalendarContent
import io.github.xiaohaoz1.jiarenxia.ui.calendar.CalendarFilterBody
import io.github.xiaohaoz1.jiarenxia.ui.calendar.CalendarYearMonthPickerBody
import io.github.xiaohaoz1.jiarenxia.ui.calendar.CompletionSnapshotBody
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.DialogTitle
import io.github.xiaohaoz1.jiarenxia.ui.reminder.AffairsHeader
import io.github.xiaohaoz1.jiarenxia.ui.reminder.ReminderContent
import io.github.xiaohaoz1.jiarenxia.ui.reminder.ReminderUiState
import io.github.xiaohaoz1.jiarenxia.ui.reminder.TaskRow
import io.github.xiaohaoz1.jiarenxia.ui.review.ReviewContent
import io.github.xiaohaoz1.jiarenxia.ui.theme.JiaRenXiaTheme
import io.github.xiaohaoz1.jiarenxia.ui.theme.JrxStyle
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 家庭日历、完成历史与回顾验收截图（Roborazzi）。
 * 固定合成家庭与 2026-12-20；输出 build/outputs/roborazzi/cal_*.png。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class FamilyCalendarShotsTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun shot(
        name: String,
        dark: Boolean = false,
        style: JrxStyle = JrxStyle.JIASHU,
        heightQualifier: String? = null,
        content: @Composable () -> Unit
    ) {
        rule.setContent {
            JiaRenXiaTheme(
                mode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT,
                style = style
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onBackground
                ) { content() }
            }
        }
        rule.onRoot().captureRoboImage(
            File("build/outputs/roborazzi/$name.png").absolutePath
        )
    }

    private fun shotLarge(
        name: String,
        scale: Float,
        dark: Boolean = false,
        style: JrxStyle = JrxStyle.JIASHU,
        content: @Composable () -> Unit
    ) {
        val res = rule.activity.resources
        val cfg = android.content.res.Configuration(res.configuration)
        cfg.fontScale = scale
        res.updateConfiguration(cfg, res.displayMetrics)
        try {
            shot(name, dark = dark, style = style, content = content)
        } finally {
            cfg.fontScale = 1.0f
            res.updateConfiguration(cfg, res.displayMetrics)
        }
    }

    private fun combinedLargeShot(
        name: String,
        dark: Boolean = false,
        style: JrxStyle = JrxStyle.JIASHU,
        content: @Composable () -> Unit
    ) {
        val base = rule.activity.resources.displayMetrics.density
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(base, fontScale = 2.0f)) {
                JiaRenXiaTheme(
                    mode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT,
                    style = style
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        contentColor = MaterialTheme.colorScheme.onBackground
                    ) { content() }
                }
            }
        }
        rule.onRoot().captureRoboImage(
            File("build/outputs/roborazzi/$name.png").absolutePath
        )
    }

    private fun calendar(
        st: io.github.xiaohaoz1.jiarenxia.ui.calendar.CalendarUiState,
        onNewTask: (LocalDate) -> Unit = {}
    ): @Composable () -> Unit = {
        CalendarContent(
            st = st,
            onPreviousMonth = {}, onNextMonth = {}, onToday = {},
            onSelectDate = {}, onSelectMonth = { _, _ -> },
            onFilter = {}, onPersonFilter = {}, onShowContactHistory = {},
            onClearFilters = {}, onOpenPerson = {}, onOpenTask = {},
            onNewTaskAt = onNewTask, onOpenTombSettings = {},
            lunar = CalendarFixtures.lunar
        )
    }

    // 1. 家事时间线与日历切换入口
    @Test
    fun `01 家事时间线与日历切换入口`() {
        val mom = CalendarFixtures.mom
        val birthday = BirthdayRow(
            person = mom,
            birthdays = listOf(BirthdayValue(PartialDate(1964, 12, 20))),
            title = "妈妈", daysUntil = 0, reminderEnabled = true,
            nextSolar = CalendarFixtures.today
        )
        val task = TaskRow(
            task = FamilyTask(
                "t1", "dad", TaskKind.CHECKUP, "陪爸爸去医院复查",
                CalendarFixtures.today, TaskRepeat.NONE
            ),
            dueDate = CalendarFixtures.today, daysUntil = 0, personLabel = "爸爸"
        )
        val st = ReminderUiState(
            loading = false, today = listOf(birthday), tasksToday = listOf(task)
        )
        shot("cal_01_entry") {
            Column(Modifier.fillMaxSize()) {
                AffairsHeader(
                    onExport = {}, onNewTask = {}
                )
                AffairsViewSwitch(selected = "timeline", onSelect = {})
                Box(Modifier.fillMaxSize()) {
                    ReminderContent(
                        st = st, notifEnabled = true,
                        onOpenPerson = {}, onDial = {}, onNotifSettings = {}
                    )
                }
            }
        }
    }

    // 2. 标准家庭月历
    @Test
    fun `02 标准家庭月历`() {
        val st = CalendarFixtures.state(selected = LocalDate.of(2026, 12, 12))
        shot("cal_02_month") {
            Column(Modifier.fillMaxSize()) {
                AffairsHeader(onExport = {}, onNewTask = {})
                AffairsViewSwitch(selected = "calendar", onSelect = {})
                Box(Modifier.weight(1f)) { calendar(st)() }
            }
        }
    }

    // 3. 有生日、事项、联系等多事件的日期
    @Test
    fun `03 多事件日期`() {
        val st = CalendarFixtures.state(selected = CalendarFixtures.today)
        shot("cal_03_multi_event", content = calendar(st))
    }

    // 4. 无事件日期
    @Test
    fun `04 无事件日期`() {
        val st = CalendarFixtures.state(selected = LocalDate.of(2026, 12, 3))
        shot("cal_04_empty_day", content = calendar(st))
    }

    // 5. 历史月份与完成记录（含已删除事项快照）
    @Test
    fun `05 历史月份与完成记录`() {
        val st = CalendarFixtures.state(
            month = YearMonth.of(2026, 11),
            selected = LocalDate.of(2026, 11, 12)
        )
        shot("cal_05_history_month", content = calendar(st))
    }

    @Test
    fun `05b 已删除事项历史快照`() {
        val deleted = CalendarFixtures.source().completions.single { it.id == "c-deleted" }
        shot("cal_05_snapshot_dialog") {
            Surface(
                modifier = Modifier.padding(24.dp).fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Column(Modifier.padding(24.dp)) {
                    DialogTitle("完成记录")
                    CompletionSnapshotBody(deleted)
                }
            }
        }
    }

    // 6. 年月选择器与筛选
    @Test
    fun `06 年月选择器`() {
        shot("cal_06_year_month_picker") {
            Surface(
                modifier = Modifier.padding(24.dp).fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Column(Modifier.padding(24.dp)) {
                    DialogTitle("选择年月")
                    CalendarYearMonthPickerBody(
                        current = YearMonth.of(2026, 12),
                        onPick = { _, _ -> }
                    )
                }
            }
        }
    }

    @Test
    fun `06b 日历筛选`() {
        shot("cal_06_filter") {
            Surface(
                modifier = Modifier.padding(24.dp).fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Column(Modifier.padding(24.dp)) {
                    DialogTitle("筛选日历")
                    CalendarFilterBody(
                        filter = CalendarFilter.CONTACT_HOME,
                        personFilter = "mom",
                        showContactHistory = true,
                        persons = CalendarFixtures.persons,
                        onFilter = {}, onPersonFilter = {}, onShowContactHistory = {},
                        onClear = {}
                    )
                }
            }
        }
    }

    // 7. 家庭日历深色模式
    @Test
    fun `07 深色模式`() {
        val st = CalendarFixtures.state(selected = CalendarFixtures.today)
        shot("cal_07_dark", dark = true, content = calendar(st))
    }

    // 8. 家书、经典两套主题
    @Test
    fun `08 家书主题`() {
        val st = CalendarFixtures.state(selected = CalendarFixtures.today)
        shot("cal_08_jiashu", style = JrxStyle.JIASHU, content = calendar(st))
    }

    @Test
    fun `08b 经典主题`() {
        val st = CalendarFixtures.state(selected = CalendarFixtures.today)
        shot("cal_08_classic", style = JrxStyle.CLASSIC, content = calendar(st))
    }

    // 9. 160% 大字号及组合大字号
    @Test
    fun `09 160%大字号`() {
        val st = CalendarFixtures.state(selected = CalendarFixtures.today)
        shotLarge("cal_09_large_160", scale = 1.6f, content = calendar(st))
    }

    @Test
    fun `09b 组合大字号`() {
        val st = CalendarFixtures.state(selected = CalendarFixtures.today)
        combinedLargeShot("cal_09_large_combined", content = calendar(st))
    }

    // 10. 改进后的月度回顾、年度回顾和个人近况
    @Test
    @Config(qualifiers = "w412dp-h1500dp-xxhdpi")
    fun `10 回顾`() {
        shot("cal_10_review_month") {
            ReviewContent(CalendarFixtures.monthReview(), {}, {})
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h1500dp-xxhdpi")
    fun `10b 年度回顾`() {
        shot("cal_10_review_year") {
            ReviewContent(CalendarFixtures.yearReview(), {}, {})
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h1500dp-xxhdpi")
    fun `10c 个人近况`() {
        shot("cal_10_review_recent") {
            ReviewContent(CalendarFixtures.personalReview(), {}, {})
        }
    }

    // 11. 大量事件情况下的布局
    @Test
    @Config(qualifiers = "w412dp-h1500dp-xxhdpi")
    fun `11 大量事件布局`() {
        val st = CalendarFixtures.state(selected = CalendarFixtures.today, heavy = true)
        shot("cal_11_heavy_events", content = calendar(st))
    }
}
