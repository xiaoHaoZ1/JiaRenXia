package io.github.xiaohaoz1.jiarenxia.widget

import android.content.Context
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.compose
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.testing.unit.GlanceAppWidgetUnitTest
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.assertHasText
import androidx.glance.testing.unit.hasTextEqualTo
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.xiaohaoz1.jiarenxia.MainActivity
import io.github.xiaohaoz1.jiarenxia.data.settings.WidgetThemeMode
import io.github.xiaohaoz1.jiarenxia.domain.LifeDays
import io.github.xiaohaoz1.jiarenxia.domain.anniversary.CoupleCounter.CoupleLine
import io.github.xiaohaoz1.jiarenxia.ui.theme.JrxStyle
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 三个桌面插件的渲染验收：每个状态先校验 Glance 节点树（含不同 4×2/4×4 尺寸），
 * 再把同一份内容翻译为 RemoteViews 生成深浅色 Roborazzi 截图。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
class JrxWidgetRenderTest {

    // ---------- 近期家事：4×2 / 4×4，浅色/深色 ----------

    @Test
    @Config(qualifiers = "w360dp-h800dp-notnight-xxhdpi")
    fun timeline4x2Light() = verifyAndCapture(
        "timeline_4x2_light", readyState(), WidgetKind.TIMELINE,
        TIMELINE_WIDTH_DP, TIMELINE_4X2_HEIGHT_DP, WidgetThemeMode.SYSTEM,
    )

    @Test
    @Config(qualifiers = "w360dp-h800dp-night-xxhdpi")
    fun timeline4x2Dark() = verifyAndCapture(
        "timeline_4x2_dark", readyState(), WidgetKind.TIMELINE,
        TIMELINE_WIDTH_DP, TIMELINE_4X2_HEIGHT_DP, WidgetThemeMode.SYSTEM,
    )

    @Test
    @Config(qualifiers = "w360dp-h800dp-notnight-xxhdpi")
    fun timeline4x4Light() = verifyAndCapture(
        "timeline_4x4_light", readyState(), WidgetKind.TIMELINE,
        TIMELINE_WIDTH_DP, TIMELINE_4X4_HEIGHT_DP, WidgetThemeMode.SYSTEM,
    )

    @Test
    @Config(qualifiers = "w360dp-h800dp-night-xxhdpi")
    fun timeline4x4Dark() = verifyAndCapture(
        "timeline_4x4_dark", readyState(), WidgetKind.TIMELINE,
        TIMELINE_WIDTH_DP, TIMELINE_4X4_HEIGHT_DP, WidgetThemeMode.SYSTEM,
    )

    /** 今日无事：4×2 焦点优先逾期，提醒使用真实的“明天/7 天后”。 */
    @Test
    @Config(qualifiers = "w360dp-h800dp-notnight-xxhdpi")
    fun timeline4x2TodayEmptyLight() = verifyAndCapture(
        "timeline_4x2_today_empty_light", todayEmptyState(), WidgetKind.TIMELINE,
        TIMELINE_WIDTH_DP, TIMELINE_4X2_HEIGHT_DP, WidgetThemeMode.SYSTEM,
    )

    @Test
    @Config(qualifiers = "w360dp-h800dp-night-xxhdpi")
    fun timeline4x4TodayEmptyDark() = verifyAndCapture(
        "timeline_4x4_today_empty_dark", todayEmptyState(), WidgetKind.TIMELINE,
        TIMELINE_WIDTH_DP, TIMELINE_4X4_HEIGHT_DP, WidgetThemeMode.SYSTEM,
    )

    /** 近期全空。 */
    @Test
    @Config(qualifiers = "w360dp-h800dp-notnight-xxhdpi")
    fun timeline4x4EmptyLight() = verifyAndCapture(
        "timeline_4x4_empty_light", WidgetState.Empty, WidgetKind.TIMELINE,
        TIMELINE_WIDTH_DP, TIMELINE_4X4_HEIGHT_DP, WidgetThemeMode.SYSTEM,
    )

