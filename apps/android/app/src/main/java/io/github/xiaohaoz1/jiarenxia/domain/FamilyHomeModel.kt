package io.github.xiaohaoz1.jiarenxia.domain

import io.github.xiaohaoz1.jiarenxia.core.model.LivingStatus

/**
 * 家庭首页的分组与折叠模型（纯函数，可单元测试）。
 *
 * 输入完整 [FamilyOverview]（家谱、查找、关系图等仍使用完整数据，不受影响），
 * 只负责把健在/已故、常用/至亲/其他家人整理成首页需要展示的结构：
 * - 已故家人在此与普通列表分离，统一放入「故去的家人」；
 * - 常用家人按用户置顶顺序展示，并从下方分组中移除，避免重复；
 * - 其他家人与已故家人的分组沿用 [FamilyGrouping] 的真实亲属分类；
 * - 折叠默认值按健在且非本人的家人数决定，用户显式设置过的分组始终优先。
 */
object FamilyHomeModel {

    /** 首页折叠分组键：常用家人。 */
    const val KEY_FAVORITES = "favorites"

    /** 首页折叠分组键：至亲（核心家人）。 */
    const val KEY_CORE = "core"

    /** 首页折叠分组键：故去的家人（外层）。 */
    const val KEY_DECEASED = "deceased"

    /** 已故家人中原本属于至亲的分组键。 */
    const val KEY_DECEASED_CORE = "deceased:core"

    private const val OTHER_PREFIX = "other:"
    private const val DECEASED_OTHER_PREFIX = "deceased:other:"

    /** 10 人以内：其他亲属分组默认展开。 */
    const val SMALL_FAMILY_MAX = 10

    /** 30 人以上：至亲默认只展示前 [CORE_PREVIEW_LIMIT] 位。 */
    const val LARGE_FAMILY_MIN = 30

    /** 大家庭至亲预览人数。 */
    const val CORE_PREVIEW_LIMIT = 6

    /** 其他家人某个亲属分组在显示偏好里的键。 */
    fun otherGroupKey(group: FamilyGrouping.OtherGroup): String =
        OTHER_PREFIX + group.name

    /** 已故家人中某个其他亲属分组在显示偏好里的键。 */
    fun deceasedOtherGroupKey(group: FamilyGrouping.OtherGroup): String =
        DECEASED_OTHER_PREFIX + group.name

    /** 首页人数统计：不含本人。 */
    data class Counts(
        /** 全部家人（含健在与已故，不含本人）。 */
        val total: Int,
        /** 健在家人（不含本人）。 */
        val alive: Int,
        /** 已故家人（不含本人）。 */
        val deceased: Int
    )

    /** 一个可折叠的亲属分组。 */
    data class Group(
        val key: String,
        val title: String,
        val members: List<PersonOverview>
    )

    /**
     * 每日显示偏好：置顶顺序、折叠覆盖、是否展开全部至亲。
     * 顺序与覆盖值为空时走按家庭规模计算的默认策略。
     */
    data class Preferences(
        val favoriteIds: List<String> = emptyList(),
        val expandedOverrides: Map<String, Boolean> = emptyMap(),
        val coreShowAll: Boolean = false
    )

    /**
     * 清洗置顶列表：去重，仅保留当前家庭中健在且非本人的人物，并保持顺序。
     * 删除人物、切换/恢复家庭后旧 ID 会在这里被清掉。
     */
    fun sanitizeFavoriteIds(overview: FamilyOverview?, ids: List<String>): List<String> {
        if (overview == null) return emptyList()
        val selfId = overview.self.person.id
        val seen = HashSet<String>()
        return ids.filter { id ->
            if (!seen.add(id)) return@filter false
            val o = overview.byId[id] ?: return@filter false
            o.person.id != selfId && o.person.livingStatus == LivingStatus.ALIVE
        }
    }

    /** 同一人物是否可作为常用家人置顶（健在、非本人、且存在于当前家庭）。 */
    fun canBeFavorite(overview: FamilyOverview?, personId: String): Boolean =
        overview != null && sanitizeFavoriteIds(overview, listOf(personId)).isNotEmpty()

