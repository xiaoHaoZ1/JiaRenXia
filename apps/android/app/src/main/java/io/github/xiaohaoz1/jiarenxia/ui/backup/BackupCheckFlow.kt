package io.github.xiaohaoz1.jiarenxia.ui.backup

import android.content.Context
import android.net.Uri
import io.github.xiaohaoz1.jiarenxia.data.backup.BackupException
import io.github.xiaohaoz1.jiarenxia.data.backup.BackupManager
import io.github.xiaohaoz1.jiarenxia.data.backup.BackupSummary
import io.github.xiaohaoz1.jiarenxia.data.backup.RestorePlan
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 「检查备份文件」的界面状态机；只做 inspect，没有任何恢复入口。 */
sealed interface BackupCheckStep {
    data object Idle : BackupCheckStep
    /** 已选好文件，等待输入备份密码。 */
    data object AskPassword : BackupCheckStep
    /** 解密与校验中。 */
    data class Working(val label: String) : BackupCheckStep
    /** 个人备份检查通过：展示备份日期与可恢复内容。 */
    data class Passed(val summary: BackupSummary) : BackupCheckStep
    /** 选到家人共享文件：提示用途，引导去共享导入。 */
    data class SharedFile(val summary: BackupSummary) : BackupCheckStep
    /** 密码错误、文件损坏、无法识别或读取失败。 */
    data class Failed(val message: String) : BackupCheckStep
}

/**
 * 检查备份文件流程：选文件 → 输入密码 → 复用 [BackupManager.inspect]
 * 解密并全量校验，只回报摘要，不写入数据库与设置。
 * 密码只短暂持有于内存，读完即以 NUL 清空。
 */
class BackupCheckFlow(
    private val scope: CoroutineScope,
    private val backup: BackupManager
) {
    private val _step = MutableStateFlow<BackupCheckStep>(BackupCheckStep.Idle)
    val step: StateFlow<BackupCheckStep> = _step

    private var pendingUri: Uri? = null
    private var pendingPassword: CharArray? = null

    /** 文件选择器返回；uri 为 null 表示用户取消，静默留在原地。 */
    fun onSource(uri: Uri?) {
        if (uri == null) return
        clearPending()
        pendingUri = uri
        _step.value = BackupCheckStep.AskPassword
    }

    /** 提交密码；调用方的数组由对话框清空，这里先复制一份。 */
    fun submitPassword(pw: CharArray, context: Context) {
        val uri = pendingUri ?: run {
            _step.value = BackupCheckStep.Idle; return
        }
        if (_step.value != BackupCheckStep.AskPassword) return
        val pwCopy = pw.copyOf()
        pendingPassword = pwCopy
        _step.value = BackupCheckStep.Working("正在检查备份…")
        scope.launch {
            try {
                // 打开文件、读取字节与校验全部放在 IO 线程，避免主线程做磁盘/内容读取
                val outcome = withContext(Dispatchers.IO) {
                    inspectOnIo(context, uri, pwCopy)
                }
                _step.value = when (outcome) {
                    CheckOutcome.ReadFailed ->
                        BackupCheckStep.Failed("无法读取备份文件")
                    is CheckOutcome.Rejected ->
                        BackupCheckStep.Failed(outcome.message)
                    is CheckOutcome.Validated -> when (outcome.plan.purpose) {
                        "backup" -> BackupCheckStep.Passed(outcome.plan.summary)
                        "share" -> BackupCheckStep.SharedFile(outcome.plan.summary)
                        else -> BackupCheckStep.Failed(UNRECOGNIZED_CHECK_MESSAGE)
                    }
                }
            } finally {
                clearPending()
            }
        }
    }

    /**
     * 在 IO 线程打开输入流并交给 [BackupManager.inspect]。
     * 读取失败（打不开、读异常）与校验失败（密码错误、内容无效）分开返回，
     * 后者仍沿用 inspect 的现有备份格式与校验逻辑。
     */
    private suspend fun inspectOnIo(
        context: Context,
        uri: Uri,
        password: CharArray
    ): CheckOutcome = try {
        val input = context.contentResolver.openInputStream(uri)
        if (input == null) {
            CheckOutcome.ReadFailed
        } else {
            input.use {
                backup.inspect(it, password).fold(
                    onSuccess = { plan -> CheckOutcome.Validated(plan) },
                    onFailure = { e ->
                        CheckOutcome.Rejected(
                            (e as? BackupException)?.error?.message
                                ?: "备份文件内容无效"
                        )
                    }
                )
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        CheckOutcome.ReadFailed
    }

    /** 关闭密码/结果/错误对话框（含取消输入密码），清空暂存并复位。 */
    fun dismiss() {
        clearPending()
        _step.value = BackupCheckStep.Idle
    }

    private fun clearPending() {
        pendingPassword?.fill('\u0000')
        pendingPassword = null
        pendingUri = null
    }

    private companion object {
        const val UNRECOGNIZED_CHECK_MESSAGE =
            "无法识别这个文件，请确认是家人侠的备份或共享文件"
    }
}

/** 检查结果：读取失败 / 校验未通过 / 校验通过（仅携带内存中的 plan）。 */
private sealed interface CheckOutcome {
    data object ReadFailed : CheckOutcome
    data class Rejected(val message: String) : CheckOutcome
    data class Validated(val plan: RestorePlan) : CheckOutcome
}
