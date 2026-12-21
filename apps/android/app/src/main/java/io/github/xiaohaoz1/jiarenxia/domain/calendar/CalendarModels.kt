package io.github.xiaohaoz1.jiarenxia.domain.calendar

import io.github.xiaohaoz1.jiarenxia.core.model.BabyCelebration
import io.github.xiaohaoz1.jiarenxia.core.model.ContactLog
import io.github.xiaohaoz1.jiarenxia.core.model.FamilyTask
import io.github.xiaohaoz1.jiarenxia.core.model.Medication
import io.github.xiaohaoz1.jiarenxia.core.model.Person
import io.github.xiaohaoz1.jiarenxia.core.model.Pregnancy
import io.github.xiaohaoz1.jiarenxia.core.model.TaskCompletion
import io.github.xiaohaoz1.jiarenxia.data.BirthdayEntry
import io.github.xiaohaoz1.jiarenxia.data.ContactPlan
import io.github.xiaohaoz1.jiarenxia.data.DateEntry
import io.github.xiaohaoz1.jiarenxia.data.HomePlan
import io.github.xiaohaoz1.jiarenxia.domain.lunar.LunarCalendar
import io.github.xiaohaoz1.jiarenxia.domain.tomb.TombMourner
import io.github.xiaohaoz1.jiarenxia.domain.tomb.TombPrefs
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** 日历事件大类（决定筛选归属与圆点颜色）。 */
enum class CalendarCategory(val label: String) {
    BIRTHDAY_ANNIVERSARY("生日与纪念日"),
    FAMILY_TASK("家庭事项"),
    CONTACT_HOME("联系与回家"),
    HEALTH_MED("健康与用药"),
    OTHER("其他重要日期")
}

/** 日历筛选入口：全部 + 五个大类。 */
enum class CalendarFilter(val label: String, val category: CalendarCategory?) {
    ALL("全部", null),
    BIRTHDAY_ANNIVERSARY("生日与纪念日", CalendarCategory.BIRTHDAY_ANNIVERSARY),
    FAMILY_TASK("家庭事项", CalendarCategory.FAMILY_TASK),
    CONTACT_HOME("联系与回家", CalendarCategory.CONTACT_HOME),
    HEALTH_MED("健康与用药", CalendarCategory.HEALTH_MED),
    OTHER("其他重要日期", CalendarCategory.OTHER);

    fun matches(event: CalendarEvent): Boolean = category == null || event.category == category
}

/** 事件具体来源类型。过去实际记录与未来安排用不同 kind 区分，不把待办复制成历史。 */
enum class CalendarEventKind {
    BIRTHDAY,
    COUPLE_ANNIVERSARY,
    DEATH_ANNIVERSARY,
    TOMB,
    BABY_CELEBRATION,
    TASK_TODO,
    TASK_OVERDUE,
    TASK_DONE,
    CONTACT_DUE,
    HOME_DUE,
    CONTACT_HISTORY,
    MED_START,
    MED_STOP,
    MED_REFILL,
    MED_COURSE_END,
    PREGNANCY_DUE,
    PREGNANCY_END,
    BIRTH
}

/**
 * 家庭日历的一条事件。
 *
 * [isHistory] 只对过去实际发生的事实为 true（完成历史、历史联系、用药记录开始/停用、
 * 出生等）；未来周期提醒、重复事项、拿药/预产期等均为安排，不冒充已发生事实。
 */
data class CalendarEvent(
    val id: String,
    val date: LocalDate,
    val category: CalendarCategory,
    val kind: CalendarEventKind,
    val title: String,
    val subtitle: String? = null,
    /** 主关联人物；全家事项为 null。 */
    val personId: String? = null,
    /** 人物筛选命中的全部人物（夫妻共享纪念日含双方、上坟节日含名单）。 */
    val personIds: Set<String> = emptySet(),
    val taskId: String? = null,
    val taskExists: Boolean = false,
    val completion: TaskCompletion? = null,
    val isHistory: Boolean = false,
    val lunarText: String? = null
)

/** 日历聚合输入（纯 JVM，ViewModel 只负责订阅并映射称谓）。 */
data class CalendarSource(
    val people: List<Person>,
    /** personId → 展示名（“我”/称谓/姓名），缺省回退人物姓名。 */
    val labels: Map<String, String>,
    val birthdays: List<BirthdayEntry>,
    val dates: List<DateEntry>,
    val tasks: List<FamilyTask>,
    val completions: List<TaskCompletion>,
    val contactPlans: List<ContactPlan>,
    val contactLogs: List<ContactLog>,
    val homePlans: List<HomePlan>,
    val medications: List<Medication>,
    val pregnancies: List<Pregnancy>,
    val babyCelebrations: List<BabyCelebration>,
    val tombEnabled: Boolean,
    val tombMourners: List<TombMourner>,
    val tombPrefs: TombPrefs,
    val today: LocalDate,
    val zone: ZoneId,
    val lunar: LunarCalendar
)

/** 一个可视月份的聚合结果：只包含该月事件，不生成多年全量。 */
data class CalendarMonth(
    val month: YearMonth,
    val eventsByDay: Map<LocalDate, List<CalendarEvent>>
) {
    fun eventsOn(date: LocalDate): List<CalendarEvent> = eventsByDay[date].orEmpty()

    /** 某天最多三个状态圆点（按大类去重，避免事件多撑破格子）。 */
    fun dotCategories(date: LocalDate, limit: Int = 3): List<CalendarCategory> {
        val out = LinkedHashSet<CalendarCategory>()
        eventsByDay[date].orEmpty().forEach { out += it.category }
        return out.take(limit)
    }

    fun dotColors(date: LocalDate, limit: Int = 3): List<CalendarCategory> =
        dotCategories(date, limit)
}
