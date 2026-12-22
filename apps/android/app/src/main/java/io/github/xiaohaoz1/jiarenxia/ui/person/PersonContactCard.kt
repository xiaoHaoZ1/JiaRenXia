package io.github.xiaohaoz1.jiarenxia.ui.person

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod
import io.github.xiaohaoz1.jiarenxia.data.ContactIntervals
import io.github.xiaohaoz1.jiarenxia.domain.contact.ContactSettingMode
import io.github.xiaohaoz1.jiarenxia.ui.contact.ContactLogEditorDialog
import io.github.xiaohaoz1.jiarenxia.ui.contactstats.relativeContactDay
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.JrxCard
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.jrxActionShape
import java.time.LocalDate

/**
 * 人物详情页「联系」卡片：最近联系、本月/今年/累计统计、
 * 三态联系设置（智能关怀 / 定期提醒 / 不提醒）、记一次联系、最近记录（点击进入编辑）。
 * 与原有联系提醒、通话确认共用 PersonDetailViewModel 数据。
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
    onOpenHistory: () -> Unit = onOpenStats,
    onSetContactSetting: (ContactSettingMode, Int?) -> Unit = { mode, days ->
        when (mode) {
            ContactSettingMode.SCHEDULED -> onSetContactPlan(days)
            ContactSettingMode.SMART_CARE,
            ContactSettingMode.NO_REMIND -> onSetContactPlan(null)
        }
    },
    onLogContactAt: (Long, ContactMethod, String?) -> Unit = { _, method, note ->
        onLogContact(method, note)
    },
    onUpdateContactLog: (String, Long, ContactMethod, String?) -> Unit =
        { _, _, _, _ -> },
    /** 已故人物只查看历史：隐藏联系设置与“记一次联系”入口。 */
    allowLogAndSettings: Boolean = true
) {
    var settingsOpen by rememberSaveable(st.detail?.person?.id) { mutableStateOf(false) }
    var logSheet by rememberSaveable { mutableStateOf(false) }
    var editingLogId by rememberSaveable { mutableStateOf<String?>(null) }
    val editingLog = editingLogId?.let { id -> st.contactLogs.firstOrNull { it.id == id } }
    val lastLog = st.contactLogs.firstOrNull()
    val personLabel = st.detail?.person?.let { p ->
        val title = st.overview?.displayTitle?.takeIf { it.isNotBlank() && !p.isSelf }
        if (title != null) title + " · " + p.name else p.name
    } ?: "家人"
    val mode = when {
        st.contactPlanDays != null -> ContactSettingMode.SCHEDULED
        st.contactCareExcluded -> ContactSettingMode.NO_REMIND
        else -> ContactSettingMode.SMART_CARE
    }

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
        if (lastLog != null || st.contactTotalCount > 0) {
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
        }
        if (allowLogAndSettings) {
            val modeLabel = when (mode) {
                ContactSettingMode.SMART_CARE -> "智能关怀"
                ContactSettingMode.NO_REMIND -> "不提醒"
                ContactSettingMode.SCHEDULED -> st.contactPlanDays?.let { ContactIntervals.label(it) } ?: "定期提醒"
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("联系提醒 · $modeLabel", modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { settingsOpen = !settingsOpen }) {
                    Text(if (settingsOpen) "收起" else "设置")
                }
            }
            if (mode == ContactSettingMode.SCHEDULED) {
                st.nextContactDate?.let { date ->
                    val status = if (date <= today) "已经到了该联系的日子"
                    else "下次该联系 · " + date.monthValue + "月" + date.dayOfMonth + "日"
                    Text(
                        status,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
            }
            if (settingsOpen) {
                // 联系设置：三态互斥
                Spacer(Modifier.height(12.dp))
                Text(
                    "多久提醒你联系一次",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(2.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = mode == ContactSettingMode.SMART_CARE,
                        onClick = { onSetContactSetting(ContactSettingMode.SMART_CARE, null) },
                        label = { Text("智能关怀") }
                    )
                    FilterChip(
                        selected = mode == ContactSettingMode.SCHEDULED,
                        onClick = {
                            if (mode != ContactSettingMode.SCHEDULED) {
                                onSetContactSetting(
                                    ContactSettingMode.SCHEDULED,
                                    st.contactPlanDays ?: ContactIntervals.WEEK
                                )
                            }
                        },
                        label = { Text("定期提醒") }
                    )
                    FilterChip(
                        selected = mode == ContactSettingMode.NO_REMIND,
                        onClick = { onSetContactSetting(ContactSettingMode.NO_REMIND, null) },
                        label = { Text("不提醒") }
                    )
                }
                when (mode) {
                    ContactSettingMode.SMART_CARE -> {
                        Text(
                            "不设固定周期，根据你们的联系习惯在「主动关怀」里轻提示，不额外推送通知。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    ContactSettingMode.SCHEDULED -> {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ContactIntervals.ALL.forEach { days ->
                                FilterChip(
                                    selected = st.contactPlanDays == days,
                                    onClick = {
                                        onSetContactSetting(ContactSettingMode.SCHEDULED, days)
                                    },
                                    label = { Text(ContactIntervals.label(days)) }
                                )
                            }
                        }
                    }
                    ContactSettingMode.NO_REMIND -> {
                        Text(
                            "不进入定期提醒、主动关怀和待联系建议；联系记录与统计照常保留。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 记一次联系（统一编辑面板，支持补记历史）
            FilledTonalButton(
                shape = jrxActionShape(),
                onClick = { logSheet = true },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            ) { Text("记一次联系") }
        }

        if (lastLog != null || st.contactTotalCount > 0) {
            // 最近联系记录 + 全部入口（点击记录进入编辑）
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
            st.contactLogs.take(2).forEach { log ->
                val d = java.time.Instant
                    .ofEpochMilli(log.atMillis)
                    .atZone(java.time.ZoneId.systemDefault())
                    .toLocalDate()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button) { editingLogId = log.id }
                        .padding(vertical = 6.dp)
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            log.method.label + " · " +
                                d.monthValue + "月" + d.dayOfMonth + "日" +
                                (log.note?.let { " · " + it } ?: ""),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = "编辑这条联系记录",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (logSheet) {
        val now = System.currentTimeMillis()
        ContactLogEditorDialog(
            personLabel = personLabel,
            nowMillis = now,
            onSave = { at, method, note ->
                onLogContactAt(at, method, note)
                logSheet = false
            },
            onDismiss = { logSheet = false }
        )
    }

    editingLog?.let { log ->
        val now = System.currentTimeMillis()
        ContactLogEditorDialog(
            personLabel = personLabel,
            initialLog = log,
            nowMillis = now,
            onSave = { at, method, note ->
                onUpdateContactLog(log.id, at, method, note)
                editingLogId = null
            },
            onDelete = {
                onDeleteContactLog(log.id)
                editingLogId = null
            },
            onDismiss = { editingLogId = null }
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
