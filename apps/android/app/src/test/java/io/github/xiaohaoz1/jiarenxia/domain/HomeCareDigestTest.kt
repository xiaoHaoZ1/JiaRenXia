package io.github.xiaohaoz1.jiarenxia.domain

import io.github.xiaohaoz1.jiarenxia.core.kinship.FamilyGraph
import io.github.xiaohaoz1.jiarenxia.core.kinship.KinshipEngine
import io.github.xiaohaoz1.jiarenxia.core.model.BirthdayValue
import io.github.xiaohaoz1.jiarenxia.core.model.CalendarType
import io.github.xiaohaoz1.jiarenxia.core.model.ContactLog
import io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod
import io.github.xiaohaoz1.jiarenxia.core.model.FamilyTask
import io.github.xiaohaoz1.jiarenxia.core.model.Gender
import io.github.xiaohaoz1.jiarenxia.core.model.ImportantDateType
import io.github.xiaohaoz1.jiarenxia.core.model.LivingStatus
import io.github.xiaohaoz1.jiarenxia.core.model.MedMeal
import io.github.xiaohaoz1.jiarenxia.core.model.MedUsage
import io.github.xiaohaoz1.jiarenxia.core.model.Medication
import io.github.xiaohaoz1.jiarenxia.core.model.MedicationPersonPrefs
import io.github.xiaohaoz1.jiarenxia.core.model.PartialDate
import io.github.xiaohaoz1.jiarenxia.core.model.Person
import io.github.xiaohaoz1.jiarenxia.core.model.Relationship
import io.github.xiaohaoz1.jiarenxia.core.model.RelationshipType
import io.github.xiaohaoz1.jiarenxia.core.model.TaskKind
import io.github.xiaohaoz1.jiarenxia.core.model.TaskRepeat
import io.github.xiaohaoz1.jiarenxia.data.ContactPlan
import io.github.xiaohaoz1.jiarenxia.data.DateEntry
import io.github.xiaohaoz1.jiarenxia.data.HomePlan
import io.github.xiaohaoz1.jiarenxia.domain.lunar.TableLunarCalendar
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 家庭首页「近期关怀」聚合：优先级、去重、每人上限、时间窗口、
 * 开关/排除/暂缓与跨日刷新（纯 JVM）。
 */
class HomeCareDigestTest {

    private val zone = ZoneId.of("Asia/Shanghai")
    private val today = LocalDate.of(2026, 12, 21)
    private val lunar = TableLunarCalendar()

    private fun nowAt(hour: Int, minute: Int, day: LocalDate = today): Long =
        day.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun b(year: Int?, month: Int, day: Int) =
        BirthdayValue(PartialDate(year, month, day))

    private val me = Person("me", "杨明", Gender.MALE, isSelf = true)
    private val mom = Person("mom", "马春玉", Gender.FEMALE)
    private val dad = Person("dad", "杨林成", Gender.MALE)
    private val grandpa = Person("grandpa", "马尚丰", Gender.MALE)
    private val wife = Person("wife", "李雪", Gender.FEMALE)

    private fun baseOverview(
        birthdays: Map<String, List<BirthdayValue>> = mapOf(
            "mom" to listOf(b(1965, 12, 24)),
            "dad" to listOf(b(1963, 5, 20))
        ),
        people: List<Person> = listOf(me, mom, dad, grandpa, wife)
    ): FamilyOverview {
        val relationships = listOf(
            Relationship("r1", "mom", "me", RelationshipType.PARENT, null),
            Relationship("r2", "dad", "me", RelationshipType.PARENT, null),
            Relationship("r3", "grandpa", "mom", RelationshipType.PARENT, null),
            Relationship("r4", "me", "wife", RelationshipType.SPOUSE, null)
        )
        val graph = FamilyGraph(
            persons = people,
            relationships = relationships,
            birthdayValues = birthdays
        )
        val engine = KinshipEngine()
        val self = people.first { it.isSelf }
        val results = engine.resolveAll(graph, self.id)
        val byId = people.associate { p ->
            p.id to PersonOverview(
                person = p,
                result = results.getValue(p.id),
                birthdays = birthdays[p.id].orEmpty()
            )
        }
        val rest = byId.values.filter { it.person.id != self.id }
        return FamilyOverview(
            self = byId.getValue(self.id),
            graph = graph,
            byId = byId,
            core = rest,
            others = emptyList()
        )
    }

