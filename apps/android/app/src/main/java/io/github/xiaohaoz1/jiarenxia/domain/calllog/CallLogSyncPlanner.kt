package io.github.xiaohaoz1.jiarenxia.domain.calllog

import io.github.xiaohaoz1.jiarenxia.core.model.CALL_MATCH_WINDOW_MILLIS
import io.github.xiaohaoz1.jiarenxia.core.model.ContactLog
import io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.abs

/** 系统通话方向（仅导入已接通的呼入/呼出）。 */
enum class CallDirection { INCOMING, OUTGOING }

/** 从系统通话记录读到的原始一行（只在内存中短暂存在，含号码但绝不落库/打日志）。 */
data class SystemCallRecord(
    val systemId: Long,
    val number: String?,
    val dateMillis: Long,
    val durationSeconds: Long,
    /** 对应 CallLog.Calls.TYPE：1=呼入，2=呼出；其余不导入。 */
    val rawType: Int
) {
    companion object {
        const val TYPE_INCOMING = 1
        const val TYPE_OUTGOING = 2
    }
}

/** 家庭成员的一条号码（用于输入匹配，不直接持久化）。 */
data class FamilyPhone(
    val personId: String,
    val personName: String,
    val number: String
)

/** 待写入的新增电话联系（不含原始号码）。 */
data class CallLogSyncCandidate(
    val eventKey: String,
    val personId: String,
    val personName: String,
    val atMillis: Long,
    val direction: CallDirection,
    val durationSeconds: Long
)

/** 预览阶段识别到的“已有同一次联系”（确认后记录为 SKIPPED_DUPLICATE）。 */
data class CallLogSyncDuplicateLink(
    val eventKey: String,
    val personId: String,
    val logId: String,
    val atMillis: Long
)

/** 同步预览：不写库、不保留陌生号码，只带计数与待新增/判重信息。 */
data class CallLogSyncPreview(
    val rangeDays: Int,
    val generatedAt: Long,
    val newEvents: List<CallLogSyncCandidate>,
    val duplicateLinks: List<CallLogSyncDuplicateLink>,
    val duplicateCount: Int,
    val unmatchedCount: Int,
    val ambiguousCount: Int,
    val ignoredCount: Int
) {
    val newCount: Int get() = newEvents.size
}

/**
 * 隐私友好的同步事件标识：HMAC-SHA256(本机随机盐,
 * 系统记录 id|时间|时长|类型|归一化号码)，截取 16 字节十六进制。
 * 相同系统记录在同一安装上得到相同 key（幂等），但库中不出现原始号码，
 * 也无法在不知道盐的情况下离线枚举号码。
 */
object CallLogEventId {
    fun derive(
        salt: ByteArray,
        record: SystemCallRecord,
        canonicalNumber: String
    ): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(salt, "HmacSHA256"))
        val payload = record.systemId.toString() + "|" + record.dateMillis + "|" +
            record.durationSeconds + "|" + record.rawType + "|" + canonicalNumber
        val bytes = mac.doFinal(payload.toByteArray(Charsets.UTF_8))
        return buildString(32) {
            var i = 0
            while (i < 16) {
                val v = bytes[i].toInt() and 0xFF
                append("0123456789abcdef"[v ushr 4])
                append("0123456789abcdef"[v and 0x0F])
                i++
            }
        }
    }

    fun newSalt(): ByteArray {
        val bytes = ByteArray(32)
        java.security.SecureRandom().nextBytes(bytes)
        return bytes
    }

    fun encodeSalt(salt: ByteArray): String = Base64.getEncoder().encodeToString(salt)

    fun decodeSalt(text: String): ByteArray? = runCatching {
        Base64.getDecoder().decode(text)
    }.getOrNull()
}

/**
 * 纯 JVM 的通话记录匹配/预览规划器（不访问 Android API、不落库）。
 *
 * 规则：
 * - 只匹配家庭成员档案中的有效号码的完整归一化结果（绝不末位模糊匹配）；
 * - 一个号码只对应一位家人 → 匹配；对应多位家人 → 歧义，不导入；
 * - 无匹配 → 只计数，不保存号码；
 * - 仅呼入/呼出且时长 > 0（可靠接通依据），未接/拒接/取消/零时长等忽略；
 * - 同一人多个号码归到同一人；
 * - 与已有联系记录（手动、通知确认、旧同步）按“同人 + 电话 + 60 秒窗内
 *   一对一最近匹配”判重，不按天合并，也不让一条旧记录吞掉同一天的多通真实电话。
 */
object CallLogSyncPlanner {

    const val DAY_MILLIS = 86_400_000L
    private const val FUTURE_SKEW_MILLIS = 60_000L

