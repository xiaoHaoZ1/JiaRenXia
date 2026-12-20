package io.github.xiaohaoz1.jiarenxia.ui.calllog

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.xiaohaoz1.jiarenxia.data.calllog.CallLogSyncCounts
import io.github.xiaohaoz1.jiarenxia.data.calllog.CallLogSyncStore
import io.github.xiaohaoz1.jiarenxia.domain.calllog.CallDirection
import io.github.xiaohaoz1.jiarenxia.domain.calllog.CallLogSyncCandidate
import io.github.xiaohaoz1.jiarenxia.domain.calllog.CallLogSyncPreview
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.JrxCard
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.jrxActionShape
import io.github.xiaohaoz1.jiarenxia.ui.mine.RowDivider
import io.github.xiaohaoz1.jiarenxia.ui.mine.SettingsGroup
import io.github.xiaohaoz1.jiarenxia.ui.mine.SettingsHint
import io.github.xiaohaoz1.jiarenxia.ui.mine.SettingsScaffold
import io.github.xiaohaoz1.jiarenxia.ui.mine.SettingsSwitchRow
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun CallLogSyncScreen(
    onBack: () -> Unit,
    viewModel: CallLogSyncViewModel = hiltViewModel()
) {
    val state by viewModel.ui.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissionAndSchedule()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> viewModel.onPermissionRequestResult(granted) }

    CallLogSyncContent(
        state = state,
        onBack = onBack,
        onEnabledToggle = viewModel::onEnabledToggle,
        onPurposeDismiss = viewModel::onPurposeDialogDismissed,
        onPurposeAgreed = {
            viewModel.onPurposeAgreed(state.permissionGranted)
            if (!state.permissionGranted) {
                permissionLauncher.launch(Manifest.permission.READ_CALL_LOG)
            }
        },
        onAutoSyncToggle = viewModel::onAutoSyncToggle,
        onRangeSelected = viewModel::onRangeSelected,
        onPreviewRequest = viewModel::requestPreview,
        onPreviewCancel = viewModel::cancelPreview,
        onPreviewConfirm = viewModel::confirmPreview,
        onErrorDismiss = viewModel::clearError
    )
}

/**
 * 通话记录同步页内容（无副作用纯渲染，供界面与截图测试复用）。
 * 预览态与主设置态共用同一页面骨架；仅原型变体入口可见。
 */
@Composable
fun CallLogSyncContent(
    state: CallLogSyncUiState,
    onBack: () -> Unit,
    onEnabledToggle: (Boolean) -> Unit = {},
    onPurposeDismiss: () -> Unit = {},
    onPurposeAgreed: () -> Unit = {},
    onAutoSyncToggle: (Boolean) -> Unit = {},
    onRangeSelected: (Int) -> Unit = {},
    onPreviewRequest: () -> Unit = {},
    onPreviewCancel: () -> Unit = {},
    onPreviewConfirm: () -> Unit = {},
    onErrorDismiss: () -> Unit = {}
) {
    if (state.preview != null) {
        CallLogSyncPreviewContent(
            preview = state.preview,
            applying = state.applying,
            error = state.error,
            onBack = onPreviewCancel,
            onConfirm = onPreviewConfirm,
            onCancel = onPreviewCancel
        )
    } else {
        CallLogSyncSettingsContent(
            state = state,
            onBack = onBack,
            onEnabledToggle = onEnabledToggle,
            onAutoSyncToggle = onAutoSyncToggle,
            onRangeSelected = onRangeSelected,
            onPreviewRequest = onPreviewRequest,
            onErrorDismiss = onErrorDismiss
        )
    }
    if (state.showPurposeDialog) {
        PurposeDialog(
            permissionGranted = state.permissionGranted,
            onConfirm = onPurposeAgreed,
            onDismiss = onPurposeDismiss
        )
    }
}