    private fun source(
        overview: FamilyOverview? = baseOverview(),
        nowMillis: Long = nowAt(9, 41),
        numbers: Map<String, String> = mapOf(
            "mom" to "13800130001", "dad" to "13800130002",
            "grandpa" to "13800130003", "wife" to "13800130004"
        ),
        dateEntries: List<DateEntry> = emptyList(),
        plans: List<ContactPlan> = emptyList(),
        logs: List<ContactLog> = emptyList(),
        tasks: List<FamilyTask> = emptyList(),
        meds: List<Medication> = emptyList(),
        prefs: List<MedicationPersonPrefs> = emptyList(),
        homes: List<HomePlan> = emptyList(),
        careEnabled: Boolean = true,
        excluded: Set<String> = emptySet(),
        deferred: Map<String, Long> = emptyMap(),
        medReminders: Boolean = true,
        medOnTime: Boolean = true
    ) = HomeCareSource(
        overview = overview,
        nowMillis = nowMillis,
        zoneId = zone,
        lunar = lunar,
        defaultNumbers = numbers,
        dateEntries = dateEntries,
        contactPlans = plans,
        contactLogs = logs,
        tasks = tasks,
        medications = meds,
        medicationPrefs = prefs,
        homePlans = homes,
        careEnabled = careEnabled,
        careExcludedPersonIds = excluded,
        careDeferredUntil = deferred,
        medRemindersEnabled = medReminders,
        medOnTimeEnabled = medOnTime
    )

    private fun log(
        id: String,
        personId: String,
        day: LocalDate,
        method: ContactMethod = ContactMethod.CALL
    ) = ContactLog(
        id = id, personId = personId,
        atMillis = day.atTime(10, 0).atZone(zone).toInstant().toEpochMilli(),
        method = method, note = null
    )

    private fun med(
        id: String = "m1",
        personId: String = "dad",
        name: String = "苯磺酸氨氯地平",
        dose: String? = "1 片",
        meal: MedMeal? = MedMeal.AFTER,
        times: List<Int> = listOf(750)
    ) = Medication(
        id = id, personId = personId, name = name, dose = dose,
        spec = null, meal = meal, usage = MedUsage.LONG_TERM,
        courseDays = null, startEpochDay = today.minusDays(30).toEpochDay(),
        purpose = null, note = null, refillEpochDay = null,
        stoppedEpochDay = null, times = times
    )

    private fun task(
        id: String,
        title: String,
        due: LocalDate,
        personId: String? = null,
        repeat: TaskRepeat = TaskRepeat.NONE,
        done: Boolean = false,
        archived: Boolean = false
    ) = FamilyTask(
        id = id, personId = personId, kind = TaskKind.CUSTOM,
        title = title, anchorDate = due, repeat = repeat,
        done = done, archived = archived
    )