    fun plan(
        records: List<SystemCallRecord>,
        familyPhones: List<FamilyPhone>,
        existingLogs: List<ContactLog>,
        knownEventKeys: Set<String>,
        salt: ByteArray,
        nowMillis: Long,
        rangeDays: Int,
        windowMillis: Long = CALL_MATCH_WINDOW_MILLIS
    ): CallLogSyncPreview {
        val days = rangeDays.coerceIn(1, 90)
        val cutoff = nowMillis - days * DAY_MILLIS
        val phonesByCanonical = HashMap<String, MutableMap<String, String>>()
        familyPhones.forEach { p ->
            val canonical = PhoneNumbers.canonical(p.number) ?: return@forEach
            val people = phonesByCanonical.getOrPut(canonical) { LinkedHashMap() }
            people[p.personId] = p.personName
        }

        var unmatched = 0
        var ambiguous = 0
        var ignored = 0
        val candidates = ArrayList<CallLogSyncCandidate>()

        records.forEach { record ->
            if (record.dateMillis <= 0L || record.dateMillis < cutoff ||
                record.dateMillis > nowMillis + FUTURE_SKEW_MILLIS
            ) return@forEach
            val direction = when (record.rawType) {
                SystemCallRecord.TYPE_INCOMING -> CallDirection.INCOMING
                SystemCallRecord.TYPE_OUTGOING -> CallDirection.OUTGOING
                else -> null
            }
            if (direction == null || record.durationSeconds <= 0L) {
                ignored++
                return@forEach
            }
            val canonical = PhoneNumbers.canonical(record.number)
            if (canonical == null) {
                ignored++
                return@forEach
            }
            val people = phonesByCanonical[canonical]
            if (people == null) {
                unmatched++
                return@forEach
            }
            if (people.size > 1) {
                ambiguous++
                return@forEach
            }
            val (personId, personName) = people.entries.single()
            val key = CallLogEventId.derive(salt, record, canonical)
            candidates += CallLogSyncCandidate(
                eventKey = key,
                personId = personId,
                personName = personName,
                atMillis = record.dateMillis,
                direction = direction,
                durationSeconds = record.durationSeconds
            )
        }

        val newCandidates = ArrayList<CallLogSyncCandidate>()
        var duplicateCount = 0
        val duplicateLinks = ArrayList<CallLogSyncDuplicateLink>()
        val existingCallsByPerson = existingLogs
            .filter { it.method == ContactMethod.CALL }
            .groupBy { it.personId }

        val unknownCandidates = ArrayList<CallLogSyncCandidate>()
        candidates.forEach { c ->
            if (c.eventKey in knownEventKeys) {
                // 已同步过（含已导入、用户已删除、或此前判重）：一律不再新增
                duplicateCount++
            } else {
                unknownCandidates += c
            }
        }

        // 一对一匹配已有联系记录（同一旧记录最多吸收一条新系统记录）
        val pairs = ArrayList<Pair<Long, Pair<CallLogSyncCandidate, ContactLog>>>()
        unknownCandidates.forEach { c ->
            existingCallsByPerson[c.personId].orEmpty().forEach { log ->
                val delta = abs(log.atMillis - c.atMillis)
                if (delta <= windowMillis) {
                    pairs += delta to (c to log)
                }
            }
        }
        pairs.sortBy { it.first }
        val matchedKeys = HashSet<String>()
        val matchedLogIds = HashSet<String>()
        pairs.forEach { (_, pair) ->
            val (candidate, log) = pair
            if (candidate.eventKey in matchedKeys || log.id in matchedLogIds) return@forEach
            matchedKeys += candidate.eventKey
            matchedLogIds += log.id
            duplicateCount++
            duplicateLinks += CallLogSyncDuplicateLink(
                eventKey = candidate.eventKey,
                personId = candidate.personId,
                logId = log.id,
                atMillis = candidate.atMillis
            )
        }
        unknownCandidates.forEach { c ->
            if (c.eventKey !in matchedKeys) newCandidates += c
        }

        return CallLogSyncPreview(
            rangeDays = days,
            generatedAt = nowMillis,
            newEvents = newCandidates.sortedBy { it.atMillis },
            duplicateLinks = duplicateLinks,
            duplicateCount = duplicateCount,
            unmatchedCount = unmatched,
            ambiguousCount = ambiguous,
            ignoredCount = ignored
        )
    }

    /**
     * 写入事务内用最新已有联系记录再次判重（防止预览后/并发手动记录造成重复）。
     * [reservedLogIds] 是预览已关联的旧记录，避免与新事件重复占用。
     */
    fun recheckAgainstFreshLogs(
        events: List<CallLogSyncCandidate>,
        freshLogs: List<ContactLog>,
        windowMillis: Long = CALL_MATCH_WINDOW_MILLIS,
        reservedLogIds: Set<String> = emptySet()
    ): FreshMatchResult {
        val callsByPerson = freshLogs
            .filter { it.method == ContactMethod.CALL && it.id !in reservedLogIds }
            .groupBy { it.personId }
        val pairs = ArrayList<Pair<Long, Pair<CallLogSyncCandidate, ContactLog>>>()
        events.forEach { e ->
            callsByPerson[e.personId].orEmpty().forEach { log ->
                val delta = abs(log.atMillis - e.atMillis)
                if (delta <= windowMillis) pairs += delta to (e to log)
            }
        }
        pairs.sortBy { it.first }
        val matchedEvents = HashSet<String>()
        val usedLogIds = HashSet<String>()
        val duplicates = ArrayList<CallLogSyncDuplicateLink>()
        pairs.forEach { (_, pair) ->
            val (event, log) = pair
            if (event.eventKey in matchedEvents || log.id in usedLogIds) return@forEach
            matchedEvents += event.eventKey
            usedLogIds += log.id
            duplicates += CallLogSyncDuplicateLink(
                eventKey = event.eventKey,
                personId = event.personId,
                logId = log.id,
                atMillis = event.atMillis
            )
        }
        return FreshMatchResult(
            toInsert = events.filter { it.eventKey !in matchedEvents },
            duplicateLinks = duplicates
        )
    }

    data class FreshMatchResult(
        val toInsert: List<CallLogSyncCandidate>,
        val duplicateLinks: List<CallLogSyncDuplicateLink>
    )
}
