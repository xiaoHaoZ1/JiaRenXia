package io.github.xiaohaoz1.jiarenxia.data

import android.database.sqlite.SQLiteConstraintException
import androidx.room.withTransaction
import io.github.xiaohaoz1.jiarenxia.core.model.CALL_MATCH_WINDOW_MILLIS
import io.github.xiaohaoz1.jiarenxia.core.model.ContactLog
import io.github.xiaohaoz1.jiarenxia.core.model.ContactLogSource
import io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod
import io.github.xiaohaoz1.jiarenxia.data.db.AppDatabase
import io.github.xiaohaoz1.jiarenxia.data.db.ContactLogEntity
import io.github.xiaohaoz1.jiarenxia.data.db.ContactPlanEntity
import io.github.xiaohaoz1.jiarenxia.data.db.CallLogSyncEventEntity
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** 联系周期可选值（天）：每周/每两周/每月/每两个月/每季度。 */
object ContactIntervals {
    const val WEEK = 7
    const val TWO_WEEKS = 14
    const val MONTH = 30
    const val TWO_MONTHS = 60
    const val QUARTER = 90
    val ALL = listOf(WEEK, TWO_WEEKS, MONTH, TWO_MONTHS, QUARTER)

    fun label(days: Int): String = when (days) {
        WEEK -> "每周"
        TWO_WEEKS -> "每两周"
        MONTH -> "每月"
        TWO_MONTHS -> "每两个月"
        QUARTER -> "每季度"
        else -> "每 " + days + " 天"
    }
}

/** 联系周期计划（含创建时间，提醒调度用）。 */
data class ContactPlan(
    val personId: String,
    val intervalDays: Int,
    val createdAt: Long
)

/** 联系计划与记录（FAMILY_AFFAIRS 联系提醒，永久免费）。 */
interface ContactRepository {
    fun observePlans(): Flow<Map<String, Int>>
    fun observePlanList(): Flow<List<ContactPlan>>
    fun observeLogs(personId: String): Flow<List<ContactLog>>
    fun observeAllLogs(): Flow<List<ContactLog>>
    suspend fun getPlans(): Map<String, Int>
    suspend fun getPlanList(): List<ContactPlan>
    suspend fun getLogs(): List<ContactLog>
    /** 设定联系周期（天）；null 关闭。 */
    suspend fun setPlan(personId: String, intervalDays: Int?)
    /** 记一次联系；[source] 标识来源。 */
    suspend fun logContact(
        personId: String,
        method: ContactMethod,
        note: String?,
        atMillis: Long,
        source: ContactLogSource = ContactLogSource.LOCAL
    ): FamilyResult<Unit>

    /**
     * 仅当同一人附近时间窗内没有电话联系时才记电话；
     * 供通知确认/并发去重使用（真实实现用单事务保证幂等）。
     * @return true 新插入，false 已存在同一次电话或人物不存在
     */
    suspend fun logCallIfAbsent(
        personId: String,
        atMillis: Long,
        source: ContactLogSource = ContactLogSource.POST_CALL
    ): FamilyResult<Boolean> {
        val near = getLogs().any {
            it.personId == personId && it.method == ContactMethod.CALL &&
                abs(it.atMillis - atMillis) <= CALL_MATCH_WINDOW_MILLIS
        }
        if (near) return FamilyResult.Success(false)
        return when (val r = logContact(personId, ContactMethod.CALL, null, atMillis, source)) {
            is FamilyResult.Success -> FamilyResult.Success(true)
            is FamilyResult.Failure -> r
        }
    }

    suspend fun deleteLog(id: String)
    /** 计划创建时间（从未联系时起算）。 */
    suspend fun getPlanCreatedAt(personId: String): Long?
}

