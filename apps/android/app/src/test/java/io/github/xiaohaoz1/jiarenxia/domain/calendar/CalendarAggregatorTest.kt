package io.github.xiaohaoz1.jiarenxia.domain.calendar

import io.github.xiaohaoz1.jiarenxia.core.model.BabyCelebration
import io.github.xiaohaoz1.jiarenxia.core.model.BabyCelebrationKind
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
import io.github.xiaohaoz1.jiarenxia.domain.lunar.BirthdayMath
import io.github.xiaohaoz1.jiarenxia.domain.lunar.TableLunarCalendar
import io.github.xiaohaoz1.jiarenxia.domain.tomb.TombDay
import io.github.xiaohaoz1.jiarenxia.domain.tomb.TombMourner
import io.github.xiaohaoz1.jiarenxia.domain.tomb.TombPrefs
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 家庭日历聚合：月份范围、农历规则、历史/未来语义、筛选、去重与性能。 */
class CalendarAggregatorTest {

    private val lunar = TableLunarCalendar()
    private val zone = ZoneId.of("Asia/Shanghai")
    private val today = LocalDate.of(2026, 12, 20)

    private val me = Person("me", "林川", Gender.MALE, isSelf = true)
    private val mom = Person("mom", "周婉清", Gender.FEMALE)
    private val dad = Person("dad", "林建国", Gender.MALE)
    private val people = listOf(me, mom, dad)
    private val labels = mapOf("me" to "我", "mom" to "妈妈", "dad" to "爸爸")

    private fun at(date: LocalDate, hour: Int = 10): Long =
        date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun base(
        birthdays: List<BirthdayEntry> = emptyList(),
        dates: List<DateEntry> = emptyList(),
        tasks: List<FamilyTask> = emptyList(),
        completions: List<TaskCompletion> = emptyList(),
        plans: List<ContactPlan> = emptyList(),
        logs: List<ContactLog> = emptyList(),
        homes: List<HomePlan> = emptyList(),
        meds: List<Medication> = emptyList(),
        pregnancies: List<Pregnancy> = emptyList(),
        celebrations: List<BabyCelebration> = emptyList(),
        tombEnabled: Boolean = false,
        mourners: List<TombMourner> = emptyList(),
        tombPrefs: TombPrefs = TombPrefs(),
        atToday: LocalDate = today
    ) = CalendarSource(
        people = people, labels = labels, birthdays = birthdays, dates = dates,
        tasks = tasks, completions = completions, contactPlans = plans,
        contactLogs = logs, homePlans = homes, medications = meds,
        pregnancies = pregnancies, babyCelebrations = celebrations,
        tombEnabled = tombEnabled, tombMourners = mourners,
        tombPrefs = tombPrefs, today = atToday, zone = zone, lunar = lunar
    )

    private fun FamilyTask.events(
        source: CalendarSource, month: YearMonth = YearMonth.from(anchorDate)
    ) = CalendarAggregator.month(source, month).eventsByDay.values.flatten()
        .filter { it.taskId == id }

    @Test
    fun 阳历生日与2月29日在平年闰年沿用既有规则() {
        val b229 = BirthdayEntry(
            mom, BirthdayValue(PartialDate(2000, 2, 29)), true
        )
        val s = base(birthdays = listOf(b229))
        val feb2026 = CalendarAggregator.month(s, YearMonth.of(2026, 2))
        val ev2026 = feb2026.eventsOn(LocalDate.of(2026, 2, 28))
            .filter { it.kind == CalendarEventKind.BIRTHDAY }
        assertEquals(1, ev2026.size)
        assertEquals("妈妈的生日", ev2026.single().title)
        val feb2024 = CalendarAggregator.month(s, YearMonth.of(2024, 2))
        assertEquals(1, feb2024.eventsOn(LocalDate.of(2024, 2, 29))
            .count { it.kind == CalendarEventKind.BIRTHDAY })
        assertTrue(feb2024.eventsOn(LocalDate.of(2024, 2, 28))
            .none { it.kind == CalendarEventKind.BIRTHDAY })
    }