    @Test
    fun `标准家庭按优先级排序并给出可执行动作`() {
        val plan = ContactPlan("grandpa", 14, createdAt = today.minusDays(60)
            .atTime(9, 0).atZone(zone).toInstant().toEpochMilli())
        val logs = listOf(log("g1", "grandpa", LocalDate.of(2026, 11, 28)))
        val anniversary = DateEntry(
            type = ImportantDateType.WEDDING_ANNIVERSARY,
            person = me,
            date = b(2019, 12, 28),
            reminderEnabled = true,
            partnerId = "wife",
            partnerName = "李雪"
        )
        val items = HomeCareDigest.build(
            source(
                dateEntries = listOf(anniversary),
                plans = listOf(plan),
                logs = logs,
                tasks = listOf(
                    task("t1", "爸爸的养老金资格认证", today.minusDays(2), personId = "dad", repeat = TaskRepeat.YEARLY)
                ),
                meds = listOf(med(personId = "me")),
                prefs = listOf(MedicationPersonPrefs("dad", onTimeEnabled = true))
            )
        )
        assertEquals(
            listOf("birthday:mom", "contact:grandpa", "med:me", "task:t1", "anniversary:WEDDING_ANNIVERSARY:me:2026-12-28"),
            items.map { it.id }
        )
        val birthday = items[0]
        assertEquals(HomeCareKind.BIRTHDAY, birthday.kind)
        assertEquals(HomeCareDigest.Priority.SPECIAL_DATE_SOON, birthday.priority)
        assertEquals("母亲的生日，还有 3 天。", birthday.title)
        assertEquals("3 天", birthday.emphasis)
        assertEquals(HomeCareActionType.DIAL, birthday.actionType)
        assertEquals("打个电话", birthday.actionLabel)
        assertEquals("马春玉 · 12月24日 · 60 岁", birthday.subtitle)
        assertTrue(birthday.title.contains(birthday.emphasis!!))

        val contact = items[1]
        assertEquals(HomeCareKind.CONTACT, contact.kind)
        assertEquals("姥爷 23 天没联系了。", contact.title)
        assertEquals("23 天", contact.emphasis)
        assertEquals(HomeCareActionType.LOG_CONTACT, contact.actionType)
        assertEquals("记一次", contact.actionLabel)
        assertTrue(contact.subtitle!!.contains("上次联系 11月28日"))

        val medication = items[2]
        assertEquals(HomeCareKind.MEDICATION, medication.kind)
        assertEquals("你今天 12:30 的药。", medication.title)
        assertEquals("12:30", medication.emphasis)
        assertEquals("共 1 种药物", medication.subtitle)
        assertEquals(HomeCareActionType.OPEN_PERSON, medication.actionType)

        val taskItem = items[3]
        assertEquals(HomeCareKind.TASK, taskItem.kind)
        assertEquals("爸爸的养老金资格认证，逾期 2 天。", taskItem.title)
        assertEquals("逾期 2 天", taskItem.emphasis)
        assertEquals(HomeCareActionType.OPEN_TASK, taskItem.actionType)
        assertEquals("去办", taskItem.actionLabel)
        assertEquals("t1", taskItem.actionTarget)

        val ann = items[4]
        assertEquals(HomeCareKind.ANNIVERSARY, ann.kind)
        assertEquals(HomeCareDigest.Priority.SPECIAL_DATE_LATER, ann.priority)
        assertEquals("结婚 7 周年，还有 7 天。", ann.title)
        assertEquals("和李雪 · 12月28日", ann.subtitle)
        assertEquals("wife", ann.personId)
        assertEquals(HomeCareActionType.OPEN_PERSON, ann.actionType)
        assertEquals("看看", ann.actionLabel)
    }

    @Test
    fun `四到七天内的生日降级到后段且没有号码时动作为查看`() {
        val ov = baseOverview(
            birthdays = mapOf("mom" to listOf(b(1965, 12, 27)))
        )
        val item = HomeCareDigest.build(source(overview = ov, numbers = emptyMap())).single()
        assertEquals(HomeCareDigest.Priority.SPECIAL_DATE_LATER, item.priority)
        assertEquals("母亲的生日，还有 6 天。", item.title)
        assertEquals("查看", item.actionLabel)
        assertEquals(HomeCareActionType.OPEN_PERSON, item.actionType)
        assertEquals(HomeCareActionType.OPEN_PERSON, item.rowType)
    }

    @Test
    fun `同一人关系类只保留优先级最高一条`() {
        val plan = ContactPlan("mom", 14, createdAt = today.minusDays(60)
            .atTime(9, 0).atZone(zone).toInstant().toEpochMilli())
        val logs = listOf(log("m1", "mom", LocalDate.of(2026, 11, 20)))
        val items = HomeCareDigest.build(
            source(plans = listOf(plan), logs = logs)
        )
        assertEquals(listOf("birthday:mom"), items.map { it.id })
    }

