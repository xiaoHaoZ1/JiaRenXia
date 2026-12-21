package io.github.xiaohaoz1.jiarenxia.ui.contact

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.xiaohaoz1.jiarenxia.core.model.ContactLog
import io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod
import io.github.xiaohaoz1.jiarenxia.domain.contact.ContactLogTime
import io.github.xiaohaoz1.jiarenxia.ui.common.AppDialogFontScale
import io.github.xiaohaoz1.jiarenxia.ui.common.JrxDatePickerDialog
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.DialogTitle
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * 统一的新增 / 编辑联系记录面板（人物详情、家事页、联系统计、主动关怀共用）。
 *
 * - 默认当前日期与时间，支持今天 / 昨天 / 选择日期（不可选未来）与时间选择器；
 * - 按本地时区把所选日期时间换算为 atMillis；
 * - 编辑已有记录只改联系日期、时间、方式与备注，不改变人物归属；
 * - 点击保存后立即禁用按钮，防止重复点击造成重复记录；
 * - 编辑时可删除记录（外部负责 Snackbar 撤销）。
 */
@Composable
fun ContactLogEditorDialog(
    personLabel: String,
    initialLog: ContactLog? = null,
    nowMillis: Long? = null,
    zoneId: ZoneId = ZoneId.systemDefault(),
    onSave: (atMillis: Long, method: ContactMethod, note: String?) -> Unit,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    // 打开时固定“现在”，避免重组导致表单默认值或未来校验基准漂移
    val fixedNow = remember(initialLog?.id) {
        nowMillis ?: System.currentTimeMillis()
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.32f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp
            ) {
                AppDialogFontScale {
                    ContactLogEditorCard(
                        personLabel = personLabel,
                        initialLog = initialLog,
                        nowMillis = fixedNow,
                        zoneId = zoneId,
                        onSave = onSave,
                        onDelete = onDelete,
                        onDismiss = onDismiss,
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(24.dp)
                    )
                }
            }
        }
    }
}