    @Test
    fun 农历生日复用BirthdayMath且闰月规则一致() {
        val lunarBirthday = BirthdayEntry(
            mom,
            BirthdayValue(PartialDate(1964, 8, 15), CalendarType.LUNAR),
            true
        )
        val leapBirthday = BirthdayEntry(
            dad,
            BirthdayValue(PartialDate(null, 6, 1), CalendarType.LUNAR, leapMonth = true),
            true
        )
        val s = base(birthdays = listOf(lunarBirthday, leapBirthday))
        val expectedMom = BirthdayMath.nextOccurrence(
            lunarBirthday.birthday, LocalDate.of(2026, 1, 1), lunar
        )!!
        val m = CalendarAggregator.month(s, YearMonth.from(expectedMom))
        val momEv = m.eventsOn(expectedMom).filter { it.personId == "mom" }
        assertEquals(1, momEv.size)
        assertEquals("农历八月十五", momEv.single().lunarText)

        // 2025 农历闰六月：闰月生日应在闰六月，且与算法结果一致
        val expectedLeap = BirthdayMath.nextOccurrence(
            leapBirthday.birthday, LocalDate.of(2025, 1, 1), lunar
        )!!
        val leapMonth = CalendarAggregator.month(s, YearMonth.from(expectedLeap))
        val dadEv = leapMonth.eventsOn(expectedLeap).filter { it.personId == "dad" }
        assertEquals(1, dadEv.size)
        // 2026 无闰六月：按普通六月初一处理
        val expectedPlain = BirthdayMath.nextOccurrence(
            leapBirthday.birthday, LocalDate.of(2026, 1, 1), lunar
        )!!
        assertEquals(1, CalendarAggregator.month(s, YearMonth.from(expectedPlain))
            .eventsOn(expectedPlain).count { it.personId == "dad" })
    }

    @Test
    fun 跨月跨年任务只落在本年月不扩散() {
        val dec = FamilyTask(
            "t-dec", "mom", TaskKind.CUSTOM, "年底缴费",
            LocalDate.of(2026, 12, 31), TaskRepeat.NONE
        )
        val jan = FamilyTask(
            "t-jan", null, TaskKind.CUSTOM, "新年体检",
            LocalDate.of(2027, 1, 5), TaskRepeat.YEARLY
        )
        val s = base(tasks = listOf(dec, jan))
        val decMonth = CalendarAggregator.month(s, YearMonth.of(2026, 12))
        assertEquals(1, decMonth.eventsOn(LocalDate.of(2026, 12, 31)).size)
        assertTrue(decMonth.eventsByDay.values.flatten().none { it.taskId == "t-jan" })
        val janMonth = CalendarAggregator.month(s, YearMonth.of(2027, 1))
        assertEquals(1, janMonth.eventsOn(LocalDate.of(2027, 1, 5)).size)
        assertTrue(janMonth.eventsByDay.values.flatten().none { it.taskId == "t-dec" })
        val future = CalendarAggregator.month(s, YearMonth.of(2028, 1))
            .eventsOn(LocalDate.of(2028, 1, 5)).single { it.taskId == "t-jan" }
        assertTrue(future.subtitle!!.contains("第2期（预计）"))
        assertFalse(future.isHistory)
        assertEquals(0, jan.periodIndex)
    }

