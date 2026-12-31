package io.github.xiaohaoz1.jiarenxia.widget

import android.content.Context
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.flow.combine
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.glance.*
import androidx.glance.action.*
import androidx.glance.appwidget.*
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.layout.*
import androidx.glance.text.*
import io.github.xiaohaoz1.jiarenxia.data.MedDiaryRepository
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.first

private val showNames = booleanPreferencesKey("showNames")
private val target = ActionParameters.Key<String>("target")

/** 默认隐藏药名。只有主动展开后才显示逐项记录按钮。 */
class DiaryWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val ep = WidgetEntryPoint.of(context)
        val theme = loadWidgetTheme(context)
        val colors = WidgetColors(theme.mode, theme.style)
        val updates = combine(ep.settings().elderMode, MedDiaryRepository(ep.database()).observe(LocalDate.now())) {
            elder, data -> if (elder) null else data
        }
        val initial = updates.first()
        provideContent {
            val reveal = currentState<androidx.datastore.preferences.core.Preferences>()[showNames] == true
            DiaryWidgetContent(context, colors, updates.collectAsState(initial).value, reveal)
        }
    }
}

/** 内容与读取分离，便于使用合成数据核对桌面实际渲染。 */
@androidx.compose.runtime.Composable
internal fun DiaryWidgetContent(
    context: Context, colors: WidgetColors, data: io.github.xiaohaoz1.jiarenxia.data.DiaryDay?, reveal: Boolean
) {
    val open = actionStartActivity(tabIntent(context, "medLog"))
    val normal = TextStyle(color = colors.text, fontSize = 15.sp)
    val action = TextStyle(color = colors.primary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    val limit = ((LocalSize.current.height.value - 88) / 44).toInt().coerceIn(0, 6)
    Column(GlanceModifier.fillMaxSize().appWidgetBackground().background(colors.surface)
        .cornerRadius(20.dp).padding(14.dp)) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("今日用药", GlanceModifier.defaultWeight().clickable(open), style = normal)
            if (data != null) Text(if (reveal) "隐藏药名" else "显示药名",
                GlanceModifier.clickable(actionRunCallback<DiaryWidgetAction>()).padding(6.dp),
                style = action)
        }
        val summary = if (data == null) "长辈模式 · 只读" else if (data.total == 0)
            "暂无计划  ›" else "已记 ${data.recorded} / ${data.total} 次 · 查看记录  ›"
        Text(summary, GlanceModifier.fillMaxWidth().clickable(open).padding(vertical = 6.dp), style = action)
        if (reveal && data != null) {
            data.rows.take(limit).forEach { row ->
                val index = row.remaining.firstOrNull()
                val token = "${row.day}:${row.plan.medId}:$index:${row.hashCode()}"
                Row(GlanceModifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(row.plan.name, GlanceModifier.defaultWeight().clickable(open),
                        style = normal, maxLines = 1)
                    if (index == null) {
                        Text("已记 ${row.recorded} 次  ›", GlanceModifier.clickable(open).padding(8.dp), style = action)
                    } else Text("第${index + 1}次 · 记一次", GlanceModifier.clickable(
                        actionRunCallback<DiaryWidgetAction>(actionParametersOf(target to token))
                    ).padding(8.dp), style = action)
                }
            }
        }
    }
}

/** 重新核对日期、药品和次数，失效的桌面按钮只刷新，不修改记录。 */
class DiaryWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val token = parameters[target]
        if (token == null) {
            updateAppWidgetState(context, glanceId) { it[showNames] = it[showNames] != true }
        } else {
            val ep = WidgetEntryPoint.of(context)
            if (!ep.settings().elderMode.first()) {
                val repo = MedDiaryRepository(ep.database())
                val data = repo.observe(LocalDate.now()).first()
                for (row in data.rows) {
                    val index = row.remaining.firstOrNull() ?: continue
                    if (token == "${row.day}:${row.plan.medId}:$index:${row.hashCode()}") {
                        repo.change(data.owner, row, index, LocalTime.now().toSecondOfDay() / 60, true)
                        break
                    }
                }
            }
        }
        DiaryWidget().update(context, glanceId)
    }
}

/** 今日用药桌面入口。 */
class DiaryWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DiaryWidget()
}