    @Test
    @Config(qualifiers = "w360dp-h800dp-night-xxhdpi")
    fun timeline4x2EmptyDark() = verifyAndCapture(
        "timeline_4x2_empty_dark", WidgetState.Empty, WidgetKind.TIMELINE,
        TIMELINE_WIDTH_DP, TIMELINE_4X2_HEIGHT_DP, WidgetThemeMode.SYSTEM,
    )

    /** 小可用高度下 4×2 仍保留标题、焦点和两条提醒。 */
    @Test
    @Config(qualifiers = "w360dp-h800dp-notnight-xxhdpi")
    fun timeline4x2SmallHeightLight() = verifyAndCapture(
        "timeline_4x2_small_light", readyState(), WidgetKind.TIMELINE,
        TIMELINE_WIDTH_DP, TIMELINE_4X2_SMALL_HEIGHT_DP, WidgetThemeMode.SYSTEM,
    )

    // ---------- 2×2 纪念卡 ----------

    @Test
    @Config(qualifiers = "w360dp-h800dp-notnight-xxhdpi")
    fun coupleLight() = verifyAndCapture(
        "couple_light", readyState(), WidgetKind.COUPLE,
        CARD_WIDTH_DP, CARD_HEIGHT_DP, WidgetThemeMode.SYSTEM,
    )

    @Test
    @Config(qualifiers = "w360dp-h800dp-night-xxhdpi")
    fun coupleDark() = verifyAndCapture(
        "couple_dark", readyState(), WidgetKind.COUPLE,
        CARD_WIDTH_DP, CARD_HEIGHT_DP, WidgetThemeMode.SYSTEM,
    )

    @Test
    @Config(qualifiers = "w360dp-h800dp-notnight-xxhdpi")
    fun lifeLight() = verifyAndCapture(
        "life_light", readyState(), WidgetKind.LIFE,
        CARD_WIDTH_DP, CARD_HEIGHT_DP, WidgetThemeMode.SYSTEM,
    )

    @Test
    @Config(qualifiers = "w360dp-h800dp-night-xxhdpi")
    fun lifeDark() = verifyAndCapture(
        "life_dark", readyState(), WidgetKind.LIFE,
        CARD_WIDTH_DP, CARD_HEIGHT_DP, WidgetThemeMode.SYSTEM,
    )

    /** 2×2 在更小可用尺寸下也不裁掉标题、天数和入口。 */
    @Test
    @Config(qualifiers = "w360dp-h800dp-notnight-xxhdpi")
    fun coupleSmallLight() = verifyAndCapture(
        "couple_small_light", readyState(), WidgetKind.COUPLE,
        CARD_SMALL_WIDTH_DP, CARD_SMALL_HEIGHT_DP, WidgetThemeMode.SYSTEM,
    )

    // ---------- 资料不足 ----------

    @Test
    @Config(qualifiers = "w360dp-h800dp-notnight-xxhdpi")
    fun coupleMissingLight() = verifyAndCapture(
        "couple_missing_light", missingState(), WidgetKind.COUPLE,
        CARD_WIDTH_DP, CARD_HEIGHT_DP, WidgetThemeMode.SYSTEM,
    )

    @Test
    @Config(qualifiers = "w360dp-h800dp-night-xxhdpi")
    fun coupleMissingDark() = verifyAndCapture(
        "couple_missing_dark", missingState(), WidgetKind.COUPLE,
        CARD_WIDTH_DP, CARD_HEIGHT_DP, WidgetThemeMode.SYSTEM,
    )

    @Test
    @Config(qualifiers = "w360dp-h800dp-notnight-xxhdpi")
    fun lifeMissingLight() = verifyAndCapture(
        "life_missing_light", missingState(), WidgetKind.LIFE,
        CARD_WIDTH_DP, CARD_HEIGHT_DP, WidgetThemeMode.SYSTEM,
    )

