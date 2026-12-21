package io.github.xiaohaoz1.jiarenxia.domain

import io.github.xiaohaoz1.jiarenxia.core.model.*
import io.github.xiaohaoz1.jiarenxia.data.BirthdayEntry
import io.github.xiaohaoz1.jiarenxia.data.DateEntry
import io.github.xiaohaoz1.jiarenxia.domain.export.ReminderExport
import io.github.xiaohaoz1.jiarenxia.domain.lunar.BirthdayMath
import io.github.xiaohaoz1.jiarenxia.domain.lunar.LunarCalendar
import io.github.xiaohaoz1.jiarenxia.reminder.TaskSchedule
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** 家事页一次只建议一人，已有明确周期的家人交给原有提醒。 */
data class CareSuggestion(val id: String, val name: String, val gap: Long, val usual: Long)

/** 最近五段间隔取中位数，至少四个联系日；多等半个周期，最短七天。 */
fun suggestCare(
    people: List<Person>, logs: List<ContactLog>, planned: Set<String>, now: Long, zone: ZoneId
): CareSuggestion? {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toEpochDay()
    val days = logs.asSequence().filter { it.atMillis <= now && it.personId !in planned }
        .groupBy({ it.personId }, { Instant.ofEpochMilli(it.atMillis).atZone(zone).toLocalDate().toEpochDay() })
    return people.asSequence().filter { ContactSchedule.eligible(it) }.mapNotNull { person ->
        val dates = days[person.id]?.distinct()?.sorted()?.takeLast(6) ?: return@mapNotNull null
        if (dates.size < 4) return@mapNotNull null
        val intervals = dates.zipWithNext { a, b -> b - a }.sorted()
        val usual = (intervals[intervals.lastIndex / 2] + intervals[intervals.size / 2] + 1) / 2
        val gap = today - dates.last()
        if (gap < maxOf(7L, usual + (usual + 1) / 2)) return@mapNotNull null
        CareSuggestion(person.id, person.name, gap, usual)
    }.sortedWith(compareByDescending<CareSuggestion> { it.gap - it.usual }.thenBy { it.id }).firstOrNull()
}

/** 回顾只读取当前保留的本地记录。 */
data class ReviewSource(
    val people: List<Person>,
    val logs: List<ContactLog>,
    val tasks: List<FamilyTask>,
    val birthdays: List<BirthdayEntry>,
    val dates: List<DateEntry>,
    val medicines: List<Medication> = emptyList(),
    /** 事项完成历史（数据库 v25）；为空时兼容旧调用/旧测试回退到 lastDoneDate。 */
    val completions: List<TaskCompletion> = emptyList()
)

/** 日期与已记录的事实或待办；taskId/personId 用于点击进入详情或查看历史快照。 */
data class ReviewLine(
    val date: LocalDate,
    val text: String,
    val taskId: String? = null,
    val taskExists: Boolean = true,
    val personId: String? = null,
    val completion: TaskCompletion? = null
)

/** 个人近况、月报、年报共用的时间范围和明细。 */
data class FamilyReview(
    val title: String,
    val period: String,
    val contacts: Int,
    val people: Int,
    val visitDays: Int,
    val completed: Int,
    val history: List<ReviewLine>,
    val highlights: List<ReviewLine>,
    val upcoming: List<ReviewLine>,
    val months: List<Int>,
    val personal: Boolean,
    val annual: Boolean,
    val current: Boolean,
    val missing: Boolean,
    /** 年度/月度标题所在年（年度月份点击跳转用）。 */
    val periodStartYear: Int = 0,
    val periodStartMonth: Int = 0,
    /** 含旧版本迁移/旧备份补出的不完整历史，界面给出准确说明。 */
    val legacyIncomplete: Boolean = false
)