    @Test
    fun `家人旧开关不产生用药条目且同一人最多两条`() {
        val items = HomeCareDigest.build(
            source(
                overview = baseOverview(birthdays = emptyMap()),
                plans = listOf(
                    ContactPlan("mom", 14, createdAt = today.minusDays(60)
                        .atTime(9, 0).atZone(zone).toInstant().toEpochMilli())
                ),
                logs = listOf(log("m1", "mom", LocalDate.of(2026, 11, 1))),
                tasks = listOf(
                    task("t1", "妈妈的事项一", today, personId = "mom"),
                    task("t2", "妈妈的事项二", today.plusDays(1), personId = "mom")
                ),
                meds = listOf(med(id = "mm", personId = "mom", times = listOf(720))),
                prefs = listOf(MedicationPersonPrefs("mom", onTimeEnabled = true))
            )
        )
        val momItems = items.filter { it.personId == "mom" }
        assertEquals(2, momItems.size)
        assertEquals(1, momItems.count { it.kind == HomeCareKind.CONTACT })
        assertEquals("task:t1", momItems[1].id)
        assertTrue(items.none { it.kind == HomeCareKind.MEDICATION || it.id == "task:t2" })
    }

    @Test
    fun `不提醒排除联系计划且主动关怀开关与暂缓生效`() {
        val plan = ContactPlan("grandpa", 14, createdAt = today.minusDays(60)
            .atTime(9, 0).atZone(zone).toInstant().toEpochMilli())
        val logs = listOf(log("g1", "grandpa", LocalDate.of(2026, 11, 1)))
        assertTrue(
            HomeCareDigest.build(
                source(
                    overview = baseOverview(birthdays = emptyMap()),
                    plans = listOf(plan), logs = logs,
                    excluded = setOf("grandpa")
                )
            ).isEmpty()
        )

        // 主动关怀：无周期、按联系习惯推断
        val momLogs = listOf(
            log("a", "mom", today.minusDays(33)),
            log("b", "mom", today.minusDays(26)),
            log("c", "mom", today.minusDays(19)),
            log("d", "mom", today.minusDays(12))
        )
        val ov = baseOverview(birthdays = emptyMap())
        val care = HomeCareDigest.build(
            source(overview = ov, logs = momLogs)
        ).single()
        assertEquals(HomeCareKind.CARE, care.kind)
        assertEquals("母亲，12 天没联系了。", care.title)
        assertEquals("12 天", care.emphasis)
        assertTrue(care.subtitle!!.contains("平时约 7 天联系一次"))
        assertEquals(HomeCareActionType.LOG_CONTACT, care.actionType)

        assertTrue(
            HomeCareDigest.build(
                source(overview = ov, logs = momLogs, careEnabled = false)
            ).isEmpty()
        )
        assertTrue(
            HomeCareDigest.build(
                source(
                    overview = ov, logs = momLogs,
                    excluded = setOf("mom")
                )
            ).isEmpty()
        )
        val deferred = mapOf("mom" to today.plusDays(2).toEpochDay())
        assertTrue(
            HomeCareDigest.build(
                source(overview = ov, logs = momLogs, deferred = deferred)
            ).isEmpty()
        )
    }

    @Test
    fun `今日按时吃药取当前之后最近一班并受开关与按人开关约束`() {
        val meds = listOf(med(personId = "me", times = listOf(480, 900))) // 08:00, 15:00
        val prefs = listOf(MedicationPersonPrefs("dad", onTimeEnabled = true))
        val item = HomeCareDigest.build(
            source(
                overview = baseOverview(birthdays = emptyMap()),
                meds = meds, prefs = prefs, nowMillis = nowAt(9, 41)
            )
        ).single()
        assertEquals("你今天 15:00 的药。", item.title)
        assertEquals("15:00", item.emphasis)

        // 当前时刻之后没有班次 → 不显示过期用药
        val late = HomeCareDigest.build(
            source(
                overview = baseOverview(birthdays = emptyMap()),
                meds = meds, prefs = prefs, nowMillis = nowAt(16, 0)
            )
        )
        assertTrue(late.isEmpty())

        // 总开关/按时吃子开关关闭
        assertTrue(
            HomeCareDigest.build(
                source(
                    overview = baseOverview(birthdays = emptyMap()),
                    meds = meds, prefs = prefs, medOnTime = false
                )
            ).isEmpty()
        )
        assertTrue(
            HomeCareDigest.build(
                source(
                    overview = baseOverview(birthdays = emptyMap()),
                    meds = meds, prefs = prefs, medReminders = false
                )
            ).isEmpty()
        )
        // 他人默认关闭按时吃；显式关闭更不出现
        assertTrue(
            HomeCareDigest.build(
                source(
                    overview = baseOverview(birthdays = emptyMap()),
                    meds = listOf(med(personId = "dad")), prefs = emptyList()
                )
            ).isEmpty()
        )
        assertTrue(
            HomeCareDigest.build(
                source(
                    overview = baseOverview(birthdays = emptyMap()),
                    meds = listOf(med(personId = "dad")),
                    prefs = listOf(MedicationPersonPrefs("dad", onTimeEnabled = false))
                )
            ).isEmpty()
        )
        // 本人默认开启按时吃
        val selfMed = HomeCareDigest.build(
            source(
                overview = baseOverview(birthdays = emptyMap()),
                meds = listOf(med(id = "self", personId = "me", times = listOf(720))),
                prefs = emptyList()
            )
        ).single()
        assertEquals("你今天 12:00 的药。", selfMed.title)
        assertEquals("me", selfMed.personId)
    }

