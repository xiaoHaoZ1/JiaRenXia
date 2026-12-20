package io.github.xiaohaoz1.jiarenxia.widget

import io.github.xiaohaoz1.jiarenxia.core.kinship.Confidence
import io.github.xiaohaoz1.jiarenxia.core.kinship.FamilyGraph
import io.github.xiaohaoz1.jiarenxia.core.kinship.KinshipKind
import io.github.xiaohaoz1.jiarenxia.core.kinship.KinshipResult
import io.github.xiaohaoz1.jiarenxia.core.model.BirthdayValue
import io.github.xiaohaoz1.jiarenxia.core.model.CalendarType
import io.github.xiaohaoz1.jiarenxia.core.model.ContactLog
import io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod
import io.github.xiaohaoz1.jiarenxia.core.model.FamilyTask
import io.github.xiaohaoz1.jiarenxia.core.model.Gender
import io.github.xiaohaoz1.jiarenxia.core.model.ImportantDateType
import io.github.xiaohaoz1.jiarenxia.core.model.LivingStatus
import io.github.xiaohaoz1.jiarenxia.core.model.PartialDate
import io.github.xiaohaoz1.jiarenxia.core.model.Person
import io.github.xiaohaoz1.jiarenxia.core.model.TaskKind
import io.github.xiaohaoz1.jiarenxia.core.model.TaskRepeat
import io.github.xiaohaoz1.jiarenxia.data.BirthdayEntry
import io.github.xiaohaoz1.jiarenxia.data.ContactPlan
import io.github.xiaohaoz1.jiarenxia.data.DateEntry
import io.github.xiaohaoz1.jiarenxia.domain.FamilyOverview
import io.github.xiaohaoz1.jiarenxia.domain.PersonOverview
import io.github.xiaohaoz1.jiarenxia.domain.lunar.LunarCalendar
import io.github.xiaohaoz1.jiarenxia.domain.lunar.LunarDate
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 桌面插件时间线组装（纯 JVM，农历历法用直通假实现）。 */
class WidgetTimelineTest {

    private val today: LocalDate = LocalDate.of(2026, 10, 15)

    private val passthroughLunar = object : LunarCalendar {
        override fun toSolar(year: Int, month: Int, day: Int, leap: Boolean): LocalDate =
            LocalDate.of(year, month, day)

        override fun fromSolar(date: LocalDate) =
            LunarDate(date.year, date.monthValue, date.dayOfMonth, leap = false)

        override fun leapMonthOf(lunarYear: Int): Int? = null

        override fun daysInMonth(lunarYear: Int, month: Int, leap: Boolean): Int = 30
    }

    /** 当天中午 12:00 毫秒（联系计划起算用，避开时区边界）。 */
    private fun atNoon(d: LocalDate): Long =
        d.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun person(id: String, name: String, self: Boolean = false) = Person(
        id = id, name = name, gender = Gender.MALE, isSelf = self,
        livingStatus = LivingStatus.ALIVE
    )

    private fun task(id: String, due: LocalDate, title: String = "办" + id) = FamilyTask(
        id = id, personId = null, kind = TaskKind.CUSTOM, title = title,
        anchorDate = due, repeat = TaskRepeat.NONE, done = false
    )

    private fun ovOf(p: Person, title: String, self: Boolean = false) = PersonOverview(
        person = p,
        result = KinshipResult(
            observerId = "me", targetId = p.id,
            relationshipPath = emptyList(),
            structuralDescription = title, standardTitle = title,
            confidence = Confidence.EXACT,
            missingInformation = emptySet(),
            kind = if (self) KinshipKind.SELF else KinshipKind.DERIVED
        )
    )

    /** “我”+ 一个家人 的最小总览（联系提醒与称谓需要）。 */
    private fun overviewWith(vararg members: Pair<Person, String>): FamilyOverview {
        val self = person("me", "我", self = true)
        val selfOv = ovOf(self, "我", self = true)
        val ovs = listOf(selfOv) + members.map { (p, t) -> ovOf(p, t) }
        return FamilyOverview(
            self = selfOv,
            graph = FamilyGraph(
                persons = ovs.map { it.person },
                relationships = emptyList()
            ),
            byId = ovs.associateBy { it.person.id },
            core = ovs.filter { it.person.id != "me" },
            others = emptyList()
        )
    }

    @Test
    fun emptyInputs_emptyState() {
        val st = WidgetTimeline.assemble(
            emptyList(), emptyList(), emptyList(), emptyList(), emptyList(),
            overview = null, today = today, lunar = passthroughLunar
        )
        assertTrue(st is WidgetState.Empty)
    }

    @Test
    fun overdueTaskSortsFirst_thenTodayItems() {
        val dad = person("dad", "张三")
        val st = WidgetTimeline.assemble(
            birthdays = listOf(
                BirthdayEntry(
                    dad, BirthdayValue(PartialDate(1960, 10, 15)),
                    reminderEnabled = false
                )
            ),
            dates = emptyList(),
            tasks = listOf(
                task("t_far", today.plusDays(5), "换驾驶证"),
                task("t_overdue", today.minusDays(3), "体检")
            ),
            plans = emptyList(), logs = emptyList(),
            overview = null, today = today, lunar = passthroughLunar
        ) as WidgetState.Ready
        assertEquals(listOf("t:t_overdue", "b:dad", "t:t_far"), st.items.map { it.key })
        assertEquals(-3, st.items[0].daysUntil)
        assertEquals("张三生日", st.items[1].title)
        assertEquals(WidgetItemKind.TASK, st.items[2].kind)
    }

