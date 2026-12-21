package io.github.xiaohaoz1.jiarenxia.data

import io.github.xiaohaoz1.jiarenxia.core.model.ContactLog
import io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod
import io.github.xiaohaoz1.jiarenxia.data.db.ContactLogEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** 测试用内存 ContactRepository（联系提醒）。 */
class FakeContactRepository : ContactRepository {
    val plans = MutableStateFlow(mutableMapOf<String, Int>())
    val planCreated = mutableMapOf<String, Long>()
    val logs = MutableStateFlow(mutableMapOf<String, MutableList<ContactLog>>())

    override fun observePlans(): Flow<Map<String, Int>> = plans

    override fun observePlanList(): Flow<List<ContactPlan>> =
        plans.map { m ->
            m.map { (pid, d) -> ContactPlan(pid, d, planCreated[pid] ?: 0L) }
        }

    override fun observeLogs(personId: String): Flow<List<ContactLog>> =
        logs.map { it[personId].orEmpty() }

    override fun observeAllLogs(): Flow<List<ContactLog>> =
        logs.map { m -> m.values.flatten() }

    override suspend fun getPlans(): Map<String, Int> = plans.value

    override suspend fun getPlanList(): List<ContactPlan> =
        plans.value.map { (pid, d) -> ContactPlan(pid, d, planCreated[pid] ?: 0L) }

    override suspend fun getLogs(): List<ContactLog> =
        logs.value.values.flatten()

    override suspend fun setPlan(personId: String, intervalDays: Int?) {
        val m = plans.value.toMutableMap()
        if (intervalDays == null) m.remove(personId) else m[personId] = intervalDays
        plans.value = m
    }

    override suspend fun logContact(
        personId: String, method: ContactMethod, note: String?, atMillis: Long
    ): FamilyResult<Unit> {
        // 深拷贝列表：StateFlow 按结构相等去重，共享同一可变列表会吞掉后续更新
        val m = logs.value.mapValuesTo(mutableMapOf()) { it.value.toMutableList() }
        m.getOrPut(personId) { mutableListOf() }
            .add(
                ContactLog(
                    "log-" + (m.values.sumOf { it.size } + 1),
                    personId, atMillis, method,
                    note?.trim()?.takeIf { it.isNotBlank() }?.take(100)
                )
            )
        logs.value = m
        return FamilyResult.Success(Unit)
    }

    override suspend fun deleteLog(id: String) {
        val m = logs.value.mapValuesTo(mutableMapOf()) { it.value.toMutableList() }
        m.values.forEach { it.removeAll { l -> l.id == id } }
        logs.value = m
    }

    override suspend fun updateLog(
        id: String,
        atMillis: Long,
        method: ContactMethod,
        note: String?
    ): FamilyResult<Unit> {
        val m = logs.value.mapValuesTo(mutableMapOf()) { it.value.toMutableList() }
        var found = false
        m.forEach { (_, list) ->
            list.replaceAll { l ->
                if (l.id == id) {
                    found = true
                    l.copy(
                        atMillis = atMillis, method = method,
                        note = note?.trim()?.takeIf { it.isNotBlank() }?.take(100)
                    )
                } else l
            }
        }
        if (!found) return FamilyResult.Failure(FamilyError.ContactLogNotFound)
        logs.value = m
        return FamilyResult.Success(Unit)
    }

    override suspend fun deleteLogForUndo(id: String): DeletedContactLog? {
        val m = logs.value.mapValuesTo(mutableMapOf()) { it.value.toMutableList() }
        var removed: ContactLog? = null
        m.forEach { (_, list) ->
            val hit = list.firstOrNull { it.id == id }
            if (hit != null) {
                removed = hit
                list.removeAll { it.id == id }
            }
        }
        val hit = removed ?: return null
        logs.value = m
        return DeletedContactLog(
            ContactLogEntity(
                id = hit.id, personId = hit.personId, atMillis = hit.atMillis,
                method = hit.method.name, note = hit.note, createdAt = 0L
            )
        )
    }

    override suspend fun restoreLog(deleted: DeletedContactLog): FamilyResult<Unit> {
        val e = deleted.record
        val m = logs.value.mapValuesTo(mutableMapOf()) { it.value.toMutableList() }
        if (m.values.any { list -> list.any { it.id == e.id } }) {
            return FamilyResult.Success(Unit)
        }
        m.getOrPut(e.personId) { mutableListOf() }.add(
            ContactLog(
                e.id, e.personId, e.atMillis,
                runCatching { ContactMethod.valueOf(e.method) }
                    .getOrDefault(ContactMethod.OTHER),
                e.note
            )
        )
        logs.value = m
        return FamilyResult.Success(Unit)
    }

    override suspend fun getPlanCreatedAt(personId: String): Long? =
        planCreated[personId]
}