/** 月、年按自然日截到今天；个人页看近九十天。本月额外展示至下月底，其他当前周期预览未来三十天。 */
fun buildReview(
    source: ReviewSource, personId: String?, annual: Boolean, offset: Int,
    now: Long, zone: ZoneId, lunar: LunarCalendar
): FamilyReview {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val personal = personId != null
    val start = when {
        personal -> today.minusDays(89)
        annual -> today.withDayOfYear(1).minusYears(offset.toLong())
        else -> today.withDayOfMonth(1).minusMonths(offset.toLong())
    }
    val end = when {
        personal || offset == 0 -> today
        annual -> start.plusYears(1).minusDays(1)
        else -> start.plusMonths(1).minusDays(1)
    }
    val until = when {
        end != today -> end
        !personal && !annual -> start.plusMonths(2).minusDays(1)
        else -> today.plusDays(30)
    }
    val roster = source.people.associateBy { it.id }
    val history = mutableListOf<ReviewLine>()
    val highlights = if (personal) history else mutableListOf<ReviewLine>()
    val upcoming = mutableListOf<ReviewLine>()
    val contacted = mutableSetOf<String>()
    val visits = mutableSetOf<LocalDate>()
    val months = MutableList(12) { 0 }
    var count = 0
    val contacts = source.logs.filter { log ->
        log.atMillis <= now && (!personal || log.personId == personId) && roster[log.personId]?.isSelf == false &&
            Instant.ofEpochMilli(log.atMillis).atZone(zone).toLocalDate() in start..end
    }.sortedByDescending { it.atMillis }
    for (log in contacts) {
        val day = Instant.ofEpochMilli(log.atMillis).atZone(zone).toLocalDate()
        contacted += log.personId
        if (log.method == ContactMethod.VISIT) visits += day
        months[day.monthValue - 1]++
        val name = if (personal) "" else roster.getValue(log.personId).name + " · "
        val note = if (personal && !log.note.isNullOrBlank()) " · " + log.note else ""
        history += ReviewLine(day, name + log.method.label + note, personId = log.personId)
    }
    // 完成次数优先按每期实际办结历史统计；同一条历史按 id 去重，按实际办结日归属。
    // 仅在完全没有完成历史（旧测试/旧调用未提供）时回退到 lastDoneDate，并标记历史不完整。
    val scopedCompletions = source.completions
        .filter { !personal || it.personId == personId }
        .distinctBy { it.id }
    val legacyFallback = source.completions.isEmpty() && source.tasks.any {
        (!personal || it.personId == personId) && it.lastDoneDate != null
    }
    val completionRows: List<TaskCompletion> = if (source.completions.isNotEmpty()) {
        scopedCompletions.filter { it.completedDate in start..end }
    } else {
        source.tasks.filter { !personal || it.personId == personId }.mapNotNull { task ->
            val done = task.lastDoneDate ?: return@mapNotNull null
            if (done !in start..end) return@mapNotNull null
            val nonRepeat = task.repeat == TaskRepeat.NONE
            TaskCompletion(
                id = "fallback-" + task.id,
                taskId = task.id,
                personId = task.personId,
                title = task.title,
                scheduledDate = if (nonRepeat) task.anchorDate else null,
                completedDate = done,
                kind = task.kind,
                repeat = task.repeat,
                periodIndex = if (nonRepeat) 0 else null,
                amountFen = task.amountFen,
                createdAt = 0,
                legacy = true
            )
        }
    }
    val existingTaskIds = source.tasks.mapTo(HashSet()) { it.id }
    for (c in completionRows) {
        val who = if (personal) "" else roster[c.personId]?.let { it.name + " · " }.orEmpty()
        count++
        highlights += ReviewLine(
            date = c.completedDate,
            text = who + "已办 · " + c.title,
            taskId = c.taskId,
            taskExists = c.taskId in existingTaskIds,
            personId = c.personId,
            completion = c
        )
    }
    val legacyIncomplete = if (source.completions.isNotEmpty()) {
        scopedCompletions.any { it.legacy }
    } else legacyFallback
    for (task in source.tasks) {
        if (personal && task.personId != personId) continue
        val who = if (personal) "" else roster[task.personId]?.let { it.name + " · " }.orEmpty()
        if (!task.done && !task.archived && until > today) {
            val due = TaskSchedule.dueDate(task)
            if (due > today && due <= until) {
                upcoming += ReviewLine(
                    due, who + task.title,
                    taskId = task.id, taskExists = true, personId = task.personId
                )
            }
        }
    }
    // 只在个人页展示用药记录，不推断实际服药情况。
    if (personal) source.medicines.filter { it.personId == personId }.forEach { med ->
        val begin = LocalDate.ofEpochDay(med.startEpochDay)
        if (begin in start..end) history += ReviewLine(begin, "用药记录开始 · " + med.name)
        med.stoppedEpochDay?.let { stop ->
            val day = LocalDate.ofEpochDay(stop)
            if (day in start..end) history += ReviewLine(day, "记录停用 · " + med.name)
        }
        if (med.stoppedEpochDay == null) med.refillEpochDay?.let { refill ->
            val day = LocalDate.ofEpochDay(refill)
            if (day > today && day <= until) upcoming += ReviewLine(day, "拿药 · " + med.name)
        }
    }
    // 复用农历换算和双生日归并，避免把出生或纪念日之前的年份列入回顾。
    fun valid(value: BirthdayValue) = BirthdayMath.solarBirthDate(value, lunar)?.let { it <= until } != false
    val dates = ReminderExport.build(
        birthdays = source.birthdays.filter { (!personal || it.person.id == personId) && valid(it.birthday) },
        dates = source.dates.filter { (!personal || it.person.id == personId || it.partnerId == personId) && valid(it.date) },
        tasks = emptyList(), labelOf = { roster[it]?.name }, from = start, to = until,
        includeOverdue = false, today = today, lunar = lunar
    )
    for (row in dates) {
        val target = if (row.date > today) upcoming else highlights
        target += ReviewLine(row.date, row.title)
    }
    return FamilyReview(
        when {
            personal -> roster[personId]?.name ?: "家人近况"
            annual -> "${start.year} 年"
            else -> "${start.year} 年 ${start.monthValue} 月"
        },
        "$start 至 $end", contacts.size, contacted.size, visits.size, count,
        history.sortedByDescending { it.date },
        if (personal) emptyList() else highlights.sortedByDescending { it.date },
        upcoming.sortedBy { it.date },
        if (annual) months.take(end.monthValue) else emptyList(),
        personal, annual, end == today, personal && personId !in roster,
        periodStartYear = start.year,
        periodStartMonth = start.monthValue,
        legacyIncomplete = legacyIncomplete
    )
}