    @Test
    fun 过去日期不复制今天待办_未来只展示当前安排() {
        val overdue = FamilyTask(
            "t-over", "mom", TaskKind.CUSTOM, "逾期体检",
            LocalDate.of(2026, 11, 15), TaskRepeat.MONTHLY, periodIndex = 0
        )
        val completions = listOf(
            TaskCompletion(
                id = "c1", taskId = "t-over", personId = "mom", title = "逾期体检",
                scheduledDate = LocalDate.of(2026, 10, 15),
                completedDate = LocalDate.of(2026, 10, 18),
                kind = TaskKind.CUSTOM, repeat = TaskRepeat.MONTHLY,
                periodIndex = 0, amountFen = 6800, createdAt = 1
            )
        )
        val s = base(tasks = listOf(overdue), completions = completions)
        // 11 月：逾期待办不复制到过去的到期日；10 月历史完成仍在 10/18
        val nov = CalendarAggregator.month(s, YearMonth.of(2026, 11))
        assertTrue(nov.eventsByDay.values.flatten().none { it.taskId == "t-over" })
        val oct = CalendarAggregator.month(s, YearMonth.of(2026, 10))
        val done = oct.eventsOn(LocalDate.of(2026, 10, 18)).single { it.taskId == "t-over" }
        assertEquals(CalendarEventKind.TASK_DONE, done.kind)
        assertTrue(done.isHistory)
        assertTrue(done.taskExists) // 任务模板仍在（当前逾期待办）
        assertEquals("已办 · 逾期体检", done.title)
        assertTrue(done.subtitle!!.contains("68.00 元") || done.subtitle!!.contains("68 元"))
        assertTrue(done.subtitle!!.contains("原定10月15日"))
        // 12 月今天：逾期只出现在今天
        val dec = CalendarAggregator.month(s, YearMonth.of(2026, 12))
        val dueToday = dec.eventsOn(today).single { it.taskId == "t-over" }
        assertEquals(CalendarEventKind.TASK_OVERDUE, dueToday.kind)
        assertTrue(dueToday.subtitle!!.contains("已逾期 35 天"))
        assertTrue(dec.eventsOn(LocalDate.of(2026, 12, 15)).isEmpty())
    }

    @Test
    fun 联系周期与历史记录_可关闭历史且预测不当事实() {
        val logs = listOf(
            ContactLog("l-mom-old", "mom", at(LocalDate.of(2026, 12, 1)),
                ContactMethod.CALL, null),
            ContactLog("l-mom-new", "mom", at(LocalDate.of(2026, 12, 18)),
                ContactMethod.MESSAGE, "问候"),
            ContactLog("l-dad", "dad", at(LocalDate.of(2026, 12, 1)),
                ContactMethod.VISIT, null)
        )
        val plans = listOf(
            ContactPlan("mom", 7, at(LocalDate.of(2026, 11, 1))),
            ContactPlan("dad", 7, at(LocalDate.of(2026, 11, 1)))
        )
        val homes = listOf(
            HomePlan("h1", listOf("mom", "dad"), 30, at(LocalDate.of(2026, 11, 1)))
        )
        val s = base(logs = logs, plans = plans, homes = homes)
        val dec = CalendarAggregator.month(s, YearMonth.of(2026, 12))
        // 妈妈最近 12/18 → 下次 12/25（未来安排）
        val momDue = dec.eventsOn(LocalDate.of(2026, 12, 25))
            .single { it.kind == CalendarEventKind.CONTACT_DUE }
        assertEquals("该联系妈妈了", momDue.title)
        assertFalse(momDue.isHistory)
        // 爸爸最近 12/1 → 12/8 已逾期 → 只显示在今天（12/20）
        assertTrue(dec.eventsOn(LocalDate.of(2026, 12, 8)).none {
            it.kind == CalendarEventKind.CONTACT_DUE
        })
        val dadOverdue = dec.eventsOn(today)
            .single { it.kind == CalendarEventKind.CONTACT_DUE }
        assertEquals("dad", dadOverdue.personId)
        // 回家看看：成员最近见面 12/1 → 12/31
        val homeDue = dec.eventsOn(LocalDate.of(2026, 12, 31))
            .single { it.kind == CalendarEventKind.HOME_DUE }
        assertTrue(homeDue.title.startsWith("该回家看看"))
        assertTrue(homeDue.title.endsWith("了"))
        // 历史联系记录：开启时显示，关闭后不显示，但周期安排仍在
        assertEquals(3, dec.eventsByDay.values.flatten()
            .count { it.kind == CalendarEventKind.CONTACT_HISTORY })
        val hidden = CalendarAggregator.month(s, YearMonth.of(2026, 12),
            showContactHistory = false)
        assertEquals(0, hidden.eventsByDay.values.flatten()
            .count { it.kind == CalendarEventKind.CONTACT_HISTORY })
        assertNotNull(hidden.eventsOn(LocalDate.of(2026, 12, 25))
            .firstOrNull { it.kind == CalendarEventKind.CONTACT_DUE })
    }

