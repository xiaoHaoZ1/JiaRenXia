package io.github.xiaohaoz1.jiarenxia.widget

import android.content.Context
import android.os.UserManager
import io.github.xiaohaoz1.jiarenxia.core.kinship.KinshipKind
import io.github.xiaohaoz1.jiarenxia.core.model.ContactLog
import io.github.xiaohaoz1.jiarenxia.core.model.FamilyTask
import io.github.xiaohaoz1.jiarenxia.core.model.LivingStatus
import io.github.xiaohaoz1.jiarenxia.core.model.RelationshipType
import io.github.xiaohaoz1.jiarenxia.data.BirthdayEntry
import io.github.xiaohaoz1.jiarenxia.data.ContactPlan
import io.github.xiaohaoz1.jiarenxia.data.DateEntry
import io.github.xiaohaoz1.jiarenxia.domain.AffairTimeline
import io.github.xiaohaoz1.jiarenxia.domain.ContactSchedule
import io.github.xiaohaoz1.jiarenxia.domain.FamilyOverview
import io.github.xiaohaoz1.jiarenxia.domain.LifeDays
import io.github.xiaohaoz1.jiarenxia.domain.anniversary.AnniversaryDurations
import io.github.xiaohaoz1.jiarenxia.domain.anniversary.CoupleCounter
import io.github.xiaohaoz1.jiarenxia.domain.anniversary.CoupleCounter.CoupleLine
import io.github.xiaohaoz1.jiarenxia.domain.lunar.BirthdayMath
import io.github.xiaohaoz1.jiarenxia.domain.lunar.LunarCalendar
import io.github.xiaohaoz1.jiarenxia.reminder.TaskSchedule
import io.github.xiaohaoz1.jiarenxia.reminder.UpcomingBirthdays
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

/** 插件行类型（旧版色块已取消，保留类型便于排序与测试断言）。 */
enum class WidgetItemKind { BIRTHDAY, ANNIVERSARY, MEMORIAL, CONTACT, TASK }

/** 桌面插件时间线一行。 */
data class WidgetItem(
    val key: String,
    val kind: WidgetItemKind,
    /** 主文案：“奶奶生日”/“换驾驶证”/“该联系老爸了”。 */
    val title: String,
    /** 副文案：周年/农历原文/关联人/联系间隔，可为空。 */
    val note: String?,
    /** 距今天天数；负数为逾期。 */
    val daysUntil: Int,
    /** 点击深链：personId → 人物详情；taskId → 事项编辑；都空 → 家事页。 */
    val personId: String? = null,
    val taskId: String? = null,
)

/**
 * 纪念卡资料不足时的提示与可点入口。
 * [personId] 非空点开对应人物详情；否则按 [openTab] 打开主界面标签（如家庭页）。
 */
data class WidgetHint(
    val title: String,
    val detail: String? = null,
    val personId: String? = null,
    val openTab: String? = null,
)

/** 插件的空资料兜底提示（[WidgetState.Empty] 时两张 2×2 纪念卡共用）。 */
internal val defaultCoupleHint = WidgetHint(
    title = "添加伴侣和相恋纪念日",
    detail = "填好日期后显示相恋天数",
    openTab = "family",
)
internal val defaultLifeHint = WidgetHint(
    title = "先添加「我」和生日",
    detail = "填好出生年份后显示天数",
    openTab = "family",
)

/** 插件数据状态。 */
sealed interface WidgetState {
    /** 未解锁（Direct Boot）：Room 属凭据保护存储，显示占位。 */
    data object Locked : WidgetState
    /** 近期没有事项，且两张纪念卡都没有可显示的计数。 */
    data object Empty : WidgetState
    /** 读取异常兜底。 */
    data object Error : WidgetState
    data class Ready(
        val items: List<WidgetItem>,
        val couple: CoupleLine? = null,
        /** “我来到这世界第 N 天”；“我”没有确定出生日时为 null。 */
        val life: LifeDays.LifeLine? = null,
        /** 相恋卡资料不足时说明要补什么；[couple] 非空时为 null。 */
        val coupleHint: WidgetHint? = null,
        /** 出生卡资料不足时说明要补什么；[life] 非空时为 null。 */
        val lifeHint: WidgetHint? = null,
    ) : WidgetState
}

