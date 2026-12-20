package io.github.xiaohaoz1.jiarenxia.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider as GlanceColorProvider
import io.github.xiaohaoz1.jiarenxia.MainActivity
import io.github.xiaohaoz1.jiarenxia.R
import io.github.xiaohaoz1.jiarenxia.data.settings.WidgetThemeMode
import io.github.xiaohaoz1.jiarenxia.domain.LifeDays.LifeLine
import io.github.xiaohaoz1.jiarenxia.domain.anniversary.CoupleCounter.CoupleLine
import io.github.xiaohaoz1.jiarenxia.ui.theme.JrxStyle
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

internal data class WidgetTheme(
    val mode: WidgetThemeMode,
    val style: JrxStyle,
)

/** 插件配色/风格读设置；Direct Boot 未解锁读不到 DataStore 时回落跟随系统 + 家书。 */
internal suspend fun loadWidgetTheme(context: Context): WidgetTheme {
    val ep = WidgetEntryPoint.of(context)
    val mode = runCatching { ep.settings().widgetThemeMode.first() }
        .getOrDefault(WidgetThemeMode.SYSTEM)
    val style = runCatching { ep.settings().themeStyle.first() }
        .getOrDefault(JrxStyle.JIASHU)
    return WidgetTheme(mode, style)
}

/**
 * 「近期家事」桌面插件（4×4 为设计目标，可纵向缩成 4×2）：
 * 今天到未来 30 天的生日 / 纪念日 / 忌日 / 家事 / 联系提醒，与家事页同口径。
 * 顶部点标题进家事页，事项点击深链进人物详情或事项编辑。
 * 尺寸按启动器给出的实际可用空间（[LocalSize]）适配：4×2 保留焦点 + 两条提醒，
 * 4×4 按“今天 / 逾期 / 接下来 / 查看家事”展开，内容过多可滚动。
 * 数据刷新：写库后由 [WidgetRefresh] 即时刷新，跨天/周期更新兜底。
 */
class JrxAppWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = withContext(Dispatchers.IO) { WidgetTimeline.load(context) }
        // 未解锁时 DataStore 也不可读；直接用默认牌面画占位
        val theme = if (state is WidgetState.Locked) {
            WidgetTheme(WidgetThemeMode.SYSTEM, JrxStyle.JIASHU)
        } else {
            withContext(Dispatchers.IO) { loadWidgetTheme(context) }
        }
        val today = LocalDate.now()
        provideContent {
            JrxWidgetContent(context, state, today, theme.mode, theme.style)
        }
    }
}

/**
 * 插件调色板：颜色取应用主题 token 的亮/暗两档，并按主题风格（[style]）取
 * 家书或经典的字面量。[mode] 为跟随系统时 day/night 各归各位；强制浅色/深色
 * 时两档都取同一套，插件不再随系统切换。
 */
