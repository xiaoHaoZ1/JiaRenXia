package io.github.xiaohaoz1.jiarenxia.ui.person

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod
import io.github.xiaohaoz1.jiarenxia.ui.contactstats.ContactLogDialog
import io.github.xiaohaoz1.jiarenxia.ui.contactstats.relativeContactDay
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.JrxCard
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.jrxActionShape
import java.time.LocalDate

/**
 * 人物详情页「联系」卡片（升级版）：
 * 标题+查看统计、最近联系时间与方式、本月/今年/累计三项统计、
 * 联系周期与下次提醒、记一次联系、最近联系记录（全部 ›）。
 * 与原有联系周期、记录删除、通话确认、提醒共用 PersonDetailViewModel 数据。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PersonContactCard(
    st: PersonDetailUiState,
    today: LocalDate,
    onOpenStats: () -> Unit,
    onSetContactPlan: (Int?) -> Unit,
    onLogContact: (ContactMethod, String?) -> Unit,
    onDeleteContactLog: (String) -> Unit,
    onOpenHistory: () -> Unit = onOpenStats
) {
    var logSheet by rememberSaveable { mutableStateOf(false) }
    val lastLog = st.contactLogs.firstOrNull()
    val personLabel = st.detail?.person?.let { p ->
        val title = st.overview?.displayTitle?.takeIf { it.isNotBlank() && !p.isSelf }
        if (title != null) title + " · " + p.name else p.name
    } ?: "家人"

    JrxCard(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "联系",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = onOpenStats,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) {
                Text("查看统计 ›", style = MaterialTheme.typography.labelLarge)
            }
        }
        if (lastLog == null) {
            Text(
                "还没有联系记录",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Text(
                relativeContactDay(lastLog.atMillis, today) + " · " +
                    lastLog.method.label,
                style = MaterialTheme.typography.bodyLarge
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ContactCountCell(
                label = "本月",
                count = st.contactMonthCount,
                modifier = Modifier.weight(1f)
            )
            ContactCountCell(
                label = "今年",
                count = st.contactYearCount,
                modifier = Modifier.weight(1f)
            )
            ContactCountCell(
                label = "累计",
                count = st.contactTotalCount,
                modifier = Modifier.weight(1f)
            )
        }

        // 联系周期
        Spacer(Modifier.height(12.dp))
        Text(
            "多久提醒你联系一次",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val options = listOf<Pair<Int?, String>>(
                null to "不提醒"
            ) + io.github.xiaohaoz1.jiarenxia.data.ContactIntervals.ALL.map {
                it to io.github.xiaohaoz1.jiarenxia.data.ContactIntervals.label(it)
            }
            options.forEach { (days, label) ->
                FilterChip(
                    selected = st.contactPlanDays == days,
                    onClick = { onSetContactPlan(days) },
                    label = { Text(label) }
                )
            }
        }
        st.nextContactDate?.let { date ->
            val status = if (date <= today) "已经到了该联系的日子"
            else "下次该联系 · " + date.monthValue + "月" + date.dayOfMonth + "日"
            Text(
                status,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }

        // 记一次联系
        FilledTonalButton(
            shape = jrxActionShape(),
            onClick = { logSheet = true },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        ) { Text("记一次联系") }

        // 最近联系记录 + 全部入口
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "最近联系记录",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = onOpenHistory,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) {
                Text("全部 ›", style = MaterialTheme.typography.labelLarge)
            }
        }
        st.contactLogs.take(5).forEach { log ->
            val d = java.time.Instant
                .ofEpochMilli(log.atMillis)
                .atZone(java.time.ZoneId.systemDefault())
                .toLocalDate()
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        log.method.label + " · " +
                            d.monthValue + "月" + d.dayOfMonth + "日" +
                            (log.note?.let { " · " + it } ?: ""),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                IconButton(onClick = { onDeleteContactLog(log.id) }) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "删除这条联系记录",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (logSheet) {
        ContactLogDialog(
            personLabel = personLabel,
            onSave = { method, note ->
                onLogContact(method, note)
                logSheet = false
            },
            onDismiss = { logSheet = false }
        )
    }
}

@Composable
private fun ContactCountCell(
    label: String,
    count: Int,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(2.dp))
        Text(
            count.toString() + " 次",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 2
        )
    }
}