    /**
     * 依据完整家庭视图与显示偏好构建首页模型。
     * 所有排序与分组都复用 [FamilyOverview] 已排好的顺序和 [FamilyGrouping]，
     * 不在这里重新实现亲属关系判定。
     */
    fun build(
        overview: FamilyOverview,
        favoriteIds: List<String> = emptyList(),
        expandedOverrides: Map<String, Boolean> = emptyMap(),
        coreShowAll: Boolean = false
    ): FamilyHomeModelData {
        val selfId = overview.self.person.id
        val members = overview.byId.values.filter { it.person.id != selfId }
        val alive = members.count { it.person.livingStatus == LivingStatus.ALIVE }
        val deceased = members.count { it.person.livingStatus == LivingStatus.DECEASED }
        val counts = Counts(total = members.size, alive = alive, deceased = deceased)

        val validFavorites = sanitizeFavoriteIds(overview, favoriteIds)
        val favoriteSet = validFavorites.toHashSet()
        val favoriteMembers = validFavorites.mapNotNull { overview.byId[it] }

        val livingCore = overview.core.filter {
            it.person.livingStatus == LivingStatus.ALIVE &&
                it.person.id !in favoriteSet
        }
        val livingOthers = overview.others.filter {
            it.person.livingStatus == LivingStatus.ALIVE &&
                it.person.id !in favoriteSet
        }
        val deceasedCore = overview.core.filter {
            it.person.livingStatus == LivingStatus.DECEASED
        }
        val deceasedOthers = overview.others.filter {
            it.person.livingStatus == LivingStatus.DECEASED
        }

        val otherGroups = FamilyGrouping.group(livingOthers, overview.byId)
            .map { (group, list) -> Group(otherGroupKey(group), group.label, list) }
        val deceasedGroups = buildList {
            if (deceasedCore.isNotEmpty()) {
                add(Group(KEY_DECEASED_CORE, "至亲", deceasedCore))
            }
            FamilyGrouping.group(deceasedOthers, overview.byId).forEach { (group, list) ->
                add(Group(deceasedOtherGroupKey(group), group.label, list))
            }
        }

        // 默认显示策略只看健在且非本人的家人数；用户显式折叠/展开过的键始终覆盖默认值。
        val otherDefaultExpanded = alive <= SMALL_FAMILY_MAX
        fun expandedValue(key: String, default: Boolean): Boolean =
            expandedOverrides[key] ?: default

        val expanded = buildMap {
            put(KEY_FAVORITES, expandedValue(KEY_FAVORITES, true))
            put(KEY_CORE, expandedValue(KEY_CORE, true))
            otherGroups.forEach {
                put(it.key, expandedValue(it.key, otherDefaultExpanded))
            }
            put(KEY_DECEASED, expandedValue(KEY_DECEASED, false))
            deceasedGroups.forEach {
                put(it.key, expandedValue(it.key, true))
            }
        }

        val coreExpanded = expanded[KEY_CORE] ?: true
        val limited = alive > LARGE_FAMILY_MIN && !coreShowAll &&
            livingCore.size > CORE_PREVIEW_LIMIT
        val visibleCore = when {
            !coreExpanded -> emptyList()
            limited -> livingCore.take(CORE_PREVIEW_LIMIT)
            else -> livingCore
        }
        val canShowAllCore = coreExpanded && alive > LARGE_FAMILY_MIN &&
            !coreShowAll && livingCore.size > CORE_PREVIEW_LIMIT

        return FamilyHomeModelData(
            counts = counts,
            livingNonSelfCount = alive,
            favorites = favoriteMembers,
            favoriteIds = favoriteSet,
            core = livingCore,
            visibleCore = visibleCore,
            coreTotal = livingCore.size,
            canShowAllCore = canShowAllCore,
            otherGroups = otherGroups,
            deceasedGroups = deceasedGroups,
            deceasedTotal = deceased,
            expanded = expanded,
            overrides = expandedOverrides.toMap()
        )
    }
}

/** [FamilyHomeModel.build] 的不可变结果。 */
data class FamilyHomeModelData(
    val counts: FamilyHomeModel.Counts,
    /** 健在且非本人的家人数（决定默认展开策略与至亲预览）。 */
    val livingNonSelfCount: Int,
    /** 常用家人（有序、已去掉无效/已故/本人）。 */
    val favorites: List<PersonOverview>,
    /** 当前有效的常用家人 ID 集合。 */
    val favoriteIds: Set<String>,
    /** 全部健在且未置顶的至亲（有序）。 */
    val core: List<PersonOverview>,
    /** 至亲实际展示的成员（折叠为空；大家庭未展开全部时只取前 6 位）。 */
    val visibleCore: List<PersonOverview>,
    val coreTotal: Int,
    /** 是否显示「查看全部至亲（N）」。 */
    val canShowAllCore: Boolean,
    /** 其他家人的健在分组（沿用 FamilyGrouping）。 */
    val otherGroups: List<FamilyHomeModel.Group>,
    /** 故去家人的分组（外层默认收起；内含至亲与其他亲属分组）。 */
    val deceasedGroups: List<FamilyHomeModel.Group>,
    val deceasedTotal: Int,
    /** 各分组当前展开状态（已合并默认值与用户覆盖）。 */
    val expanded: Map<String, Boolean>,
    /** 用户显式设置的覆盖值。 */
    val overrides: Map<String, Boolean>
) {
    /** 分组当前是否展开；未知键按收起处理。 */
    fun isExpanded(key: String): Boolean = expanded[key] ?: false
}