internal class WidgetColors(
    private val mode: WidgetThemeMode,
    private val style: JrxStyle = JrxStyle.JIASHU
) {

    /** 按模式收拢 day/night 两档：强制模式下两档同色。 */
    private fun themed(day: Color, night: Color): GlanceColorProvider = when (mode) {
        WidgetThemeMode.LIGHT -> ColorProvider(day = day, night = day)
        WidgetThemeMode.DARK -> ColorProvider(day = night, night = night)
        WidgetThemeMode.SYSTEM -> ColorProvider(day = day, night = night)
    }

    /** 保留旧 token（单测与兼容引用）。 */
    val surface = if (style == JrxStyle.JIASHU)
        themed(day = Color(0xFFF3EDE2), night = Color(0xFF1E2120))
    else themed(day = Color(0xFFFBF8F5), night = Color(0xFF26201C))

    /** 新版插件卡片实底：家书用比页面纸色浅一档的卡片纸，经典沿用暖白。 */
    val cardSurface = if (style == JrxStyle.JIASHU)
        themed(day = Color(0xFFFBF8F2), night = Color(0xFF1E2120))
    else themed(day = Color(0xFFFBF8F5), night = Color(0xFF26201C))

    val text = if (style == JrxStyle.JIASHU)
        themed(day = Color(0xFF1F2A29), night = Color(0xFFECE4D6))
    else themed(day = Color(0xFF1F1A17), night = Color(0xFFF4EDEA))
    val secondary = if (style == JrxStyle.JIASHU)
        themed(day = Color(0xFF6B6357), night = Color(0xFFA39B8D))
    else themed(day = Color(0xFF7A6E68), night = Color(0xFFB8AAA3))
    /** 插件的强调色是“今天、相恋”：家书取朱砂（2.22），经典取砖红。 */
    val primary = if (style == JrxStyle.JIASHU)
        themed(day = Color(0xFFB23E2D), night = Color(0xFFE07B63))
    else themed(day = Color(0xFFB4473C), night = Color(0xFFFFB4A7))
    val onPrimary = if (style == JrxStyle.JIASHU)
        themed(day = Color(0xFFF8EDE0), night = Color(0xFF191C1B))
    else themed(day = Color.White, night = Color(0xFF3A1010))
    val error = if (style == JrxStyle.JIASHU)
        themed(day = Color(0xFFB3261E), night = Color(0xFFF2B8B5))
    else themed(day = Color(0xFFBA1A1A), night = Color(0xFFFF8A80))

    val primaryContainer = if (style == JrxStyle.JIASHU)
        themed(day = Color(0xFFF5E1DA), night = Color(0xFF3A2420))
    else themed(day = Color(0xFFFBEAE7), night = Color(0xFF3A2420))
    val onPrimaryContainer = if (style == JrxStyle.JIASHU)
        themed(day = Color(0xFF7A2A1E), night = Color(0xFFF0B4A4))
    else themed(day = Color(0xFF7E2A22), night = Color(0xFFFFB4A7))
    val onPrimaryContainerMuted = if (style == JrxStyle.JIASHU)
        themed(day = Color(0xBF7A2A1E), night = Color(0xBFF0B4A4))
    else themed(day = Color(0xBF7E2A22), night = Color(0xBFFFB4A7))
    val tertiaryContainer = if (style == JrxStyle.JIASHU)
        themed(day = Color(0xFFF1E6C8), night = Color(0xFF3A3218))
    else themed(day = Color(0xFFF1F6F2), night = Color(0xFF24322A))
    val onTertiaryContainer = if (style == JrxStyle.JIASHU)
        themed(day = Color(0xFF4A3800), night = Color(0xFFF1E2B5))
    else themed(day = Color(0xFF1C3B2B), night = Color(0xFFBDD3B9))
    val secondaryContainer = if (style == JrxStyle.JIASHU)
        themed(day = Color(0xFFE6DDCC), night = Color(0xFF2A2E2C))
    else themed(day = Color(0xFFF6EDE4), night = Color(0xFF2E2420))
    val onSecondaryContainer = if (style == JrxStyle.JIASHU)
        themed(day = Color(0xFF1F2A29), night = Color(0xFFECE4D6))
    else themed(day = Color(0xFF53433E), night = Color(0xFFEDBFA2))
    val contactContainer = if (style == JrxStyle.JIASHU)
        themed(day = Color(0xFFDCE7E4), night = Color(0xFF1F3A3C))
    else themed(day = Color(0xFFE4F0E9), night = Color(0xFF223528))
    val onContactContainer = if (style == JrxStyle.JIASHU)
        themed(day = Color(0xFF0C4247), night = Color(0xFFCDE6E2))
    else themed(day = Color(0xFF1E4A35), night = Color(0xFF9BD8B2))
    val memorialContainer = if (style == JrxStyle.JIASHU)
        themed(day = Color(0xFFE6DDCC), night = Color(0xFF2A2E2C))
    else themed(day = Color(0xFFF2ECE8), night = Color(0xFF322A26))
    val onMemorialContainer = if (style == JrxStyle.JIASHU)
        themed(day = Color(0xFF8E8578), night = Color(0xFF8A847A))
    else themed(day = Color(0xFF8A817D), night = Color(0xFF9C948F))
    val hairline = if (style == JrxStyle.JIASHU)
        themed(day = Color(0xFFD9CFBE), night = Color(0xFF343937))
    else themed(day = Color(0xFFEFE7E1), night = Color(0xFF342A25))
    val focusBadge = themed(day = Color(0x66FFFFFF), night = Color(0x66FFFFFF))
}