/**
 * 联系记录编辑卡片主体（与 Dialog 内完全同款，截图测试可直接渲染）。
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun ContactLogEditorCard(
    personLabel: String,
    initialLog: ContactLog? = null,
    nowMillis: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault(),
    onSave: (atMillis: Long, method: ContactMethod, note: String?) -> Unit,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    initialDateOverride: LocalDate? = null,
    initialTimeOverride: LocalTime? = null
) {
    val nowLocal = remember(nowMillis, zoneId) {
        Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDateTime()
    }
    val today = nowLocal.toLocalDate()
    val initialDate = initialDateOverride
        ?: initialLog?.let { ContactLogTime.localDate(it.atMillis, zoneId) }
        ?: today
    val initialTime = initialTimeOverride
        ?: initialLog?.let { ContactLogTime.localTime(it.atMillis, zoneId) }
        ?: nowLocal.toLocalTime()

    val stateKey = (initialLog?.id ?: "new") + "-" + nowMillis
    var dateEpochDay by rememberSaveable(stateKey) {
        mutableLongStateOf(initialDate.toEpochDay())
    }
    var hour by rememberSaveable(stateKey) {
        mutableIntStateOf(initialTime.hour)
    }
    var minute by rememberSaveable(stateKey) {
        mutableIntStateOf(initialTime.minute)
    }
    var methodName by rememberSaveable(stateKey) {
        mutableStateOf((initialLog?.method ?: ContactMethod.CALL).name)
    }
    var note by rememberSaveable(stateKey) {
        mutableStateOf(initialLog?.note.orEmpty())
    }
    var submitted by rememberSaveable(stateKey) { mutableStateOf(false) }
    var showDateMenu by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val date = LocalDate.ofEpochDay(dateEpochDay)
    val method = ContactMethod.entries.firstOrNull { it.name == methodName }
        ?: ContactMethod.CALL
    val selectedMillis = ContactLogTime.toMillis(date, hour, minute, zoneId)
    val isFuture = selectedMillis > nowMillis
    val isEdit = initialLog != null

    Column(modifier) {
        DialogTitle(if (isEdit) "编辑联系记录" else "记一次联系")
        Spacer(Modifier.height(12.dp))

        ReadOnlyRow(label = "家人", value = personLabel)
        Spacer(Modifier.height(10.dp))

        Text(
            "联系方式",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(4.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            ContactMethod.entries.forEach { m ->
                FilterChip(
                    selected = method == m,
                    onClick = {
                        methodName = m.name
                        submitted = false
                    },
                    label = { Text(m.label) }
                )
            }
        }
        Spacer(Modifier.height(6.dp))

        // 联系日期：点击弹出 今天 / 昨天 / 选择日期
        Box(Modifier.fillMaxWidth()) {
            SelectorRow(
                label = "联系日期",
                value = ContactLogTime.dateLabel(date, today),
                contentDescription = "选择联系日期",
                onClick = { showDateMenu = true }
            )
            DropdownMenu(
                expanded = showDateMenu,
                onDismissRequest = { showDateMenu = false }
            ) {
                DropdownMenuItem(
                    text = { Text("今天") },
                    onClick = {
                        dateEpochDay = today.toEpochDay()
                        submitted = false
                        showDateMenu = false
                    }
                )
                DropdownMenuItem(
                    text = { Text("昨天") },
                    onClick = {
                        dateEpochDay = today.minusDays(1).toEpochDay()
                        submitted = false
                        showDateMenu = false
                    }
                )
                DropdownMenuItem(
                    text = { Text("选择日期…") },
                    onClick = {
                        showDateMenu = false
                        showDatePicker = true
                    }
                )
            }
        }

        SelectorRow(
            label = "联系时间",
            value = ContactLogTime.timeLabel(hour, minute),
            contentDescription = "选择联系时间",
            onClick = { showTimePicker = true }
        )
        Spacer(Modifier.height(6.dp))

        OutlinedTextField(
            value = note,
            onValueChange = { note = it.take(100) },
            label = { Text("备注（选填，最多100字）") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        if (isFuture) {
            Spacer(Modifier.height(6.dp))
            Text(
                "联系时间不能晚于现在，请调整日期或时间。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isEdit && onDelete != null) {
                TextButton(
                    onClick = {
                        if (!submitted) {
                            submitted = true
                            onDelete()
                        }
                    }
                ) {
                    Text("删除这条记录", color = MaterialTheme.colorScheme.error)
                }
            }
            Spacer(Modifier.weight(1f))
            TextButton(
                onClick = onDismiss,
                enabled = !submitted
            ) { Text("取消") }
            Spacer(Modifier.width(4.dp))
            TextButton(
                onClick = {
                    if (!submitted && !isFuture) {
                        submitted = true
                        onSave(
                            selectedMillis,
                            method,
                            note.trim().ifBlank { null }
                        )
                    }
                },
                enabled = !submitted && !isFuture
            ) { Text("保存") }
        }
    }

    if (showDatePicker) {
        JrxDatePickerDialog(
            current = date,
            maxDate = today,
            onPick = { picked ->
                dateEpochDay = picked.coerceAtMost(today).toEpochDay()
                submitted = false
            },
            onDismiss = { showDatePicker = false }
        )
    }

    if (showTimePicker) {
        val timeState = rememberTimePickerState(
            initialHour = hour,
            initialMinute = minute,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = {
                AppDialogFontScale { DialogTitle("选择联系时间") }
            },
            text = {
                AppDialogFontScale {
                    Box(
                        modifier = Modifier.fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        contentAlignment = Alignment.Center
                    ) {
                        TimePicker(state = timeState)
                    }
                }
            },
            confirmButton = {
                AppDialogFontScale {
                    TextButton(onClick = {
                        hour = timeState.hour
                        minute = timeState.minute
                        submitted = false
                        showTimePicker = false
                    }) { Text("确定") }
                }
            },
            dismissButton = {
                AppDialogFontScale {
                    TextButton(onClick = { showTimePicker = false }) { Text("取消") }
                }
            }
        )
    }
}

@Composable
private fun ReadOnlyRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.3f)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            value,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(0.7f)
        )
    }
}

@Composable
private fun SelectorRow(
    label: String,
    value: String,
    contentDescription: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.3f)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            value,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(0.7f)
        )
        Icon(
            Icons.Rounded.ChevronRight,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