@Composable
private fun CallLogSyncSettingsContent(
    state: CallLogSyncUiState,
    onBack: () -> Unit,
    onEnabledToggle: (Boolean) -> Unit,
    onAutoSyncToggle: (Boolean) -> Unit,
    onRangeSelected: (Int) -> Unit,
    onPreviewRequest: () -> Unit,
    onErrorDismiss: () -> Unit
) {
    SettingsScaffold("通话记录同步", onBack) {
        SettingsHint(
            "原型功能：从系统通话记录中找出与家人档案号码一致的已接通来电/去电，" +
                "预览确认后记为电话联系。全部在本机处理，不上传、不读取短信或聊天内容。"
        )
        SettingsGroup("同步开关") {
            SettingsSwitchRow(
                title = "启用通话记录同步",
                subtitle = if (state.enabled) "已开启；可随时关闭，关闭后不再读取通话记录"
                else "默认关闭；开启前会说明用途并请求通话记录权限",
                checked = state.enabled,
                onCheckedChange = onEnabledToggle
            )
            RowDivider()
            SettingsSwitchRow(
                title = "自动同步",
                subtitle = "开启后约每 6 小时在本机检查一次；系统省电策略可能延迟，不保证实时",
                checked = state.autoSync,
                onCheckedChange = onAutoSyncToggle,
                enabled = state.enabled && state.permissionGranted
            )
        }
        if (!state.permissionGranted) {
            SettingsHint(
                if (state.enabled) "正在等待通话记录权限…"
                else "未授予通话记录权限：功能保持关闭；拒绝授权不影响手动记录联系。"
            )
        }
        if (state.enabled && !state.firstSyncConfirmed) {
            SettingsHint("首次同步会先展示预览，由你确认后才会写入。确认前自动同步不会写入数据。")
        }

        SettingsGroup("同步范围") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CallLogSyncStore.RANGES.forEach { days ->
                    FilterChip(
                        selected = state.rangeDays == days,
                        onClick = { onRangeSelected(days) },
                        label = { Text("近" + days + "天") },
                        enabled = !state.loadingPreview && !state.applying
                    )
                }
            }
        }

        SettingsGroup("同步") {
            Button(
                shape = jrxActionShape(),
                onClick = onPreviewRequest,
                enabled = state.enabled && state.permissionGranted &&
                    !state.loadingPreview && !state.applying,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
            ) {
                Icon(Icons.Rounded.Sync, contentDescription = null,
                    modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (state.loadingPreview) "正在读取…" else "立即同步")
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "上次同步：" + formatSyncTime(state.lastSyncAt),
                style = MaterialTheme.typography.bodyMedium
            )
            val counts = state.lastCounts
            if (counts != null) {
                Spacer(Modifier.height(8.dp))
                SyncCountsRow(counts)
            } else {
                Spacer(Modifier.height(4.dp))
                Text(
                    "尚未同步。首次确认预览后会显示新增、重复、未匹配、存在歧义的数量。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (state.firstSyncConfirmed) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "只导入已接通的呼入/呼出（零时长、未接、拒接等不导入）；" +
                        "多人共用的号码不擅自归属；未匹配的陌生号码不会保存。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        state.notice?.let { notice ->
            Spacer(Modifier.height(8.dp))
            JrxCard(Modifier.fillMaxWidth()) {
                Text(notice, style = MaterialTheme.typography.bodyMedium)
            }
        }
        state.error?.let { error ->
            Spacer(Modifier.height(8.dp))
            JrxCard(Modifier.fillMaxWidth()) {
                Text(
                    error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
                TextButton(onClick = onErrorDismiss) { Text("知道了") }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun CallLogSyncPreviewContent(
    preview: CallLogSyncPreview,
    applying: Boolean,
    error: String?,
    onBack: () -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    SettingsScaffold(
        title = "同步预览",
        onBack = onBack,
        bottomBar = {
            Column(
                Modifier.fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                error?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.height(6.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(
                        onClick = onCancel,
                        enabled = !applying,
                        shape = jrxActionShape(),
                        modifier = Modifier.weight(1f)
                    ) { Text("取消") }
                    Button(
                        onClick = onConfirm,
                        enabled = !applying,
                        shape = jrxActionShape(),
                        modifier = Modifier.weight(2f)
                    ) {
                        Text(if (applying) "正在导入…" else "确认导入 " + preview.newCount + " 条")
                    }
                }
            }
        }
    ) {
        Text(
            "范围：近" + preview.rangeDays + "天 · 本次只在你确认后写入联系记录。",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(10.dp))
        JrxCard(Modifier.fillMaxWidth()) {
            SyncCountsRow(
                CallLogSyncCounts(
                    added = preview.newCount,
                    duplicate = preview.duplicateCount,
                    unmatched = preview.unmatchedCount,
                    ambiguous = preview.ambiguousCount,
                    ignored = preview.ignoredCount
                )
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "未匹配的陌生号码不会保存；存在歧义的号码（多位家人共用）不会擅自归属；" +
                "未接、拒接、取消、零时长等已忽略。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        SettingsGroup("将新增的联系（" + preview.newCount + "）") {
            if (preview.newEvents.isEmpty()) {
                SettingsHint("本次没有需要新增的联系记录。")
            } else {
                preview.newEvents.take(50).forEach { event ->
                    PreviewEventRow(event)
                    RowDivider()
                }
                if (preview.newEvents.size > 50) {
                    SettingsHint("还有 " + (preview.newEvents.size - 50) + " 条未在列表中展开，确认导入时会一并处理。")
                }
            }
        }
        if (preview.duplicateCount > 0) {
            SettingsHint("重复 " + preview.duplicateCount + " 条：已有相同/相近时间的联系记录，本次不会重复写入。")
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun PreviewEventRow(event: CallLogSyncCandidate) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)
    ) {
        Icon(
            Icons.Rounded.Call,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                event.personName.ifBlank { "家人" },
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Text(
                (if (event.direction == CallDirection.INCOMING) "呼入" else "呼出") +
                    " · " + formatDateTime(event.atMillis) +
                    " · 时长 " + formatDuration(event.durationSeconds),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SyncCountsRow(counts: CallLogSyncCounts) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        CountItem("新增", counts.added)
        CountItem("重复", counts.duplicate)
        CountItem("未匹配", counts.unmatched)
        CountItem("存在歧义", counts.ambiguous)
    }
}

@Composable
private fun CountItem(label: String, value: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value.toString(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PurposeDialog(
    permissionGranted: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
        title = { Text("开启通话记录同步？") },
        text = {
            Text(
                "家人侠只会读取本机通话记录中的号码、时间、时长和呼入/呼出类型，" +
                    "在本机匹配家人档案并生成联系记录预览，由你确认后写入。\n\n" +
                    "不会读取短信、聊天内容或录音，不会上传任何数据。" +
                    "你可以随时关闭；拒绝权限时功能保持关闭，仍可在人物详情页手动记录联系。"
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(if (permissionGranted) "同意并开启" else "同意并请求权限")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

private fun formatSyncTime(millis: Long?): String =
    if (millis == null) "尚未同步"
    else formatDateTime(millis)

private fun formatDateTime(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("M月d日 HH:mm"))

private fun formatDuration(seconds: Long): String {
    val s = seconds.coerceAtLeast(0)
    val m = s / 60
    val r = s % 60
    return if (m > 0) m.toString() + " 分 " + r + " 秒" else r.toString() + " 秒"
}