    @Test
    fun 用药节点与孕期数据_产检事项只展示一次() {
        val longMed = Medication(
            id = "m1", personId = "mom", name = "降压药", dose = null, spec = null,
            meal = null, usage = MedUsage.LONG_TERM, courseDays = null,
            startEpochDay = LocalDate.of(2026, 12, 1).toEpochDay(),
            purpose = null, note = null,
            refillEpochDay = LocalDate.of(2026, 12, 25).toEpochDay(),
            stoppedEpochDay = null
        )
        val stoppedMed = Medication(
            id = "m2", personId = "dad", name = "消炎药", dose = null, spec = null,
            meal = null, usage = MedUsage.SHORT_COURSE, courseDays = 5,
            startEpochDay = LocalDate.of(2026, 12, 1).toEpochDay(),
            purpose = null, note = null, refillEpochDay = null,
            stoppedEpochDay = LocalDate.of(2026, 12, 10).toEpochDay()
        )
        val futureCourse = Medication(
            id = "m3", personId = "dad", name = "疗程药", dose = null, spec = null,
            meal = null, usage = MedUsage.SHORT_COURSE, courseDays = 5,
            startEpochDay = LocalDate.of(2026, 12, 18).toEpochDay(),
            purpose = null, note = null, refillEpochDay = null, stoppedEpochDay = null
        )
        val activePreg = Pregnancy(
            id = "p1", personId = "mom", dueDate = LocalDate.of(2026, 12, 28),
            lmpDate = null, status = PregnancyStatus.ACTIVE, endedOn = null
        )
        val bornPreg = Pregnancy(
            id = "p2", personId = "dad", dueDate = LocalDate.of(2026, 12, 1),
            lmpDate = null, status = PregnancyStatus.BORN,
            endedOn = LocalDate.of(2026, 12, 15)
        )
        val prenatal = FamilyTask(
            "t-prenatal", "mom", TaskKind.CHECKUP, "妈妈的产检",
            LocalDate.of(2026, 12, 22), TaskRepeat.NONE, pregnancyId = "p1"
        )
        val s = base(
            tasks = listOf(prenatal),
            meds = listOf(longMed, stoppedMed, futureCourse),
            pregnancies = listOf(activePreg, bornPreg),
            celebrations = listOf(
                BabyCelebration("dad", BabyCelebrationKind.HUNDRED_DAYS,
                    LocalDate.of(2026, 12, 19).toEpochDay())
            )
        )
        val dec = CalendarAggregator.month(s, YearMonth.of(2026, 12))
        // 用药：开始/停用为历史记录，拿药与未来疗程为安排；过去疗程节点不预测
        assertTrue(dec.eventsOn(LocalDate.of(2026, 12, 1))
            .any { it.kind == CalendarEventKind.MED_START && it.isHistory })
        assertTrue(dec.eventsOn(LocalDate.of(2026, 12, 10))
            .any { it.kind == CalendarEventKind.MED_STOP && it.isHistory })
        assertTrue(dec.eventsOn(LocalDate.of(2026, 12, 25))
            .any { it.kind == CalendarEventKind.MED_REFILL && !it.isHistory })
        assertTrue(dec.eventsOn(LocalDate.of(2026, 12, 5))
            .none { it.kind == CalendarEventKind.MED_COURSE_END })
        assertTrue(dec.eventsOn(LocalDate.of(2026, 12, 22))
            .any { it.kind == CalendarEventKind.MED_COURSE_END })
        // 孕期：预产期/出生记录；产检只由事项产生一次
        assertTrue(dec.eventsOn(LocalDate.of(2026, 12, 28))
            .any { it.kind == CalendarEventKind.PREGNANCY_DUE })
        assertTrue(dec.eventsOn(LocalDate.of(2026, 12, 15))
            .any { it.kind == CalendarEventKind.BIRTH && it.isHistory })
        assertEquals(1, dec.eventsByDay.values.flatten().count { it.taskId == "t-prenatal" })
        assertTrue(dec.eventsOn(LocalDate.of(2026, 12, 19))
            .any { it.kind == CalendarEventKind.BABY_CELEBRATION })
    }

