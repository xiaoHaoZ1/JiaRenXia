package io.github.xiaohaoz1.jiarenxia.ui.backup

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.xiaohaoz1.jiarenxia.data.backup.BackupSummary
import io.github.xiaohaoz1.jiarenxia.ui.common.AppDialogFontScale
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.DialogTitle
import io.github.xiaohaoz1.jiarenxia.ui.restore.PasswordDialog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 「检查备份文件」对话框：输入密码 / 检查中 / 通过摘要 / 共享文件提示 / 失败提示。
 * 检查流程只展示结果，没有执行恢复的按钮，也不改动当前资料。
 */
@Composable
fun BackupCheckDialogs(
    step: BackupCheckStep,
    onSubmitPassword: (CharArray) -> Unit,
    onDismiss: () -> Unit
) {
    when (step) {
        BackupCheckStep.Idle -> {}
        BackupCheckStep.AskPassword -> PasswordDialog(
            title = "输入备份密码",
            onSubmit = onSubmitPassword,
            onDismiss = onDismiss
        )
        is BackupCheckStep.Working -> AlertDialog(
            onDismissRequest = {},
            text = {
                AppDialogFontScale {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(24.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(step.label)
                    }
                }
            },
            confirmButton = {}
        )
        is BackupCheckStep.Passed -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { AppDialogFontScale { DialogTitle("备份文件可用") } },
            text = {
                AppDialogFontScale { BackupCheckPassedBody(step.summary) }
            },
            confirmButton = {
                AppDialogFontScale {
                    TextButton(onClick = onDismiss) { Text("知道了") }
                }
            }
        )
        is BackupCheckStep.SharedFile -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { AppDialogFontScale { DialogTitle("这是家人共享文件") } },
            text = {
                AppDialogFontScale { BackupCheckSharedBody(step.summary) }
            },
            confirmButton = {
                AppDialogFontScale {
                    TextButton(onClick = onDismiss) { Text("知道了") }
                }
            }
        )
        is BackupCheckStep.Failed -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { AppDialogFontScale { DialogTitle("无法检查这个文件") } },
            text = {
                AppDialogFontScale {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Text(step.message)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "当前资料没有被修改。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                AppDialogFontScale {
                    TextButton(onClick = onDismiss) { Text("知道了") }
                }
            }
        )
    }
}

/** 检查通过正文：备份日期、可恢复人数与内容摘要，并明确未改动当前资料。 */
@Composable
fun BackupCheckPassedBody(summary: BackupSummary) {
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Text(backupCheckSummaryText(summary))
    }
}

/** 共享文件提示正文：说明不是个人备份、去哪里导入，并确认未改动当前资料。 */
@Composable
fun BackupCheckSharedBody(summary: BackupSummary) {
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Text(backupCheckSharedText(summary))
    }
}

/** 备份日期格式（本地时区，与恢复确认页一致）。 */
internal fun formatBackupDate(millis: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(Date(millis))

/** 检查通过文案：包含备份日期、可恢复人数等摘要与「当前资料没有被修改」。 */
internal fun backupCheckSummaryText(summary: BackupSummary): String {
    val date = summary.createdAt?.let { formatBackupDate(it) } ?: "未知"
    val self = summary.selfName?.let { "\n备份里的“我”：$it" } ?: ""
    return "备份日期：$date\n" +
        "可恢复 ${summary.persons} 位家人，包含 " +
        "${summary.relationships} 条关系、" +
        "${summary.birthdays} 个生日、" +
        "${summary.anniversaries} 个纪念日、" +
        "${summary.tasks} 个事项。$self\n" +
        "当前资料没有被修改。这次只检查密码和文件内容，不会执行恢复。"
}

/** 共享文件提示文案：不把它当备份恢复，引导到共享与连接导入。 */
internal fun backupCheckSharedText(summary: BackupSummary): String =
    "这个文件用于分享给家人，不是自己的个人备份；不能当作备份来恢复。" +
        "\n包含 ${summary.persons} 位家人、${summary.relationships} 条关系。" +
        "\n如需导入，请到 家庭页 → 共享与连接。" +
        "\n当前资料没有被修改。"
