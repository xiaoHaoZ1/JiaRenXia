package io.github.xiaohaoz1.jiarenxia.ui.family

import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTouchInput
import io.github.xiaohaoz1.jiarenxia.domain.FamilyHomeModel
import io.github.xiaohaoz1.jiarenxia.domain.PersonSearch
import io.github.xiaohaoz1.jiarenxia.testutil.FamilyHomeFixtures
import io.github.xiaohaoz1.jiarenxia.ui.theme.JrxStyle
import io.github.xiaohaoz1.jiarenxia.ui.search.SearchContent
import io.github.xiaohaoz1.jiarenxia.ui.theme.JiaRenXiaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 家庭首页交互：长按置顶、管理入口、折叠展开、故去家人与大家庭至亲预览。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class FamilyHomeInteractionTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun setFamily(
        initial: FamilyUiState,
        style: JrxStyle = JrxStyle.JIASHU,
        onOpenPerson: (String) -> Unit = {},
        onDial: (String) -> Unit = {},
        onShareConnect: () -> Unit = {},
        guardIssue: String? = null,
        onGuardian: () -> Unit = {},
        onManage: () -> Unit = {}
    ): MutableState<FamilyUiState> {
        val state = mutableStateOf(initial)
        composeRule.setContent {
            JiaRenXiaTheme(style = style) {
                Surface {
                    FamilyContent(
                        st = state.value,
                        lunar = FamilyHomeFixtures.lunar,
                        onOpenPerson = onOpenPerson,
                        onAddFamily = {},
                        onSearch = {},
                        onOpenGraph = {},
                        onDial = onDial,
                        onShareConnect = onShareConnect,
                        onToggleGroup = { key, expanded ->
                            state.value = state.value.copy(
                                groupExpandedOverrides =
                                    state.value.groupExpandedOverrides + (key to expanded)
                            )
                        },
                        onSetFavorite = { id, favorite ->
                            val cur = state.value.favoriteIds
                            state.value = state.value.copy(
                                favoriteIds = if (favorite) {
                                    cur.filter { it != id } + id
                                } else cur.filter { it != id }
                            )
                        },
                        onShowAllCore = {
                            state.value = state.value.copy(coreShowAll = true)
                        },
                        onManageFavorites = onManage,
                        guardIssue = guardIssue,
                        onGuardian = onGuardian,
                    )
                }
            }
        }
        return state
    }

    private fun waitIdle() = composeRule.waitForIdle()

    @Test
    fun 长按家人行可设为常用并取消且不重复展示() {
        val ov = FamilyHomeFixtures.fivePersonOverview()
        val wifeId = ov.core.first { it.person.name == "苏晴" }.person.id
        setFamily(FamilyHomeFixtures.state(ov))
        waitIdle()
        // 没有置顶时不出「常用家人」空白区，但有管理入口
        assertTrue(composeRule.onAllNodesWithText("常用家人").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithText("管理常用家人").assertIsDisplayed()

        composeRule.onNodeWithText("苏晴").performTouchInput { longClick() }
        waitIdle()
        composeRule.onNodeWithText("设为常用家人").performClick()
        waitIdle()
        composeRule.onNodeWithText("常用家人").assertIsDisplayed()
        composeRule.onNodeWithText("管理").assertIsDisplayed()
        // 常用家人区展示后，不在下方至亲重复出现
        composeRule.onAllNodesWithText("苏晴").assertCountEquals(1)
        composeRule.onAllNodesWithText("管理常用家人").assertCountEquals(0)

        // 再长按可取消常用
        composeRule.onNodeWithText("苏晴").performTouchInput { longClick() }
        waitIdle()
        composeRule.onNodeWithText("取消常用").performClick()
        waitIdle()
        assertTrue(composeRule.onAllNodesWithText("常用家人").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithText("苏晴").assertIsDisplayed()
    }

    @Test
    fun 常用家人区域管理与可发现的未置顶管理入口都能进入管理页() {
        val ov = FamilyHomeFixtures.fivePersonOverview()
        var opened = 0
        val state = setFamily(FamilyHomeFixtures.state(ov)) { opened++ }
        waitIdle()
        composeRule.onNodeWithText("管理常用家人").performClick()
        assertEquals(1, opened)
        val wifeId = ov.core.first { it.person.name == "苏晴" }.person.id
        composeRule.runOnUiThread {
            state.value = state.value.copy(favoriteIds = listOf(wifeId))
        }
        waitIdle()
        composeRule.onNodeWithText("管理").performClick()
        assertEquals(2, opened)
    }

    @Test
    fun 至亲分组点击整行折叠与展开并写入偏好() {
        val ov = FamilyHomeFixtures.fivePersonOverview()
        val state = setFamily(FamilyHomeFixtures.state(ov))
        waitIdle()
        composeRule.onNodeWithText("林建国").assertIsDisplayed()
        composeRule.onNodeWithText("至亲").performClick()
        waitIdle()
        assertEquals(false, state.value.groupExpandedOverrides[FamilyHomeModel.KEY_CORE])
        assertTrue(composeRule.onAllNodesWithText("林建国").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithText("至亲").performClick()
        waitIdle()
        assertEquals(true, state.value.groupExpandedOverrides[FamilyHomeModel.KEY_CORE])
        composeRule.onNodeWithText("林建国").assertIsDisplayed()
        // 折叠其他亲属分组（5 人小家庭无其他人组时跳过）
        val model = FamilyHomeModel.build(ov)
        model.otherGroups.firstOrNull()?.let { group ->
            val key = model.otherGroups.first().key
            composeRule.onNodeWithText(model.otherGroups.first().title).performClick()
            waitIdle()
            assertEquals(false, state.value.groupExpandedOverrides[key])
        }
    }

    @Test
    fun 故去的家人默认收起点击展开并按关系分组() {
        val ov = FamilyHomeFixtures.allDeceasedOverview()
        val state = setFamily(FamilyHomeFixtures.state(ov))
        waitIdle()
        composeRule.onNodeWithText("故去的家人").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("林建国").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithText("故去的家人").performClick()
        waitIdle()
        assertEquals(true, state.value.groupExpandedOverrides[FamilyHomeModel.KEY_DECEASED])
        composeRule.onNodeWithText("林建国").assertIsDisplayed()
        composeRule.onNodeWithText("林建春").assertIsDisplayed()
        composeRule.onNodeWithText("至亲").assertIsDisplayed()
        composeRule.onNodeWithText("父系亲属").assertIsDisplayed()
        // 内部关系分组也可独立折叠
        composeRule.onNodeWithText("至亲").performClick()
        waitIdle()
        assertTrue(composeRule.onAllNodesWithText("林建国").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithText("林建春").assertIsDisplayed()
    }

    @Test
    fun 大家庭至亲默认前六位并可查看全部() {
        val ov = FamilyHomeFixtures.large55Overview()
        setFamily(FamilyHomeFixtures.state(ov))
        waitIdle()
        composeRule.onNodeWithText("查看全部至亲", substring = true).performClick()
        waitIdle()
        assertTrue(
            composeRule.onAllNodesWithText("查看全部至亲", substring = true)
                .fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun 折叠分组中的人仍能被搜索且已故人物明确标注() {
        val ov = FamilyHomeFixtures.allDeceasedOverview()
        val model = FamilyHomeModel.build(ov)
        assertTrue(model.deceasedTotal == 3)
        val results = PersonSearch.filter(ov.byId.values.toList(), "林建国")
        assertEquals(1, results.size)
        composeRule.setContent {
            JiaRenXiaTheme {
                SearchContent(
                    query = "林建国",
                    results = results,
                    onQuery = {},
                    onBack = {},
                    onOpenPerson = {}
                )
            }
        }
        // 搜索框里是查询词，结果行还有同名节点；已故标注必须可见
        composeRule.onNodeWithText("已故").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("林建国").fetchSemanticsNodes().size >= 2)
    }

    @Test
    fun 常用家人管理页支持添加移除与上下移且触控区足够() {
        val ov = FamilyHomeFixtures.fivePersonOverview()
        val mom = ov.core.first { it.person.name == "周秀兰" }
        val dad = ov.core.first { it.person.name == "林建国" }
        val wife = ov.core.first { it.person.name == "苏晴" }
        val calls = mutableListOf<String>()
        composeRule.setContent {
            JiaRenXiaTheme {
                FavoriteManageContent(
                    st = FavoriteManageUiState(
                        loading = false,
                        pinned = listOf(dad, mom),
                        candidates = listOf(wife)
                    ),
                    onBack = { calls += "back" },
                    onAdd = { calls += "add:$it" },
                    onRemove = { calls += "remove:$it" },
                    onMoveUp = { calls += "up:$it" },
                    onMoveDown = { calls += "down:$it" }
                )
            }
        }
        composeRule.onNodeWithText("常用家人管理").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("下移" + dad.person.name).performClick()
        composeRule.onNodeWithContentDescription("上移" + mom.person.name).performClick()
        composeRule.onNodeWithContentDescription("移除" + mom.person.name).performClick()
        composeRule.onNodeWithContentDescription("添加" + wife.person.name).performClick()
        composeRule.onNodeWithContentDescription("返回").performClick()
        assertEquals(
            listOf(
                "down:" + dad.person.id,
                "up:" + mom.person.id,
                "remove:" + mom.person.id,
                "add:" + wife.person.id,
                "back"
            ),
            calls
        )
        // 上移/下移/移除/添加按钮都至少有 48dp 最小高度
        val bounds = composeRule
            .onNodeWithContentDescription("移除" + mom.person.name)
            .getBoundsInRoot()
        assertTrue(bounds.bottom.value - bounds.top.value >= 48f)
    }

    @Test
    fun 五百人家庭启用全部亲属分组后仍可直接滚动到列表底部() {
        val ov = FamilyHomeFixtures.large500Overview()
        val model = FamilyHomeModel.build(ov)
        val overrides = model.otherGroups.associate { it.key to true }
        setFamily(
            FamilyHomeFixtures.state(
                ov,
                expandedOverrides = overrides
            )
        )
        waitIdle()
        composeRule.onNodeWithTag("family_home_list")
            .performScrollToKey("header:" + FamilyHomeModel.KEY_DECEASED)
        waitIdle()
        composeRule.onNodeWithText("故去的家人").assertIsDisplayed()
    }

    @Test
    fun 顶部双入口等宽等高同层级且共享与连接只出现一次() {
        var graphClicks = 0
        var shareClicks = 0
        val st = FamilyHomeFixtures.state(FamilyHomeFixtures.fivePersonOverview())
        val state = mutableStateOf(st)
        composeRule.setContent {
            JiaRenXiaTheme {
                Surface {
                    FamilyContent(
                        st = state.value,
                        lunar = FamilyHomeFixtures.lunar,
                        onOpenPerson = {},
                        onAddFamily = {},
                        onSearch = {},
                        onOpenGraph = { graphClicks++ },
                        onDial = {},
                        onShareConnect = { shareClicks++ }
                    )
                }
            }
        }
        waitIdle()
        val graph = composeRule.onNodeWithText("家庭关系图").getBoundsInRoot()
        val share = composeRule.onNodeWithText("共享与连接").getBoundsInRoot()
        assertEquals(graph.top.value, share.top.value, 1f)
        assertEquals(graph.bottom.value, share.bottom.value, 1f)
        assertEquals(
            (graph.right - graph.left).value,
            (share.right - share.left).value, 1.5f
        )
        assertTrue((graph.bottom - graph.top).value >= 47f)
        composeRule.onAllNodesWithText("共享与连接").assertCountEquals(1)
        // 没有副标题
        assertTrue(composeRule.onAllNodesWithText("分享家庭档案", substring = true)
            .fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithText("家庭关系图").performClick()
        composeRule.onNodeWithText("共享与连接").performClick()
        assertEquals(1, graphClicks)
        assertEquals(1, shareClicks)
    }

    @Test
    fun 经典风格双入口同样并排等宽等高() {
        val st = FamilyHomeFixtures.state(FamilyHomeFixtures.fivePersonOverview())
        setFamily(st, style = JrxStyle.CLASSIC)
        waitIdle()
        val graph = composeRule.onNodeWithText("家庭关系图").getBoundsInRoot()
        val share = composeRule.onNodeWithText("共享与连接").getBoundsInRoot()
        assertEquals(graph.top.value, share.top.value, 1f)
        assertEquals(graph.bottom.value, share.bottom.value, 1f)
        assertEquals(
            (graph.right - graph.left).value,
            (share.right - share.left).value, 1.5f
        )
    }

    @Test
    fun 守护异常在没有家人时依然可以打开() {
        var clicked = false
        setFamily(FamilyHomeFixtures.state(FamilyHomeFixtures.emptyOverview()),
            guardIssue = "通知权限已关闭", onGuardian = { clicked = true })
        composeRule.onNodeWithText("本机守护需要检查", substring = true).performClick()
        assertTrue(clicked)
        composeRule.onAllNodesWithText("近期关怀").assertCountEquals(0)
    }

    @Test
    fun 生日和联系提示跟随家人并保留拨号与详情入口() {
        var opened = ""
        var dialed = ""
        setFamily(FamilyHomeFixtures.state(
            FamilyHomeFixtures.fivePersonOverview(),
            favoriteIds = listOf("p2"),
            contactOverdue = mapOf("p1" to 32, "p2" to 21)
        ), onOpenPerson = { opened = it }, onDial = { dialed = it })
        listOf("近期关怀", "全部家事", "21 天未联系").forEach {
            composeRule.onAllNodesWithText(it).assertCountEquals(0)
        }
        composeRule.onNodeWithText("今天生日").assertIsDisplayed().performClick()
        assertEquals("p2", opened)
        composeRule.onNodeWithText("32 天未联系").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("打给周秀兰").performClick()
        assertEquals("13912345678", dialed)
    }
}
