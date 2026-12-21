package io.github.xiaohaoz1.jiarenxia.domain

import io.github.xiaohaoz1.jiarenxia.core.model.BirthdayValue
import io.github.xiaohaoz1.jiarenxia.core.model.CalendarType
import io.github.xiaohaoz1.jiarenxia.core.model.ContactLog
import io.github.xiaohaoz1.jiarenxia.core.model.FamilyTask
import io.github.xiaohaoz1.jiarenxia.core.model.ImportantDateType
import io.github.xiaohaoz1.jiarenxia.core.model.LivingStatus
import io.github.xiaohaoz1.jiarenxia.core.model.MedMeal
import io.github.xiaohaoz1.jiarenxia.core.model.Medication
import io.github.xiaohaoz1.jiarenxia.core.model.MedicationPersonPrefs
import io.github.xiaohaoz1.jiarenxia.core.model.TaskRepeat
import io.github.xiaohaoz1.jiarenxia.data.ContactIntervals
import io.github.xiaohaoz1.jiarenxia.data.ContactPlan
import io.github.xiaohaoz1.jiarenxia.data.DateEntry
import io.github.xiaohaoz1.jiarenxia.data.HomePlan
import io.github.xiaohaoz1.jiarenxia.domain.lunar.BirthdayMath
import io.github.xiaohaoz1.jiarenxia.domain.lunar.LunarCalendar
import io.github.xiaohaoz1.jiarenxia.domain.lunar.LunarFormat
import io.github.xiaohaoz1.jiarenxia.domain.med.MedOnTime
import io.github.xiaohaoz1.jiarenxia.domain.med.MedSchedule
import io.github.xiaohaoz1.jiarenxia.reminder.TaskSchedule
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** 家庭首页「近期关怀」的条目类型。 */
enum class HomeCareKind {
    BIRTHDAY,
    ANNIVERSARY,
    CONTACT,
    CARE,
    MEDICATION,
    TASK,
    HOME_VISIT
}

/** 标题中强调片段的语义色（只在文字上着色，不铺底色）。 */
enum class HomeCareTone {
    NONE,
    SEAL,
    PRIMARY,
    TERTIARY
}

/** 条目右侧动作 / 行点击动作。 */
enum class HomeCareActionType {
    NONE,
    DIAL,
    LOG_CONTACT,
    OPEN_PERSON,
    OPEN_TASK,
    LOG_HOME_VISIT
}

/**
 * 家庭首页近期关怀条目（纯数据，界面不参与排序与文案拼接）。
 *
 * @param id 稳定唯一键（LazyColumn key / 去重）
 * @param personId 主体人物；同一人物最多占 2 条，其中「关系类」最多 1 条
 * @param personLabel 选中「记一次联系」时显示的称谓（无称谓用姓名，本人为“我”）
 * @param title 主句（完整纯文本；强调片段由 [emphasis] 标出）
 * @param emphasis [title] 中需要加粗/着色的连续片段，必须能在 title 中找到
 * @param actionTarget 动作目标：人物 id / 事项 id / 回家计划 id
 */
data class HomeCareItem(
    val id: String,
    val kind: HomeCareKind,
    val priority: Int,
    val personId: String? = null,
    val personLabel: String = "",
    val title: String,
    val emphasis: String? = null,
    val emphasisTone: HomeCareTone = HomeCareTone.NONE,
    val subtitle: String? = null,
    val actionLabel: String? = null,
    val actionType: HomeCareActionType = HomeCareActionType.NONE,
    val actionTarget: String? = null,
    val rowType: HomeCareActionType = HomeCareActionType.NONE,
    val rowTarget: String? = null
)

/**
 * 近期关怀聚合输入（全部来自现有仓库流，不新增数据源）。
 * 时间统一从 [nowMillis] + [zoneId] 计算，跨天由调用方时钟信号触发重算。
 */