@Singleton
class ContactRepositoryImpl @Inject constructor(
    private val db: AppDatabase,
    private val ids: IdGenerator,
    private val clock: TimeSource
) : ContactRepository {

    private val logDao get() = db.contactLogDao()
    private val planDao get() = db.contactPlanDao()

    override fun observePlans(): Flow<Map<String, Int>> =
        planDao.observeAll().map {
            it.associate { p -> p.personId to p.intervalDays }
        }

    override fun observePlanList(): Flow<List<ContactPlan>> =
        planDao.observeAll().map { l ->
            l.map { ContactPlan(it.personId, it.intervalDays, it.createdAt) }
        }

    override fun observeLogs(personId: String): Flow<List<ContactLog>> =
        logDao.observeForPerson(personId).map { l -> l.map { it.toModel() } }

    override fun observeAllLogs(): Flow<List<ContactLog>> =
        logDao.observeAll().map { l -> l.map { it.toModel() } }

    override suspend fun getPlans(): Map<String, Int> =
        planDao.getAll().associate { it.personId to it.intervalDays }

    override suspend fun getPlanList(): List<ContactPlan> =
        planDao.getAll().map { ContactPlan(it.personId, it.intervalDays, it.createdAt) }

    override suspend fun getLogs(): List<ContactLog> =
        logDao.getAll().map { it.toModel() }

    override suspend fun setPlan(personId: String, intervalDays: Int?) {
        val now = clock.now()
        // 读取旧 createdAt 与写回同事务，避免与并发删除/重设交错
        db.withTransaction {
            if (intervalDays == null) {
                planDao.delete(personId)
            } else {
                // 保留原 createdAt（重设周期不重置起算语义里的“从未联系”基准）
                val created = planDao.get(personId)?.createdAt ?: now
                planDao.upsert(
                    ContactPlanEntity(personId, intervalDays, created, now))
            }
        }
    }

    override suspend fun logContact(
        personId: String,
        method: ContactMethod,
        note: String?,
        atMillis: Long,
        source: ContactLogSource
    ): FamilyResult<Unit> {
        // 人物存在性校验与插入同事务；并发删人报明确错误而非外键异常逃逸
        return try {
            db.withTransaction {
                if (db.personDao().getById(personId) == null) {
                    return@withTransaction FamilyResult.Failure(FamilyError.PersonNotFound)
                }
                // 已有同步导入的同一通电话（系统时间与拨号时刻相差数秒）不再由手动/通知重复记；
                // 普通两次相隔数秒的真实呼叫（本地记录之间）不在此合并。
                if (method == ContactMethod.CALL &&
                    source != ContactLogSource.CALL_LOG_SYNC &&
                    hasNearbySyncedCallLocked(personId, atMillis)
                ) {
                    return@withTransaction FamilyResult.Success(Unit)
                }
                logDao.insert(
                    ContactLogEntity(
                        id = ids.newId(), personId = personId,
                        atMillis = atMillis, method = method.name,
                        note = note?.trim()?.takeIf { it.isNotBlank() }
                            ?.take(100),
                        createdAt = clock.now(),
                        source = source.name
                    )
                )
                FamilyResult.Success(Unit)
            }
        } catch (e: SQLiteConstraintException) {
            FamilyResult.Failure(FamilyError.PersonNotFound)
        }
    }

    /** 事务内判断该人附近是否有通话记录（同一次通知/同步精确判重，调用方须在事务中）。 */
    private suspend fun hasExactCallLocked(personId: String, atMillis: Long): Boolean =
        logDao.countCallsInWindow(personId, atMillis, atMillis) > 0

    /** 事务内判断该人附近是否有同步导入的电话（拨号时刻与系统记录时间可能差几秒）。 */
    private suspend fun hasNearbySyncedCallLocked(personId: String, atMillis: Long): Boolean =
        logDao.countSyncedCallsInWindow(
            personId,
            atMillis - CALL_MATCH_WINDOW_MILLIS,
            atMillis + CALL_MATCH_WINDOW_MILLIS
        ) > 0

    override suspend fun logCallIfAbsent(
        personId: String,
        atMillis: Long,
        source: ContactLogSource
    ): FamilyResult<Boolean> = try {
        db.withTransaction {
            if (db.personDao().getById(personId) == null) {
                return@withTransaction FamilyResult.Failure(FamilyError.PersonNotFound)
            }
            if (hasExactCallLocked(personId, atMillis) ||
                hasNearbySyncedCallLocked(personId, atMillis)
            ) {
                return@withTransaction FamilyResult.Success(false)
            }
            logDao.insert(
                ContactLogEntity(
                    id = ids.newId(), personId = personId,
                    atMillis = atMillis, method = ContactMethod.CALL.name,
                    note = null, createdAt = clock.now(), source = source.name
                )
            )
            FamilyResult.Success(true)
        }
    } catch (e: SQLiteConstraintException) {
        FamilyResult.Failure(FamilyError.PersonNotFound)
    }

    override suspend fun deleteLog(id: String) {
        db.withTransaction {
            val log = logDao.getById(id) ?: return@withTransaction
            // 同步来源记录删除后保留 USER_DELETED 标记，下次同步不再重新导入
            log.sourceEventId?.let { key ->
                if (db.callLogSyncEventDao().get(key) != null) {
                    db.callLogSyncEventDao().markDeleted(key, clock.now())
                } else {
                    db.callLogSyncEventDao().insertIgnore(
                        CallLogSyncEventEntity(
                            eventKey = key, personId = log.personId,
                            status = "USER_DELETED", logId = null,
                            atMillis = log.atMillis, createdAt = clock.now(),
                            updatedAt = clock.now()
                        )
                    )
                }
            }
            logDao.delete(id)
        }
    }

    override suspend fun getPlanCreatedAt(personId: String): Long? =
        planDao.get(personId)?.createdAt
}

private fun ContactLogEntity.toModel() = ContactLog(
    id = id, personId = personId, atMillis = atMillis,
    method = runCatching { ContactMethod.valueOf(method) }
        .getOrDefault(ContactMethod.OTHER),
    note = note,
    source = runCatching { ContactLogSource.valueOf(source) }
        .getOrDefault(ContactLogSource.LOCAL)
)