private val WEEK_CN = arrayOf("日", "一", "二", "三", "四", "五", "六")

private fun todayLabel(today: LocalDate): String =
    "${today.monthValue}月${today.dayOfMonth}日 周" + WEEK_CN[today.dayOfWeek.value % 7]

/** 分组标题：逾期合并，今明后天单列，其他按日期。 */
internal fun groupLabel(daysUntil: Int, today: LocalDate): String = when {
    daysUntil < 0 -> "逾期"
    daysUntil == 0 -> "今天"
    daysUntil == 1 -> "明天"
    daysUntil == 2 -> "后天"
    else -> dateLabel(today.plusDays(daysUntil.toLong()))
}

/** 行尾标签强调今天和近期，更远日期直接显示月日；“逾期 2 天/明天/7 天后”为真实状态。 */
internal fun trailingLabel(daysUntil: Int, today: LocalDate): String = when {
    daysUntil < 0 -> "逾期 ${-daysUntil} 天"
    daysUntil == 0 -> "今天"
    daysUntil == 1 -> "明天"
    daysUntil == 2 -> "后天"
    daysUntil in 3..14 -> "${daysUntil} 天后"
    else -> dateLabel(today.plusDays(daysUntil.toLong()))
}

private fun dateLabel(date: LocalDate): String = "${date.monthValue}月${date.dayOfMonth}日"

private fun stableItemId(key: String): Long = key.hashCode().toLong()

internal fun tabIntent(context: Context, tab: String = MainActivity.TAB_REMINDER): Intent =
    Intent(context, MainActivity::class.java)
        .addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        )
        .putExtra(MainActivity.EXTRA_TAB, tab)

internal fun itemIntent(context: Context, item: WidgetItem): Intent {
    val base = Intent(context, MainActivity::class.java)
        .addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        )
    return when {
        item.personId != null ->
            base.putExtra(MainActivity.EXTRA_PERSON_ID, item.personId)
        item.taskId != null ->
            base.putExtra(MainActivity.EXTRA_TASK_ID, item.taskId)
        else -> base.putExtra(MainActivity.EXTRA_TAB, MainActivity.TAB_REMINDER)
    }
}

/** 焦点卡/纪念卡点击：进入指定人物的详情页。 */
internal fun personIntent(context: Context, personId: String): Intent =
    Intent(context, MainActivity::class.java)
        .addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        )
        .putExtra(MainActivity.EXTRA_PERSON_ID, personId)

/**
 * 字体度量：Glance 用 sp、系统大字号会放大字号；小组件高度固定，
 * 这里把实际放大倍率封顶在 1.25 倍，并按可用宽度收缩单行长文案，避免裁掉标题/天数。
 */
internal class WidgetFontMetrics(context: Context) {

    private val rawScale: Float = context.resources.configuration.fontScale.coerceAtLeast(0.1f)
    private val capMultiplier: Float = (1.25f / rawScale).coerceAtMost(1f)

    /** 期望布局里的 1sp 最终占多少 dp（封顶 1.25 倍）。 */
    val effectiveScale: Float = rawScale * capMultiplier

    fun sp(baseSp: Float): TextUnit = (baseSp * capMultiplier).sp

    fun fitSp(
        text: String,
        maxWidthDp: Float,
        preferredSp: Float,
        minSp: Float = 6f,
    ): TextUnit {
        val em = estimatedEm(text).coerceAtLeast(0.5f)
        val fitBase = if (maxWidthDp > 0f) maxWidthDp / (em * effectiveScale) else preferredSp
        val base = minOf(preferredSp, fitBase).coerceAtLeast(minSp)
        return (base * capMultiplier).sp
    }
}

/** 估算文本宽度（em）：中文全角 1，数字 0.58，空格/标点更窄。 */
internal fun estimatedEm(text: String): Float {
    var em = 0f
    for (ch in text) {
        em += when {
            ch.code > 0x2E7F -> 1.0f
            ch == ' ' -> 0.3f
            ch == ',' || ch == '.' || ch == '·' || ch == ':' -> 0.35f
            ch.isDigit() -> 0.58f
            ch.isUpperCase() -> 0.68f
            else -> 0.55f
        }
    }
    return em
}