    @Test
    fun 纪念日祭扫与家人筛选() {
        val wedding = DateEntry(
            type = ImportantDateType.WEDDING_ANNIVERSARY,
            person = mom,
            date = BirthdayValue(PartialDate(2010, 12, 12)),
            reminderEnabled = true,
            partnerId = "dad", partnerName = "林建国"
        )
        val death = DateEntry(
            type = ImportantDateType.DEATH_ANNIVERSARY,
            person = dad,
            date = BirthdayValue(PartialDate(2020, 12, 5)),
            reminderEnabled = true
        )
        val mourners = listOf(TombMourner("dad", "爸爸", "林建国", defaultOn = true))
        val s = base(
            dates = listOf(wedding, death),
            tombEnabled = true,
            mourners = mourners,
            tombPrefs = TombPrefs(days = setOf(TombDay.QINGMING))
        )
        val dec = CalendarAggregator.month(s, YearMonth.of(2026, 12))
        val weddingEv = dec.eventsOn(LocalDate.of(2026, 12, 12))
            .single { it.kind == CalendarEventKind.COUPLE_ANNIVERSARY }
        assertTrue(weddingEv.title.contains("结婚纪念日"))
        assertEquals(setOf("mom", "dad"), weddingEv.personIds)
        assertEquals(CalendarCategory.BIRTHDAY_ANNIVERSARY, weddingEv.category)
        val deathEv = dec.eventsOn(LocalDate.of(2026, 12, 5))
            .single { it.kind == CalendarEventKind.DEATH_ANNIVERSARY }
        assertEquals(CalendarCategory.OTHER, deathEv.category)
        // 按家人筛选：夫妻纪念日双方都能命中；爸爸命中忌日
        val dadOnly = CalendarAggregator.month(s, YearMonth.of(2026, 12), personFilter = "dad")
        assertTrue(dadOnly.eventsOn(LocalDate.of(2026, 12, 12))
            .any { it.kind == CalendarEventKind.COUPLE_ANNIVERSARY })
        assertTrue(dadOnly.eventsOn(LocalDate.of(2026, 12, 5))
            .any { it.kind == CalendarEventKind.DEATH_ANNIVERSARY })
        val momOnly = CalendarAggregator.month(s, YearMonth.of(2026, 12), personFilter = "mom")
        assertTrue(momOnly.eventsOn(LocalDate.of(2026, 12, 5)).isEmpty())
        // 清明祭扫：启用时展示，关闭时不展示
        val aprOn = CalendarAggregator.month(s, YearMonth.of(2026, 4))
        assertTrue(aprOn.eventsByDay.values.flatten().any { it.kind == CalendarEventKind.TOMB })
        val aprOff = CalendarAggregator.month(s.copy(tombEnabled = false), YearMonth.of(2026, 4))
        assertTrue(aprOff.eventsByDay.values.flatten().none { it.kind == CalendarEventKind.TOMB })
    }

