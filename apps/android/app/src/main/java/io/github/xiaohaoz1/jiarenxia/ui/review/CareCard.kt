package io.github.xiaohaoz1.jiarenxia.ui.review

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.xiaohaoz1.jiarenxia.domain.CareSuggestion
import io.github.xiaohaoz1.jiarenxia.ui.common.AppDialogFontScale
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.DialogTitle
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.JrxCard

/**
 * 主动关怀建议卡（轻量风格）。
 * 操作：打电话（有有效号码时）、记一次、看近况、暂不提醒。
 * 「暂不提醒」只针对当前人物，提供今天略过 / 7天后 / 30天后 / 不再提醒这位家人。
 */
@Composable
internal fun CareCard(
    suggestion: CareSuggestion,
    onDial: (() -> Unit)?,
    onLog: () -> Unit,
    onRecent: () -> Unit,
    onSkip: () -> Unit = {},
    onDeferDays: (Int) -> Unit = { onSkip() },
    onStopForPerson: () -> Unit = {}
) {
    var deferOpen by remember { mutableStateOf(false) }
    JrxCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            "主动关怀",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(6.dp))
        Text("和${suggestion.name}聊聊近况？", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(4.dp))
        Text(
            "上次联系是 ${suggestion.gap} 天前，平时你们大约每 ${suggestion.usual} 天联系一次。",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium
        )
        androidx.compose.foundation.layout.FlowRow {
            if (onDial != null) {
                TextButton(onClick = onDial) { Text("打电话") }
            }
            TextButton(onClick = onLog) { Text("记一次") }
            TextButton(onClick = onRecent) { Text("看近况") }
            TextButton(onClick = { deferOpen = true }) { Text("暂不提醒") }
        }
    }

    if (deferOpen) {
        CareDeferDialog(
            personName = suggestion.name,
            onSkipToday = {
                deferOpen = false
                onSkip()
            },
            onDefer7 = {
                deferOpen = false
                onDeferDays(7)
            },
            onDefer30 = {
                deferOpen = false
                onDeferDays(30)
            },
            onStopForPerson = {
                deferOpen = false
                onStopForPerson()
            },
            onDismiss = { deferOpen = false }
        )
    }
}

@Composable
private fun CareDeferDialog(
    personName: String,
    onSkipToday: () -> Unit,
    onDefer7: () -> Unit,
    onDefer30: () -> Unit,
    onStopForPerson: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            AppDialogFontScale {
                Column {
                    DialogTitle("暂不提醒")
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "只对${personName}生效，不影响其他家人和定期联系提醒。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            AppDialogFontScale {
                CareDeferOptionsBody(
                    onSkipToday = onSkipToday,
                    onDefer7 = onDefer7,
                    onDefer30 = onDefer30,
                    onStopForPerson = onStopForPerson
                )
            }
        },
        confirmButton = {
            AppDialogFontScale {
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        }
    )
}

/** 逐人暂缓选项正文（同时供截图测试直接渲染同款卡片）。 */
@Composable
internal fun CareDeferOptionsBody(
    onSkipToday: () -> Unit,
    onDefer7: () -> Unit,
    onDefer30: () -> Unit,
    onStopForPerson: () -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        DeferOption("今天略过", "今天不再显示这位家人的建议", onSkipToday)
        DeferOption("7天后再提醒", "7 天后如果仍符合条件再提示", onDefer7)
        DeferOption("30天后再提醒", "30 天后再根据联系习惯提示", onDefer30)
        DeferOption("不再提醒这位家人", "不进入主动关怀和催联建议，统计照常保留", onStopForPerson)
    }
}

@Composable
private fun DeferOption(title: String, subtitle: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp)
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** 截图预览用同款卡片（不依赖 AlertDialog 窗口）。 */
@Composable
internal fun CareDeferOptionsCard(
    onSkipToday: () -> Unit = {},
    onDefer7: () -> Unit = {},
    onDefer30: () -> Unit = {},
    onStopForPerson: () -> Unit = {}
) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp
    ) {
        AppDialogFontScale {
            Column(Modifier.padding(24.dp)) {
                DialogTitle("暂不提醒")
                Spacer(Modifier.height(4.dp))
                Text(
                    "只对这位家人生效，不影响其他家人和定期联系提醒。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                CareDeferOptionsBody(
                    onSkipToday = onSkipToday,
                    onDefer7 = onDefer7,
                    onDefer30 = onDefer30,
                    onStopForPerson = onStopForPerson
                )
                Row(Modifier.fillMaxWidth()) {
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = {}) { Text("取消") }
                }
            }
        }
    }
}
