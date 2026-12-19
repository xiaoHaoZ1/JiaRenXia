package io.github.xiaohaoz1.jiarenxia.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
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
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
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
import io.github.xiaohaoz1.jiarenxia.MainActivity
import io.github.xiaohaoz1.jiarenxia.data.settings.WidgetThemeMode
import io.github.xiaohaoz1.jiarenxia.domain.LifeDays
import io.github.xiaohaoz1.jiarenxia.domain.anniversary.CoupleCounter.CoupleLine
import io.github.xiaohaoz1.jiarenxia.ui.theme.JrxStyle
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 「相恋天数」2×2 桌面插件：点击进入伴侣详情；资料不足时说明要补什么并可点开对应入口。
 * 与「近期家事」「来到世界的天数」共享 [WidgetColors] 主题与 [WidgetRefresh] 刷新机制。
 */
class JrxCoupleWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = withContext(Dispatchers.IO) { WidgetTimeline.load(context) }
        val theme = if (state is WidgetState.Locked) {
            WidgetTheme(WidgetThemeMode.SYSTEM, JrxStyle.JIASHU)
        } else {
            withContext(Dispatchers.IO) { loadWidgetTheme(context) }
        }
        provideContent {
            JrxCoupleWidgetContent(context, state, theme.mode, theme.style)
        }
    }
}

/**
 * 「来到世界的天数」2×2 桌面插件：点击进入“我”的详情；资料不足时说明要补什么并可点开对应入口。
 */
class JrxLifeWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = withContext(Dispatchers.IO) { WidgetTimeline.load(context) }
        val theme = if (state is WidgetState.Locked) {
            WidgetTheme(WidgetThemeMode.SYSTEM, JrxStyle.JIASHU)
        } else {
            withContext(Dispatchers.IO) { loadWidgetTheme(context) }
        }
        provideContent {
            JrxLifeWidgetContent(context, state, theme.mode, theme.style)
        }
    }
}

@Composable
internal fun JrxCoupleWidgetContent(
    context: Context,
    state: WidgetState,
    themeMode: WidgetThemeMode = WidgetThemeMode.SYSTEM,
    themeStyle: JrxStyle = JrxStyle.JIASHU,
) {
    val colors = WidgetColors(themeMode, themeStyle)
    val size = currentWidgetSize()
    val ready = (state as? WidgetState.Ready)
    val couple = ready?.couple
    when (state) {
        WidgetState.Locked, WidgetState.Error -> CardPlaceholder(
            context = context,
            state = state,
            size = size,
            colors = colors,
            background = colors.primaryContainer,
        )
        else -> {
            val hint = ready?.coupleHint ?: defaultCoupleHint
            val intent = if (couple != null) {
                personIntent(context, couple.partnerId)
            } else {
                hintIntent(context, hint)
            }
            CounterCard(
                context = context,
                size = size,
                background = colors.primaryContainer,
                accent = colors.primary,
                footerColor = colors.secondary,
                detailColor = colors.secondary,
                ctaColor = colors.primary,
                intent = intent,
                label = couple?.label ?: "我们相恋第",
                days = couple?.let { coupleDays(it) },
                unit = "天",
                footer = couple?.note?.takeIf { it.isNotBlank() },
                hint = if (couple == null) hint else null,
            )
        }
    }
}

@Composable
internal fun JrxLifeWidgetContent(
    context: Context,
    state: WidgetState,
    themeMode: WidgetThemeMode = WidgetThemeMode.SYSTEM,
    themeStyle: JrxStyle = JrxStyle.JIASHU,
) {
    val colors = WidgetColors(themeMode, themeStyle)
    val size = currentWidgetSize()
    val ready = (state as? WidgetState.Ready)
    val life = ready?.life
    when (state) {
        WidgetState.Locked, WidgetState.Error -> CardPlaceholder(
            context = context,
            state = state,
            size = size,
            colors = colors,
            background = colors.cardSurface,
        )
        else -> {
            val hint = ready?.lifeHint ?: defaultLifeHint
            val intent = if (life != null) {
                personIntent(context, life.personId)
            } else {
                hintIntent(context, hint)
            }
            CounterCard(
                context = context,
                size = size,
                background = colors.cardSurface,
                accent = colors.text,
                footerColor = colors.secondary,
                detailColor = colors.secondary,
                ctaColor = colors.primary,
                intent = intent,
                label = "我来到这世界第",
                days = life?.let { lifeDays(it) },
                unit = "天",
                footer = life?.let { lifeMilestoneText(it) },
                hint = if (life == null) hint else null,
            )
        }
    }
}

@Composable
private fun currentWidgetSize(): DpSize {
    val size = LocalSize.current
    val width = if (size.width.value > 0f) size.width else 158.dp
    val height = if (size.height.value > 0f) size.height else 150.dp
    return DpSize(width, height)
}