    @Test
    fun contactDue_showsAsToday_withDaysSinceLast() {
        val dad = person("dad", "张三")
        val overview = overviewWith(dad to "爸爸")
        val st = WidgetTimeline.assemble(
            birthdays = emptyList(), dates = emptyList(), tasks = emptyList(),
            plans = listOf(
                ContactPlan("dad", intervalDays = 7, createdAt = atNoon(today.minusDays(20)))
            ),
            logs = listOf(
                ContactLog(
                    id = "l1", personId = "dad",
                    atMillis = atNoon(today.minusDays(10)),
                    method = ContactMethod.CALL, note = null
                )
            ),
            overview = overview, today = today, lunar = passthroughLunar
        ) as WidgetState.Ready
        assertEquals(1, st.items.size)
        val item = st.items[0]
        assertEquals("该联系爸爸了", item.title)
        assertEquals("已经 10 天没联系", item.note)
        assertEquals(0, item.daysUntil)
        assertEquals("dad", item.personId)
        assertEquals(WidgetItemKind.CONTACT, item.kind)
    }

    @Test
    fun solarAndLunarSameDay_mergeIntoOneRow() {
        val p = person("p1", "张三")
        val st = WidgetTimeline.assemble(
            birthdays = listOf(
                BirthdayEntry(
                    p, BirthdayValue(PartialDate(1960, 10, 15)),
                    reminderEnabled = false
                ),
                BirthdayEntry(
                    p, BirthdayValue(
                        PartialDate(1960, 10, 15), CalendarType.LUNAR),
                    reminderEnabled = false
                )
            ),
            dates = emptyList(), tasks = emptyList(),
            plans = emptyList(), logs = emptyList(),
            overview = null, today = today, lunar = passthroughLunar
        ) as WidgetState.Ready
        assertEquals(1, st.items.size)
        assertEquals("双历同日", st.items[0].note)
    }

    @Test
    fun selfBirthdayOnly_readyWithLifeLine_noTimelineRows() {
        val me = person("me", "我", self = true)
        val st = WidgetTimeline.assemble(
            birthdays = listOf(
                BirthdayEntry(
                    me, BirthdayValue(PartialDate(2000, 1, 1)),
                    reminderEnabled = false
                )
            ),
            dates = emptyList(), tasks = emptyList(),
            plans = emptyList(), logs = emptyList(),
            overview = null, today = today, lunar = passthroughLunar
        ) as WidgetState.Ready
        assertTrue(st.items.isEmpty())
        assertNull(st.couple)
        assertEquals("我来到这世界第 9785 天", st.life?.title)
        assertEquals("26 岁 · 离第 10000 天还有 215 天", st.life?.note)
    }

    @Test
    fun rowsCappedAt30() {
        val st = WidgetTimeline.assemble(
            birthdays = emptyList(), dates = emptyList(),
            tasks = (1..40).map { task("t$it", today, "事$it") },
            plans = emptyList(), logs = emptyList(),
            overview = null, today = today, lunar = passthroughLunar
        ) as WidgetState.Ready
        assertEquals(WidgetTimeline.MAX_ROWS, st.items.size)
    }

    @Test
    fun trailingLabel_usesRealStatusAndDates() {
        assertEquals("逾期 2 天", trailingLabel(-2, today))
        assertEquals("明天", trailingLabel(1, today))
        assertEquals("后天", trailingLabel(2, today))
        assertEquals("7 天后", trailingLabel(7, today))
        assertEquals("11月2日", trailingLabel(18, today))
    }

    @Test
    fun compactSelection_todayFocus_reservesOverdueSlot() {
        val items = listOf(
            WidgetItem("t:late", WidgetItemKind.TASK, "更换驾驶证", "我", -2),
            WidgetItem("b:mom", WidgetItemKind.BIRTHDAY, "妈妈生日", "农历九月十六", 0),
            WidgetItem("c:dad", WidgetItemKind.CONTACT, "该联系爸爸了", null, 0),
            WidgetItem("d:ann", WidgetItemKind.ANNIVERSARY, "结婚纪念日", null, 1),
        )
        val sel = compactTimeline(items)
        assertEquals("b:mom", sel.focus?.key)
        assertEquals(listOf("t:late", "c:dad"), sel.reminders.map { it.key })
        assertTrue(sel.hasMore)
    }

    @Test
    fun compactSelection_noToday_prefersOverdueThenNearestFuture() {
        val items = listOf(
            WidgetItem("t:late", WidgetItemKind.TASK, "更换驾驶证", "我", -2),
            WidgetItem("d:ann", WidgetItemKind.ANNIVERSARY, "结婚纪念日", null, 1),
            WidgetItem("t:insurance", WidgetItemKind.TASK, "续家庭保险", "妈妈", 7),
        )
        val sel = compactTimeline(items)
        assertEquals("t:late", sel.focus?.key)
        assertEquals(listOf("d:ann", "t:insurance"), sel.reminders.map { it.key })
        assertTrue(!sel.hasMore)
    }