    @Test
    @Config(qualifiers = "w360dp-h800dp-night-xxhdpi")
    fun lifeMissingDark() = verifyAndCapture(
        "life_missing_dark", missingState(), WidgetKind.LIFE,
        CARD_WIDTH_DP, CARD_HEIGHT_DP, WidgetThemeMode.SYSTEM,
    )

    // ---------- 未解锁：只显示占位 ----------

    @Test
    @Config(qualifiers = "w360dp-h800dp-notnight-xxhdpi")
    fun lockedTimelineLight() = verifyAndCapture(
        "timeline_locked_light", WidgetState.Locked, WidgetKind.TIMELINE,
        TIMELINE_WIDTH_DP, TIMELINE_4X4_HEIGHT_DP, WidgetThemeMode.SYSTEM,
    )

    @Test
    @Config(qualifiers = "w360dp-h800dp-night-xxhdpi")
    fun lockedTimelineDark() = verifyAndCapture(
        "timeline_locked_dark", WidgetState.Locked, WidgetKind.TIMELINE,
        TIMELINE_WIDTH_DP, TIMELINE_4X4_HEIGHT_DP, WidgetThemeMode.SYSTEM,
    )

    @Test
    @Config(qualifiers = "w360dp-h800dp-notnight-xxhdpi")
    fun lockedCoupleLight() = verifyAndCapture(
        "couple_locked_light", WidgetState.Locked, WidgetKind.COUPLE,
        CARD_WIDTH_DP, CARD_HEIGHT_DP, WidgetThemeMode.SYSTEM,
    )

    @Test
    @Config(qualifiers = "w360dp-h800dp-night-xxhdpi")
    fun lockedCoupleDark() = verifyAndCapture(
        "couple_locked_dark", WidgetState.Locked, WidgetKind.COUPLE,
        CARD_WIDTH_DP, CARD_HEIGHT_DP, WidgetThemeMode.SYSTEM,
    )

    @Test
    @Config(qualifiers = "w360dp-h800dp-notnight-xxhdpi")
    fun lockedLifeLight() = verifyAndCapture(
        "life_locked_light", WidgetState.Locked, WidgetKind.LIFE,
        CARD_WIDTH_DP, CARD_HEIGHT_DP, WidgetThemeMode.SYSTEM,
    )

    @Test
    @Config(qualifiers = "w360dp-h800dp-night-xxhdpi")
    fun lockedLifeDark() = verifyAndCapture(
        "life_locked_dark", WidgetState.Locked, WidgetKind.LIFE,
        CARD_WIDTH_DP, CARD_HEIGHT_DP, WidgetThemeMode.SYSTEM,
    )

    // ---------- 强制配色 ----------

    @Test
    @Config(qualifiers = "w360dp-h800dp-night-xxhdpi")
    fun forcedLightOnNightSystem() = verifyAndCapture(
        "timeline_4x4_forced_light", readyState(), WidgetKind.TIMELINE,
        TIMELINE_WIDTH_DP, TIMELINE_4X4_HEIGHT_DP, WidgetThemeMode.LIGHT,
    )

    @Test
    @Config(qualifiers = "w360dp-h800dp-notnight-xxhdpi")
    fun forcedDarkOnLightSystem() = verifyAndCapture(
        "timeline_4x4_forced_dark", readyState(), WidgetKind.TIMELINE,
        TIMELINE_WIDTH_DP, TIMELINE_4X4_HEIGHT_DP, WidgetThemeMode.DARK,
    )

    /** 深链与纪念卡文案：复用原有 MainActivity 的 personId/taskId/tab 入口。 */
    @Test
    @Config(qualifiers = "w360dp-h800dp-notnight-xxhdpi")
    fun deepLinksAndCardCopyMatchExistingEntryPoints() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tab = tabIntent(context)
        assertEquals(MainActivity.TAB_REMINDER, tab.getStringExtra(MainActivity.EXTRA_TAB))
        assertEquals(MainActivity::class.java.name, tab.component?.className)

