package io.github.xiaohaoz1.jiarenxia.data.calllog

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import io.github.xiaohaoz1.jiarenxia.BuildConfig

/**
 * 原型自动同步 Worker：WorkManager 跨进程重启/设备重启保持；省电策略下可能延迟。
 * 权限被撤回或功能关闭时直接成功退出（不崩溃、不请求权限）；
 * 其他异常按 WorkManager 指数退避重试。不输出任何号码/通话内容日志。
 */
@HiltWorker
class CallLogSyncWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted params: WorkerParameters,
    private val repository: CallLogSyncRepository
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        if (!BuildConfig.CALL_LOG_SYNC_PROTOTYPE) return Result.success()
        return try {
            when (repository.autoSync()) {
                is CallLogAutoSyncOutcome.Failed -> Result.retry()
                else -> Result.success()
            }
        } catch (_: SecurityException) {
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