    @Test
    fun `事项只保留未办七天内且跳过已办归档`() {
        val items = HomeCareDigest.build(
            source(
                overview = baseOverview(birthdays = emptyMap()),
                tasks = listOf(
                    task("overdue", "医保缴费", today.minusDays(3)),
                    task("today", "年检", today),
                    task("soon", "体检", today.plusDays(7)),
                    task("far", "明年的事", today.plusDays(8)),
                    task("done", "已办的事", today, done = true),
                    task("archived", "归档产检", today, archived = true)
                )
            )
        )
        // 首页最多展示 2 条事项，避免变成第二个家事页；7 天内包含边界
        assertEquals(
            listOf("task:overdue", "task:today"),
            items.map { it.id }
        )
        assertEquals("医保缴费，逾期 3 天。", items[0].title)
        assertEquals("年检，今天到期。", items[1].title)
        assertEquals("全家 · 一次", items[0].subtitle)
        assertEquals(HomeCareActionType.OPEN_TASK, items[0].rowType)

        val soon = HomeCareDigest.build(
            source(
                overview = baseOverview(birthdays = emptyMap()),
                tasks = listOf(
                    task("soon", "体检", today.plusDays(7)),
                    task("far", "明年的事", today.plusDays(8))
                )
            )
        ).single()
        assertEquals("体检，7 天后到期。", soon.title)
        assertEquals("task:soon", soon.id)
    }

    @Test
    fun `回家看看到期进入关怀且全员不提醒时跳过`() {
        val home = HomePlan(
            id = "home1",
            memberIds = listOf("mom", "dad"),
            intervalDays = 30,
            createdAt = today.minusDays(100).atTime(9, 0)
                .atZone(zone).toInstant().toEpochMilli()
        )
        val logs = listOf(log("v1", "mom", today.minusDays(40), ContactMethod.VISIT))
        val items = HomeCareDigest.build(
            source(
                overview = baseOverview(birthdays = emptyMap()),
                homes = listOf(home), logs = logs
            )
        )
        val item = items.single()
        assertEquals(HomeCareKind.HOME_VISIT, item.kind)
        assertEquals(HomeCareDigest.Priority.HOME_VISIT, item.priority)
        assertTrue(item.title.startsWith("该回家看看"))
        assertTrue(item.title.endsWith("了。"))
        assertTrue(item.subtitle!!.contains("上次回去"))
        assertEquals(HomeCareActionType.LOG_HOME_VISIT, item.actionType)
        assertEquals("home1", item.actionTarget)
        assertEquals(HomeCareActionType.NONE, item.rowType)
        // 两位成员都选择「不提醒」→ 不出现
        assertTrue(
            HomeCareDigest.build(
                source(
                    overview = baseOverview(birthdays = emptyMap()),
                    homes = listOf(home), logs = logs,
                    excluded = setOf("mom", "dad")
                )
            ).isEmpty()
        )
    }