/** 4×2 紧凑布局的焦点与两条提醒（纯函数便于单测）。 */
data class CompactTimeline(
    val focus: WidgetItem? = null,
    val reminders: List<WidgetItem> = emptyList(),
    val hasMore: Boolean = false,
)

/**
 * 4×2 选择规则：
 * - 有今天事项时第一条今天事项做大字焦点；存在逾期则给逾期保留一个提醒位；
 * - 今天没有事项时优先逾期，其次最近的未来事项，日期/状态如实显示；
 * - 其余提醒位按“今天剩余 → 未来 → 其余逾期”补齐，最多两条；
 * - 被截掉的事项通过 [CompactTimeline.hasMore] 提示保留完整家事页入口。
 */
internal fun compactTimeline(items: List<WidgetItem>): CompactTimeline {
    if (items.isEmpty()) return CompactTimeline()
    val today = items.filter { it.daysUntil == 0 }
    val overdue = items.filter { it.daysUntil < 0 }
    val future = items.filter { it.daysUntil > 0 }
    val focus: WidgetItem
    val reminders: List<WidgetItem>
    if (today.isNotEmpty()) {
        focus = today.first()
        val restToday = today.drop(1)
        reminders = buildList {
            if (overdue.isNotEmpty()) {
                // 逾期固定占一个位置，另一个位置给最近的下一条。
                add(overdue.first())
                (restToday + future + overdue.drop(1)).firstOrNull()?.let { add(it) }
            } else {
                addAll((restToday + future).take(2))
            }
        }
    } else {
        val ordered = overdue + future
        focus = ordered.first()
        reminders = ordered.drop(1).take(2)
    }
    return CompactTimeline(
        focus = focus,
        reminders = reminders,
        hasMore = items.size > 1 + reminders.size,
    )
}

/**
 * 插件时间线组装：与家事页同口径（生日 + 纪念日/忌日 + 家事 + 联系提醒，
 * 今天到未来 30 天，逾期事项置顶）。[assemble] 为纯函数便于单测。
 */
object WidgetTimeline {

    /** RemoteViews 列表不宜过长。 */
    const val MAX_ROWS = 30

