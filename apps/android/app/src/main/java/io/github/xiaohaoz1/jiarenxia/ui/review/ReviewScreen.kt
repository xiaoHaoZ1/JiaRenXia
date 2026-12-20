package io.github.xiaohaoz1.jiarenxia.ui.review

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.xiaohaoz1.jiarenxia.domain.CareSuggestion
import io.github.xiaohaoz1.jiarenxia.domain.FamilyReview
import io.github.xiaohaoz1.jiarenxia.domain.ReviewLine
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.JrxCard
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.PageHeader
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.PageTitle

/** 关怀建议共用家事页拨号和记联系流程，点开前不生成记录。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CareCard(
    suggestion: CareSuggestion, onDial: (() -> Unit)?, onLog: () -> Unit,
    onRecent: () -> Unit, onSkip: () -> Unit
) {
    JrxCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text("主动关怀", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(6.dp))
        Text("和${suggestion.name}聊聊近况？", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(4.dp))
        Text("上次联系是 ${suggestion.gap} 天前。最近几次，你们通常隔 ${suggestion.usual} 天联系一次。",
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        FlowRow {
            if (onDial != null) TextButton(onClick = onDial) { Text("打电话") }
            TextButton(onClick = onLog) { Text("记一次") }
            TextButton(onClick = onRecent) { Text("看近况") }
            TextButton(onClick = onSkip) { Text("今天略过") }
        }
    }
}

/** 月度回顾、年度回顾和家人近况的统一入口。 */
@Composable
fun ReviewScreen(onBack: () -> Unit, model: ReviewViewModel = hiltViewModel()) {
    val review by model.review.collectAsStateWithLifecycle()
    ReviewContent(review, onBack, model::move)
}

@Composable
internal fun ReviewContent(review: FamilyReview?, onBack: () -> Unit, move: (Int) -> Unit) {
    val heading = when {
        review == null -> "正在整理"
        review.personal -> "家人近况"
        review.annual -> "年度回顾"
        else -> "月度回顾"
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column {
            PageHeader(contentPadding = PaddingValues(start = 4.dp, end = 16.dp, bottom = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                    PageTitle(heading, secondary = true)
                }
            }
            if (review == null || review.missing) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (review == null) CircularProgressIndicator() else Text("这位家人已不在名册中")
                }
                return@Column
            }
            key(review.title) {
                val list = rememberLazyListState()
                LazyColumn(
                    Modifier.fillMaxSize().navigationBarsPadding(), state = list,
                    contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item { ReviewSummary(review, move) }
                    if (review.months.isNotEmpty() && review.contacts > 0) {
                        item { MonthBars(review.months) }
                    }
                    if (review.highlights.isNotEmpty()) {
                        item { Text("重要日子和已办家事", style = MaterialTheme.typography.titleMedium) }
                        items(review.highlights) { Event(it) }
                    }
                    if (review.upcoming.isNotEmpty()) {
                        item { Text(if (review.personal || review.annual) "接下来 30 天" else "从明天到下月底", style = MaterialTheme.typography.titleMedium) }
                        items(review.upcoming) { Event(it) }
                    }
                    if (review.history.isNotEmpty() || review.highlights.isEmpty()) item {
                        Text(if (review.personal) "最近 90 天" else "联系记录",
                            style = MaterialTheme.typography.titleMedium)
                    }
                    if (review.history.isEmpty() && review.highlights.isEmpty()) {
                        item { Text("这段时间还没有记录。", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    items(review.history) { Event(it) }
                    item {
                        Text("按本机现有记录整理。同一天见多位家人算一个见面日，重复事项只保留最近一次办结日期。",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewSummary(r: FamilyReview, move: (Int) -> Unit) {
    JrxCard(Modifier.fillMaxWidth()) {
        Text(r.title, style = MaterialTheme.typography.headlineMedium)
        Text(r.period, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))
        val summary = when {
            r.personal -> "联系 ${r.contacts} 次"
            r.people == 0 -> "这段时间还没有联系记录"
            else -> "和 ${r.people} 位家人联系了 ${r.contacts} 次"
        }
        Text(summary, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(6.dp))
        Text("见面 ${r.visitDays} 天   ·   办完 ${r.completed} 件家事")
        if (!r.personal) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { move(1) }) { Text(if (r.annual) "上一年" else "上个月") }
                TextButton(onClick = { move(-1) }, enabled = !r.current) {
                    Text(if (r.annual) "下一年" else "下个月")
                }
            }
        }
    }
}

@Composable
private fun Event(line: ReviewLine) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text("${line.date.monthValue}月${line.date.dayOfMonth}日",
            modifier = Modifier.weight(0.32f), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary)
        Text(line.text, Modifier.weight(0.68f), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun MonthBars(months: List<Int>) {
    val max = months.max().coerceAtLeast(1)
    JrxCard(Modifier.fillMaxWidth()) {
        Text("每月联系次数", style = MaterialTheme.typography.titleMedium)
        months.forEachIndexed { i, n ->
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}月", Modifier.widthIn(min = 52.dp), style = MaterialTheme.typography.labelLarge)
                Box(Modifier.weight(1f).height(7.dp).background(MaterialTheme.colorScheme.surfaceVariant)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(n.toFloat() / max).background(MaterialTheme.colorScheme.primary))
                }
                Text(n.toString(), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
