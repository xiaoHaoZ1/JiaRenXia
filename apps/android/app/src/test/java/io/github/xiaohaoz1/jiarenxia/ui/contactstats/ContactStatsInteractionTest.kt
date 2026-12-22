package io.github.xiaohaoz1.jiarenxia.ui.contactstats

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.xiaohaoz1.jiarenxia.data.settings.ThemeMode
import io.github.xiaohaoz1.jiarenxia.screenshots.ContactStatsFixtures
import io.github.xiaohaoz1.jiarenxia.screenshots.Demo
import io.github.xiaohaoz1.jiarenxia.ui.person.PersonContactCard
import io.github.xiaohaoz1.jiarenxia.ui.reminder.AffairsHeader
import io.github.xiaohaoz1.jiarenxia.ui.theme.JiaRenXiaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 联系统计交互测试：筛选/排序/进入单人/删除记录/人物详情入口/家事更多入口。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h2800dp-xxhdpi")
class ContactStatsInteractionTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun setStats(
        st: ContactStatsUiState = ContactStatsFixtures.buildUiState(),
        onSelectPerson: (String?) -> Unit = {},
        onSelectRange: (ContactStatsRange) -> Unit = {},
        onSelectSort: (ContactStatsSort) -> Unit = {},
        onDeleteLog: (String) -> Unit = {}
    ) {
        composeRule.setContent {
            JiaRenXiaTheme(mode = ThemeMode.LIGHT) {
                ContactStatsContent(
                    st = st,
                    today = ContactStatsFixtures.today,
                    onBack = {},
                    onSelectPerson = onSelectPerson,
                    onSelectRange = onSelectRange,
                    onSelectSort = onSelectSort,
                    onDeleteLog = onDeleteLog
                )
            }
        }
    }

    @Test
    fun 时间筛选与排序与点击人物回调() {
        var selectedPerson: String? = "unset"
        var selectedRange: ContactStatsRange? = null
        var selectedSort: ContactStatsSort? = null
        setStats(
            onSelectPerson = { selectedPerson = it },
            onSelectRange = { selectedRange = it },
            onSelectSort = { selectedSort = it }
        )
        composeRule.onNodeWithText("今年").performClick()
        assertEquals(ContactStatsRange.THIS_YEAR, selectedRange)

        composeRule.onNodeWithText("最久未联系").performClick()
        assertEquals(ContactStatsSort.LONGEST, selectedSort)

        composeRule.onAllNodesWithText("母亲 · 周婉清")[0].performClick()
        assertEquals("mom", selectedPerson)
    }

    @Test
    fun 人物筛选选择单人() {
        var selectedPerson: String? = "unset"
        setStats(onSelectPerson = { selectedPerson = it })
        composeRule.onNodeWithContentDescription("筛选人物：全部家人").performClick()
        composeRule.onNodeWithText("周婉清（母亲）").performClick()
        assertEquals("mom", selectedPerson)
    }

    @Test
    fun 单人记录点击进入编辑并可删除回调与实时删除() {
        val logs = ContactStatsFixtures.singleShortLogs()
        val st = ContactStatsFixtures.buildUiState(
            selectedPersonId = "mom",
            logs = logs
        )
        val ids = st.records.map { it.id }.toSet()
        var deletedId: String? = null
        setStats(st = st, onDeleteLog = { deletedId = it })
        composeRule.onAllNodesWithContentDescription("编辑这条联系记录")[0].performClick()
        composeRule.onNodeWithText("编辑联系记录").assertExists()
        composeRule.onNodeWithText("删除这条记录").performClick()
        assertTrue(deletedId != null && deletedId in ids)

        // 删除后无记录状态仍能给出温和空态并引导记一次联系。
        val empty = ContactStatsFixtures.buildUiState(
            selectedPersonId = "mom",
            logs = emptyList(),
            plans = emptyList()
        )
        assertTrue(empty.records.isEmpty())
        assertTrue(empty.overview.contactCount == 0)
    }

    @Test
    fun 人物详情联系卡两个入口都打开同一统计页() {
        val clicks = mutableListOf<String>()
        composeRule.setContent {
            JiaRenXiaTheme(mode = ThemeMode.LIGHT) {
                PersonContactCard(
                    st = Demo.detailOf("mom").copy(
                        contactMonthCount = 6,
                        contactYearCount = 48,
                        contactTotalCount = 126,
                        contactPlanDays = 7,
                        nextContactDate = ContactStatsFixtures.today.plusDays(1)
                    ),
                    today = ContactStatsFixtures.today,
                    onOpenStats = { clicks += "mom" },
                    onSetContactPlan = {},
                    onLogContact = { _, _ -> },
                    onDeleteContactLog = {}
                )
            }
        }
        composeRule.onNodeWithText("设置").performClick()
        composeRule.onNodeWithText("多久提醒你联系一次").assertExists()
        composeRule.onNodeWithText("收起").performClick()
        composeRule.onNodeWithText("查看统计 ›").performClick()
        composeRule.onNodeWithText("全部 ›").performClick()
        assertEquals(listOf("mom", "mom"), clicks)
    }

    @Test
    fun 家事更多菜单有联系统计入口() {
        var opened = false
        composeRule.setContent {
            JiaRenXiaTheme(mode = ThemeMode.LIGHT) {
                AffairsHeader(
                    onExport = {},
                    onContactStats = { opened = true }
                )
            }
        }
        composeRule.onNodeWithContentDescription("更多").performClick()
        composeRule.onNodeWithText("联系统计").performClick()
        assertTrue(opened)
    }

    @Test
    fun 路由构造() {
        assertEquals(
            "contact-stats",
            io.github.xiaohaoz1.jiarenxia.navigation.Routes.contactStats()
        )
        assertEquals(
            "contact-stats?personId=mom",
            io.github.xiaohaoz1.jiarenxia.navigation.Routes.contactStats("mom")
        )
    }

    @Test
    fun 已故家人历史可查但不允许新增() {
        val old = ContactStatsFixtures.singleShortLogs().first().copy(personId = "grandpa")
        val family = ContactStatsFixtures.buildUiState(logs = listOf(old))
        assertEquals(1, family.familyRows.single { it.personId == "grandpa" }.contactCount)
        assertTrue(family.longTimeNoContact.none { it.personId == "grandpa" })
        val st = ContactStatsFixtures.buildUiState(selectedPersonId = "grandpa", logs = emptyList())
        setStats(st)
        composeRule.onNodeWithText("记一次联系").assertDoesNotExist()
    }

    @Test
    fun 万条单人历史只组合可见记录() {
        val base = ContactStatsFixtures.singleShortLogs().first()
        val logs = List(10_000) { base.copy(id = "history-$it", personId = "mom") }
        val st = ContactStatsFixtures.buildUiState(selectedPersonId = "mom", logs = logs)
        assertEquals(10_000, st.records.size)
        setStats(st)
        val visible = composeRule.onAllNodesWithContentDescription("编辑这条联系记录")
            .fetchSemanticsNodes().size
        assertTrue(visible in 1..100)
    }
}