/**
 * 两张 2×2 纪念卡的共用三层布局：标签 → 大号天数 + 小号“天” → 一行说明。
 * 资料不足时同一位置改为“要补什么 + 去补充”，整张卡仍可点。
 */
@Composable
private fun CounterCard(
    context: Context,
    size: DpSize,
    background: androidx.glance.unit.ColorProvider,
    accent: androidx.glance.unit.ColorProvider,
    footerColor: androidx.glance.unit.ColorProvider,
    detailColor: androidx.glance.unit.ColorProvider,
    ctaColor: androidx.glance.unit.ColorProvider,
    intent: Intent,
    label: String,
    days: Int?,
    unit: String,
    footer: String?,
    hint: WidgetHint?,
) {
    val metrics = WidgetFontMetrics(LocalContext.current)
    val widthDp = size.width.value
    val heightDp = size.height.value
    // 卡片字号/间距按实际可用尺寸缩放；系统大字号只放大到 1.25 倍并在这里抵消，
    // 同时大号数字还会按可用宽度单独收缩，避免裁掉标题、天数或入口。
    val baseScale = minOf(widthDp / 158f, heightDp / 150f).coerceIn(0.64f, 1.12f)
    val scale = baseScale / metrics.effectiveScale.coerceAtLeast(0.1f)
    val hPad = (14f * baseScale).coerceIn(9f, 16f)
    val vPad = (13f * baseScale).coerceIn(8f, 15f)
    val contentWidth = (widthDp - hPad * 2f).coerceAtLeast(30f)
    Column(
        GlanceModifier.fillMaxSize()
            .appWidgetBackground()
            .background(background)
            .cornerRadius((20f * scale).coerceIn(14f, 22f).dp)
            .clickable(actionStartActivity(intent))
            .padding(horizontal = hPad.dp, vertical = vPad.dp)
    ) {
        Text(
            label,
            style = TextStyle(
                fontSize = metrics.fitSp(label, contentWidth, 13f * scale, minSp = 9f),
                fontWeight = FontWeight.Bold,
                color = accent,
            ),
            maxLines = 1,
        )
        if (days == null) {
            HintBlock(
                hint = hint ?: defaultCoupleHint,
                contentWidth = contentWidth,
                scale = scale,
                metrics = metrics,
                titleColor = accent,
                detailColor = detailColor,
                ctaColor = ctaColor,
            )
        } else {
            Spacer(GlanceModifier.height((5f * scale).dp))
            val numberText = formatDayCount(days)
            val unitBaseSp = 11f * scale
            val unitWidthDp = estimatedEm(unit) * unitBaseSp * metrics.effectiveScale
            val numberWidthDp = (contentWidth - unitWidthDp - 4f * scale).coerceAtLeast(contentWidth * 0.5f)
            val numberSp = metrics.fitSp(
                numberText,
                numberWidthDp,
                preferredSp = 36f * scale,
                minSp = 15f,
            )
            Row(
                GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    numberText,
                    style = TextStyle(
                        fontSize = numberSp,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                    ),
                    maxLines = 1,
                )
                Spacer(GlanceModifier.width((4f * scale).dp))
                Text(
                    unit,
                    modifier = GlanceModifier.padding(bottom = (3f * scale).dp),
                    style = TextStyle(
                        fontSize = metrics.fitSp(unit, contentWidth * 0.25f, unitBaseSp, minSp = 8f),
                        color = accent,
                    ),
                    maxLines = 1,
                )
            }
            Spacer(GlanceModifier.defaultWeight())
            if (!footer.isNullOrBlank()) {
                Text(
                    footer,
                    style = TextStyle(
                        fontSize = metrics.fitSp(footer, contentWidth, 10.5f * scale, minSp = 8f),
                        color = footerColor,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.HintBlock(
    hint: WidgetHint,
    contentWidth: Float,
    scale: Float,
    metrics: WidgetFontMetrics,
    titleColor: androidx.glance.unit.ColorProvider,
    detailColor: androidx.glance.unit.ColorProvider,
    ctaColor: androidx.glance.unit.ColorProvider,
) {
    Spacer(GlanceModifier.height((7f * scale).dp))
    Text(
        hint.title,
        style = TextStyle(
            fontSize = metrics.fitSp(hint.title, contentWidth, 14f * scale, minSp = 9f),
            fontWeight = FontWeight.Bold,
            color = titleColor,
        ),
        maxLines = 2,
    )
    if (!hint.detail.isNullOrBlank()) {
        Spacer(GlanceModifier.height((4f * scale).dp))
        Text(
            hint.detail,
            style = TextStyle(
                fontSize = metrics.fitSp(hint.detail, contentWidth, 10.5f * scale, minSp = 8f),
                color = detailColor,
            ),
            maxLines = 2,
        )
    }
    Spacer(GlanceModifier.defaultWeight())
    Spacer(GlanceModifier.height((5f * scale).dp))
    val cta = if (hint.personId != null) "去补充 ›" else "去添加 ›"
    Text(
        cta,
        style = TextStyle(
            fontSize = metrics.fitSp(cta, contentWidth, 11.5f * scale, minSp = 8f),
            fontWeight = FontWeight.Bold,
            color = ctaColor,
        ),
        maxLines = 1,
    )
}

@Composable
private fun CardPlaceholder(
    context: Context,
    state: WidgetState,
    size: DpSize,
    colors: WidgetColors,
    background: androidx.glance.unit.ColorProvider,
) {
    val metrics = WidgetFontMetrics(LocalContext.current)
    val baseScale = minOf(size.width.value / 158f, size.height.value / 150f)
        .takeIf { it > 0f }?.coerceIn(0.64f, 1.12f) ?: 1f
    val scale = baseScale / metrics.effectiveScale.coerceAtLeast(0.1f)
    val text = when (state) {
        WidgetState.Locked -> context.getString(io.github.xiaohaoz1.jiarenxia.R.string.widget_locked)
        else -> context.getString(io.github.xiaohaoz1.jiarenxia.R.string.widget_error)
    }
    Box(
        GlanceModifier.fillMaxSize()
            .appWidgetBackground()
            .background(background)
            .cornerRadius((20f * baseScale).coerceIn(14f, 22f).dp)
            .clickable(actionStartActivity(appIntent(context)))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = TextStyle(
                fontSize = metrics.fitSp(text, 132f * baseScale, 12.5f * scale, minSp = 9f),
                color = colors.secondary,
            ),
            maxLines = 2,
        )
    }
}

/** 兼容旧测试构造的 CoupleLine（未填 days 时从主标题里取数字）。 */
internal fun coupleDays(line: CoupleLine): Int {
    if (line.days > 0) return line.days
    return Regex("\\d+").find(line.title.replace(",", ""))?.value?.toIntOrNull() ?: 0
}

/** 兼容旧测试构造的 LifeLine（未填 days 时从主标题里取数字）。 */
internal fun lifeDays(line: LifeDays.LifeLine): Int {
    if (line.days > 0) return line.days
    return Regex("\\d+").find(line.title.replace(",", ""))?.value?.toIntOrNull() ?: 0
}

/** 2×2 出生卡底行：“离一万天还有 204 天”（优先用 LifeLine 结构化字段）。 */
internal fun lifeMilestoneText(line: LifeDays.LifeLine): String? {
    var next = line.nextMilestone
    var remain = line.daysToMilestone
    if (next <= 0 || remain <= 0) {
        val match = Regex("离第\\s*(\\d+)\\s*天还有\\s*(\\d+)\\s*天").find(line.note)
        if (match != null) {
            next = match.groupValues[1].toIntOrNull() ?: 0
            remain = match.groupValues[2].toIntOrNull() ?: 0
        }
    }
    if (next <= 0 || remain <= 0) return null
    return "离" + milestoneName(next) + "天还有 " + remain + " 天"
}

/** 天数加千位逗号：3650 → 3,650。 */
internal fun formatDayCount(days: Int): String = String.format(Locale.US, "%,d", days)

/** 整千天里程碑中文写法：10000 → 一万，11000 → 一万一千。 */
internal fun milestoneName(milestone: Int): String {
    if (milestone <= 0) return milestone.toString()
    if (milestone > 99999) return formatDayCount(milestone)
    val digits = arrayOf("零", "一", "二", "三", "四", "五", "六", "七", "八", "九")
    val wan = milestone / 10000
    val qian = (milestone % 10000) / 1000
    val tail = milestone % 1000
    // 非整千也按数值写出来，避免丢数；里程碑正常情况下都是 1000 的整数倍。
    if (qian == 0 && tail == 0 && wan in 1..9) {
        return (if (wan == 2) "两" else digits[wan]) + "万"
    }
    if (wan == 0 && tail == 0 && qian in 1..9) {
        return (if (qian == 2) "两" else digits[qian]) + "千"
    }
    if (wan in 1..9 && tail == 0 && qian in 0..9) {
        return (if (wan == 2) "两" else digits[wan]) + "万" +
            (if (qian > 0) digits[qian] + "千" else "")
    }
    return formatDayCount(milestone)
}

/** 资料不足提示的点击目标：优先人物详情，其次指定标签页，最后打开应用。 */
internal fun hintIntent(context: Context, hint: WidgetHint): Intent = when {
    hint.personId != null -> personIntent(context, hint.personId)
    hint.openTab != null -> tabIntent(context, hint.openTab)
    else -> appIntent(context)
}

private fun appIntent(context: Context): Intent =
    Intent(context, MainActivity::class.java)
        .addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        )