    suspend fun load(context: Context): WidgetState {
        val unlocked = context.getSystemService(UserManager::class.java)
            ?.isUserUnlocked != false
        if (!unlocked) return WidgetState.Locked
        return try {
            val ep = WidgetEntryPoint.of(context)
            assemble(
                birthdays = ep.familyRepository().getBirthdayEntries(),
                dates = ep.familyRepository().getDateEntries(),
                tasks = ep.taskRepository().getTasks(),
                plans = ep.contactRepository().observePlanList().first(),
                logs = ep.contactRepository().observeAllLogs().first(),
                overview = ep.observeOverview().invoke().first(),
                today = LocalDate.now(),
                lunar = ep.lunarCalendar(),
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            WidgetState.Error
        }
    }

    fun assemble(
        birthdays: List<BirthdayEntry>,
        dates: List<DateEntry>,
        tasks: List<FamilyTask>,
        plans: List<ContactPlan>,
        logs: List<ContactLog>,
        overview: FamilyOverview?,
        today: LocalDate,
        lunar: LunarCalendar,
    ): WidgetState {
        val titles = overview?.byId?.mapValues { (_, o) ->
            val k = o.result.kind
            if (k == KinshipKind.UNRELATED || k == KinshipKind.SELF) null
            else o.displayTitle
        }.orEmpty()
        val names = overview?.byId?.mapValues { it.value.person.name }.orEmpty()
        val selfId = overview?.self?.person?.id
        val window = UpcomingBirthdays.WINDOW_DAYS

        val items = mutableListOf<WidgetItem>()

        // 生日（同一人阳历/农历落同一公历日的已合并为一行）
        val bRes = UpcomingBirthdays.build(birthdays, titles, today, lunar)
        for (row in bRes.today + bRes.upcoming) {
            items += WidgetItem(
                key = "b:" + row.person.id,
                kind = WidgetItemKind.BIRTHDAY,
                title = (row.title ?: row.person.name) + "生日",
                note = if (row.merged) "双历同日" else row.lunarText,
                daysUntil = row.daysUntil,
                personId = row.person.id,
            )
        }

        // 纪念日 / 忌日
        val (dToday, dNext) = AffairTimeline.dateRows(dates, titles, today, lunar, overview)
        for (row in dToday + dNext) {
            items += WidgetItem(
                key = "d:" + row.personId + ":" + row.kind + ":" + row.occurrence + ":" + (row.milestoneDays ?: 0),
                kind = if (row.kind.isCoupleShared) {
                    WidgetItemKind.ANNIVERSARY
                } else {
                    WidgetItemKind.MEMORIAL
                },
                title = row.label,
                note = listOfNotNull(row.yearLabel, row.lunarText)
                    .joinToString(" · ").ifEmpty { null },
                daysUntil = row.daysUntil,
                personId = row.personId,
            )
        }

        // 联系提醒：到期未联系的家人（均归入“今天”）
        val logsBy = logs.groupBy { it.personId }
        for (plan in plans) {
            val person = overview?.byId?.get(plan.personId)?.person
            if (!ContactSchedule.eligible(person)) continue
            val status = ContactSchedule.status(
                logsBy[plan.personId].orEmpty(), plan.intervalDays,
                plan.createdAt, today)
            if (!status.due) continue
            val label = titles[plan.personId] ?: names[plan.personId] ?: continue
            items += WidgetItem(
                key = "c:" + plan.personId,
                kind = WidgetItemKind.CONTACT,
                title = "该联系" + label + "了",
                note = status.daysSinceLast?.let { "已经 " + it + " 天没联系" }
                    ?: "还没联系过",
                daysUntil = 0,
                personId = plan.personId,
            )
        }

        // 家事任务：未办且当期落在窗口内（逾期的 daysUntil<0 排在最前）
        for (t in tasks) {
            if (t.done) continue
            val days = TaskSchedule.daysUntil(t, today)
            if (days > window) continue
            val label = t.personId?.let { pid ->
                if (pid == selfId) "我" else titles[pid] ?: names[pid]
            }
            items += WidgetItem(
                key = "t:" + t.id,
                kind = WidgetItemKind.TASK,
                title = t.title,
                note = label,
                daysUntil = days,
                taskId = t.id,
            )
        }

        val couple = CoupleCounter.counter(dates, overview, today, lunar)
        val life = LifeDays.line(birthdays, today, lunar)
        val effectiveSelfId = selfId
            ?: birthdays.firstOrNull { it.person.isSelf }?.person?.id
            ?: dates.firstOrNull { it.person.isSelf }?.person?.id
        val coupleHint = if (couple == null) {
            coupleMissingHint(dates, overview, effectiveSelfId, today, lunar)
        } else null
        val lifeHint = if (life == null) {
            lifeMissingHint(birthdays, effectiveSelfId, today, lunar)
        } else null
        val hasAnyProfile = overview != null ||
            birthdays.isNotEmpty() || dates.isNotEmpty() ||
            tasks.isNotEmpty() || plans.isNotEmpty() || logs.isNotEmpty()
        if (items.isEmpty() && couple == null && life == null && !hasAnyProfile) {
            return WidgetState.Empty
        }
        items.sortWith(compareBy({ it.daysUntil }, { it.kind.ordinal }, { it.title }))
        return WidgetState.Ready(
            items = items.take(MAX_ROWS),
            couple = couple,
            life = life,
            coupleHint = coupleHint,
            lifeHint = lifeHint,
        )
    }

    /** 出生卡缺什么资料：区分没有“我”、没填生日、缺年份、双历冲突或日期晚于今天。 */
    private fun lifeMissingHint(
        birthdays: List<BirthdayEntry>,
        selfId: String?,
        today: LocalDate,
        lunar: LunarCalendar,
    ): WidgetHint {
        val mine = birthdays.filter { it.person.isSelf }
        if (mine.isEmpty()) {
            return if (selfId == null) {
                WidgetHint(
                    title = "先添加「我」和生日",
                    detail = "填好出生年份后显示天数",
                    openTab = "family",
                )
            } else {
                WidgetHint(
                    title = "补上「我」的生日",
                    detail = "需要填写出生日期和年份",
                    personId = selfId,
                )
            }
        }
        val personId = selfId ?: mine.first().person.id
        val resolved = BirthdayMath.resolveBirthDate(mine.map { it.birthday }, lunar)
        val born = resolved.date
        return when {
            resolved.conflict -> WidgetHint(
                title = "「我」的生日信息对不上",
                detail = "阳历与农历不一致，点按核对",
                personId = personId,
            )
            born == null -> WidgetHint(
                title = "补上「我」的出生年份",
                detail = "生日需要完整的年、月、日",
                personId = personId,
            )
            born.isAfter(today) -> WidgetHint(
                title = "核对「我」的出生日期",
                detail = "出生日期不能晚于今天",
                personId = personId,
            )
            else -> WidgetHint(
                title = "补全「我」的生日资料",
                detail = "点按编辑生日",
                personId = personId,
            )
        }
    }

    /** 相恋卡缺什么资料：区分没有“我”、没有伴侣/纪念日、缺年份或起始日晚于今天。 */
    private fun coupleMissingHint(
        dates: List<DateEntry>,
        overview: FamilyOverview?,
        selfId: String?,
        today: LocalDate,
        lunar: LunarCalendar,
    ): WidgetHint {
        val selfCouple = dates.filter {
            it.type.isCoupleShared && (it.person.isSelf || it.partnerIsSelf)
        }
        val partnerFromEntries = selfCouple.firstNotNullOfOrNull { e ->
            val pid = if (e.person.isSelf) e.partnerId else e.person.id
            val status = pid?.let { overview?.byId?.get(it)?.person?.livingStatus }
            if (pid != null && (status == null || status == LivingStatus.ALIVE)) pid else null
        }
        val partnerFromGraph = selfId?.let { sid ->
            overview?.graph?.relationships
                ?.firstOrNull {
                    it.type == RelationshipType.SPOUSE &&
                        (it.sourcePersonId == sid || it.targetPersonId == sid)
                }
                ?.let { if (it.sourcePersonId == sid) it.targetPersonId else it.sourcePersonId }
        }
        val partnerId = partnerFromEntries ?: partnerFromGraph
        if (selfId == null) {
            return WidgetHint(
                title = "先添加「我」和伴侣",
                detail = "填好相恋纪念日后显示天数",
                openTab = "family",
            )
        }
        if (selfCouple.isEmpty()) {
            return if (partnerId == null) {
                WidgetHint(
                    title = "添加伴侣和相恋纪念日",
                    detail = "填好日期后显示相恋天数",
                    openTab = "family",
                )
            } else {
                WidgetHint(
                    title = "补上你们的相恋纪念日",
                    detail = "需要填写日期和年份",
                    personId = partnerId,
                )
            }
        }
        val starts = selfCouple.mapNotNull { AnniversaryDurations.startDate(it.date, lunar) }
        val missingYear = starts.size < selfCouple.size
        val allFuture = starts.isNotEmpty() && starts.none { !it.isAfter(today) }
        return when {
            missingYear -> WidgetHint(
                title = "补上纪念日的年份",
                detail = "相恋纪念日需要完整日期",
                personId = partnerId,
            )
            allFuture -> WidgetHint(
                title = "核对相恋纪念日日期",
                detail = "纪念日不能晚于今天",
                personId = partnerId,
            )
            else -> WidgetHint(
                title = "补全相恋纪念日资料",
                detail = "点按编辑纪念日",
                personId = partnerId,
            )
        }
    }
}