data class HomeCareSource(
    val overview: FamilyOverview?,
    val nowMillis: Long,
    val zoneId: ZoneId,
    val lunar: LunarCalendar,
    val defaultNumbers: Map<String, String> = emptyMap(),
    val dateEntries: List<DateEntry> = emptyList(),
    val contactPlans: List<ContactPlan> = emptyList(),
    val contactLogs: List<ContactLog> = emptyList(),
    val tasks: List<FamilyTask> = emptyList(),
    val medications: List<Medication> = emptyList(),
    val medicationPrefs: List<MedicationPersonPrefs> = emptyList(),
    val homePlans: List<HomePlan> = emptyList(),
    val careEnabled: Boolean = true,
    val careExcludedPersonIds: Set<String> = emptySet(),
    val careDeferredUntil: Map<String, Long> = emptyMap(),
    val medRemindersEnabled: Boolean = true,
    val medOnTimeEnabled: Boolean = true
)

/**
 * 家庭首页「近期关怀」聚合与排序（纯 JVM）。
 *
 * 输出最多 [MAX_VISIBLE] 条，界面默认只展示前 [DEFAULT_VISIBLE] 条。
 * 排序：优先级 → 紧急度 → 稳定键；同一人物最多 2 条且关系类最多 1 条。
 * 优先级分级见 [HomeCarePriority]。
 */
object HomeCareDigest {

    /** 首页默认展示条数。 */
    const val DEFAULT_VISIBLE = 3

    /** 展开后最多展示条数（更多内容去家事页）。 */
    const val MAX_VISIBLE = 6

    /** 同一人物最多占用的条数，避免一个人刷屏。 */
    const val MAX_ITEMS_PER_PERSON = 2

    /** 首页最多展示的事项条数，避免变成第二个家事页。 */
    const val MAX_TASK_ITEMS = 2

    /** 首页最多展示的「回家看看」条数。 */
    const val MAX_HOME_VISIT_ITEMS = 1

    /** 优先级：数字越小越靠前。 */
    object Priority {
        const val SPECIAL_DATE_SOON = 1 // 生日/纪念日今天起 3 天内
        const val CONTACT = 2          // 联系计划到期 / 主动关怀
        const val MEDICATION = 3       // 今日下一个按时吃药时刻
        const val TASK = 4             // 逾期 / 7 天内到期事项
        const val SPECIAL_DATE_LATER = 5 // 4–7 天内的生日/纪念日
        const val HOME_VISIT = 6       // 回家看看到期
    }

    private val RELATION_KINDS = setOf(
        HomeCareKind.BIRTHDAY,
        HomeCareKind.ANNIVERSARY,
        HomeCareKind.CONTACT,
        HomeCareKind.CARE,
        HomeCareKind.HOME_VISIT
    )

    private data class Ranked(
        val item: HomeCareItem,
        val urgency: Int,
        val stable: String
    )

