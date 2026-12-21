package io.github.xiaohaoz1.jiarenxia.domain.calendar

import io.github.xiaohaoz1.jiarenxia.core.model.BirthdayValue
import io.github.xiaohaoz1.jiarenxia.core.model.CalendarType
import io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod
import io.github.xiaohaoz1.jiarenxia.core.model.FamilyTask
import io.github.xiaohaoz1.jiarenxia.core.model.ImportantDateType
import io.github.xiaohaoz1.jiarenxia.core.model.MedUsage
import io.github.xiaohaoz1.jiarenxia.core.model.TaskRepeat
import io.github.xiaohaoz1.jiarenxia.data.ContactIntervals
import io.github.xiaohaoz1.jiarenxia.domain.ContactSchedule
import io.github.xiaohaoz1.jiarenxia.domain.HomeVisitSchedule
import io.github.xiaohaoz1.jiarenxia.domain.lunar.BirthdayMath
import io.github.xiaohaoz1.jiarenxia.domain.lunar.LunarFormat
import io.github.xiaohaoz1.jiarenxia.domain.med.MedSchedule
import io.github.xiaohaoz1.jiarenxia.domain.tomb.TombCalendar
import io.github.xiaohaoz1.jiarenxia.reminder.TaskSchedule
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/**
 * 家庭日历聚合（纯 JVM、可独立测试）。
 *
 * 设计约束：
 * - 只按当前可视月份 [month] 生成事件，不一次生成多年全量；
 * - 过去日期只展示已有实际记录（完成历史、联系记录、用药记录开始/停用、出生等）；
 *   不把今天的待办、逾期、预测联系/服药/重复事项复制到过去日期；
 * - 未来日期只展示有依据的安排（当前到期事项、联系/回家周期、拿药/疗程节点、
 *   预产期、按年计次的生日/纪念日/祭扫日），不把预测当成已发生事实；
 * - 生日快乐/纪念日复用 BirthdayMath，事项周期复用 TaskSchedule，联系/回家复用
 *   ContactSchedule / HomeVisitSchedule，用药复用 MedSchedule，祭扫复用 TombCalendar；
 * - 同一事件只从一个来源生成（产检只由 FamilyTask 生成，孕期数据只补预产期/出生），
 *   不重复展示同一事件。
 */
object CalendarAggregator {