@Composable
internal fun JrxWidgetContent(
    context: Context,
    state: WidgetState,
    today: LocalDate = LocalDate.now(),
    themeMode: WidgetThemeMode = WidgetThemeMode.SYSTEM,
    themeStyle: JrxStyle = JrxStyle.JIASHU,
    staticTimelineForTest: Boolean = false,
) {
    val colors = WidgetColors(themeMode, themeStyle)
    val rawSize = LocalSize.current
    val size = DpSize(
        width = if (rawSize.width.value > 0f) rawSize.width else 328.dp,
        height = if (rawSize.height.value > 0f) rawSize.height else 380.dp,
    )
    // 4×2 约 150–200dp；低于 225dp 一律按紧凑布局，避免中间高度把入口裁掉。
    val compact = size.height.value < 225f
    val metrics = WidgetFontMetrics(LocalContext.current)
    val widthDp = size.width.value
    val heightDp = size.height.value
    val format = if (compact) {
        // 4×2 没有滚动余地：按实际高度统一缩放字号/留白，并抵消系统大字号导致的纵向膨胀，
        // 保证标题、焦点、两条提醒和“查看家事”入口都在可用高度内。
        val baseScale = (heightDp / 195f).coerceIn(0.64f, 1f)
        val scale = baseScale / metrics.effectiveScale.coerceAtLeast(0.1f)
        TimelineFormat(
            hPad = 15f,
            vPad = 8f * scale,
            scale = scale,
            titleBaseSp = 22f,
            headerSp = 16f,
            dateSp = 11.5f,
            kickerSp = 11.5f,
            focusNoteSp = 11.5f,
            rowSp = 13.5f,
            rowTrailingSp = 11.5f,
            footerSp = 12f,
            sectionSp = 12.5f,
            divider = false,
        )
    } else {
        TimelineFormat(
            hPad = if (widthDp < 270f) 14f else 18f,
            vPad = if (heightDp < 290f) 12f else 14f,
            scale = 1f,
            titleBaseSp = 27f,
            headerSp = 17f,
            dateSp = 12f,
            kickerSp = 13f,
            focusNoteSp = 13f,
            rowSp = 15f,
            rowTrailingSp = 12f,
            footerSp = 14f,
            sectionSp = 13f,
            divider = true,
        )
    }
    val contentWidth = (widthDp - format.hPad * 2f).coerceAtLeast(60f)
    Box(
        GlanceModifier.fillMaxSize()
            .appWidgetBackground()
            .background(colors.cardSurface)
            .cornerRadius(if (compact) 22.dp else 24.dp)
    ) {
        when (state) {
            WidgetState.Locked, WidgetState.Error -> TimelinePlaceholder(
                context = context,
                state = state,
                colors = colors,
                metrics = metrics,
                contentWidth = contentWidth,
                format = format,
            )
            else -> {
                val items = (state as? WidgetState.Ready)?.items.orEmpty()
                if (compact) {
                    CompactTimelineContent(
                        context = context,
                        items = items,
                        today = today,
                        colors = colors,
                        metrics = metrics,
                        contentWidth = contentWidth,
                        format = format,
                    )
                } else {
                    FullTimelineContent(
                        context = context,
                        items = items,
                        today = today,
                        colors = colors,
                        metrics = metrics,
                        contentWidth = contentWidth,
                        format = format,
                        staticTimelineForTest = staticTimelineForTest,
                    )
                }
            }
        }
    }
}

private data class TimelineFormat(
    val hPad: Float,
    val vPad: Float,
    val scale: Float,
    val titleBaseSp: Float,
    val headerSp: Float,
    val dateSp: Float,
    val kickerSp: Float,
    val focusNoteSp: Float,
    val rowSp: Float,
    val rowTrailingSp: Float,
    val footerSp: Float,
    val sectionSp: Float,
    val divider: Boolean,
)