    fun build(source: HomeCareSource): List<HomeCareItem> {
        val overview = source.overview ?: return emptyList()
        if (overview.byId.size <= 1) return emptyList()

        val zone = source.zoneId
        val now = Instant.ofEpochMilli(source.nowMillis).atZone(zone)
        val today = now.toLocalDate()
        val nowMinuteOfDay = now.hour * 60 + now.minute
        val byId = overview.byId
        val selfId = overview.self.person.id
        val ranked = ArrayList<Ranked>()

        fun labelOf(personId: String): String {
            val o = byId[personId] ?: return ""
            return if (o.person.isSelf) "我"
            else o.displayTitle.ifBlank { o.person.name }
        }

        fun dateText(day: LocalDate): String =
            "${day.monthValue}月${day.dayOfMonth}日"

        fun dateTextFromMillis(millis: Long): String =
            dateText(Instant.ofEpochMilli(millis).atZone(zone).toLocalDate())

        fun add(item: HomeCareItem, urgency: Int, stable: String) {
            ranked += Ranked(item, urgency, stable)
        }

        // ---------- 1. 生日（0–7 天内，在世；含本人） ----------
        for (o in byId.values) {
            if (o.person.livingStatus != LivingStatus.ALIVE) continue
            val next = o.birthdays.mapNotNull { b ->
                BirthdayMath.nextOccurrence(b, today, source.lunar)?.let { b to it }
            }.minByOrNull { it.second } ?: continue
            val (birthday, occ) = next
            val days = ChronoUnit.DAYS.between(today, occ).toInt()
            if (days !in 0..7) continue

            val isSelf = o.person.isSelf
            val label = if (isSelf) "你" else labelOf(o.person.id)
            val title = if (days == 0) {
                if (isSelf) "今天是你的生日。" else "今天是${label}的生日。"
            } else {
                if (isSelf) "你的生日，还有 $days 天。"
                else "${label}的生日，还有 $days 天。"
            }
            val emphasis = if (days == 0) "今天" else "$days 天"
            val occurrenceLabel = birthdayLabel(birthday, occ)
            val age = AgeMath.ageAt(o.birthdays, today, source.lunar)
            val sub = if (isSelf) {
                occurrenceLabel + (age?.let { " · $it 岁" } ?: "")
            } else {
                o.person.name + " · " + occurrenceLabel +
                    (age?.let { " · $it 岁" } ?: "")
            }
            val canDial = !isSelf && source.defaultNumbers[o.person.id] != null
            add(
                HomeCareItem(
                    id = "birthday:${o.person.id}",
                    kind = HomeCareKind.BIRTHDAY,
                    priority = if (days <= 3) Priority.SPECIAL_DATE_SOON
                    else Priority.SPECIAL_DATE_LATER,
                    personId = o.person.id,
                    personLabel = if (isSelf) "我" else label,
                    title = title,
                    emphasis = emphasis,
                    emphasisTone = HomeCareTone.SEAL,
                    subtitle = sub,
                    actionLabel = if (canDial) "打个电话" else "查看",
                    actionType = if (canDial) HomeCareActionType.DIAL
                    else HomeCareActionType.OPEN_PERSON,
                    actionTarget = o.person.id,
                    rowType = HomeCareActionType.OPEN_PERSON,
                    rowTarget = o.person.id
                ),
                urgency = days,
                stable = "birthday:${o.person.id}"
            )
        }

        // ---------- 2. 纪念日（结婚 / 领证 / 恋爱，夫妻共享；忌日留给家事） ----------
        for (entry in source.dateEntries) {
            if (!entry.type.isCoupleShared) continue
            val occ = BirthdayMath.nextOccurrence(entry.date, today, source.lunar)
                ?: continue
            val days = ChronoUnit.DAYS.between(today, occ).toInt()
            if (days !in 0..7) continue

            val owner = entry.person
            val ownerOv = byId[owner.id] ?: continue
            // 已故者（或已故配偶）不进入关怀
            if (owner.livingStatus != LivingStatus.ALIVE) continue
            val partnerOv = entry.partnerId?.let { byId[it] }
            if (partnerOv != null &&
                partnerOv.person.livingStatus != LivingStatus.ALIVE
            ) continue

            val ownerIsSelf = owner.isSelf
            val partnerIsSelf = entry.partnerIsSelf ||
                partnerOv?.person?.isSelf == true
            val subjectId = when {
                ownerIsSelf -> partnerOv?.person?.id ?: owner.id
                partnerIsSelf -> owner.id
                else -> owner.id
            }
            val subjectO = byId[subjectId] ?: ownerOv
            val subjectLabel = labelOf(subjectId)
            val baseYear = entry.date.date.year
            val years = baseYear?.let { occ.year - it }?.takeIf { it > 0 }
            val typeName = when (entry.type) {
                ImportantDateType.LICENSE_ANNIVERSARY -> "领证"
                ImportantDateType.DATING_ANNIVERSARY -> "恋爱"
                else -> "结婚"
            }
            val partnerName = partnerOv?.person?.name
                ?.takeIf { it.isNotBlank() } ?: entry.partnerName.orEmpty()
            val ownerName = owner.name
            val title: String
            val sub: String
            if (ownerIsSelf) {
                val other = partnerName.ifBlank { "伴侣" }
                title = when {
                    days == 0 -> "今天是${typeName}纪念日。"
                    years != null -> "${typeName} $years 周年，还有 $days 天。"
                    else -> "${typeName}纪念日，还有 $days 天。"
                }
                sub = "和$other · ${dateText(occ)}"
            } else if (partnerIsSelf) {
                val other = ownerName.ifBlank { "伴侣" }
                title = when {
                    days == 0 -> "今天是和${other}的${typeName}纪念日。"
                    years != null ->
                        "和${other}的${typeName} $years 周年，还有 $days 天。"
                    else -> "和${other}的${typeName}纪念日，还有 $days 天。"
                }
                sub = dateText(occ)
            } else {
                val other = partnerName.ifBlank { "伴侣" }
                title = if (days == 0) {
                    "今天是${subjectLabel}和${other}的${typeName}纪念日。"
                } else {
                    "${subjectLabel}和${other}的${typeName}纪念日，还有 $days 天。"
                }
                sub = dateText(occ) + (years?.let { " · $it 周年" } ?: "")
            }
            val emphasis = if (days == 0) "今天" else "$days 天"
            add(
                HomeCareItem(
                    id = "anniversary:${entry.type.name}:${owner.id}:${occ}",
                    kind = HomeCareKind.ANNIVERSARY,
                    priority = if (days <= 3) Priority.SPECIAL_DATE_SOON
                    else Priority.SPECIAL_DATE_LATER,
                    personId = subjectO.person.id,
                    personLabel = if (subjectO.person.isSelf) "我" else subjectLabel,
                    title = title,
                    emphasis = emphasis,
                    emphasisTone = HomeCareTone.TERTIARY,
                    subtitle = sub,
                    actionLabel = "看看",
                    actionType = HomeCareActionType.OPEN_PERSON,
                    actionTarget = subjectO.person.id,
                    rowType = HomeCareActionType.OPEN_PERSON,
                    rowTarget = subjectO.person.id
                ),
                urgency = days,
                stable = "anniversary:${entry.type.name}:${owner.id}:${occ}"
            )
        }

        // ---------- 3. 联系计划到期（排除「不提醒」） ----------
        val excluded = source.careExcludedPersonIds
        val logsByPerson = source.contactLogs.groupBy { it.personId }
        val plannedIds = source.contactPlans.mapTo(HashSet()) { it.personId }
        for (plan in source.contactPlans) {
            val personId = plan.personId
            if (personId in excluded) continue
            val o = byId[personId] ?: continue
            if (!ContactSchedule.eligible(o.person)) continue
            val status = ContactSchedule.status(
                logsByPerson[personId].orEmpty(), plan.intervalDays,
                plan.createdAt, today
            )
            if (!status.due) continue
            val label = labelOf(personId)
            val days = status.daysSinceLast
            val intervalLabel = ContactIntervals.label(plan.intervalDays)
            val title = if (days == null) {
                "还没有记录过和${label}的联系。"
            } else {
                "$label $days 天没联系了。"
            }
            val sub = if (status.lastAt != null) {
                "上次联系 ${dateTextFromMillis(status.lastAt)} · $intervalLabel"
            } else {
                "从未记录联系 · $intervalLabel"
            }
            add(
                HomeCareItem(
                    id = "contact:$personId",
                    kind = HomeCareKind.CONTACT,
                    priority = Priority.CONTACT,
                    personId = personId,
                    personLabel = label,
                    title = title,
                    emphasis = days?.let { "$it 天" },
                    emphasisTone = HomeCareTone.PRIMARY,
                    subtitle = sub,
                    actionLabel = "记一次",
                    actionType = HomeCareActionType.LOG_CONTACT,
                    actionTarget = personId,
                    rowType = HomeCareActionType.OPEN_PERSON,
                    rowTarget = personId
                ),
                urgency = -status.overdueDays,
                stable = "contact:$personId"
            )
        }

        // ---------- 4. 主动关怀（无周期、按联系习惯推断；受开关/不提醒/暂缓约束） ----------
        if (source.careEnabled) {
            val suggestion = suggestCare(
                people = byId.values.map { it.person },
                logs = source.contactLogs,
                planned = plannedIds,
                now = source.nowMillis,
                zone = zone,
                excluded = excluded,
                deferredUntil = source.careDeferredUntil
            )
            val o = suggestion?.let { byId[it.id] }
            if (suggestion != null && o != null &&
                o.person.livingStatus == LivingStatus.ALIVE &&
                ContactSchedule.eligible(o.person)
            ) {
                val label = labelOf(o.person.id)
                val lastAt = logsByPerson[o.person.id].orEmpty()
                    .maxOfOrNull { it.atMillis }
                val sub = buildString {
                    if (lastAt != null) {
                        append("上次联系 ").append(dateTextFromMillis(lastAt))
                            .append(" · ")
                    }
                    append("平时约 ").append(suggestion.usual).append(" 天联系一次")
                }
                add(
                    HomeCareItem(
                        id = "care:${o.person.id}",
                        kind = HomeCareKind.CARE,
                        priority = Priority.CONTACT,
                        personId = o.person.id,
                        personLabel = label,
                        title = "$label，${suggestion.gap} 天没联系了。",
                        emphasis = "${suggestion.gap} 天",
                        emphasisTone = HomeCareTone.PRIMARY,
                        subtitle = sub,
                        actionLabel = "记一次",
                        actionType = HomeCareActionType.LOG_CONTACT,
                        actionTarget = o.person.id,
                        rowType = HomeCareActionType.OPEN_PERSON,
                        rowTarget = o.person.id
                    ),
                    urgency = -(suggestion.gap - suggestion.usual).toInt(),
                    stable = "care:${o.person.id}"
                )
            }
        }

        // ---------- 5. 今日按时吃药（启用按时吃的人；取当前时刻之后最近一班） ----------
        if (source.medRemindersEnabled && source.medOnTimeEnabled) {
            val livingIds = byId.values
                .filter { it.person.livingStatus == LivingStatus.ALIVE }
                .mapTo(HashSet()) { it.person.id }
            val prefsByPerson = source.medicationPrefs.associateBy { it.personId }
            val nextSlot = MedOnTime.slots(
                meds = source.medications,
                prefsByPerson = prefsByPerson,
                selfId = selfId,
                livingIds = livingIds,
                settings = MedOnTime.Settings(
                    remindersEnabled = source.medRemindersEnabled,
                    onTimeEnabled = source.medOnTimeEnabled
                ),
                today = today
            ).filter { it.minute >= nowMinuteOfDay }
                .sortedWith(compareBy({ it.minute }, { it.personId }))
                .firstOrNull()
            val o = nextSlot?.let { byId[it.personId] }
            if (nextSlot != null && o != null &&
                o.person.livingStatus == LivingStatus.ALIVE
            ) {
                val isSelf = o.person.isSelf
                val label = if (isSelf) "你" else labelOf(o.person.id)
                val time = "%02d:%02d".format(
                    nextSlot.minute / 60, nextSlot.minute % 60
                )
                val med = nextSlot.meds
                val drugText = med.joinToString("、") { m ->
                    m.name + (m.dose?.takeIf { it.isNotBlank() }?.let { " $it" } ?: "") +
                        if (MedSchedule.coursePending(m)) "（疗程待确认）" else ""
                }
                val meal = med.mapNotNull { it.meal }.distinct().singleOrNull()
                    ?.let {
                        when (it) {
                            MedMeal.BEFORE -> "饭前"
                            MedMeal.AFTER -> "饭后"
                            MedMeal.WITH -> "随餐"
                        }
                    }
                val sub = drugText + (meal?.let { " · $it" } ?: "")
                add(
                    HomeCareItem(
                        id = "med:${o.person.id}",
                        kind = HomeCareKind.MEDICATION,
                        priority = Priority.MEDICATION,
                        personId = o.person.id,
                        personLabel = if (isSelf) "我" else label,
                        title = "${label}今天 $time 的药。",
                        emphasis = time,
                        emphasisTone = HomeCareTone.PRIMARY,
                        subtitle = sub,
                        actionLabel = "查看",
                        actionType = HomeCareActionType.OPEN_PERSON,
                        actionTarget = o.person.id,
                        rowType = HomeCareActionType.OPEN_PERSON,
                        rowTarget = o.person.id
                    ),
                    urgency = nextSlot.minute,
                    stable = "med:${o.person.id}"
                )
            }
        }

        // ---------- 6. 家庭事项（逾期 / 7 天内到期；不含已办与归档） ----------
        for (task in source.tasks) {
            if (task.done || task.archived) continue
            val due = TaskSchedule.dueDate(task)
            val days = TaskSchedule.daysUntil(due, today)
            if (days > 7) continue
            val taskPersonId = task.personId
            val label = when {
                taskPersonId == null -> "全家"
                taskPersonId == selfId -> "我"
                else -> labelOf(taskPersonId).ifBlank { "家人" }
            }
            val repeatLabel = when (task.repeat) {
                TaskRepeat.YEARLY -> "每年"
                TaskRepeat.MONTHLY -> "每月"
                TaskRepeat.NONE -> "一次"
            }
            val phrase = when {
                days < 0 -> "逾期 ${-days} 天"
                days == 0 -> "今天到期"
                else -> "$days 天后到期"
            }
            add(
                HomeCareItem(
                    id = "task:${task.id}",
                    kind = HomeCareKind.TASK,
                    priority = Priority.TASK,
                    personId = task.personId,
                    personLabel = label,
                    title = "${task.title}，$phrase。",
                    emphasis = phrase,
                    emphasisTone = if (days <= 0) HomeCareTone.SEAL
                    else HomeCareTone.PRIMARY,
                    subtitle = "$label · $repeatLabel",
                    actionLabel = "去办",
                    actionType = HomeCareActionType.OPEN_TASK,
                    actionTarget = task.id,
                    rowType = HomeCareActionType.OPEN_TASK,
                    rowTarget = task.id
                ),
                urgency = days,
                stable = "task:${task.id}"
            )
        }

        // ---------- 7. 回家看看（到期；成员全部不提醒则跳过） ----------
        val homes = HomeVisitSchedule.homes(
            source.homePlans, overview, source.contactLogs, today
        )
        for (home in homes) {
            if (!home.status.due) continue
            val members = home.members
            if (members.isNotEmpty() && members.all { it.personId in excluded }) continue
            val subject = members.firstOrNull { it.personId !in excluded }
                ?: members.firstOrNull()
            val sub = if (home.status.lastAt != null) {
                "上次回去 ${dateTextFromMillis(home.status.lastAt)}"
            } else {
                "还没有记录过回家"
            }
            add(
                HomeCareItem(
                    id = "home:${home.planId}",
                    kind = HomeCareKind.HOME_VISIT,
                    priority = Priority.HOME_VISIT,
                    personId = subject?.personId,
                    personLabel = subject?.label ?: "家人",
                    title = "该回家看看${home.label}了。",
                    emphasis = null,
                    subtitle = sub,
                    actionLabel = "记一次",
                    actionType = HomeCareActionType.LOG_HOME_VISIT,
                    actionTarget = home.planId,
                    rowType = HomeCareActionType.NONE,
                    rowTarget = null
                ),
                urgency = -home.status.overdueDays,
                stable = "home:${home.planId}"
            )
        }

        // ---------- 去重、每人上限、截断到 6 条 ----------
        val sorted = ranked.sortedWith(
            compareBy<Ranked>({ it.item.priority }, { it.urgency }, { it.stable })
        )
        val out = ArrayList<HomeCareItem>(MAX_VISIBLE)
        val seenIds = HashSet<String>()
        val relationByPerson = HashSet<String>()
        val countByPerson = HashMap<String, Int>()
        var taskCount = 0
        var homeVisitCount = 0
        for (r in sorted) {
            val item = r.item
            if (!seenIds.add(item.id)) continue
            if (item.kind == HomeCareKind.TASK && taskCount >= MAX_TASK_ITEMS) continue
            if (item.kind == HomeCareKind.HOME_VISIT &&
                homeVisitCount >= MAX_HOME_VISIT_ITEMS
            ) continue
            val personId = item.personId
            if (personId != null) {
                val isRelation = item.kind in RELATION_KINDS
                if (isRelation && personId in relationByPerson) continue
                val count = countByPerson[personId] ?: 0
                if (count >= MAX_ITEMS_PER_PERSON) continue
                countByPerson[personId] = count + 1
                if (isRelation) relationByPerson += personId
            }
            if (item.kind == HomeCareKind.TASK) taskCount++
            if (item.kind == HomeCareKind.HOME_VISIT) homeVisitCount++
            out += item
            if (out.size >= MAX_VISIBLE) break
        }
        return out
    }

    /** 生日在标题副句里的日期：农历保留历法原文，公历用 M月D日。 */
    private fun birthdayLabel(
        birthday: BirthdayValue,
        occurrence: LocalDate
    ): String = if (birthday.calendar == CalendarType.LUNAR) {
        LunarFormat.lunarShort(birthday)
            ?: "${occurrence.monthValue}月${occurrence.dayOfMonth}日"
    } else {
        "${occurrence.monthValue}月${occurrence.dayOfMonth}日"
    }
}
