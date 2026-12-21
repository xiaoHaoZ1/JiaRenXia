package io.github.xiaohaoz1.jiarenxia.screenshots

import io.github.xiaohaoz1.jiarenxia.core.model.BirthdayValue
import io.github.xiaohaoz1.jiarenxia.core.model.CalendarType
import io.github.xiaohaoz1.jiarenxia.core.model.ContactLog
import io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod
import io.github.xiaohaoz1.jiarenxia.core.model.FamilyTask
import io.github.xiaohaoz1.jiarenxia.core.model.Gender
import io.github.xiaohaoz1.jiarenxia.core.model.ImportantDateType
import io.github.xiaohaoz1.jiarenxia.core.model.LivingStatus
import io.github.xiaohaoz1.jiarenxia.core.model.MedUsage
import io.github.xiaohaoz1.jiarenxia.core.model.Medication
import io.github.xiaohaoz1.jiarenxia.core.model.PartialDate
import io.github.xiaohaoz1.jiarenxia.core.model.Person
import io.github.xiaohaoz1.jiarenxia.core.model.Pregnancy
import io.github.xiaohaoz1.jiarenxia.core.model.PregnancyStatus
import io.github.xiaohaoz1.jiarenxia.core.model.TaskCompletion
import io.github.xiaohaoz1.jiarenxia.core.model.TaskKind
import io.github.xiaohaoz1.jiarenxia.core.model.TaskRepeat
import io.github.xiaohaoz1.jiarenxia.data.BirthdayEntry
import io.github.xiaohaoz1.jiarenxia.data.ContactPlan
import io.github.xiaohaoz1.jiarenxia.data.DateEntry
import io.github.xiaohaoz1.jiarenxia.data.HomePlan
import io.github.xiaohaoz1.jiarenxia.domain.FamilyReview
import io.github.xiaohaoz1.jiarenxia.domain.ReviewSource
import io.github.xiaohaoz1.jiarenxia.domain.buildReview
import io.github.xiaohaoz1.jiarenxia.domain.calendar.CalendarAggregator
import io.github.xiaohaoz1.jiarenxia.domain.calendar.CalendarFilter
import io.github.xiaohaoz1.jiarenxia.domain.calendar.CalendarSource
import io.github.xiaohaoz1.jiarenxia.domain.lunar.TableLunarCalendar
import io.github.xiaohaoz1.jiarenxia.domain.tomb.TombPrefs
import io.github.xiaohaoz1.jiarenxia.ui.calendar.CalendarPersonOption
import io.github.xiaohaoz1.jiarenxia.ui.calendar.CalendarUiState
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** 家庭日历与回顾截图的合成家庭（全部虚构姓名，固定 2026-12-20）。 */
internal object CalendarFixtures {
    val today: LocalDate = LocalDate.of(2026, 12, 20)
    val zone: ZoneId = ZoneId.systemDefault()
    val lunar = TableLunarCalendar()

    val me = Person("me", "林川", Gender.MALE, isSelf = true)
    val mom = Person("mom", "周婉清", Gender.FEMALE)
    val dad = Person("dad", "林建国", Gender.MALE)
    val wife = Person("wife", "苏念安", Gender.FEMALE)
    val sister = Person("sister", "林知夏", Gender.FEMALE)
    val grandma = Person("grandma", "沈玉兰", Gender.FEMALE)
    val waipo = Person("waipo", "王秀珍", Gender.FEMALE)
    val grandpa = Person("grandpa", "林福安", Gender.MALE, livingStatus = LivingStatus.DECEASED)

    val people = listOf(me, mom, dad, wife, sister, grandma, waipo, grandpa)
    val labels = mapOf(
        "me" to "我", "mom" to "妈妈", "dad" to "爸爸", "wife" to "妻子",
        "sister" to "妹妹", "grandma" to "奶奶", "waipo" to "外婆", "grandpa" to "爷爷"
    )
    val persons = listOf(
        CalendarPersonOption("me", "我"), CalendarPersonOption("mom", "妈妈"),
        CalendarPersonOption("dad", "爸爸"), CalendarPersonOption("wife", "妻子"),
        CalendarPersonOption("sister", "妹妹"), CalendarPersonOption("grandma", "奶奶"),
        CalendarPersonOption("waipo", "外婆")
    )

    fun at(date: LocalDate, hour: Int = 10): Long =
        date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun log(id: String, personId: String, date: LocalDate, method: ContactMethod,
                    note: String? = null) =
        ContactLog(id, personId, at(date, 10), method, note)

