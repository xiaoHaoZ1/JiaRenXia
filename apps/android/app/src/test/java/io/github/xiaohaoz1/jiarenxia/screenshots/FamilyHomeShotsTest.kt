package io.github.xiaohaoz1.jiarenxia.screenshots

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.xiaohaoz1.jiarenxia.data.settings.ThemeMode
import io.github.xiaohaoz1.jiarenxia.domain.FamilyHomeModel
import io.github.xiaohaoz1.jiarenxia.domain.PersonSearch
import io.github.xiaohaoz1.jiarenxia.core.model.LivingStatus
import io.github.xiaohaoz1.jiarenxia.testutil.FamilyHomeFixtures
import io.github.xiaohaoz1.jiarenxia.ui.common.LocalAppFontFactor
import io.github.xiaohaoz1.jiarenxia.ui.family.FamilyContent
import io.github.xiaohaoz1.jiarenxia.ui.family.FamilyUiState
import io.github.xiaohaoz1.jiarenxia.ui.family.FavoriteManageContent
import io.github.xiaohaoz1.jiarenxia.ui.family.FavoriteManageUiState
import io.github.xiaohaoz1.jiarenxia.ui.search.SearchContent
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
 * 家庭首页重构验收截图（Roborazzi，输出到 build/outputs/roborazzi/family_home/）。
 * 数据全部来自 FamilyHomeFixtures / Demo 的合成家庭，经真实 KinshipEngine 计算。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class FamilyHomeShotsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val outDir = File("build/outputs/roborazzi/family_home")

    private fun capture(
        name: String,
        dark: Boolean = false,
        style: JrxStyle = JrxStyle.JIASHU,
        systemFontScale: Float = 1f,
        appFontScale: Float = 1f,
        beforeCapture: () -> Unit = {},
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
            beforeCapture()
            outDir.mkdirs()
            composeRule.onRoot().captureRoboImage(
                File(outDir, "$name.png").absolutePath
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

    private fun shotFamily(
        name: String,
        st: FamilyUiState,
        dark: Boolean = false,
        style: JrxStyle = JrxStyle.JIASHU,
        systemFontScale: Float = 1f,
        appFontScale: Float = 1f,
        beforeCapture: () -> Unit = {},
        after: () -> Unit = {}
    ) {
        capture(
            name = name,
            dark = dark,
            style = style,
            systemFontScale = systemFontScale,
            appFontScale = appFontScale,
            beforeCapture = beforeCapture
        ) {
            FamilyContent(
                st = st,
                lunar = FamilyHomeFixtures.lunar,
                onOpenPerson = {},
                onAddFamily = {},
                onSearch = {},
                onOpenGraph = {},
                onDial = {}
            )
        }
        after()
    }

    // ---------- 1. 5 人小家庭 ----------

    @Test
    @Config(qualifiers = "w412dp-h1500dp-xxhdpi")
    fun familyHome05Small() {
        shotFamily(
            "family_home_05_small",
            FamilyHomeFixtures.state(FamilyHomeFixtures.fivePersonOverview())
        ) {
            assertTexts("5 位家人", "至亲", "林建国", "管理常用家人")
            assertNoTexts("故去的家人", "共 5 位家人 · 健在")
        }
    }

    // ---------- 2. 55 人大家庭默认首页 ----------

    @Test
    @Config(qualifiers = "w412dp-h2000dp-xxhdpi")
    fun familyHome55Default() {
        shotFamily(
            "family_home_55_default",
            FamilyHomeFixtures.state(FamilyHomeFixtures.large55Overview())
        ) {
            assertTexts(
                "共 55 位家人", "至亲", "查看全部至亲（", "故去的家人",
                "管理常用家人", "共享与连接"
            )
            check(
                composeRule.onAllNodes(hasText("常用家人")).fetchSemanticsNodes().isEmpty()
            ) { "未置顶时不应出现常用家人分区" }
        }
    }

    // ---------- 3. 200 人家庭默认首页 ----------

    @Test
    @Config(qualifiers = "w412dp-h2000dp-xxhdpi")
    fun familyHome200Default() {
        shotFamily(
            "family_home_200_default",
            FamilyHomeFixtures.state(FamilyHomeFixtures.large200Overview())
        ) {
            assertTexts("共 200 位家人", "查看全部至亲（", "故去的家人")
        }
    }

    // ---------- 4. 常用家人置顶后首页 ----------

    @Test
    @Config(qualifiers = "w412dp-h2000dp-xxhdpi")
    fun familyHomeFavoritesPinned() {
        val ov = FamilyHomeFixtures.fivePersonOverview()
        val wife = ov.core.first { it.person.name == "苏晴" }
        val dad = ov.core.first { it.person.name == "林建国" }
        val mom = ov.core.first { it.person.name == "周秀兰" }
        val st = FamilyHomeFixtures.state(
            ov,
            favoriteIds = listOf(wife.person.id, dad.person.id, mom.person.id),
            contactOverdue = mapOf(wife.person.id to 12)
        )
        capture("family_home_favorites_pinned") {
            FamilyContent(
                st = st,
                lunar = FamilyHomeFixtures.lunar,
                onOpenPerson = {}, onAddFamily = {}, onSearch = {},
                onOpenGraph = {}, onDial = {}
            )
        }
        assertTexts("常用家人", "管理", "苏晴", "12 天未联系")
        // 苏晴只出现一次（不在至亲重复）
        val count = composeRule.onAllNodes(hasText("苏晴")).fetchSemanticsNodes().size
        check(count == 1) { "常用家人重复展示: $count" }
    }

    // ---------- 5. 常用家人管理页 ----------

    @Test
    @Config(qualifiers = "w412dp-h1500dp-xxhdpi")
    fun familyHomeFavoritesManage() {
        val ov = FamilyHomeFixtures.fivePersonOverview()
        val wife = ov.core.first { it.person.name == "苏晴" }
        val dad = ov.core.first { it.person.name == "林建国" }
        val mom = ov.core.first { it.person.name == "周秀兰" }
        val others = ov.core.filter {
            it.person.id !in setOf(wife.person.id, dad.person.id)
        }
        capture("family_home_favorites_manage") {
            FavoriteManageContent(
                st = FavoriteManageUiState(
                    loading = false,
                    pinned = listOf(wife, dad),
                    candidates = others
                ),
                onBack = {}
            )
        }
        assertTexts("常用家人管理", "已置顶", "添加常用家人", "上移", "下移", "移除", "添加")
    }

    // ---------- 6. 至亲展开与折叠 ----------

    @Test
    @Config(qualifiers = "w412dp-h1500dp-xxhdpi")
    fun familyHomeCoreExpanded() {
        shotFamily(
            "family_home_core_expanded",
            FamilyHomeFixtures.state(FamilyHomeFixtures.fivePersonOverview())
        ) { assertTexts("至亲", "林建国") }
    }

    @Test
    @Config(qualifiers = "w412dp-h1500dp-xxhdpi")
    fun familyHomeCoreCollapsed() {
        shotFamily(
            "family_home_core_collapsed",
            FamilyHomeFixtures.state(
                FamilyHomeFixtures.fivePersonOverview(),
                expandedOverrides = mapOf(FamilyHomeModel.KEY_CORE to false)
            )
        ) {
            assertTexts("至亲")
            assertNoTexts("林建国")
        }
    }

    // ---------- 7. 故去的家人展开与折叠 ----------

    @Test
    @Config(qualifiers = "w412dp-h2600dp-xxhdpi")
    fun familyHomeDeceasedCollapsed() {
        shotFamily(
            "family_home_deceased_collapsed",
            FamilyHomeFixtures.state(FamilyHomeFixtures.large55Overview())
        ) {
            assertTexts("故去的家人")
            // 默认收起：已故成员（如林福生）不直接出现在首页
            assertNoTexts("林福生")
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h3000dp-xxhdpi")
    fun familyHomeDeceasedExpanded() {
        shotFamily(
            "family_home_deceased_expanded",
            FamilyHomeFixtures.state(
                FamilyHomeFixtures.large55Overview(),
                expandedOverrides = mapOf(FamilyHomeModel.KEY_DECEASED to true)
            )
        ) {
            assertTexts("故去的家人", "至亲", "父系亲属")
        }
    }

    // ---------- 8. 所有家人均已故 ----------

    @Test
    @Config(qualifiers = "w412dp-h1400dp-xxhdpi")
    fun familyHomeAllDeceased() {
        shotFamily(
            "family_home_all_deceased",
            FamilyHomeFixtures.state(
                FamilyHomeFixtures.allDeceasedOverview(), generationCount = 1
            )
        ) {
            assertTexts("共 3 位家人 · 健在 0 位", "故去的家人")
            assertNoTexts("至亲", "管理常用家人")
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h1600dp-xxhdpi")
    fun familyHomeAllDeceasedExpanded() {
        shotFamily(
            "family_home_all_deceased_expanded",
            FamilyHomeFixtures.state(
                FamilyHomeFixtures.allDeceasedOverview(),
                expandedOverrides = mapOf(FamilyHomeModel.KEY_DECEASED to true),
                generationCount = 1
            )
        ) {
            assertTexts("林建国", "周秀兰", "林建春", "父系亲属")
        }
    }

    // ---------- 9. 空状态 ----------

    @Test
    @Config(qualifiers = "w412dp-h1400dp-xxhdpi")
    fun familyHomeEmpty() {
        shotFamily(
            "family_home_empty",
            FamilyHomeFixtures.state(
                FamilyHomeFixtures.emptyOverview(), generationCount = 0
            )
        ) {
            assertTexts("从父母开始，记录你的家人", "添加家人")
            assertNoTexts("至亲", "故去的家人")
        }
    }

    // ---------- 10. 家书浅色/深色/经典 ----------

    @Test
    @Config(qualifiers = "w412dp-h2000dp-xxhdpi")
    fun familyHomeJiashuLight() {
        shotFamily("family_home_jiashu_light", Demo.familyState()) {
            assertTexts("杨家", "至亲", "故去的家人")
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h2000dp-xxhdpi")
    fun familyHomeJiashuDark() {
        shotFamily("family_home_jiashu_dark", Demo.familyState(), dark = true) {
            assertTexts("杨家", "至亲", "故去的家人")
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h2000dp-xxhdpi")
    fun familyHomeClassic() {
        shotFamily(
            "family_home_classic", Demo.familyState(), style = JrxStyle.CLASSIC
        ) {
            assertTexts("家庭", "至亲", "故去的家人", "管理常用家人")
        }
    }

    // ---------- 10.5 近期关怀（样式 / 展开 / 深色 / 大字号 / 空 / 大家庭） ----------

    @Test
    @Config(qualifiers = "w412dp-h2400dp-xxhdpi")
    fun familyHomeCareJiashu() {
        val st = FamilyHomeFixtures.state(
            FamilyHomeFixtures.fivePersonOverview(),
            careItems = FamilyHomeFixtures.careItems()
        )
        shotFamily("family_home_care_jiashu", st) {
            assertTexts(
                "近期关怀", "全部家事", "今天是母亲的生日",
                "18 天没联系了", "12:30", "展开另外 2 项",
                "家庭关系图", "共享与连接", "至亲"
            )
            assertNoTexts("今日惦记", "养老金资格认证", "结婚 4 周年")
            // 顶部双入口各出现一次，底部不再有重复入口
            check(
                composeRule.onAllNodes(hasText("共享与连接"))
                    .fetchSemanticsNodes().size == 1
            ) { "共享与连接应只在顶部出现一次" }
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h2800dp-xxhdpi")
    fun familyHomeCareExpanded() {
        val st = FamilyHomeFixtures.state(
            FamilyHomeFixtures.fivePersonOverview(),
            careItems = FamilyHomeFixtures.careItems()
        )
        capture(
            name = "family_home_care_expanded",
            beforeCapture = {
                composeRule.onNodeWithText("展开另外 2 项").performClick()
                composeRule.waitForIdle()
            }
        ) {
            FamilyContent(
                st = st,
                lunar = FamilyHomeFixtures.lunar,
                onOpenPerson = {}, onAddFamily = {}, onSearch = {},
                onOpenGraph = {}, onDial = {}
            )
        }
        assertTexts("收起", "养老金资格认证", "结婚 4 周年，还有 6 天")
    }

    @Test
    @Config(qualifiers = "w412dp-h2400dp-xxhdpi")
    fun familyHomeCareClassic() {
        val st = FamilyHomeFixtures.state(
            FamilyHomeFixtures.fivePersonOverview(),
            careItems = FamilyHomeFixtures.careItems()
        )
        shotFamily("family_home_care_classic", st, style = JrxStyle.CLASSIC) {
            assertTexts(
                "近期关怀", "全部家事", "今天是母亲的生日",
                "家庭关系图", "共享与连接", "至亲"
            )
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h2400dp-xxhdpi")
    fun familyHomeCareDark() {
        val st = FamilyHomeFixtures.state(
            FamilyHomeFixtures.fivePersonOverview(),
            careItems = FamilyHomeFixtures.careItems()
        )
        shotFamily("family_home_care_jiashu_dark", st, dark = true) {
            assertTexts("近期关怀", "全部家事", "今天是母亲的生日", "展开另外 2 项")
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h2600dp-xxhdpi")
    fun familyHomeCareClassicDark() {
        val st = FamilyHomeFixtures.state(
            FamilyHomeFixtures.fivePersonOverview(),
            careItems = FamilyHomeFixtures.careItems()
        )
        shotFamily(
            "family_home_care_classic_dark", st,
            dark = true, style = JrxStyle.CLASSIC
        ) {
            assertTexts("近期关怀", "全部家事", "今天是母亲的生日")
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h3600dp-xxhdpi")
    fun familyHomeCareLargeFont() {
        val st = FamilyHomeFixtures.state(
            FamilyHomeFixtures.fivePersonOverview(),
            careItems = FamilyHomeFixtures.careItems()
        )
        shotFamily(
            "family_home_care_large",
            st,
            systemFontScale = 1.6f,
            appFontScale = 1.3f
        ) {
            assertTexts("近期关怀", "全部家事", "家庭关系图", "至亲")
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h2400dp-xxhdpi")
    fun familyHomeCareEmpty() {
        val st = FamilyHomeFixtures.state(FamilyHomeFixtures.fivePersonOverview())
        shotFamily("family_home_care_empty", st) {
            assertTexts("家庭关系图", "共享与连接", "至亲")
            assertNoTexts("近期关怀", "全部家事")
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h2600dp-xxhdpi")
    fun familyHomeCareLargeFamily() {
        val st = FamilyHomeFixtures.state(
            FamilyHomeFixtures.large55Overview(),
            careItems = FamilyHomeFixtures.careItems()
        )
        shotFamily("family_home_care_large_family", st) {
            assertTexts(
                "共 55 位家人", "近期关怀", "今天是母亲的生日",
                "全部家事", "查看全部至亲（", "故去的家人"
            )
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h2000dp-xxhdpi")
    fun familyHomeCareLongNames() {
        val st = FamilyHomeFixtures.state(
            FamilyHomeFixtures.longNamesOverview(),
            careItems = FamilyHomeFixtures.careItems()
        )
        shotFamily("family_home_care_long_names", st) {
            assertTexts("欧阳家", "近期关怀", "今天是母亲的生日", "至亲")
        }
    }

    // ---------- 11. 160% 大字号与组合大字号 ----------

    @Test
    @Config(qualifiers = "w412dp-h2600dp-xxhdpi")
    fun familyHomeLarge160() {
        shotFamily(
            "family_home_large_160", Demo.familyState(),
            systemFontScale = 1.6f
        ) {
            assertTexts("杨家", "至亲", "故去的家人")
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h2800dp-xxhdpi")
    fun familyHomeLargeCombo() {
        shotFamily(
            "family_home_large_combo",
            FamilyHomeFixtures.state(FamilyHomeFixtures.longNamesOverview()),
            systemFontScale = 1.25f,
            appFontScale = 1.3f
        ) {
            assertTexts("欧阳家", "欧阳建国·长姓名测试", "至亲")
        }
    }

    // ---------- 12. 长姓名与复杂称谓 ----------

    @Test
    @Config(qualifiers = "w412dp-h1800dp-xxhdpi")
    fun familyHomeLongNames() {
        shotFamily(
            "family_home_long_names",
            FamilyHomeFixtures.state(FamilyHomeFixtures.longNamesOverview())
        ) {
            assertTexts(
                "欧阳建国·长姓名测试", "周秀兰·长姓名测试",
                "母亲大人（长称谓）", "妻子（领证纪念日）"
            )
        }
    }

    // ---------- 附加：已故家人搜索结果标注 ----------

    @Test
    @Config(qualifiers = "w412dp-h915dp-xxhdpi")
    fun familyHomeSearchDeceased() {
        val ov = FamilyHomeFixtures.allDeceasedOverview()
        val dead = ov.byId.values.filter {
            it.person.livingStatus == LivingStatus.DECEASED &&
                it.person.name == "林建国"
        }
        val results = PersonSearch.filter(dead, "林建国")
        capture("family_home_search_deceased") {
            SearchContent(
                query = "林建国",
                results = results,
                onQuery = {},
                onBack = {},
                onOpenPerson = {}
            )
        }
        assertTexts("林建国", "已故")
    }
}