    @Test
    fun compactSelection_empty() {
        val sel = compactTimeline(emptyList())
        assertNull(sel.focus)
        assertTrue(sel.reminders.isEmpty())
        assertTrue(!sel.hasMore)
    }

    @Test
    fun coupleCard_exposesStructuredDaysAndLabel() {
        val me = person("me", "我", self = true)
        val wife = person("w1", "李雪")
        val start = today.minusDays(99)
        val dates = listOf(
            DateEntry(
                type = ImportantDateType.DATING_ANNIVERSARY,
                person = me,
                date = BirthdayValue(PartialDate(start.year, start.monthValue, start.dayOfMonth)),
                reminderEnabled = true,
                partnerId = "w1",
                partnerName = "李雪",
            )
        )
        val st = WidgetTimeline.assemble(
            birthdays = emptyList(), dates = dates, tasks = emptyList(),
            plans = emptyList(), logs = emptyList(),
            overview = overviewWith(wife to "妻子"),
            today = today, lunar = passthroughLunar,
        ) as WidgetState.Ready
        val couple = st.couple!!
        assertEquals("w1", couple.partnerId)
        assertEquals("我们相恋第", couple.label)
        assertEquals(100, couple.days)
        assertTrue(couple.title.contains("第 100 天"))
    }

    @Test
    fun lifeCard_exposesStructuredMilestoneFields() {
        val me = person("me", "我", self = true)
        val born = today.minusDays(9795)
        val st = WidgetTimeline.assemble(
            birthdays = listOf(
                BirthdayEntry(
                    me,
                    BirthdayValue(PartialDate(born.year, born.monthValue, born.dayOfMonth)),
                    reminderEnabled = false,
                )
            ),
            dates = emptyList(), tasks = emptyList(),
            plans = emptyList(), logs = emptyList(),
            overview = null, today = today, lunar = passthroughLunar,
        ) as WidgetState.Ready
        val life = st.life!!
        assertEquals(9796, life.days)
        assertEquals(10000, life.nextMilestone)
        assertEquals(204, life.daysToMilestone)
        assertEquals("离一万天还有 204 天", lifeMilestoneText(life))
    }

    @Test
    fun missingData_hintsTellWhatToFillAndWhereToGo() {
        val me = person("me", "我", self = true)
        val wife = person("w1", "李雪")
        // “我”有生日但缺年份；相恋纪念日也缺年份。
        val st = WidgetTimeline.assemble(
            birthdays = listOf(
                BirthdayEntry(
                    me,
                    BirthdayValue(PartialDate(null, 5, 20)),
                    reminderEnabled = false,
                )
            ),
            dates = listOf(
                DateEntry(
                    type = ImportantDateType.DATING_ANNIVERSARY,
                    person = me,
                    date = BirthdayValue(PartialDate(null, 5, 20)),
                    reminderEnabled = true,
                    partnerId = "w1",
                    partnerName = "李雪",
                )
            ),
            tasks = emptyList(), plans = emptyList(), logs = emptyList(),
            overview = overviewWith(wife to "妻子"),
            today = today, lunar = passthroughLunar,
        ) as WidgetState.Ready
        assertNull(st.life)
        assertEquals("补上「我」的出生年份", st.lifeHint?.title)
        assertEquals("me", st.lifeHint?.personId)
        assertNull(st.couple)
        assertEquals("补上纪念日的年份", st.coupleHint?.title)
        assertEquals("w1", st.coupleHint?.personId)
    }

    @Test
    fun missingSelfAndPartner_hintsOpenFamilyTab() {
        val st = WidgetTimeline.assemble(
            birthdays = emptyList(), dates = emptyList(), tasks = emptyList(),
            plans = emptyList(), logs = emptyList(),
            overview = overviewWith(), today = today, lunar = passthroughLunar,
        ) as WidgetState.Ready
        assertEquals("补上「我」的生日", st.lifeHint?.title)
        assertEquals("me", st.lifeHint?.personId)
        assertEquals("添加伴侣和相恋纪念日", st.coupleHint?.title)
        assertEquals("family", st.coupleHint?.openTab)
    }

    @Test
    fun noRecentItemsButCardsReady_staysReadyWithEmptyTimeline() {
        val me = person("me", "我", self = true)
        val st = WidgetTimeline.assemble(
            birthdays = listOf(
                BirthdayEntry(
                    me,
                    BirthdayValue(PartialDate(2000, 1, 1)),
                    reminderEnabled = false,
                )
            ),
            dates = emptyList(), tasks = emptyList(),
            plans = emptyList(), logs = emptyList(),
            overview = null, today = today, lunar = passthroughLunar,
        ) as WidgetState.Ready
        assertTrue(st.items.isEmpty())
        assertTrue(st.life != null)
        assertEquals("添加伴侣和相恋纪念日", st.coupleHint?.title)
    }
}
