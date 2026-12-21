package io.github.xiaohaoz1.jiarenxia.domain

import io.github.xiaohaoz1.jiarenxia.core.model.ContactLog
import io.github.xiaohaoz1.jiarenxia.core.model.Person
import java.time.Instant
import java.time.ZoneId

/**
 * 主动关怀建议：只根据本机真实联系记录与联系习惯计算，不产生通知或闹钟。
 * [gap] 为距上次联系的天数，[usual] 为最近联系间隔的中位数（天）。
 */
data class CareSuggestion(val id: String, val name: String, val gap: Long, val usual: Long)

/**
 * 选出一条主动关怀建议（每天最多展示一条，避免连续催促）。
 *
 * - 只考虑在世、非本人的家人；
 * - 已设置定期联系周期、明确选择「不提醒」、或当天处于逐人暂缓期的人不参与；
 * - 至少有 4 个不同联系日（最近 6 个联系日的间隔取中位数，向上取整）；
 * - 距上次联系至少 7 天，且达到平时间隔的 1.5 倍；
 * - 优先展示超出平时间隔天数最多的人。
 *
 * @param planned 已设置定期联系周期的家人 id（与智能关怀互斥）
 * @param excluded 用户明确选择「不提醒」的家人 id（不进入任何催联建议）
 * @param deferredUntil personId → 恢复展示的起始本地 epochDay（当天早于该日则暂缓）
 */
fun suggestCare(
    people: List<Person>,
    logs: List<ContactLog>,
    planned: Set<String>,
    now: Long,
    zone: ZoneId,
    excluded: Set<String> = emptySet(),
    deferredUntil: Map<String, Long> = emptyMap()
): CareSuggestion? {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toEpochDay()
    val days = logs.asSequence()
        .filter {
            it.atMillis <= now && it.personId !in planned && it.personId !in excluded
        }
        .groupBy(
            { it.personId },
            {
                Instant.ofEpochMilli(it.atMillis).atZone(zone)
                    .toLocalDate().toEpochDay()
            }
        )
    return people.asSequence()
        .filter { ContactSchedule.eligible(it) }
        .filter { it.id !in planned && it.id !in excluded }
        .filter { person ->
            val until = deferredUntil[person.id] ?: return@filter true
            today >= until
        }
        .mapNotNull { person ->
            val dates = days[person.id]?.distinct()?.sorted()?.takeLast(6)
                ?: return@mapNotNull null
            if (dates.size < 4) return@mapNotNull null
            val intervals = dates.zipWithNext { a, b -> b - a }.sorted()
            val usual = (intervals[intervals.lastIndex / 2] +
                intervals[intervals.size / 2] + 1) / 2
            val gap = today - dates.last()
            if (gap < maxOf(7L, usual + (usual + 1) / 2)) return@mapNotNull null
            CareSuggestion(person.id, person.name, gap, usual)
        }
        .sortedWith(
            compareByDescending<CareSuggestion> { it.gap - it.usual }
                .thenBy { it.id }
        )
        .firstOrNull()
}
