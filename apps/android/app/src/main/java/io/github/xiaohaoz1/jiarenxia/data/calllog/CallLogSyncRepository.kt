package io.github.xiaohaoz1.jiarenxia.data.calllog

import android.content.Context
import androidx.room.withTransaction
import androidx.work.BackoffPolicy
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.xiaohaoz1.jiarenxia.BuildConfig
import io.github.xiaohaoz1.jiarenxia.data.IdGenerator
import io.github.xiaohaoz1.jiarenxia.data.TimeSource
import io.github.xiaohaoz1.jiarenxia.data.db.AppDatabase
import io.github.xiaohaoz1.jiarenxia.data.db.CallLogSyncEventEntity
import io.github.xiaohaoz1.jiarenxia.data.db.CallLogSyncStateEntity
import io.github.xiaohaoz1.jiarenxia.data.db.ContactLogEntity
import io.github.xiaohaoz1.jiarenxia.domain.calllog.CallLogEventId
import io.github.xiaohaoz1.jiarenxia.domain.calllog.CallLogSyncPlanner
import io.github.xiaohaoz1.jiarenxia.domain.calllog.CallLogSyncPreview
import io.github.xiaohaoz1.jiarenxia.domain.calllog.FamilyPhone
import io.github.xiaohaoz1.jiarenxia.domain.calllog.SystemCallRecord
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/** 预览生成结果。 */
sealed interface CallLogPreviewOutcome {
    data class Ready(val preview: CallLogSyncPreview) : CallLogPreviewOutcome
    data object PermissionMissing : CallLogPreviewOutcome
    data class Failed(val message: String) : CallLogPreviewOutcome
}

/** 确认导入结果（实际写入后的计数）。 */
data class CallLogApplyOutcome(
    val imported: Int,
    val duplicate: Int,
    val unmatched: Int,
    val ambiguous: Int,
    val ignored: Int,
    val syncedAt: Long
)

/** 自动同步结果（不承诺实时；失败可重试）。 */
sealed interface CallLogAutoSyncOutcome {
    data object Disabled : CallLogAutoSyncOutcome
    data object PermissionMissing : CallLogAutoSyncOutcome
    data object NotConfirmed : CallLogAutoSyncOutcome
    data class Synced(val outcome: CallLogApplyOutcome) : CallLogAutoSyncOutcome
    data class Failed(val message: String) : CallLogAutoSyncOutcome
}

/** 通话记录同步服务接口（原型；不提供任何网络能力）。 */
interface CallLogSyncRepository {
    suspend fun hasPermission(): Boolean
    suspend fun preview(rangeDays: Int, nowMillis: Long = System.currentTimeMillis()): CallLogPreviewOutcome
    suspend fun applyPreview(preview: CallLogSyncPreview): CallLogApplyOutcome
    suspend fun autoSync(): CallLogAutoSyncOutcome
}

/**
 * 通话记录同步本地仓库：所有识别/匹配在本机完成，事务写入 contact_logs
 * 与 call_log_sync_events。不保存未匹配号码、不保存原始系统通话记录、
 * 不写任何号码日志；不读取短信/聊天/录音。
 */
