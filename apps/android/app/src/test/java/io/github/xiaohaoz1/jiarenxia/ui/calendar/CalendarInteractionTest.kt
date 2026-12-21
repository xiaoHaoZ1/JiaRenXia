package io.github.xiaohaoz1.jiarenxia.ui.calendar

import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.xiaohaoz1.jiarenxia.data.settings.ThemeMode
import io.github.xiaohaoz1.jiarenxia.screenshots.CalendarFixtures
import io.github.xiaohaoz1.jiarenxia.ui.review.ReviewContent
import io.github.xiaohaoz1.jiarenxia.ui.theme.JiaRenXiaTheme
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 家庭日历与回顾交互：选日期、空状态新建默认日期、年月选择、筛选、月份与事项跳转。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h1400dp-xxhdpi")
class CalendarInteractionTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun setCalendar(
        onOpenPerson: (String) -> Unit = {},
        onOpenTask: (String) -> Unit = {},
        onNewTaskAt: (LocalDate) -> Unit = {},
        onSelectMonth: (Int, Int) -> Unit = { _, _ -> }
    ) {
        rule.setContent {
            JiaRenXiaTheme(mode = ThemeMode.LIGHT) {
                Surface {
                    var st by remember {
                        mutableStateOf(CalendarFixtures.state(selected = CalendarFixtures.today))
                    }
                    CalendarContent(
                        st = st,
                        onPreviousMonth = {}, onNextMonth = {}, onToday = {},
                        onSelectDate = { st = st.copy(selectedDate = it) },
                        onSelectMonth = { y, m -> onSelectMonth(y, m) },
                        onFilter = { st = st.copy(filter = it) },
                        onPersonFilter = { st = st.copy(personFilter = it) },
                        onShowContactHistory = { st = st.copy(showContactHistory = it) },
                        onClearFilters = { st = st.copy(filter = io.github.xiaohaoz1.jiarenxia.domain.calendar.CalendarFilter.ALL, personFilter = null) },
                        onOpenPerson = onOpenPerson,
                        onOpenTask = onOpenTask,
                        onNewTaskAt = onNewTaskAt,
                        lunar = CalendarFixtures.lunar
                    )
                }
            }
        }
    }

    @Test
    fun 选中日期高亮并显示对应事件与空状态新建入口() {
        var newTaskDate: LocalDate? = null
        var openedPerson: String? = null
        var openedTask: String? = null
        setCalendar(
            onOpenPerson = { openedPerson = it },
            onOpenTask = { openedTask = it },
            onNewTaskAt = { newTaskDate = it }
        )
        // 20 日：多事件；点击生日与事项行进入对应详情
        rule.onNodeWithText("妈妈的生日").performClick()
        assertEquals("mom", openedPerson)
        rule.onNodeWithText("陪爸爸去医院复查").performClick()
        assertEquals("t-review", openedTask)

        // 3 日：空状态，新建事项默认使用选中的 3 日
        rule.onNodeWithContentDescription("12月3日", substring = true).performClick()
        rule.onNodeWithText("这一天没有安排").assertExists()
        rule.onNodeWithText("新建事项").performClick()
        assertEquals(LocalDate.of(2026, 12, 3), newTaskDate)
    }

    @Test
    fun 年月选择器与筛选弹框() {
        var picked: Pair<Int, Int>? = null
        setCalendar(onSelectMonth = { y, m -> picked = y to m })
        rule.onNodeWithContentDescription("选择年月").performClick()
        rule.onNodeWithText("选择年月").assertExists()
        rule.onAllNodesWithText("1月")[0].performClick()
        assertEquals(2026 to 1, picked)
    }

    @Test
    fun 筛选入口打开弹框并可切换类别与家人() {
        setCalendar()
        rule.onNodeWithText("筛选").performClick()
        rule.onNodeWithText("筛选日历").assertExists()
        rule.onNodeWithText("健康与用药").performClick()
        rule.onNodeWithText("全部家人").performClick()
    }

    @Test
    fun 年度回顾点击月份与已办事项回跳() {
        var monthClick: Pair<Int, Int>? = null
        var taskClick: String? = null
        rule.setContent {
            JiaRenXiaTheme(mode = ThemeMode.LIGHT) {
                Surface {
                    ReviewContent(
                        review = CalendarFixtures.yearReview(),
                        onBack = {}, move = {},
                        onOpenTask = { taskClick = it },
                        onOpenMonth = { y, m -> monthClick = y to m }
                    )
                }
            }
        }
        rule.onNodeWithContentDescription("查看1月月度回顾").performClick()
        assertEquals(2026 to 1, monthClick)
        rule.onAllNodesWithText("已办 · 陪爸爸复查", substring = true)[0].performClick()
        assertTrue(taskClick == "t-review")
    }
}