    fun month(
        source: CalendarSource,
        month: YearMonth,
        filter: CalendarFilter = CalendarFilter.ALL,
        personFilter: String? = null,
        showContactHistory: Boolean = true
    ): CalendarMonth {
        val from = month.atDay(1)
        val to = month.atEndOfMonth()
        val byId = source.people.associateBy { it.id }
        fun labelOf(personId: String?): String? = personId?.let { pid ->
            if (byId[pid]?.isSelf == true) "我"
            else source.labels[pid]?.takeIf { it.isNotBlank() } ?: byId[pid]?.name
        }
        val out = ArrayList<CalendarEvent>()

        // ---------- 生日（阳历/农历同日合并，复用 BirthdayMath） ----------
        val birthdayGroups = LinkedHashMap<Pair<String, LocalDate>, MutableList<io.github.xiaohaoz1.jiarenxia.data.BirthdayEntry>>()
        for (entry in source.birthdays) {
            eachOccurrence(entry.birthday, from, to, source) { occ ->
                birthdayGroups.getOrPut(entry.person.id to occ) { ArrayList() }.add(entry)
            }
        }
        birthdayGroups.forEach { (key, entries) ->
            val person = entries.first().person
            val who = labelOf(person.id) ?: person.name
            val values = entries.map { it.birthday }.distinctBy { it.calendar }
                .sortedBy { it.calendar }
            val notes = values.mapNotNull { calendarNote(it) }
            val merged = values.size > 1
            val lunarText = values.firstOrNull { it.calendar == CalendarType.LUNAR }
                ?.let { calendarNote(it) }
            val subtitle = when {
                merged -> listOf("阳历和农历同一天", notes.joinToString("；")).joinToString(" · ")
                notes.isNotEmpty() -> notes.joinToString("；")
                else -> null
            }
            out += CalendarEvent(
                id = "birthday:${person.id}:${key.second}",
                date = key.second,
                category = CalendarCategory.BIRTHDAY_ANNIVERSARY,
                kind = CalendarEventKind.BIRTHDAY,
                title = if (person.isSelf) "我的生日" else who + "的生日",
                subtitle = subtitle,
                personId = person.id,
                personIds = setOf(person.id),
                lunarText = lunarText
            )
        }

        // ---------- 纪念日 / 忌日（生日行已由 birthdays 源处理） ----------
        for (entry in source.dates) {
            if (entry.type.isBirthday) continue
            val who = labelOf(entry.person.id) ?: entry.person.name
            val partnerId = entry.partnerId
            val partner = partnerId?.let { labelOf(it) ?: entry.partnerName } ?: entry.partnerName
            eachOccurrence(entry.date, from, to, source) { occ ->
                val baseY = entry.date.date.year
                val suffix = if (baseY != null && occ.year > baseY) {
                    if (entry.type.isCoupleShared) "（第 " + (occ.year - baseY) + " 年）"
                    else "（" + (occ.year - baseY) + " 周年）"
                } else ""
                val couple = entry.type.isCoupleShared
                val name = when (entry.type) {
                    ImportantDateType.LICENSE_ANNIVERSARY -> "领证纪念日"
                    ImportantDateType.DATING_ANNIVERSARY -> "恋爱纪念日"
                    ImportantDateType.WEDDING_ANNIVERSARY -> "结婚纪念日"
                    else -> ""
                }
                val title = if (couple) {
                    listOfNotNull(who, partner).joinToString("") + "的" + name + suffix
                } else {
                    who + "的忌日" + suffix
                }
                val ids = buildSet {
                    add(entry.person.id)
                    partnerId?.let { add(it) }
                }
                out += CalendarEvent(
                    id = "date:${entry.type}:${entry.person.id}:${occ}",
                    date = occ,
                    category = if (couple) CalendarCategory.BIRTHDAY_ANNIVERSARY
                    else CalendarCategory.OTHER,
                    kind = if (couple) CalendarEventKind.COUPLE_ANNIVERSARY
                    else CalendarEventKind.DEATH_ANNIVERSARY,
                    title = title,
                    subtitle = listOfNotNull(
                        if (couple && partner != null) "与" + partner else null,
                        if (entry.date.calendar == CalendarType.LUNAR) {
                            "农历" + LunarFormat.monthName(
                                entry.date.date.month, entry.date.leapMonth
                            ) + LunarFormat.dayName(entry.date.date.day)
                        } else null
                    ).joinToString(" · ").ifEmpty { null },
                    personId = entry.person.id,
                    personIds = ids,
                    lunarText = if (entry.date.calendar == CalendarType.LUNAR) {
                        "农历" + LunarFormat.monthName(
                            entry.date.date.month, entry.date.leapMonth
                        ) + LunarFormat.dayName(entry.date.date.day)
                    } else null
                )
            }
        }

        // ---------- 祭扫安排（仅启用时；复用 TombCalendar 区间算法） ----------
        if (source.tombEnabled) {
            val tombEvents = TombCalendar.eventsInRange(
                from = from,
                to = to,
                lunar = source.lunar,
                mourners = source.tombMourners,
                deathEntries = source.dates.filter {
                    it.type == ImportantDateType.DEATH_ANNIVERSARY
                },
                prefs = source.tombPrefs
            )
            for (ev in tombEvents) {
                out += CalendarEvent(
                    id = "tomb:${ev.day}:${ev.date}:${ev.title}",
                    date = ev.date,
                    category = CalendarCategory.OTHER,
                    kind = CalendarEventKind.TOMB,
                    title = ev.title,
                    subtitle = TombCalendar.timelineSubtitle(ev),
                    personId = ev.personIds.singleOrNull(),
                    personIds = ev.personIds.toSet()
                )
            }
        }

        // ---------- 宝宝满月 / 百天（用户另设日期） ----------
        for (c in source.babyCelebrations) {
            val day = LocalDate.ofEpochDay(c.epochDay)
            if (day !in from..to) continue
            val who = labelOf(c.personId) ?: byId[c.personId]?.name ?: "宝宝"
            val kindLabel = when (c.kind.name) {
                "HUNDRED_DAYS" -> "百天"
                else -> "满月"
            }
            out += CalendarEvent(
                id = "baby:${c.personId}:${c.kind}:${day}",
                date = day,
                category = CalendarCategory.OTHER,
                kind = CalendarEventKind.BABY_CELEBRATION,
                title = if (c.kind.name == "HUNDRED_DAYS") who + "百天" else who + "满月",
                subtitle = kindLabel,
                personId = c.personId,
                personIds = setOf(c.personId),
                isHistory = day <= source.today
            )
        }

        // ---------- 家庭事项：完成历史（实际办结日）与当前安排（今天/未来） ----------
        val currentTaskIds = source.tasks.mapTo(HashSet()) { it.id }
        for (c in source.completions) {
            if (c.completedDate !in from..to) continue
            if (c.completedDate > source.today) continue
            val who = labelOf(c.personId)
            val parts = ArrayList<String>()
            if (who != null) parts += "给" + who
            c.amountFen?.let { parts += fenText(it) }
            val scheduled = c.scheduledDate
            if (scheduled != null && scheduled != c.completedDate) {
                parts += "原定" + md(scheduled)
            }
            val period = c.periodIndex
            if (c.repeat != TaskRepeat.NONE && period != null) {
                parts += "第" + (period + 1) + "期"
            }
            out += CalendarEvent(
                id = "completion:" + c.id,
                date = c.completedDate,
                category = CalendarCategory.FAMILY_TASK,
                kind = CalendarEventKind.TASK_DONE,
                title = "已办 · " + c.title,
                subtitle = parts.joinToString(" · ").ifEmpty { null },
                personId = c.personId,
                personIds = setOfNotNull(c.personId),
                taskId = c.taskId,
                taskExists = c.taskId in currentTaskIds,
                completion = c,
                isHistory = true
            )
        }
        for (task in source.tasks) {
            if (task.repeat == TaskRepeat.NONE && task.done) continue
            // 只投影所看月份，不推进数据库期数，也不生成通知。
            val index = when (task.repeat) {
                TaskRepeat.MONTHLY -> java.time.temporal.ChronoUnit.MONTHS.between(
                    YearMonth.from(task.anchorDate), YearMonth.from(from)
                ).toInt()
                TaskRepeat.YEARLY -> from.year - task.anchorDate.year
                TaskRepeat.NONE -> task.periodIndex
            }
            val projected = index > task.periodIndex && from > source.today
            val period = if (projected) index else task.periodIndex
            val due = TaskSchedule.dueDate(task.anchorDate, task.repeat, period)
            val who = labelOf(task.personId)
            val parts = ArrayList<String>()
            if (who != null) parts += who
            task.amountFen?.let { parts += fenText(it) }
            if (task.repeat != TaskRepeat.NONE) {
                parts += (if (task.repeat == TaskRepeat.YEARLY) "每年" else "每月") +
                    "第" + (period + 1) + "期" + if (projected) "（预计）" else ""
            }
            if (due < source.today) {
                // 逾期的当前事项只出现在“今天”，不把今天的待办状态复制到过去的到期日
                if (source.today in from..to) {
                    val overdue = TaskSchedule.daysUntil(due, source.today).let { -it }
                    out += CalendarEvent(
                        id = "task:${task.id}:overdue",
                        date = source.today,
                        category = CalendarCategory.FAMILY_TASK,
                        kind = CalendarEventKind.TASK_OVERDUE,
                        title = task.title,
                        subtitle = (parts + listOf("已逾期 " + overdue + " 天", "原定" + md(due)))
                            .joinToString(" · "),
                        personId = task.personId,
                        personIds = setOfNotNull(task.personId),
                        taskId = task.id,
                        taskExists = true
                    )
                }
            } else if (due in from..to) {
                out += CalendarEvent(
                    id = "task:${task.id}:${due.toEpochDay()}",
                    date = due,
                    category = CalendarCategory.FAMILY_TASK,
                    kind = CalendarEventKind.TASK_TODO,
                    title = task.title,
                    subtitle = parts.joinToString(" · ").ifEmpty { null },
                    personId = task.personId,
                    personIds = setOfNotNull(task.personId),
                    taskId = task.id,
                    taskExists = true
                )
            }
        }

        // ---------- 联系周期 / 回家看看（未来或今天的安排） ----------
        val logsByPerson = source.contactLogs.groupBy { it.personId }
        for (plan in source.contactPlans) {
            val person = byId[plan.personId]
            if (!ContactSchedule.eligible(person)) continue
            val logs = logsByPerson[plan.personId].orEmpty()
            val starts = startDay(plan.createdAt, logs.maxOfOrNull { it.atMillis }, source.zone)
            val due = starts.plusDays(plan.intervalDays.toLong())
            val who = labelOf(plan.personId) ?: person?.name ?: continue
            val subtitle = ContactIntervals.label(plan.intervalDays)
            if (due >= source.today) {
                if (due in from..to) {
                    out += CalendarEvent(
                        id = "contact-plan:${plan.personId}:${due.toEpochDay()}",
                        date = due,
                        category = CalendarCategory.CONTACT_HOME,
                        kind = CalendarEventKind.CONTACT_DUE,
                        title = "该联系" + who + "了",
                        subtitle = subtitle,
                        personId = plan.personId,
                        personIds = setOf(plan.personId)
                    )
                }
            } else if (source.today in from..to) {
                val overdue = source.today.toEpochDay() - due.toEpochDay()
                out += CalendarEvent(
                    id = "contact-plan:${plan.personId}:overdue",
                    date = source.today,
                    category = CalendarCategory.CONTACT_HOME,
                    kind = CalendarEventKind.CONTACT_DUE,
                    title = "该联系" + who + "了",
                    subtitle = subtitle + " · 已逾期 " + overdue + " 天",
                    personId = plan.personId,
                    personIds = setOf(plan.personId)
                )
            }
        }
        val visitLogs = source.contactLogs.filter { it.method == ContactMethod.VISIT }
        for (plan in source.homePlans) {
            val members = plan.memberIds.mapNotNull { id ->
                byId[id]?.takeIf { ContactSchedule.eligible(it) }?.let { id to (labelOf(id) ?: it.name) }
            }
            if (members.isEmpty()) continue
            val memberIds = members.mapTo(HashSet()) { it.first }
            val lastVisit = visitLogs.filter { it.personId in memberIds }.maxOfOrNull { it.atMillis }
            val starts = startDay(plan.createdAt, lastVisit, source.zone)
            val due = starts.plusDays(plan.intervalDays.toLong())
            val homeName = HomeVisitSchedule.homeLabel(members.map { it.second })
            val title = "该回家看看" + homeName + "了"
            if (due >= source.today) {
                if (due in from..to) {
                    out += CalendarEvent(
                        id = "home-plan:${plan.id}:${due.toEpochDay()}",
                        date = due,
                        category = CalendarCategory.CONTACT_HOME,
                        kind = CalendarEventKind.HOME_DUE,
                        title = title,
                        subtitle = "每 " + plan.intervalDays + " 天 · 回家看看",
                        personId = members.singleOrNull()?.first,
                        personIds = memberIds
                    )
                }
            } else if (source.today in from..to) {
                val overdue = source.today.toEpochDay() - due.toEpochDay()
                out += CalendarEvent(
                    id = "home-plan:${plan.id}:overdue",
                    date = source.today,
                    category = CalendarCategory.CONTACT_HOME,
                    kind = CalendarEventKind.HOME_DUE,
                    title = title,
                    subtitle = "每 " + plan.intervalDays + " 天 · 已逾期 " + overdue + " 天",
                    personId = members.singleOrNull()?.first,
                    personIds = memberIds
                )
            }
        }

        // ---------- 历史联系记录（可按用户开关关闭） ----------
        if (showContactHistory) {
            val startMillis = from.atStartOfDay(source.zone).toInstant().toEpochMilli()
            val endExclusive = to.plusDays(1).atStartOfDay(source.zone).toInstant().toEpochMilli()
            for (log in source.contactLogs) {
                if (log.atMillis < startMillis || log.atMillis >= endExclusive) continue
                val day = Instant.ofEpochMilli(log.atMillis).atZone(source.zone).toLocalDate()
                if (day > source.today) continue
                val person = byId[log.personId] ?: continue
                val who = labelOf(person.id) ?: person.name
                val note = log.note?.takeIf { it.isNotBlank() }
                out += CalendarEvent(
                    id = "contact-log:" + log.id,
                    date = day,
                    category = CalendarCategory.CONTACT_HOME,
                    kind = CalendarEventKind.CONTACT_HISTORY,
                    title = "联系了" + who,
                    subtitle = listOfNotNull(log.method.label, note).joinToString(" · "),
                    personId = person.id,
                    personIds = setOf(person.id),
                    isHistory = true
                )
            }
        }

        // ---------- 用药重要日期 / 拿药 / 疗程节点（不推断实际服药） ----------
        for (med in source.medications) {
            val who = labelOf(med.personId) ?: byId[med.personId]?.name
            val start = LocalDate.ofEpochDay(med.startEpochDay)
            if (start in from..to && start <= source.today) {
                out += CalendarEvent(
                    id = "med-start:${med.id}:${start}",
                    date = start,
                    category = CalendarCategory.HEALTH_MED,
                    kind = CalendarEventKind.MED_START,
                    title = "开始用药记录 · " + med.name,
                    subtitle = who,
                    personId = med.personId,
                    personIds = setOf(med.personId),
                    isHistory = true
                )
            }
            med.stoppedEpochDay?.let { epoch ->
                val stop = LocalDate.ofEpochDay(epoch)
                if (stop in from..to && stop <= source.today) {
                    out += CalendarEvent(
                        id = "med-stop:${med.id}:${stop}",
                        date = stop,
                        category = CalendarCategory.HEALTH_MED,
                        kind = CalendarEventKind.MED_STOP,
                        title = "记录停用 · " + med.name,
                        subtitle = who,
                        personId = med.personId,
                        personIds = setOf(med.personId),
                        isHistory = true
                    )
                }
            }
            if (med.stoppedEpochDay == null) {
                MedSchedule.refillDayOf(med)?.let { refill ->
                    if (refill in from..to && refill >= source.today) {
                        out += CalendarEvent(
                            id = "med-refill:${med.id}:${refill}",
                            date = refill,
                            category = CalendarCategory.HEALTH_MED,
                            kind = CalendarEventKind.MED_REFILL,
                            title = "拿药 · " + med.name,
                            subtitle = who,
                            personId = med.personId,
                            personIds = setOf(med.personId)
                        )
                    }
                }
                if (med.usage == MedUsage.SHORT_COURSE) {
                    MedSchedule.lastDayOf(med)?.let { last ->
                        if (last in from..to && last >= source.today) {
                            out += CalendarEvent(
                                id = "med-course:${med.id}:${last}",
                                date = last,
                                category = CalendarCategory.HEALTH_MED,
                                kind = CalendarEventKind.MED_COURSE_END,
                                title = "疗程记录最后一天 · " + med.name,
                                subtitle = who,
                                personId = med.personId,
                                personIds = setOf(med.personId)
                            )
                        }
                    }
                }
            }
        }

        // ---------- 孕期：预产期（安排）与已记录的分娩/结束（历史） ----------
        for (preg in source.pregnancies) {
            val who = labelOf(preg.personId) ?: byId[preg.personId]?.name ?: continue
            if (preg.status == io.github.xiaohaoz1.jiarenxia.core.model.PregnancyStatus.ACTIVE) {
                if (preg.dueDate in from..to && preg.dueDate >= source.today) {
                    out += CalendarEvent(
                        id = "preg-due:${preg.id}:${preg.dueDate}",
                        date = preg.dueDate,
                        category = CalendarCategory.HEALTH_MED,
                        kind = CalendarEventKind.PREGNANCY_DUE,
                        title = who + "的预产期",
                        subtitle = "预产期",
                        personId = preg.personId,
                        personIds = setOf(preg.personId)
                    )
                }
            } else if (preg.status == io.github.xiaohaoz1.jiarenxia.core.model.PregnancyStatus.BORN) {
                preg.endedOn?.let { day ->
                    if (day in from..to && day <= source.today) {
                        out += CalendarEvent(
                            id = "birth:${preg.id}:${day}",
                            date = day,
                            category = CalendarCategory.HEALTH_MED,
                            kind = CalendarEventKind.BIRTH,
                            title = who + "的宝宝出生",
                            subtitle = "出生记录",
                            personId = preg.personId,
                            personIds = setOf(preg.personId),
                            isHistory = true
                        )
                    }
                }
            } else {
                preg.endedOn?.let { day ->
                    if (day in from..to && day <= source.today) {
                        out += CalendarEvent(
                            id = "preg-end:${preg.id}:${day}",
                            date = day,
                            category = CalendarCategory.HEALTH_MED,
                            kind = CalendarEventKind.PREGNANCY_END,
                            title = who + "的孕期记录结束",
                            subtitle = "记录结束",
                            personId = preg.personId,
                            personIds = setOf(preg.personId),
                            isHistory = true
                        )
                    }
                }
            }
        }

        // 统一筛选（大类 + 指定家人）与排序；同一 id 只保留第一条。
        val filtered = out.asSequence()
            .filter { filter.matches(it) }
            .filter { personFilter == null || personFilter in it.personIds }
            .distinctBy { it.id }
            .sortedWith(compareBy({ it.date }, { kindOrder(it.kind) }, { it.title }, { it.id }))
            .toList()
        return CalendarMonth(month, filtered.groupBy { it.date })
    }