@Singleton
class CallLogSyncRepositoryImpl @Inject constructor(
    private val db: AppDatabase,
    private val ids: IdGenerator,
    private val clock: TimeSource,
    private val source: CallLogSource,
    private val store: CallLogSyncStore
) : CallLogSyncRepository {

    override suspend fun hasPermission(): Boolean = source.hasPermission()

    override suspend fun preview(
        rangeDays: Int,
        nowMillis: Long
    ): CallLogPreviewOutcome {
        if (!source.hasPermission()) return CallLogPreviewOutcome.PermissionMissing
        val range = CallLogSyncStore.normalizeRange(rangeDays)
        val records: List<SystemCallRecord> = try {
            source.readSince(nowMillis - range * CallLogSyncPlanner.DAY_MILLIS)
        } catch (_: SecurityException) {
            return CallLogPreviewOutcome.PermissionMissing
        }
        val snapshot = db.withTransaction {
            val people = db.personDao().getAll().associate { it.id to it.name }
            val phones = db.phoneNumberDao().getAll().map { p ->
                FamilyPhone(p.personId, people[p.personId] ?: "", p.number)
            }
            val logs = db.contactLogDao().getAll().map { e ->
                io.github.xiaohaoz1.jiarenxia.core.model.ContactLog(
                    id = e.id, personId = e.personId, atMillis = e.atMillis,
                    method = runCatching {
                        io.github.xiaohaoz1.jiarenxia.core.model
                            .ContactMethod.valueOf(e.method)
                    }.getOrDefault(io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod.OTHER),
                    note = e.note
                )
            }
            val events = db.callLogSyncEventDao().getAll().mapTo(HashSet()) { it.eventKey }
            val salt = getOrCreateSaltLocked()
            PreviewSnapshot(phones, logs, events, salt)
        }
        val preview = CallLogSyncPlanner.plan(
            records = records,
            familyPhones = snapshot.phones,
            existingLogs = snapshot.logs,
            knownEventKeys = snapshot.eventKeys,
            salt = snapshot.salt,
            nowMillis = nowMillis,
            rangeDays = range
        )
        return CallLogPreviewOutcome.Ready(preview)
    }

    override suspend fun applyPreview(preview: CallLogSyncPreview): CallLogApplyOutcome {
        if (!source.hasPermission()) {
            throw SecurityException("READ_CALL_LOG 未授权")
        }
        val now = clock.now()
        val applied = db.withTransaction {
            val freshLogs = db.contactLogDao().getAll().map { e ->
                io.github.xiaohaoz1.jiarenxia.core.model.ContactLog(
                    id = e.id, personId = e.personId, atMillis = e.atMillis,
                    method = runCatching {
                        io.github.xiaohaoz1.jiarenxia.core.model
                            .ContactMethod.valueOf(e.method)
                    }.getOrDefault(io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod.OTHER),
                    note = e.note
                )
            }
            val existingEventKeys = db.callLogSyncEventDao().getAll()
                .mapTo(HashSet()) { it.eventKey }
            val reservedLogIds = preview.duplicateLinks.mapTo(HashSet()) { it.logId }

            // 预览后可能出现新的手动/通知记录：事务内再次一对一判重
            val fresh = CallLogSyncPlanner.recheckAgainstFreshLogs(
                events = preview.newEvents,
                freshLogs = freshLogs,
                reservedLogIds = reservedLogIds
            )
            var imported = 0
            var extraDuplicates = 0
            var skipped = 0

            // 预览已识别的重复（已有手动/通知/旧同步记录）落判重标记，防止删除旧记录后复现
            val duplicateLinks = preview.duplicateLinks + fresh.duplicateLinks
            duplicateLinks.forEach { link ->
                if (link.eventKey !in existingEventKeys) {
                    val r = db.callLogSyncEventDao().insertIgnore(
                        CallLogSyncEventEntity(
                            eventKey = link.eventKey,
                            personId = link.personId,
                            status = STATUS_SKIPPED_DUPLICATE,
                            logId = link.logId,
                            atMillis = link.atMillis,
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                    if (r != -1L) existingEventKeys += link.eventKey
                }
            }
            extraDuplicates += fresh.duplicateLinks.size

            fresh.toInsert.forEach { event ->
                if (event.eventKey in existingEventKeys) {
                    extraDuplicates++
                    return@forEach
                }
                if (db.personDao().getById(event.personId) == null) {
                    skipped++
                    return@forEach
                }
                val logId = ids.newId()
                val existingLog = db.contactLogDao().getBySourceEventId(event.eventKey)
                if (existingLog != null) {
                    extraDuplicates++
                    db.callLogSyncEventDao().insertIgnore(
                        CallLogSyncEventEntity(
                            eventKey = event.eventKey,
                            personId = event.personId,
                            status = STATUS_SKIPPED_DUPLICATE,
                            logId = existingLog.id,
                            atMillis = event.atMillis,
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                    existingEventKeys += event.eventKey
                    return@forEach
                }
                db.contactLogDao().insert(
                    ContactLogEntity(
                        id = logId,
                        personId = event.personId,
                        atMillis = event.atMillis,
                        method = io.github.xiaohaoz1.jiarenxia.core.model
                            .ContactMethod.CALL.name,
                        note = null,
                        createdAt = now,
                        source = io.github.xiaohaoz1.jiarenxia.core.model
                            .ContactLogSource.CALL_LOG_SYNC.name,
                        sourceEventId = event.eventKey
                    )
                )
                db.callLogSyncEventDao().insertIgnore(
                    CallLogSyncEventEntity(
                        eventKey = event.eventKey,
                        personId = event.personId,
                        status = STATUS_IMPORTED,
                        logId = logId,
                        atMillis = event.atMillis,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                existingEventKeys += event.eventKey
                imported++
            }
            // 保留 180 天（最大同步范围 90 天）：只清理过期事件元数据
            db.callLogSyncEventDao().deleteOlderThan(now - RETENTION_MILLIS)
            AppliedCounts(
                imported = imported,
                duplicate = preview.duplicateCount + extraDuplicates,
                unmatched = preview.unmatchedCount,
                ambiguous = preview.ambiguousCount,
                ignored = preview.ignoredCount + skipped
            )
        }
        val outcome = CallLogApplyOutcome(
            imported = applied.imported,
            duplicate = applied.duplicate,
            unmatched = applied.unmatched,
            ambiguous = applied.ambiguous,
            ignored = applied.ignored,
            syncedAt = now
        )
        store.recordSyncResult(
            now,
            CallLogSyncCounts(
                added = outcome.imported,
                duplicate = outcome.duplicate,
                unmatched = outcome.unmatched,
                ambiguous = outcome.ambiguous,
                ignored = outcome.ignored
            )
        )
        return outcome
    }

    override suspend fun autoSync(): CallLogAutoSyncOutcome {
        if (!store.enabled.first()) return CallLogAutoSyncOutcome.Disabled
        if (!store.autoSync.first()) return CallLogAutoSyncOutcome.Disabled
        if (!source.hasPermission()) return CallLogAutoSyncOutcome.PermissionMissing
        if (!store.firstSyncConfirmed.first()) return CallLogAutoSyncOutcome.NotConfirmed
        val range = store.rangeDays.first()
        return when (val p = preview(range, clock.now())) {
            is CallLogPreviewOutcome.PermissionMissing ->
                CallLogAutoSyncOutcome.PermissionMissing
            is CallLogPreviewOutcome.Failed ->
                CallLogAutoSyncOutcome.Failed(p.message)
            is CallLogPreviewOutcome.Ready -> try {
                CallLogAutoSyncOutcome.Synced(applyPreview(p.preview))
            } catch (_: SecurityException) {
                CallLogAutoSyncOutcome.PermissionMissing
            } catch (e: Exception) {
                CallLogAutoSyncOutcome.Failed("同步失败，稍后重试")
            }
        }
    }

    private suspend fun getOrCreateSaltLocked(): ByteArray {
        val existing = db.callLogSyncStateDao().get()
        if (existing != null) {
            CallLogEventId.decodeSalt(existing.salt)?.takeIf { it.isNotEmpty() }?.let {
                return it
            }
        }
        val salt = CallLogEventId.newSalt()
        db.callLogSyncStateDao().upsert(
            CallLogSyncStateEntity(
                id = 1,
                salt = CallLogEventId.encodeSalt(salt),
                updatedAt = clock.now()
            )
        )
        return salt
    }

    private data class PreviewSnapshot(
        val phones: List<FamilyPhone>,
        val logs: List<io.github.xiaohaoz1.jiarenxia.core.model.ContactLog>,
        val eventKeys: Set<String>,
        val salt: ByteArray
    )

    private data class AppliedCounts(
        val imported: Int,
        val duplicate: Int,
        val unmatched: Int,
        val ambiguous: Int,
        val ignored: Int
    )

    companion object {
        const val STATUS_IMPORTED = "IMPORTED"
        const val STATUS_USER_DELETED = "USER_DELETED"
        const val STATUS_SKIPPED_DUPLICATE = "SKIPPED_DUPLICATE"
        const val RETENTION_MILLIS = 180L * CallLogSyncPlanner.DAY_MILLIS
    }
}

/** WorkManager 自动同步调度（约 6 小时一次，允许系统延迟；不承诺实时）。 */
@Singleton
class CallLogSyncScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: CallLogSyncStore,
    private val source: CallLogSource
) {
    suspend fun reconcile() {
        if (!BuildConfig.CALL_LOG_SYNC_PROTOTYPE) return
        val enabled = store.enabled.first()
        val auto = store.autoSync.first()
        val confirmed = store.firstSyncConfirmed.first()
        if (enabled && auto && confirmed && source.hasPermission()) {
            val request = PeriodicWorkRequestBuilder<CallLogSyncWorker>(
                6, java.util.concurrent.TimeUnit.HOURS,
                1, java.util.concurrent.TimeUnit.HOURS
            )
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL, 30,
                    java.util.concurrent.TimeUnit.SECONDS
                )
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request
            )
        } else {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }

    fun cancel() {
        if (!BuildConfig.CALL_LOG_SYNC_PROTOTYPE) return
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }

    companion object {
        const val WORK_NAME = "calllog-sync-prototype-periodic"
    }
}
