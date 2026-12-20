package io.github.xiaohaoz1.jiarenxia.screenshots

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.xiaohaoz1.jiarenxia.data.settings.ThemeMode
import io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsCalculator
import io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsRange as CoreRange
import io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsRequest
import io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsScope
import io.github.xiaohaoz1.jiarenxia.ui.common.LocalAppFontFactor
import io.github.xiaohaoz1.jiarenxia.ui.contactstats.ContactStatsContent
import io.github.xiaohaoz1.jiarenxia.ui.person.PersonContactCard
import io.github.xiaohaoz1.jiarenxia.ui.person.PersonDetailContent
import io.github.xiaohaoz1.jiarenxia.ui.person.PersonDetailUiState
import io.github.xiaohaoz1.jiarenxia.ui.theme.JiaRenXiaTheme
import io.github.xiaohaoz1.jiarenxia.ui.theme.JrxStyle
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 「联系统计界面」验收截图（Roborazzi，输出到 build/outputs/roborazzi/）：
 * 人物详情联系卡、全家统计、单人统计、空状态、大量记录、深色、经典、
 * 160% 应用内大字号、系统+应用组合大字号、长姓名+四位数次数。
 * 数据全部为合成家庭（ContactStatsFixtures），并经真实统计引擎计算。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class ContactStatsScreenShotsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun capture(
        name: String,
        dark: Boolean = false,
        style: JrxStyle = JrxStyle.JIASHU,
        systemFontScale: Float = 1f,
        appFontScale: Float = 1f,
        content: @Composable () -> Unit
    ) {
        val res = composeRule.activity.resources
        val cfg = Configuration(res.configuration)
        if (systemFontScale != 1f) {
            cfg.fontScale = systemFontScale
            res.updateConfiguration(cfg, res.displayMetrics)
        }
        try {
            composeRule.setContent {
                val base = LocalDensity.current
                CompositionLocalProvider(
                    LocalAppFontFactor provides appFontScale,
                    LocalDensity provides Density(
                        base.density,
                        (base.fontScale * appFontScale).coerceAtMost(2.0f)
                    )
                ) {
                    JiaRenXiaTheme(
                        mode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT,
                        style = style
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = MaterialTheme.colorScheme.background,
                            contentColor = MaterialTheme.colorScheme.onBackground
                        ) { content() }
                    }
                }
            }
            composeRule.onRoot().captureRoboImage(
                File("build/outputs/roborazzi/$name.png").absolutePath
            )
        } finally {
            if (systemFontScale != 1f) {
                cfg.fontScale = 1f
                res.updateConfiguration(cfg, res.displayMetrics)
            }
        }
    }

    private fun assertTexts(vararg texts: String) {
        texts.forEach {
            check(
                composeRule.onAllNodes(hasText(it, substring = true))
                    .fetchSemanticsNodes().isNotEmpty()
            ) { "未找到包含文本的节点: " + it }
        }
    }

    private fun assertNoTexts(vararg texts: String) {
        texts.forEach {
            check(
                composeRule.onAllNodes(hasText(it, substring = true))
                    .fetchSemanticsNodes().isEmpty()
            ) { "不应出现文本: " + it }
        }
    }

    private fun assertDescs(vararg descs: String) {
        descs.forEach {
            check(
                composeRule.onAllNodes(hasContentDescription(it))
                    .fetchSemanticsNodes().isNotEmpty()
            ) { "未找到 contentDescription: " + it }
        }
    }

    private fun countText(text: String): Int =
        composeRule.onAllNodes(hasText(text)).fetchSemanticsNodes().size

    /** 人物详情联系卡（有记录）：3 天前 · 电话 / 本月 6 次 / 今年 48 次 / 累计 126 次。 */
    private fun personCardState(withLogs: Boolean): PersonDetailUiState {
        val base = Demo.detailOf("mom")
        if (!withLogs) {
            return base.copy(
                contactLogs = emptyList(),
                contactMonthCount = 0,
                contactYearCount = 0,
                contactTotalCount = 0,
                contactPlanDays = null,
                nextContactDate = null
            )
        }
        val person = base.detail!!.person
        val logs = ContactStatsFixtures.familyLogs()
            .filter { it.personId == "mom" }
            .sortedByDescending { it.atMillis }
        val now = ContactStatsFixtures.nowMillis()
        val zone = ContactStatsFixtures.zone
        fun count(range: CoreRange): Int = ContactStatsCalculator.calculate(
            logs = logs,
            people = listOf(person),
            request = ContactStatsRequest(
                scope = ContactStatsScope.Person(person.id),
                range = range
            ),
            nowMillis = now,
            zoneId = zone
        ).totalContacts
        val month = count(CoreRange.ThisMonth)
        val year = count(CoreRange.ThisYear)
        val total = count(CoreRange.All)
        return base.copy(
            contactLogs = logs,
            contactMonthCount = month,
            contactYearCount = year,
            contactTotalCount = total,
            contactPlanDays = 7,
            nextContactDate = ContactStatsFixtures.today.plusDays(4)
        )
    }

    @Test
    @Config(qualifiers = "w412dp-h1100dp-xxhdpi")
    fun personContactCard() {
        capture("contact_person_card") {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                PersonContactCard(
                    st = personCardState(withLogs = true),
                    today = ContactStatsFixtures.today,
                    onOpenStats = {},
                    onSetContactPlan = {},
                    onLogContact = { _, _ -> },
                    onDeleteContactLog = {}
                )
            }
        }.also {
            check(countText("6 次") >= 1) { "应显示本月 6 次" }
            check(countText("48 次") >= 1) { "应显示今年 48 次" }
            check(countText("126 次") >= 1) { "应显示累计 126 次" }
            assertTexts(
                "联系", "查看统计 ›", "3 天前 · 电话",
                "本月", "今年", "累计",
                "多久提醒你联系一次", "下次该联系 · 10月24日",
                "记一次联系", "全部 ›",
                "打电话问了降压药还有没有"
            )
            assertDescs("删除这条联系记录")
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h1100dp-xxhdpi")
    fun personContactCardEmpty() {
        capture("contact_person_card_empty") {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                PersonContactCard(
                    st = personCardState(withLogs = false),
                    today = ContactStatsFixtures.today,
                    onOpenStats = {},
                    onSetContactPlan = {},
                    onLogContact = { _, _ -> },
                    onDeleteContactLog = {}
                )
            }
        }.also {
            assertTexts("联系", "还没有联系记录", "查看统计 ›", "记一次联系")
            check(countText("0 次") == 3) { "无记录时三项统计都应显示 0 次" }
            assertNoTexts("126 次", "48 次", "示例")
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h1500dp-xxhdpi")
    fun personContactCardLarge160() {
        capture("contact_person_card_large160", appFontScale = 1.6f) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                PersonContactCard(
                    st = personCardState(withLogs = true),
                    today = ContactStatsFixtures.today,
                    onOpenStats = {},
                    onSetContactPlan = {},
                    onLogContact = { _, _ -> },
                    onDeleteContactLog = {}
                )
            }
        }.also {
            assertTexts("联系", "查看统计 ›", "3 天前 · 电话", "6 次", "48 次", "126 次")
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h1700dp-xxhdpi")
    fun personContactCardCombinedLarge() {
        capture(
            "contact_person_card_combined_large",
            systemFontScale = 1.3f,
            appFontScale = 1.3f
        ) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                PersonContactCard(
                    st = personCardState(withLogs = true),
                    today = ContactStatsFixtures.today,
                    onOpenStats = {},
                    onSetContactPlan = {},
                    onLogContact = { _, _ -> },
                    onDeleteContactLog = {}
                )
            }
        }.also {
            assertTexts("联系", "查看统计 ›", "3 天前 · 电话", "6 次", "48 次", "126 次")
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h2500dp-xxhdpi")
    fun personDetailPageWithContactCard() {
        capture("contact_person_detail_page") {
            PersonDetailContent(
                lunar = Demo.lunar,
                st = personCardState(withLogs = true),
                today = ContactStatsFixtures.today,
                snackbar = androidx.compose.material3.SnackbarHostState(),
                onBack = {}, onEdit = {}, onRelate = {}, onOpenPerson = {},
                onDial = {}, onSetReminder = { _, _ -> },
                onSetReminderOffsets = { _, _ -> }, onSetCustomTitle = {},
                onDeletePerson = {}, onSetSiblingOrder = { _, _, _ -> },
                onRemoveRelation = {}
            )
        }.also {
            assertTexts("联系", "查看统计 ›", "3 天前 · 电话", "记一次联系")
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h2800dp-xxhdpi")
    fun statsFamily() {
        val st = ContactStatsFixtures.buildUiState()
        capture("contact_stats_family") {
            ContactStatsContent(st = st, today = ContactStatsFixtures.today, onBack = {})
        }.also {
            assertTexts(
                "联系统计", "全部家人", "本月", "近30天", "今年", "全部",
                "联系次数", "联系家人数", "联系天数",
                "联系趋势", "最近六个月，每月联系次数（不随上方筛选范围变化）",
                "5月", "6月", "7月", "8月", "9月", "10月",
                "联系方式", "电话", "见面", "微信/消息", "视频", "其他",
                "家人联系情况", "排序", "联系次数", "最近联系", "最久未联系",
                "周婉清", "林建国", "沈玉兰", "欧阳夏侯司徒长风",
                "很久没联系了", "已超过 9 天", "已超过 20 天"
            )
            assertNoTexts("评分", "排行", "守护")
            check(countText("0") >= 1) { "七月零值应在趋势图中显示 0" }
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h2600dp-xxhdpi")
    fun statsSingle() {
        val st = ContactStatsFixtures.buildUiState(
            selectedPersonId = "mom",
            logs = ContactStatsFixtures.singleShortLogs()
        )
        capture("contact_stats_single") {
            ContactStatsContent(st = st, today = ContactStatsFixtures.today, onBack = {})
        }.also {
            assertTexts(
                "联系统计", "母亲 · 周婉清",
                "联系次数", "联系天数", "最近联系",
                "12 次", "全部联系记录", "共 12 条",
                "讲了一下最近的身体情况", "约好周末回家吃饭"
            )
            assertNoTexts("家人联系情况", "很久没联系了")
            assertDescs("删除这条联系记录")
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h2500dp-xxhdpi")
    fun statsEmpty() {
        val st = ContactStatsFixtures.buildUiState(
            logs = emptyList(),
            plans = emptyList()
        )
        capture("contact_stats_empty") {
            ContactStatsContent(st = st, today = ContactStatsFixtures.today, onBack = {})
        }.also {
            assertTexts(
                "联系统计", "全部家人", "还没有联系记录",
                "记下第一次联系，这里会慢慢出现你和家人的往来。",
                "记一次联系"
            )
            check(countText("0 次") >= 3) { "空数据各项统计应显示 0 次" }
            assertNoTexts("126 次", "示例", "虚假")
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h2800dp-xxhdpi")
    fun statsManyRecords() {
        val st = ContactStatsFixtures.buildUiState(
            selectedPersonId = "mom",
            logs = ContactStatsFixtures.manyLogs()
        )
        capture("contact_stats_many_records") {
            ContactStatsContent(st = st, today = ContactStatsFixtures.today, onBack = {})
        }.also {
            assertTexts(
                "母亲 · 周婉清", "126 次", "全部联系记录", "共 126 条",
                "2026年10月17日 · 电话", "打电话问了降压药还有没有"
            )
            assertDescs("删除这条联系记录")
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h2800dp-xxhdpi")
    fun statsDark() {
        val st = ContactStatsFixtures.buildUiState()
        capture("contact_stats_dark", dark = true) {
            ContactStatsContent(st = st, today = ContactStatsFixtures.today, onBack = {})
        }.also {
            assertTexts("联系统计", "全部家人", "联系趋势", "联系方式", "很久没联系了")
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h2800dp-xxhdpi")
    fun statsClassic() {
        val st = ContactStatsFixtures.buildUiState()
        capture("contact_stats_classic", style = JrxStyle.CLASSIC) {
            ContactStatsContent(st = st, today = ContactStatsFixtures.today, onBack = {})
        }.also {
            assertTexts("联系统计", "全部家人", "联系趋势", "联系方式", "家人联系情况")
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h3400dp-xxhdpi")
    fun statsLarge160() {
        val st = ContactStatsFixtures.buildUiState()
        capture("contact_stats_large160", appFontScale = 1.6f) {
            ContactStatsContent(st = st, today = ContactStatsFixtures.today, onBack = {})
        }.also {
            assertTexts("联系统计", "全部家人", "联系趋势", "联系方式", "很久没联系了")
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h3400dp-xxhdpi")
    fun statsCombinedLarge() {
        val st = ContactStatsFixtures.buildUiState()
        capture(
            "contact_stats_combined_large",
            systemFontScale = 1.3f,
            appFontScale = 1.3f
        ) {
            ContactStatsContent(st = st, today = ContactStatsFixtures.today, onBack = {})
        }.also {
            assertTexts("联系统计", "全部家人", "联系趋势")
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h2800dp-xxhdpi")
    fun statsLongNameAndCounts() {
        val st = ContactStatsFixtures.buildUiState(
            logs = ContactStatsFixtures.longValueLogs(),
            plans = ContactStatsFixtures.longValuePlans()
        )
        capture("contact_stats_long_values") {
            ContactStatsContent(st = st, today = ContactStatsFixtures.today, onBack = {})
        }.also {
            assertTexts(
                "欧阳夏侯司徒长风", "1236 次", "1024 次", "2260 次"
            )
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h3600dp-xxhdpi")
    fun statsLongValuesLarge160() {
        val st = ContactStatsFixtures.buildUiState(
            logs = ContactStatsFixtures.longValueLogs(),
            plans = ContactStatsFixtures.longValuePlans()
        )
        capture("contact_stats_long_values_large160", appFontScale = 1.6f) {
            ContactStatsContent(st = st, today = ContactStatsFixtures.today, onBack = {})
        }.also {
            assertTexts("欧阳夏侯司徒长风", "1236 次", "1024 次")
        }
    }
}