@Composable
private fun TimelineHeader(
    context: Context,
    today: LocalDate,
    colors: WidgetColors,
    metrics: WidgetFontMetrics,
    contentWidth: Float,
    format: TimelineFormat,
    bottomDp: Float,
) {
    val dateText = todayLabel(today)
    Row(
        GlanceModifier.fillMaxWidth()
            .clickable(actionStartActivity(tabIntent(context)))
            .padding(bottom = bottomDp.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            context.getString(R.string.widget_affairs_name),
            modifier = GlanceModifier.defaultWeight(),
            style = TextStyle(
                fontSize = metrics.fitSp(
                    context.getString(R.string.widget_affairs_name),
                    contentWidth * 0.58f,
                    format.headerSp * format.scale,
                    minSp = 11f,
                ),
                fontWeight = FontWeight.Bold,
                color = colors.text,
            ),
            maxLines = 1,
        )
        Spacer(GlanceModifier.width((6f * format.scale).dp))
        Text(
            dateText,
            style = TextStyle(
                fontSize = metrics.fitSp(
                    dateText,
                    contentWidth * 0.42f,
                    format.dateSp * format.scale,
                    minSp = 8f,
                ),
                color = colors.secondary,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun CompactTimelineContent(
    context: Context,
    items: List<WidgetItem>,
    today: LocalDate,
    colors: WidgetColors,
    metrics: WidgetFontMetrics,
    contentWidth: Float,
    format: TimelineFormat,
) {
    val s = format.scale
    Column(
        GlanceModifier.fillMaxSize()
            .padding(horizontal = format.hPad.dp, vertical = format.vPad.dp)
    ) {
        TimelineHeader(
            context, today, colors, metrics, contentWidth, format,
            bottomDp = 3f * s,
        )
        if (items.isEmpty()) {
            Box(
                GlanceModifier.fillMaxWidth().defaultWeight()
                    .clickable(actionStartActivity(tabIntent(context))),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        context.getString(R.string.widget_empty),
                        style = TextStyle(
                            fontSize = metrics.fitSp(
                                context.getString(R.string.widget_empty),
                                contentWidth,
                                13f * s,
                                minSp = 9f,
                            ),
                            color = colors.secondary,
                        ),
                        maxLines = 1,
                    )
                    Spacer(GlanceModifier.height((3f * s).dp))
                    Text(
                        context.getString(R.string.widget_empty_sub),
                        style = TextStyle(
                            fontSize = metrics.fitSp(
                                context.getString(R.string.widget_empty_sub),
                                contentWidth,
                                11f * s,
                                minSp = 8f,
                            ),
                            color = colors.secondary,
                        ),
                        maxLines = 1,
                    )
                }
            }
            return@Column
        }
        val selection = compactTimeline(items)
        val focus = selection.focus ?: return@Column
        val focusNote = focusNote(focus)
        val kicker = if (focus.daysUntil == 0) "今天" else trailingLabel(focus.daysUntil, today)
        Column(
            GlanceModifier.fillMaxWidth()
                .clickable(actionStartActivity(itemIntent(context, focus)))
        ) {
            Text(
                kicker,
                style = TextStyle(
                    fontSize = metrics.fitSp(kicker, contentWidth, format.kickerSp * s, minSp = 8f),
                    fontWeight = FontWeight.Bold,
                    color = focusStatusColor(focus, colors),
                ),
                maxLines = 1,
            )
            Text(
                focus.title,
                style = TextStyle(
                    fontSize = metrics.fitSp(
                        focus.title,
                        contentWidth,
                        format.titleBaseSp * s,
                        minSp = 12f,
                    ),
                    fontWeight = FontWeight.Bold,
                    color = colors.text,
                ),
                maxLines = 1,
            )
            if (focusNote != null) {
                Text(
                    focusNote,
                    style = TextStyle(
                        fontSize = metrics.fitSp(
                            focusNote,
                            contentWidth,
                            format.focusNoteSp * s,
                            minSp = 8f,
                        ),
                        color = colors.secondary,
                    ),
                    maxLines = 1,
                )
            }
        }
        if (selection.reminders.isNotEmpty()) {
            Spacer(GlanceModifier.height((2f * s).dp))
            selection.reminders.forEach { item ->
                CompactReminderRow(context, item, today, colors, metrics, contentWidth, format)
            }
        }
        if (selection.hasMore) {
            Spacer(GlanceModifier.defaultWeight())
            TimelineFooter(
                context, colors, metrics, contentWidth, format.footerSp * s,
                topPaddingDp = 3f * s,
            )
        }
    }
}

@Composable
private fun CompactReminderRow(
    context: Context,
    item: WidgetItem,
    today: LocalDate,
    colors: WidgetColors,
    metrics: WidgetFontMetrics,
    contentWidth: Float,
    format: TimelineFormat,
) {
    val s = format.scale
    val trailing = if (item.daysUntil == 0) "今天" else trailingLabel(item.daysUntil, today)
    Row(
        GlanceModifier.fillMaxWidth()
            .clickable(actionStartActivity(itemIntent(context, item)))
            .padding(vertical = (1f * s).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            item.title,
            modifier = GlanceModifier.defaultWeight(),
            style = TextStyle(
                fontSize = metrics.fitSp(
                    item.title,
                    contentWidth * 0.62f,
                    format.rowSp * s,
                    minSp = 9f,
                ),
                color = colors.text,
            ),
            maxLines = 1,
        )
        Spacer(GlanceModifier.width((6f * s).dp))
        Text(
            trailing,
            style = TextStyle(
                fontSize = metrics.fitSp(
                    trailing,
                    contentWidth * 0.36f,
                    format.rowTrailingSp * s,
                    minSp = 8f,
                ),
                color = trailingColor(item, colors),
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun FullTimelineContent(
    context: Context,
    items: List<WidgetItem>,
    today: LocalDate,
    colors: WidgetColors,
    metrics: WidgetFontMetrics,
    contentWidth: Float,
    format: TimelineFormat,
    staticTimelineForTest: Boolean,
) {
    val todayItems = items.filter { it.daysUntil == 0 }
    val overdueItems = items.filter { it.daysUntil < 0 }
    val futureItems = items.filter { it.daysUntil > 0 }
    Column(
        GlanceModifier.fillMaxSize()
            .padding(horizontal = format.hPad.dp, vertical = format.vPad.dp)
    ) {
        TimelineHeader(
            context, today, colors, metrics, contentWidth, format,
            bottomDp = if (items.isEmpty()) 0f else 8f,
        )
        if (items.isEmpty()) {
            Box(
                GlanceModifier.fillMaxWidth().defaultWeight()
                    .clickable(actionStartActivity(tabIntent(context))),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    context.getString(R.string.widget_empty),
                    style = TextStyle(
                        fontSize = metrics.fitSp(
                            context.getString(R.string.widget_empty),
                            contentWidth,
                            14f,
                            minSp = 10f,
                        ),
                        color = colors.secondary,
                    ),
                    maxLines = 1,
                )
            }
        } else if (staticTimelineForTest) {
            Column(GlanceModifier.fillMaxWidth().defaultWeight()) {
                DaySections(
                    context, todayItems, overdueItems, futureItems, today,
                    colors, metrics, contentWidth, format,
                )
            }
        } else {
            LazyColumn(GlanceModifier.fillMaxWidth().defaultWeight()) {
                if (todayItems.isNotEmpty()) {
                    item(itemId = stableItemId("sec:today")) {
                        TodaySection(context, todayItems, colors, metrics, contentWidth, format)
                    }
                }
                if (overdueItems.isNotEmpty()) {
                    if (todayItems.isNotEmpty()) {
                        item(itemId = stableItemId("div:overdue")) {
                            SectionDivider(colors, format)
                        }
                    }
                    items(overdueItems, itemId = { stableItemId("o:${it.key}") }) { item ->
                        TimelineRow(
                            context, item, today, colors, metrics, contentWidth, format,
                            showTrailing = true,
                        )
                    }
                }
                if (futureItems.isNotEmpty()) {
                    if (todayItems.isNotEmpty() || overdueItems.isNotEmpty()) {
                        item(itemId = stableItemId("div:next")) {
                            SectionDivider(colors, format)
                        }
                    }
                    item(itemId = stableItemId("sec:next")) {
                        SectionLabel("接下来", colors, metrics, format, contentWidth)
                    }
                    items(futureItems, itemId = { stableItemId("n:${it.key}") }) { item ->
                        TimelineRow(
                            context, item, today, colors, metrics, contentWidth, format,
                            showTrailing = true,
                        )
                    }
                }
            }
        }
        TimelineFooter(
            context, colors, metrics, contentWidth, format.footerSp,
            topPaddingDp = if (items.isEmpty()) 0f else 10f,
            withHairline = items.isNotEmpty(),
        )
    }
}

@Composable
private fun DaySections(
    context: Context,
    todayItems: List<WidgetItem>,
    overdueItems: List<WidgetItem>,
    futureItems: List<WidgetItem>,
    today: LocalDate,
    colors: WidgetColors,
    metrics: WidgetFontMetrics,
    contentWidth: Float,
    format: TimelineFormat,
) {
    if (todayItems.isNotEmpty()) {
        TodaySection(context, todayItems, colors, metrics, contentWidth, format)
    }
    if (overdueItems.isNotEmpty()) {
        if (todayItems.isNotEmpty()) SectionDivider(colors, format)
        overdueItems.forEach { item ->
            TimelineRow(context, item, today, colors, metrics, contentWidth, format, showTrailing = true)
        }
    }
    if (futureItems.isNotEmpty()) {
        if (todayItems.isNotEmpty() || overdueItems.isNotEmpty()) {
            SectionDivider(colors, format)
        }
        SectionLabel("接下来", colors, metrics, format, contentWidth)
        futureItems.forEach { item ->
            TimelineRow(context, item, today, colors, metrics, contentWidth, format, showTrailing = true)
        }
    }
}

@Composable
private fun TodaySection(
    context: Context,
    todayItems: List<WidgetItem>,
    colors: WidgetColors,
    metrics: WidgetFontMetrics,
    contentWidth: Float,
    format: TimelineFormat,
) {
    val focus = todayItems.first()
    val focusNote = focusNote(focus)
    Column(GlanceModifier.fillMaxWidth()) {
        Text(
            "今天",
            style = TextStyle(
                fontSize = metrics.fitSp("今天", contentWidth, format.kickerSp, minSp = 9f),
                fontWeight = FontWeight.Bold,
                color = colors.primary,
            ),
            maxLines = 1,
        )
        Spacer(GlanceModifier.height(2.dp))
        Column(
            GlanceModifier.fillMaxWidth()
                .clickable(actionStartActivity(itemIntent(context, focus)))
                .padding(bottom = 4.dp)
        ) {
            Text(
                focus.title,
                style = TextStyle(
                    fontSize = metrics.fitSp(
                        focus.title,
                        contentWidth,
                        format.titleBaseSp,
                        minSp = 14f,
                    ),
                    fontWeight = FontWeight.Bold,
                    color = colors.text,
                ),
                maxLines = 1,
            )
            if (focusNote != null) {
                Spacer(GlanceModifier.height(2.dp))
                Text(
                    focusNote,
                    style = TextStyle(
                        fontSize = metrics.fitSp(
                            focusNote,
                            contentWidth,
                            format.focusNoteSp,
                            minSp = 9f,
                        ),
                        color = colors.secondary,
                    ),
                    maxLines = 1,
                )
            }
        }
        todayItems.drop(1).forEach { item ->
            Row(
                GlanceModifier.fillMaxWidth()
                    .clickable(actionStartActivity(itemIntent(context, item)))
                    .padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    item.title,
                    style = TextStyle(
                        fontSize = metrics.fitSp(
                            item.title,
                            contentWidth,
                            format.rowSp,
                            minSp = 10f,
                        ),
                        color = colors.text,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(
    label: String,
    colors: WidgetColors,
    metrics: WidgetFontMetrics,
    format: TimelineFormat,
    contentWidth: Float,
) {
    Text(
        label,
        modifier = GlanceModifier.padding(top = 3.dp, bottom = 1.dp),
        style = TextStyle(
            fontSize = metrics.fitSp(label, contentWidth, format.sectionSp, minSp = 9f),
            fontWeight = FontWeight.Bold,
            color = colors.secondary,
        ),
        maxLines = 1,
    )
}

@Composable
private fun TimelineRow(
    context: Context,
    item: WidgetItem,
    today: LocalDate,
    colors: WidgetColors,
    metrics: WidgetFontMetrics,
    contentWidth: Float,
    format: TimelineFormat,
    showTrailing: Boolean,
) {
    val trailing = if (showTrailing) trailingLabel(item.daysUntil, today) else null
    Row(
        GlanceModifier.fillMaxWidth()
            .clickable(actionStartActivity(itemIntent(context, item)))
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            item.title,
            modifier = GlanceModifier.defaultWeight(),
            style = TextStyle(
                fontSize = metrics.fitSp(
                    item.title,
                    contentWidth * 0.66f,
                    format.rowSp,
                    minSp = 10f,
                ),
                color = colors.text,
            ),
            maxLines = 1,
        )
        if (trailing != null) {
            Spacer(GlanceModifier.width(8.dp))
            Text(
                trailing,
                style = TextStyle(
                    fontSize = metrics.fitSp(
                        trailing,
                        contentWidth * 0.32f,
                        format.rowTrailingSp,
                        minSp = 9f,
                    ),
                    color = trailingColor(item, colors),
                ),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SectionDivider(colors: WidgetColors, format: TimelineFormat) {
    Box(
        GlanceModifier.fillMaxWidth()
            .padding(vertical = (2f * format.scale).dp)
            .height(1.dp)
            .background(colors.hairline)
    ) {}
}

@Composable
private fun TimelineFooter(
    context: Context,
    colors: WidgetColors,
    metrics: WidgetFontMetrics,
    contentWidth: Float,
    footerSp: Float,
    topPaddingDp: Float,
    withHairline: Boolean = true,
) {
    Column(GlanceModifier.fillMaxWidth().clickable(actionStartActivity(tabIntent(context)))) {
        if (withHairline) {
            Box(
                GlanceModifier.fillMaxWidth()
                    .height(1.dp)
                    .background(colors.hairline)
            ) {}
        }
        Row(
            GlanceModifier.fillMaxWidth().padding(top = topPaddingDp.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "查看家事",
                modifier = GlanceModifier.defaultWeight(),
                style = TextStyle(
                    fontSize = metrics.fitSp("查看家事", contentWidth * 0.7f, footerSp, minSp = 9f),
                    fontWeight = FontWeight.Bold,
                    color = colors.text,
                ),
                maxLines = 1,
            )
            Text(
                "›",
                style = TextStyle(fontSize = metrics.sp(footerSp + 4f), color = colors.secondary),
                maxLines = 1,
            )
        }
    }
}

/** 焦点副文案只在有信息量时显示一行；任务默认关联“我”不算有效副文案。 */
internal fun focusNote(item: WidgetItem): String? {
    val note = item.note?.trim().orEmpty()
    if (note.isEmpty() || note == item.title) return null
    if (item.kind == WidgetItemKind.TASK && note == "我") return null
    return note
}

private fun focusStatusColor(item: WidgetItem, colors: WidgetColors): GlanceColorProvider = when {
    item.daysUntil < 0 -> colors.error
    item.daysUntil == 0 -> colors.primary
    else -> colors.secondary
}

private fun trailingColor(item: WidgetItem, colors: WidgetColors): GlanceColorProvider = when {
    item.daysUntil < 0 -> colors.error
    item.daysUntil == 0 -> colors.primary
    else -> colors.secondary
}

@Composable
private fun TimelinePlaceholder(
    context: Context,
    state: WidgetState,
    colors: WidgetColors,
    metrics: WidgetFontMetrics,
    contentWidth: Float,
    format: TimelineFormat,
) {
    val (main, sub) = when (state) {
        WidgetState.Locked -> R.string.widget_locked to null
        else -> R.string.widget_error to R.string.widget_open_app
    }
    Box(
        GlanceModifier.fillMaxSize()
            .padding(horizontal = format.hPad.dp, vertical = format.vPad.dp)
            .clickable(actionStartActivity(tabIntent(context))),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                context.getString(main),
                style = TextStyle(
                    fontSize = metrics.fitSp(
                        context.getString(main),
                        contentWidth,
                        13f,
                        minSp = 9f,
                    ),
                    color = colors.secondary,
                ),
                maxLines = 1,
            )
            if (sub != null) {
                Spacer(GlanceModifier.height(4.dp))
                Text(
                    context.getString(sub),
                    style = TextStyle(
                        fontSize = metrics.fitSp(
                            context.getString(sub),
                            contentWidth,
                            11f,
                            minSp = 8f,
                        ),
                        color = colors.secondary,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}