    @Test
    fun 筛选与圆点上限() {
        val logs = (1..6).map { i ->
            ContactLog("log$i", "mom", at(LocalDate.of(2026, 12, 10), 9 + i),
                ContactMethod.CALL, null)
        }
        val task = FamilyTask(
            "t1", "mom", TaskKind.CUSTOM, "缴费", LocalDate.of(2026, 12, 10),
            TaskRepeat.NONE
        )
        val birthday = BirthdayEntry(mom, BirthdayValue(PartialDate(1980, 12, 10)), true)
        val s = base(birthdays = listOf(birthday), tasks = listOf(task), logs = logs)
        val dec = CalendarAggregator.month(s, YearMonth.of(2026, 12))
        // 6 条联系记录 + 生日 = 7；逾期待办不复制到过去到期日（今天才显示）
        assertEquals(7, dec.eventsOn(LocalDate.of(2026, 12, 10)).size)
        assertTrue(dec.dotCategories(LocalDate.of(2026, 12, 10)).size <= 3)
        val onlyTasks = CalendarAggregator.month(
            s, YearMonth.of(2026, 12), filter = CalendarFilter.FAMILY_TASK
        )
        assertTrue(onlyTasks.eventsByDay.values.flatten().all {
            it.category == CalendarCategory.FAMILY_TASK
        })
        val momLogsOff = CalendarAggregator.month(
            s, YearMonth.of(2026, 12), filter = CalendarFilter.CONTACT_HOME,
            showContactHistory = false
        )
        assertTrue(momLogsOff.eventsByDay.isEmpty())
    }

    @Test
    fun 性能_200位家人一万条联系记录数千条完成历史() {
        val bigPeople = (0 until 200).map { i ->
            Person("p$i", "家人$i", if (i % 2 == 0) Gender.FEMALE else Gender.MALE)
        }
        val bigLabels = bigPeople.associate { it.id to it.name }
        val start = LocalDate.of(2026, 1, 1)
        val logs = (0 until 10_000).map { i ->
            val day = start.plusDays(((i * 7) % 365).toLong())
            ContactLog(
                "log$i", "p${i % 200}", at(day, 8 + (i % 10)),
                ContactMethod.entries[i % ContactMethod.entries.size], null
            )
        }
        val completions = (0 until 4_000).map { i ->
            val taskId = "task${i % 200}"
            val day = start.plusDays(((i * 11) % 364).toLong())
            TaskCompletion(
                id = "c$i", taskId = taskId, personId = "p${i % 200}",
                title = "事项${i % 200}", scheduledDate = day.minusDays(2),
                completedDate = day, kind = TaskKind.CUSTOM,
                repeat = TaskRepeat.MONTHLY, periodIndex = i / 200,
                amountFen = null, createdAt = i.toLong()
            )
        }
        val tasks = (0 until 200).map { i ->
            FamilyTask(
                "task$i", "p$i", TaskKind.CUSTOM, "事项$i",
                LocalDate.of(2026, 12, 1 + (i % 20)), TaskRepeat.MONTHLY
            )
        }
        val birthdays = bigPeople.mapIndexed { i, p ->
            BirthdayEntry(p, BirthdayValue(PartialDate(1970 + i % 40, 12, 1 + i % 28)), true)
        }
        val source = CalendarSource(
            people = bigPeople, labels = bigLabels, birthdays = birthdays,
            dates = emptyList(), tasks = tasks, completions = completions,
            contactPlans = emptyList(), contactLogs = logs, homePlans = emptyList(),
            medications = emptyList(), pregnancies = emptyList(),
            babyCelebrations = emptyList(), tombEnabled = false,
            tombMourners = emptyList(), tombPrefs = TombPrefs(),
            today = today, zone = zone, lunar = lunar
        )
        // 预热后再计时
        CalendarAggregator.month(source, YearMonth.of(2026, 12))
        val begin = System.nanoTime()
        val dec = CalendarAggregator.month(source, YearMonth.of(2026, 12))
        val elapsedMs = (System.nanoTime() - begin) / 1_000_000
        assertTrue("按月聚合耗时过长: ${elapsedMs}ms", elapsedMs < 2000)
        assertTrue(dec.eventsByDay.isNotEmpty())
        assertTrue(dec.eventsByDay.keys.all { it.year == 2026 && it.monthValue == 12 })
        // 只按当前可视月份生成，不包含其它月份
        assertTrue(dec.eventsByDay.values.flatten().all {
            it.date.year == 2026 && it.date.monthValue == 12
        })
    }
}