    fun source(heavy: Boolean = false): CalendarSource {
        val birthdays = listOf(
            BirthdayEntry(mom, BirthdayValue(PartialDate(1964, 12, 20)), true),
            BirthdayEntry(dad, BirthdayValue(PartialDate(1962, 12, 10)), true),
            BirthdayEntry(wife, BirthdayValue(PartialDate(1992, 12, 8)), true),
            BirthdayEntry(sister, BirthdayValue(PartialDate(1996, 12, 18)), true),
            BirthdayEntry(grandma, BirthdayValue(PartialDate(1945, 12, 22)), true),
            BirthdayEntry(waipo, BirthdayValue(PartialDate(1948, 12, 15)), true)
        )
        val dates = listOf(
            DateEntry(ImportantDateType.WEDDING_ANNIVERSARY, mom,
                BirthdayValue(PartialDate(1990, 12, 12)), true,
                partnerId = "dad", partnerName = "林建国"),
            DateEntry(ImportantDateType.DATING_ANNIVERSARY, me,
                BirthdayValue(PartialDate(2016, 12, 24)), true,
                partnerId = "wife", partnerName = "苏念安")
        )
        val tasks = mutableListOf(
            FamilyTask("t-review", "dad", TaskKind.CHECKUP, "陪爸爸去医院复查",
                LocalDate.of(2026, 12, 20), TaskRepeat.NONE),
            FamilyTask("t-fee", null, TaskKind.CUSTOM, "缴水电费",
                LocalDate.of(2026, 12, 28), TaskRepeat.MONTHLY),
            FamilyTask("t-old", "mom", TaskKind.CHECKUP, "妈妈的体检",
                LocalDate.of(2026, 11, 10), TaskRepeat.NONE, done = true,
                amountFen = 68000),
            FamilyTask("t-insurance", "dad", TaskKind.INSURANCE_PREMIUM, "爸爸的保险缴费",
                LocalDate.of(2027, 1, 15), TaskRepeat.YEARLY)
        )
        if (heavy) {
            repeat(10) { i ->
                tasks += FamilyTask(
                    "t-heavy-$i", listOf("mom", "dad", "wife", "sister")[i % 4],
                    TaskKind.CUSTOM, "今天要办的第 ${i + 1} 件家事",
                    LocalDate.of(2026, 12, 20), TaskRepeat.NONE
                )
            }
        }
        val completions = mutableListOf(
            TaskCompletion("c1", "t-old", "mom", "妈妈的体检",
                LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 12),
                TaskKind.CHECKUP, TaskRepeat.NONE, 0, 68000, 1),
            TaskCompletion("c-deleted", "t-gone", "dad", "换身份证",
                LocalDate.of(2026, 11, 18), LocalDate.of(2026, 11, 20),
                TaskKind.ID_EXPIRY, TaskRepeat.NONE, 0, null, 1, legacy = true),
            TaskCompletion("c-property", "t-property", null, "缴物业费",
                LocalDate.of(2026, 11, 25), LocalDate.of(2026, 11, 25),
                TaskKind.CUSTOM, TaskRepeat.MONTHLY, 2, 32000, 1),
            TaskCompletion("c2", "t-fee", null, "缴水电费",
                LocalDate.of(2026, 12, 8), LocalDate.of(2026, 12, 9),
                TaskKind.CUSTOM, TaskRepeat.MONTHLY, 1, 18600, 1)
        )
        if (heavy) {
            repeat(12) { i ->
                completions += TaskCompletion(
                    "c-heavy-$i", "t-review", "mom", "已办的第 ${i + 1} 件家事",
                    LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 20),
                    TaskKind.CUSTOM, TaskRepeat.NONE, 0, null, 1
                )
            }
        }
        val plans = listOf(
            ContactPlan("waipo", 7, at(LocalDate.of(2026, 11, 1))),
            ContactPlan("grandma", 14, at(LocalDate.of(2026, 11, 1))),
            ContactPlan("mom", 7, at(LocalDate.of(2026, 11, 1)))
        )
        val logs = mutableListOf(
            log("l1", "mom", LocalDate.of(2026, 11, 3), ContactMethod.CALL),
            log("l2", "dad", LocalDate.of(2026, 11, 12), ContactMethod.VISIT),
            log("l3", "sister", LocalDate.of(2026, 11, 20), ContactMethod.MESSAGE),
            log("l4", "waipo", LocalDate.of(2026, 12, 13), ContactMethod.CALL),
            log("l5", "grandma", LocalDate.of(2026, 12, 10), ContactMethod.MESSAGE),
            log("l6", "mom", LocalDate.of(2026, 12, 18), ContactMethod.CALL),
            log("l7", "dad", LocalDate.of(2026, 12, 5), ContactMethod.MESSAGE),
            log("l8", "wife", LocalDate.of(2026, 12, 8), ContactMethod.VISIT)
        )
        if (heavy) {
            repeat(8) { i ->
                logs += log("l-heavy-$i", "wife", LocalDate.of(2026, 12, 20),
                    ContactMethod.entries[i % ContactMethod.entries.size])
            }
        }
        val homes = listOf(
            HomePlan("h1", listOf("mom", "dad"), 14, at(LocalDate.of(2026, 11, 1)))
        )
        val meds = listOf(
            Medication("m1", "grandma", "降压药", "1 片", "5mg", null,
                MedUsage.LONG_TERM, null,
                LocalDate.of(2026, 11, 2).toEpochDay(), null, null,
                LocalDate.of(2026, 12, 20).toEpochDay(), null),
            Medication("m2", "dad", "消炎药", "1 粒", null, null,
                MedUsage.SHORT_COURSE, 5,
                LocalDate.of(2026, 12, 17).toEpochDay(), null, null, null, null),
            Medication("m3", "mom", "维生素", null, null, null,
                MedUsage.SHORT_COURSE, 14,
                LocalDate.of(2026, 11, 15).toEpochDay(), null, null, null,
                LocalDate.of(2026, 11, 28).toEpochDay())
        )
        val pregnancies = listOf(
            Pregnancy("p1", "sister", LocalDate.of(2026, 12, 30), null,
                PregnancyStatus.ACTIVE, null),
            Pregnancy("p2", "wife", LocalDate.of(2026, 12, 6), null,
                PregnancyStatus.BORN, LocalDate.of(2026, 12, 6))
        )
        return CalendarSource(
            people = people, labels = labels, birthdays = birthdays, dates = dates,
            tasks = tasks, completions = completions, contactPlans = plans,
            contactLogs = logs, homePlans = homes, medications = meds,
            pregnancies = pregnancies, babyCelebrations = emptyList(),
            tombEnabled = true,
            tombMourners = listOf(
                io.github.xiaohaoz1.jiarenxia.domain.tomb.TombMourner(
                    "grandpa", "爷爷", "林福安", defaultOn = true
                )
            ),
            tombPrefs = TombPrefs(),
            today = today, zone = zone, lunar = lunar
        )
    }

    fun state(
        month: YearMonth = YearMonth.of(2026, 12),
        selected: LocalDate = today,
        filter: CalendarFilter = CalendarFilter.ALL,
        personFilter: String? = null,
        showContactHistory: Boolean = true,
        heavy: Boolean = false
    ): CalendarUiState {
        val source = source(heavy)
        return CalendarUiState(
            loading = false,
            month = month,
            selectedDate = selected,
            today = today,
            filter = filter,
            personFilter = personFilter,
            showContactHistory = showContactHistory,
            calendarMonth = CalendarAggregator.month(
                source, month, filter, personFilter, showContactHistory
            ),
            persons = persons
        )
    }

    /** 回顾截图数据：多年/多月联系、每期完成历史与用药记录。 */
    fun reviewSource(): ReviewSource {
        val tasks = source().tasks
        val completions = (1..24).map { i ->
            val month = ((i - 1) % 11) + 1
            val day = minOf(2 + (i * 3) % 24, 27)
            val date = LocalDate.of(2026, month, day)
            TaskCompletion(
                id = "rc$i", taskId = if (i % 3 == 0) "t-fee" else "t-review",
                personId = listOf("mom", "dad", null)[i % 3],
                title = listOf("妈妈的体检", "陪爸爸复查", "缴水电费")[i % 3],
                scheduledDate = date.minusDays(4), completedDate = date,
                kind = TaskKind.CUSTOM,
                repeat = if (i % 2 == 0) TaskRepeat.MONTHLY else TaskRepeat.NONE,
                periodIndex = i / 2, amountFen = if (i % 4 == 0) 68000 else null,
                createdAt = i.toLong(), legacy = i <= 2
            )
        }
        val logs = (1..36).map { i ->
            val month = ((i - 1) % 12) + 1
            val date = LocalDate.of(2026, month, minOf(3 + (i * 5) % 24, 27))
            ContactLog(
                id = "rl$i", personId = listOf("mom", "dad", "wife", "sister")[i % 4],
                atMillis = at(date, 9 + i % 8),
                method = ContactMethod.entries[i % ContactMethod.entries.size],
                note = if (i % 3 == 0) "聊了最近的身体情况" else null
            )
        }
        return ReviewSource(
            people = people, logs = logs, tasks = tasks,
            birthdays = source().birthdays, dates = source().dates,
            medicines = source().medications, completions = completions
        )
    }

    fun monthReview(): FamilyReview = buildReview(
        reviewSource(), null, false, 1,
        today.atTime(19, 0).atZone(zone).toInstant().toEpochMilli(), zone, lunar
    )

    fun yearReview(): FamilyReview = buildReview(
        reviewSource(), null, true, 0,
        today.atTime(19, 0).atZone(zone).toInstant().toEpochMilli(), zone, lunar
    )

    fun personalReview(): FamilyReview = buildReview(
        reviewSource(), "mom", false, 0,
        today.atTime(19, 0).atZone(zone).toInstant().toEpochMilli(), zone, lunar
    )
}
