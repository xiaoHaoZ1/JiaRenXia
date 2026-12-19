package io.github.xiaohaoz1.jiarenxia.ui.backup

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import io.github.xiaohaoz1.jiarenxia.data.backup.BackupManager
import io.github.xiaohaoz1.jiarenxia.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 备份导出流程的界面状态机（密码不落盘，只在对话框与内存变量中流转）。 */
sealed interface BackupExportStep {
    data object Idle : BackupExportStep
    /** 导出：设置密码对话框（两次输入）。 */
    data object SetPassword : BackupExportStep
    /** 导出：等待用户选保存位置（由界面发起 CreateDocument）。 */
    data object PickExportTarget : BackupExportStep
    /** 耗时操作进行中（加密写盘）。 */
    data class Working(val label: String) : BackupExportStep
    /** 导出成功：展示系统实际保存的文件名与换机提醒，关闭后复位。 */
    data class Saved(val persons: Int, val fileName: String?) : BackupExportStep
}

/**
 * “备份到文件”共用流程：我的页与关系图共用。
 * 设密码 → 界面发起系统保存对话框（CreateDocument）→ 加密写出；
 * 成功后把时刻写入 SettingsRepository.lastBackupAt（“上次备份”副标题的数据源）。
 * 密码只短暂持有于内存，用完即以 NUL 清空。
 */
class BackupExportFlow(
    private val scope: CoroutineScope,
    private val backup: BackupManager,
    private val settings: SettingsRepository,
    private val onMessage: (String) -> Unit
) {
    private val _step = MutableStateFlow<BackupExportStep>(BackupExportStep.Idle)
    val step: StateFlow<BackupExportStep> = _step

    /** 仅在提交后短暂持有的导出密码；用完即清空。 */
    private var pendingPassword: CharArray? = null

    fun start() { _step.value = BackupExportStep.SetPassword }

    /**
     * 密码校验通过 → 界面接着发起 CreateDocument。
     * 对话框提交后会清空它持有的数组，这里必须复制一份再保存。
     */
    fun submitPassword(pw: CharArray) {
        pendingPassword = pw.copyOf()
        _step.value = BackupExportStep.PickExportTarget
    }

    /** 系统保存对话框返回：uri 为 null 即用户取消，清空暂存密码并复位。 */
    fun onTarget(uri: Uri?, context: Context) {
        val pw = pendingPassword ?: run {
            _step.value = BackupExportStep.Idle; return
        }
        if (uri == null) { clearPending(); _step.value = BackupExportStep.Idle; return }
        _step.value = BackupExportStep.Working("正在加密备份…")
        scope.launch {
            var saved: BackupExportStep.Saved? = null
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    val summary = backup.export(out, pw)
                    // 文件已写出：时间戳写不进只影响“上次备份”副标题，不算导出失败
                    runCatching {
                        settings.setLastBackupAt(System.currentTimeMillis())
                    }
                    // 保存对话框允许改文件名：显示系统实际落盘的名字，而不是默认名
                    val savedName = withContext(Dispatchers.IO) {
                        backupDisplayName(context, uri)
                    }
                    saved = BackupExportStep.Saved(summary.persons, savedName)
                } ?: run { onMessage("备份失败，请重试") }
            } catch (e: Exception) {
                onMessage("备份失败，请重试")
            } finally {
                clearPending()
                _step.value = saved ?: BackupExportStep.Idle
            }
        }
    }

    fun dismiss() { clearPending(); _step.value = BackupExportStep.Idle }

    private fun clearPending() {
        pendingPassword?.fill(' '); pendingPassword = null
    }
}

/**
 * 导出成功对话框正文：带系统实际保存的文件名（能取到才显示），
 * 提醒用户把备份文件留一份到另一台设备。
 * 长文件名/提醒用对话框完整展示（Android 12+ 的 Toast 只显示两行，会截断）。
 */
internal fun backupSavedMessage(persons: Int, fileName: String?): String {
    val lines = mutableListOf("已备份 $persons 位家人。")
    fileName?.takeIf { it.isNotBlank() }?.let { lines += "文件名：$it" }
    lines += "请把备份文件留一份到另一台设备，换机时用它恢复。"
    return lines.joinToString("\n")
}

/**
 * 取系统保存对话框实际落盘的文件名：优先查 SAF 的 DISPLAY_NAME
 * （用户可能在保存时改名），查询不可用时退回 Uri 路径末段。
 */
internal fun backupDisplayName(context: Context, uri: Uri): String? {
    var queried: String? = null
    runCatching {
        context.contentResolver.query(
            uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) {
                    queried = cursor.getString(index)?.trim()?.takeIf { it.isNotEmpty() }
                }
            }
        }
    }
    queried?.let { return it }
    val segment = uri.lastPathSegment?.trim()?.trimEnd('/', '\\')?.takeIf { it.isNotEmpty() }
        ?: return null
    return segment.substringAfterLast('/').substringAfterLast('\\')
        .substringAfterLast(':').ifBlank { segment }
}