    private fun kindOrder(kind: CalendarEventKind): Int = when (kind) {
        CalendarEventKind.BIRTHDAY,
        CalendarEventKind.COUPLE_ANNIVERSARY,
        CalendarEventKind.DEATH_ANNIVERSARY -> 0
        CalendarEventKind.TOMB,
        CalendarEventKind.BABY_CELEBRATION -> 1
        CalendarEventKind.TASK_OVERDUE,
        CalendarEventKind.TASK_TODO,
        CalendarEventKind.TASK_DONE -> 2
        CalendarEventKind.CONTACT_DUE,
        CalendarEventKind.HOME_DUE,
        CalendarEventKind.CONTACT_HISTORY -> 3
        CalendarEventKind.MED_START,
        CalendarEventKind.MED_STOP,
        CalendarEventKind.MED_REFILL,
        CalendarEventKind.MED_COURSE_END,
        CalendarEventKind.PREGNANCY_DUE,
        CalendarEventKind.PREGNANCY_END,
        CalendarEventKind.BIRTH -> 4
    }

    private fun startDay(createdAt: Long, lastAt: Long?, zone: java.time.ZoneId): LocalDate {
        val millis = lastAt ?: createdAt
        return Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
    }

    private inline fun eachOccurrence(
        value: BirthdayValue,
        from: LocalDate,
        to: LocalDate,
        source: CalendarSource,
        emit: (LocalDate) -> Unit
    ) {
        var cursor = from
        var guard = 0
        val baseYear = value.date.year
        while (guard++ < 200) {
            val occ = BirthdayMath.nextOccurrence(value, cursor, source.lunar) ?: break
            if (occ > to) break
            // 年份已知时，不把生日/纪念日/忌日倒推到起始年份之前
            if (baseYear == null || occ.year >= baseYear) emit(occ)
            cursor = occ.plusDays(1)
        }
    }

    private fun calendarNote(b: BirthdayValue): String? =
        if (b.calendar == CalendarType.LUNAR) {
            "农历" + LunarFormat.monthName(b.date.month, b.leapMonth) +
                LunarFormat.dayName(b.date.day)
        } else null

    private fun md(date: LocalDate): String = date.monthValue.toString() + "月" + date.dayOfMonth + "日"

    private fun fenText(fen: Long): String =
        if (fen % 100 == 0L) (fen / 100).toString() + " 元"
        else String.format(Locale.CHINA, "%.2f 元", fen / 100.0)
}
