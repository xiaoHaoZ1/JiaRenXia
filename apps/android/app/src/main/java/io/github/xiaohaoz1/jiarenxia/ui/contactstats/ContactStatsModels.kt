package io.github.xiaohaoz1.jiarenxia.ui.contactstats

import io.github.xiaohaoz1.jiarenxia.core.model.ContactLog
import io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod
import io.github.xiaohaoz1.jiarenxia.domain.PersonOverview

/** 联系统计页的时间范围筛选。 */
enum class ContactStatsRange(val label: String) {
    THIS_MONTH("本月"),
    LAST_30_DAYS("近30天"),
    THIS_YEAR("今年"),
    ALL("全部");

    companion object {
        fun fromName(name: String?): ContactStatsRange =
            entries.firstOrNull { it.name == name } ?: ALL
    }
}

/** 家人联系情况排序方式。 */
enum class ContactStatsSort(val label: String) {
    COUNT("联系次数"),
    RECENT("最近联系"),
    LONGEST("最久未联系");

    companion object {
        fun fromName(name: String?): ContactStatsSort =
            entries.firstOrNull { it.name == name } ?: COUNT
    }
}

/**
 * 单个家人在当前筛选范围内的联系统计。
 * 只存展示所需数据，统计口径由统计领域层注入（见 ContactStatsViewModel）。
 */
data class ContactPersonStats(
    val personId: String,
    val name: String,
    /** 当前视角的称谓；无称谓或“我”为 null。 */
    val title: String? = null,
    val avatarPath: String? = null,
    /** 筛选范围内的联系次数。 */
    val contactCount: Int = 0,
    /** 最近一次联系（全量，毫秒）；从未联系为 null。 */
    val lastContactMillis: Long? = null,
    val lastContactMethod: ContactMethod? = null,
    /** 距最近一次联系（全量）的自然日天数；从未联系为 null。 */
    val daysSinceLastContact: Int? = null,
    /** 已设置的联系周期（天）；null = 不提醒。 */
    val planIntervalDays: Int? = null,
    /** 超过联系周期的天数；未超过或未设置周期为 null。 */
    val overdueDays: Int? = null,
    /** 人物选择器搜索用（合成预览数据可留空）。 */
    val overview: PersonOverview? = null
) {
    /** “母亲 · 王秀兰” / “王秀兰”。 */
    val displayLabel: String
        get() = if (title.isNullOrBlank()) name else title + " · " + name
}

/** 概览卡的三项指标。 */
data class ContactOverview(
    val contactCount: Int = 0,
    val contactPeopleCount: Int = 0,
    val contactDaysCount: Int = 0,
    val lastContactMillis: Long? = null,
    val lastContactMethod: ContactMethod? = null
)

/** 趋势图一个月的数据点。 */
data class ContactMonthPoint(
    val year: Int,
    val month: Int,
    val count: Int
)

/** 一种联系方式的次数与占比（ratio 为 0f..1f）。 */
data class ContactMethodStat(
    val method: ContactMethod,
    val count: Int,
    val ratio: Float
)

/** 联系统计页 UI 状态（全部数据来自统计领域层，不在 Composable 中计算）。 */
data class ContactStatsUiState(
    val loading: Boolean = true,
    /** 当前筛选人物 id；null = 全部家人。 */
    val selectedPersonId: String? = null,
    val range: ContactStatsRange = ContactStatsRange.THIS_MONTH,
    val sort: ContactStatsSort = ContactStatsSort.COUNT,
    /** 可选人物（非本人，含历史记录所属家人），按家庭排序；供人物筛选与家人列表基础数据。 */
    val people: List<ContactPersonStats> = emptyList(),
    val overview: ContactOverview = ContactOverview(),
    val trend: List<ContactMonthPoint> = emptyList(),
    val methods: List<ContactMethodStat> = emptyList(),
    /** 家人联系情况（已按 sort 排序；单人模式为空）。 */
    val familyRows: List<ContactPersonStats> = emptyList(),
    /** 很久没联系了（已按需优先排序；单人模式为空）。 */
    val longTimeNoContact: List<ContactPersonStats> = emptyList(),
    /** 单人模式下当前人物。 */
    val selectedPerson: ContactPersonStats? = null,
    /** 单人模式下的全部联系记录（新的在前）。 */
    val records: List<ContactLog> = emptyList()
) {
    /** 当前是否单人统计（已选人物且人物存在）。 */
    val isSingle: Boolean get() = selectedPersonId != null && selectedPerson != null

    /** 所有指标都没有联系记录（用于温和空状态）。 */
    val hasNoContactData: Boolean
        get() = !loading && overview.contactCount == 0 && !isSingle
}