        val person = itemIntent(
            context,
            WidgetItem("k", WidgetItemKind.BIRTHDAY, "妈妈生日", null, 0, personId = "mom"),
        )
        assertEquals("mom", person.getStringExtra(MainActivity.EXTRA_PERSON_ID))
        val task = itemIntent(
            context,
            WidgetItem("k", WidgetItemKind.TASK, "换驾驶证", null, -1, taskId = "t1"),
        )
        assertEquals("t1", task.getStringExtra(MainActivity.EXTRA_TASK_ID))
        assertEquals(
            "partner",
            personIntent(context, "partner").getStringExtra(MainActivity.EXTRA_PERSON_ID),
        )
        assertEquals(
            "me",
            personIntent(context, "me").getStringExtra(MainActivity.EXTRA_PERSON_ID),
        )
        assertEquals(
            "partner",
            hintIntent(context, WidgetHint("补", personId = "partner"))
                .getStringExtra(MainActivity.EXTRA_PERSON_ID),
        )
        assertEquals(
            "family",
            hintIntent(context, WidgetHint("添加", openTab = "family"))
                .getStringExtra(MainActivity.EXTRA_TAB),
        )

        assertEquals("3,650", formatDayCount(3650))
        assertEquals("一万", milestoneName(10000))
        assertEquals("离一万天还有 204 天", lifeMilestoneText(lifeReadyState().life!!))
    }

    /** 调色板断言：强制模式下 day/night 两档解出同一个颜色。 */
    @Test
    @Config(qualifiers = "w360dp-h800dp-notnight-xxhdpi")
    fun paletteRespectsForcedMode() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val light = WidgetColors(WidgetThemeMode.LIGHT)
        val dark = WidgetColors(WidgetThemeMode.DARK)
        // 浅色环境下：强制浅色是纸色，强制深色是墨色纸（「家书」改版 2.22）
        assertEquals(
            Color(0xFFF3EDE2), light.surface.getColor(context))
        assertEquals(
            Color(0xFF1E2120), dark.surface.getColor(context))
        assertEquals(
            Color(0xFFFBF8F2), light.cardSurface.getColor(context))
        assertEquals(
            Color(0xFF1E2120), dark.cardSurface.getColor(context))
        // 强制模式下正文色也不随环境翻转
        assertEquals(
            Color(0xFF1F2A29), light.text.getColor(context))
        assertEquals(
            Color(0xFFECE4D6), dark.text.getColor(context))
    }

    private fun verifyAndCapture(
        name: String,
        state: WidgetState,
        kind: WidgetKind,
        widthDp: Int,
        heightDp: Int,
        themeMode: WidgetThemeMode,
    ) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        runGlanceAppWidgetUnitTest {
            setContext(context)
            setAppWidgetSize(DpSize(widthDp.dp, heightDp.dp))
            provideComposable {
                when (kind) {
                    WidgetKind.TIMELINE -> JrxWidgetContent(
                        context, state, FIXED_TODAY, themeMode, JrxStyle.JIASHU,
                        staticTimelineForTest = true,
                    )
                    WidgetKind.COUPLE -> JrxCoupleWidgetContent(
                        context, state, themeMode, JrxStyle.JIASHU)
                    WidgetKind.LIFE -> JrxLifeWidgetContent(
                        context, state, themeMode, JrxStyle.JIASHU)
                }
            }
            assertNodes(state, kind, heightDp)
        }
        captureRemoteViews(name, state, kind, widthDp, heightDp, themeMode)
    }

    private fun GlanceAppWidgetUnitTest.assertNodes(
        state: WidgetState,
        kind: WidgetKind,
        heightDp: Int,
    ) {
        fun node(text: String) {
            onNode(hasTextEqualTo(text)).assertHasText(text)
        }
        fun absent(text: String) {
            onAllNodes(hasTextEqualTo(text)).assertCountEquals(0)
        }
        fun count(text: String, expected: Int) {
            onAllNodes(hasTextEqualTo(text)).assertCountEquals(expected)
        }
        when (kind) {
            WidgetKind.TIMELINE -> when (state) {
                WidgetState.Locked -> {
                    node("解锁手机后显示")
                    absent("近期家事")
                    absent("解锁手机后显示家事")
                }
                WidgetState.Empty -> {
                    node("近期家事")
                    node("10月26日 周一")
                    node("近期没有家事安排")
                    if (heightDp < 225) {
                        node("点按查看家事页")
                    } else {
                        node("查看家事")
                    }
                }
                is WidgetState.Ready -> {
                    node("近期家事")
                    node("10月26日 周一")
                    if (heightDp < 225) {
                        // 4×2：一条大字焦点 + 两条简短提醒，逾期占一个提醒位。
                        if (state.isTodayEmpty()) {
                            node("逾期 2 天")
                            node("更换驾驶证")
                            node("结婚纪念日")
                            node("明天")
                            node("续家庭保险")
                            node("7 天后")
                            node("查看家事")
                            absent("今天")
                            absent("该联系爸爸了")
                        } else {
                            // 焦点“今天” + “该联系爸爸了”行尾状态，同一事项各写一次。
                            count("今天", 2)
                            node("妈妈生日")
                            node("农历九月十六")
                            node("更换驾驶证")
                            node("逾期 2 天")
                            node("该联系爸爸了")
                            node("查看家事")
                            absent("结婚纪念日")
                            absent("接下来")
                        }
                    } else {
                        // 4×4：今天 / 逾期 / 接下来 / 查看家事。
                        if (state.isTodayEmpty()) {
                            node("逾期 2 天")
                            node("更换驾驶证")
                            node("接下来")
                            node("结婚纪念日")
                            node("明天")
                            node("续家庭保险")
                            node("7 天后")
                            node("查看家事")
                            absent("今天")
                        } else {
                            node("今天")
                            node("妈妈生日")
                            node("农历九月十六")
                            node("该联系爸爸了")
                            node("更换驾驶证")
                            node("逾期 2 天")
                            node("接下来")
                            node("结婚纪念日")
                            node("明天")
                            node("续家庭保险")
                            node("7 天后")
                            node("查看家事")
                            absent("10月27日")
                        }
                    }
                    // 去掉旧版彩色字块与旧插件名。
                    listOf("生", "念", "忌", "联", "事", "家事时间线").forEach {
                        absent(it)
                    }
                }
                WidgetState.Error -> error("本测试不覆盖 Error 状态")
            }
            WidgetKind.COUPLE -> when (state) {
                WidgetState.Locked -> {
                    node("解锁手机后显示")
                    absent("我们相恋第")
                }
                WidgetState.Empty, is WidgetState.Ready -> {
                    val ready = state as? WidgetState.Ready
                    if (ready?.couple == null) {
                        node("我们相恋第")
                        node("补上纪念日的年份")
                        node("相恋纪念日需要完整日期")
                        node("去补充 ›")
                        absent("3,650")
                    } else {
                        node("我们相恋第")
                        node("3,650")
                        node("天")
                        node("结婚 8 年 · 领证 3,000 天")
                    }
                }
                WidgetState.Error -> error("本测试不覆盖 Error 状态")
            }
            WidgetKind.LIFE -> when (state) {
                WidgetState.Locked -> {
                    node("解锁手机后显示")
                    absent("我来到这世界第")
                }
                WidgetState.Empty, is WidgetState.Ready -> {
                    val ready = state as? WidgetState.Ready
                    if (ready?.life == null) {
                        node("我来到这世界第")
                        node("补上「我」的出生年份")
                        node("生日需要完整的年、月、日")
                        node("去补充 ›")
                        absent("9,796")
                    } else {
                        node("我来到这世界第")
                        node("9,796")
                        node("天")
                        node("离一万天还有 204 天")
                    }
                }
                WidgetState.Error -> error("本测试不覆盖 Error 状态")
            }
        }
    }

    @Test
    fun diaryWidget() {
        captureRemoteViews("diary", WidgetState.Empty, WidgetKind.TIMELINE, 320, 220,
            WidgetThemeMode.LIGHT, object : GlanceAppWidget() {
                override suspend fun provideGlance(context: Context, id: GlanceId) {
                    val day = FIXED_TODAY.toEpochDay()
                    val data = io.github.xiaohaoz1.jiarenxia.data.DiaryDay("me", FIXED_TODAY,
                        listOf("示例咀嚼片", "乙片", "丙胶囊").map { name ->
                            io.github.xiaohaoz1.jiarenxia.data.DiaryRow(
                                io.github.xiaohaoz1.jiarenxia.data.db.MedPlan(name, day, name, null,
                                    day, null, 1, ""), day, emptyList(), true)
                        })
                    provideContent { DiaryWidgetContent(context, WidgetColors(WidgetThemeMode.LIGHT), data, true) }
                }
            })
    }

    private fun captureRemoteViews(
        name: String,
        state: WidgetState,
        kind: WidgetKind,
        widthDp: Int,
        heightDp: Int,
        themeMode: WidgetThemeMode,
        widget: GlanceAppWidget = FixtureWidget(state, themeMode, kind),
    ) {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val remoteViews = runBlocking {
            widget.compose(
                context = activity,
                size = DpSize(widthDp.dp, heightDp.dp),
            )
        }
        val root = FrameLayout(activity)
        val density = activity.resources.displayMetrics.density
        val width = (widthDp * density).toInt()
        val height = (heightDp * density).toInt()
        activity.setContentView(root, ViewGroup.LayoutParams(width, height))
        root.addView(remoteViews.apply(activity, root))
        shadowOf(Looper.getMainLooper()).idle()
        root.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, width, height)

        val output = File("build/outputs/roborazzi/widget_$name.png").absoluteFile
        output.parentFile?.mkdirs()
        root.captureRoboImage(output.absolutePath)
        controller.pause().stop().destroy()
    }

    private enum class WidgetKind { TIMELINE, COUPLE, LIFE }

    private class FixtureWidget(
        private val state: WidgetState,
        private val themeMode: WidgetThemeMode,
        private val kind: WidgetKind,
    ) : GlanceAppWidget() {
        override val sizeMode: SizeMode = SizeMode.Exact
        override suspend fun provideGlance(context: Context, id: GlanceId) {
            provideContent {
                when (kind) {
                    WidgetKind.TIMELINE -> JrxWidgetContent(
                        context = context,
                        state = state,
                        today = FIXED_TODAY,
                        themeMode = themeMode,
                        themeStyle = JrxStyle.JIASHU,
                        staticTimelineForTest = true,
                    )
                    WidgetKind.COUPLE -> JrxCoupleWidgetContent(
                        context = context,
                        state = state,
                        themeMode = themeMode,
                        themeStyle = JrxStyle.JIASHU,
                    )
                    WidgetKind.LIFE -> JrxLifeWidgetContent(
                        context = context,
                        state = state,
                        themeMode = themeMode,
                        themeStyle = JrxStyle.JIASHU,
                    )
                }
            }
        }
    }

    companion object {
        private val FIXED_TODAY: LocalDate = LocalDate.of(2026, 10, 26)
        private const val TIMELINE_WIDTH_DP = 328
        private const val TIMELINE_4X2_HEIGHT_DP = 170
        private const val TIMELINE_4X2_SMALL_HEIGHT_DP = 138
        private const val TIMELINE_4X4_HEIGHT_DP = 380
        private const val CARD_WIDTH_DP = 158
        private const val CARD_HEIGHT_DP = 150
        private const val CARD_SMALL_WIDTH_DP = 132
        private const val CARD_SMALL_HEIGHT_DP = 126

        private fun WidgetState.Ready.isTodayEmpty(): Boolean =
            items.none { it.daysUntil == 0 }

        private fun lifeReadyState(): WidgetState.Ready = WidgetState.Ready(
            items = emptyList(),
            life = LifeDays.LifeLine(
                personId = "me",
                title = "我来到这世界第 9796 天",
                note = "26 岁 · 离第 10000 天还有 204 天",
                days = 9796,
                nextMilestone = 10000,
                daysToMilestone = 204,
                age = 26,
            ),
        )

        private fun readyState(): WidgetState.Ready = WidgetState.Ready(
            life = lifeReadyState().life,
            couple = CoupleLine(
                partnerId = "partner",
                title = "和老婆相恋第 3650 天",
                note = "结婚 8 年 · 领证 3,000 天",
                days = 3650,
                label = "我们相恋第",
            ),
            items = listOf(
                WidgetItem(
                    key = "t:overdue",
                    kind = WidgetItemKind.TASK,
                    title = "更换驾驶证",
                    note = "我",
                    daysUntil = -2,
                    taskId = "overdue",
                ),
                WidgetItem(
                    key = "b:mother",
                    kind = WidgetItemKind.BIRTHDAY,
                    title = "妈妈生日",
                    note = "农历九月十六",
                    daysUntil = 0,
                    personId = "mother",
                ),
                WidgetItem(
                    key = "c:father",
                    kind = WidgetItemKind.CONTACT,
                    title = "该联系爸爸了",
                    note = "已经 14 天没联系",
                    daysUntil = 0,
                    personId = "father",
                ),
                WidgetItem(
                    key = "d:anniversary",
                    kind = WidgetItemKind.ANNIVERSARY,
                    title = "结婚纪念日",
                    note = "第 8 年",
                    daysUntil = 1,
                    personId = "partner",
                ),
                WidgetItem(
                    key = "t:insurance",
                    kind = WidgetItemKind.TASK,
                    title = "续家庭保险",
                    note = "妈妈",
                    daysUntil = 7,
                    taskId = "insurance",
                ),
            ),
        )

        private fun todayEmptyState(): WidgetState.Ready = WidgetState.Ready(
            life = readyState().life,
            couple = readyState().couple,
            items = listOf(
                WidgetItem(
                    key = "t:overdue",
                    kind = WidgetItemKind.TASK,
                    title = "更换驾驶证",
                    note = "我",
                    daysUntil = -2,
                    taskId = "overdue",
                ),
                WidgetItem(
                    key = "d:anniversary",
                    kind = WidgetItemKind.ANNIVERSARY,
                    title = "结婚纪念日",
                    note = "第 8 年",
                    daysUntil = 1,
                    personId = "partner",
                ),
                WidgetItem(
                    key = "t:insurance",
                    kind = WidgetItemKind.TASK,
                    title = "续家庭保险",
                    note = "妈妈",
                    daysUntil = 7,
                    taskId = "insurance",
                ),
                WidgetItem(
                    key = "b:sister",
                    kind = WidgetItemKind.BIRTHDAY,
                    title = "姐姐生日",
                    note = null,
                    daysUntil = 20,
                    personId = "sister",
                ),
            ),
        )

        private fun missingState(): WidgetState.Ready = WidgetState.Ready(
            items = emptyList(),
            couple = null,
            life = null,
            coupleHint = WidgetHint(
                title = "补上纪念日的年份",
                detail = "相恋纪念日需要完整日期",
                personId = "partner",
            ),
            lifeHint = WidgetHint(
                title = "补上「我」的出生年份",
                detail = "生日需要完整的年、月、日",
                personId = "me",
            ),
        )
    }
}