    @Test
    fun `最多返回六条且去重稳定`() {
        val tasks = (1..10).map {
            task("t$it", "家里的事$it", today.plusDays((it % 5).toLong()))
        }
        val overview = baseOverview(
            birthdays = mapOf(
                "mom" to listOf(b(1965, 12, 24)),
                "dad" to listOf(b(1963, 12, 22)),
                "grandpa" to listOf(b(1944, 12, 25)),
                "wife" to listOf(b(1992, 12, 26))
            )
        )
        val items = HomeCareDigest.build(
            source(overview = overview, tasks = tasks)
        )
        assertEquals(HomeCareDigest.MAX_VISIBLE, items.size)
        assertEquals(items.size, items.map { it.id }.distinct().size)
        // 前三条默认展示，排序稳定
        assertEquals(
            HomeCareDigest.build(source(overview = overview, tasks = tasks)).map { it.id },
            items.map { it.id }
        )
    }

    @Test
    fun `时间窗口跨日与农历生日按注入时刻计算`() {
        // 12-21 23:59 → 还有 3 天；12-24 00:01 → 今天
        val before = HomeCareDigest.build(
            source(
                nowMillis = nowAt(23, 59, LocalDate.of(2026, 12, 21))
            )
        ).first()
        assertEquals("母亲的生日，还有 3 天。", before.title)
        val onDay = HomeCareDigest.build(
            source(
                nowMillis = nowAt(0, 1, LocalDate.of(2026, 12, 24))
            )
        ).first()
        assertEquals("今天是母亲的生日。", onDay.title)
        assertEquals("今天", onDay.emphasis)
        assertEquals(HomeCareDigest.Priority.SPECIAL_DATE_SOON, onDay.priority)

        // 农历生日：构造两天后的农历日期，标题/副句按农历原文展示
        val target = today.plusDays(2)
        val l = lunar.fromSolar(target)
        val lunarBirthday = BirthdayValue(
            PartialDate(null, l.month, l.day), CalendarType.LUNAR, l.leap
        )
        val ov = baseOverview(birthdays = mapOf("mom" to listOf(lunarBirthday)))
        val lunarItem = HomeCareDigest.build(source(overview = ov)).single()
        assertEquals("母亲的生日，还有 2 天。", lunarItem.title)
        assertTrue(lunarItem.subtitle!!.contains("农历"))
    }

    @Test
    fun `空家庭不展示且只有自己时仍提醒`() {
        assertTrue(HomeCareDigest.build(source(overview = null)).isEmpty())
        val onlySelf = baseOverview(
            birthdays = mapOf("me" to listOf(b(1990, 12, 21))),
            people = listOf(me)
        )
        val items = HomeCareDigest.build(source(overview = onlySelf,
            meds = listOf(med(personId = "me", times = listOf(720)))))
        assertEquals(listOf("birthday:me", "med:me"), items.map { it.id })
        assertEquals(nowAt(12, 1), items.last().refreshAtMillis)
    }

    @Test
    fun `已故家人的生日联系与纪念日不进入关怀`() {
        val deadMom = mom.copy(livingStatus = LivingStatus.DECEASED)
        val ov = baseOverview(
            birthdays = mapOf("mom" to listOf(b(1965, 12, 24))),
            people = listOf(me, deadMom, dad, grandpa, wife)
        )
        val plan = ContactPlan("mom", 14, createdAt = today.minusDays(60)
            .atTime(9, 0).atZone(zone).toInstant().toEpochMilli())
        val items = HomeCareDigest.build(
            source(overview = ov, plans = listOf(plan), logs = listOf(log("m", "mom", today.minusDays(40))))
        )
        assertFalse(items.any { it.personId == "mom" })
    }

    @Test
    fun `联系计划从未记录与主动关怀不重复`() {
        val plan = ContactPlan("grandpa", 14, createdAt = today.minusDays(20)
            .atTime(9, 0).atZone(zone).toInstant().toEpochMilli())
        val items = HomeCareDigest.build(
            source(
                overview = baseOverview(birthdays = emptyMap()),
                plans = listOf(plan), logs = emptyList()
            )
        )
        val item = items.single()
        assertEquals("还没有记录过和姥爷的联系。", item.title)
        assertNotNull(item.subtitle)
        assertTrue(item.subtitle!!.startsWith("从未记录联系"))
    }
}
