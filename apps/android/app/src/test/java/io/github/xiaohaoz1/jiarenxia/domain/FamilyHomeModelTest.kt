package io.github.xiaohaoz1.jiarenxia.domain

import io.github.xiaohaoz1.jiarenxia.core.model.LivingStatus
import io.github.xiaohaoz1.jiarenxia.testutil.FamilyHomeFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 家庭首页模型：已故分离、常用家人、默认折叠策略与偏好覆盖。 */
class FamilyHomeModelTest {

    @Test
    fun 小家庭人数统计准确且没有已故入口() {
        val ov = FamilyHomeFixtures.fivePersonOverview()
        val model = FamilyHomeModel.build(ov)
        assertEquals(5, model.counts.total)
        assertEquals(5, model.counts.alive)
        assertEquals(0, model.counts.deceased)
        assertEquals(5, model.livingNonSelfCount)
        assertEquals(0, model.deceasedTotal)
        assertTrue(model.deceasedGroups.isEmpty())
        assertTrue(model.favorites.isEmpty())
        assertTrue(model.isExpanded(FamilyHomeModel.KEY_CORE))
        // 10 人以内其他亲属分组默认展开
        model.otherGroups.forEach { assertTrue(model.isExpanded(it.key)) }
    }

    @Test
    fun 已故家人从普通列表分离且不丢数据() {
        val ov = FamilyHomeFixtures.allDeceasedOverview()
        val model = FamilyHomeModel.build(ov)
        assertEquals(3, model.counts.total)
        assertEquals(0, model.counts.alive)
        assertEquals(3, model.counts.deceased)
        assertEquals(0, model.livingNonSelfCount)
        assertTrue(model.core.isEmpty())
        assertTrue(model.otherGroups.isEmpty())
        assertEquals(3, model.deceasedTotal)
        assertEquals(3, model.deceasedGroups.sumOf { it.members.size })
        // 默认收起；分组内部仍保留原有关系分类（至亲 + 父系亲属）
        assertFalse(model.isExpanded(FamilyHomeModel.KEY_DECEASED))
        assertEquals(
            listOf("至亲", "父系亲属"),
            model.deceasedGroups.map { it.title }
        )
        // 已故家人不允许置顶，清掉历史残留的置顶引用
        assertTrue(FamilyHomeModel.sanitizeFavoriteIds(ov, listOf("p1", "p2")).isEmpty())
        assertFalse(FamilyHomeModel.canBeFavorite(ov, "p1"))
    }

    @Test
    fun 已故家人展开覆盖生效且内部组可单独折叠() {
        val ov = FamilyHomeFixtures.allDeceasedOverview()
        val model = FamilyHomeModel.build(
            ov,
            expandedOverrides = mapOf(
                FamilyHomeModel.KEY_DECEASED to true,
                FamilyHomeModel.KEY_DECEASED_CORE to false
            )
        )
        assertTrue(model.isExpanded(FamilyHomeModel.KEY_DECEASED))
        assertFalse(model.isExpanded(FamilyHomeModel.KEY_DECEASED_CORE))
        assertTrue(model.isExpanded(FamilyHomeModel.deceasedOtherGroupKey(
            FamilyGrouping.OtherGroup.PATERNAL)))
    }

    @Test
    fun 常用家人有序且从下方分组移除不重复计数() {
        val ov = FamilyHomeFixtures.fivePersonOverview()
        val wife = ov.core.first { it.person.name == "苏晴" }
        val dad = ov.core.first { it.person.name == "林建国" }
        val model = FamilyHomeModel.build(
            ov,
            favoriteIds = listOf(wife.person.id, dad.person.id)
        )
        assertEquals(listOf("苏晴", "林建国"), model.favorites.map { it.person.name })
        // 下方至亲不再重复展示
        assertEquals(3, model.core.size)
        assertTrue(model.core.none { it.person.id == wife.person.id || it.person.id == dad.person.id })
        // 总人数仍按完整家庭计算
        assertEquals(5, model.counts.total)
        assertEquals(5, model.counts.alive)
    }

    @Test
    fun 置顶列表清洗无效重复本人与已故() {
        val aliveOv = FamilyHomeFixtures.fivePersonOverview()
        val dadId = aliveOv.core.first { it.person.name == "林建国" }.person.id
        val cleaned = FamilyHomeModel.sanitizeFavoriteIds(
            aliveOv,
            listOf(dadId, "不存在", aliveOv.self.person.id, dadId, "")
        )
        assertEquals(listOf(dadId), cleaned)
        assertFalse(FamilyHomeModel.canBeFavorite(aliveOv, aliveOv.self.person.id))
        assertFalse(FamilyHomeModel.canBeFavorite(aliveOv, "不存在"))
    }

    @Test
    fun 人物状态健在与已故切换时自动移动() {
        val base = FamilyHomeFixtures.fivePersonOverview()
        val dadId = base.core.first { it.person.name == "林建国" }.person.id
        fun withDadStatus(status: LivingStatus): FamilyOverview {
            val byId = base.byId.mapValues { (id, o) ->
                if (id == dadId) o.copy(person = o.person.copy(livingStatus = status)) else o
            }
            return base.copy(
                self = byId.getValue(base.self.person.id),
                byId = byId,
                core = base.core.map { byId.getValue(it.person.id) },
                others = base.others.map { byId.getValue(it.person.id) }
            )
        }
        val deadOv = withDadStatus(LivingStatus.DECEASED)
        val deadModel = FamilyHomeModel.build(
            deadOv,
            favoriteIds = listOf(dadId)
        )
        // 已故后不允许留在常用家人，也不留在至亲；自动移入故去的家人
        assertTrue(deadModel.favorites.isEmpty())
        assertTrue(deadModel.favoriteIds.isEmpty())
        assertEquals(4, deadModel.counts.alive)
        assertEquals(1, deadModel.counts.deceased)
        assertTrue(deadModel.core.none { it.person.id == dadId })
        val deadGroup = deadModel.deceasedGroups.first { it.key == FamilyHomeModel.KEY_DECEASED_CORE }
        assertEquals(listOf(dadId), deadGroup.members.map { it.person.id })

        // 恢复健在并重新置顶后回归至亲
        val aliveModel = FamilyHomeModel.build(
            withDadStatus(LivingStatus.ALIVE),
            favoriteIds = listOf(dadId)
        )
        assertTrue(aliveModel.favorites.any { it.person.id == dadId })
        assertTrue(aliveModel.deceasedGroups.isEmpty())
    }

    @Test
    fun 十人以内默认全部展开() {
        val model = FamilyHomeModel.build(FamilyHomeFixtures.fivePersonOverview())
        assertTrue(model.isExpanded(FamilyHomeModel.KEY_FAVORITES))
        assertTrue(model.isExpanded(FamilyHomeModel.KEY_CORE))
        assertFalse(model.isExpanded(FamilyHomeModel.KEY_DECEASED))
    }

    @Test
    fun 十一到三十人其他亲属默认收起至亲展开() {
        val ov = FamilyHomeFixtures.medium20Overview()
        val model = FamilyHomeModel.build(ov)
        assertEquals(20, model.counts.total)
        assertTrue(model.livingNonSelfCount in 11..30)
        assertTrue(model.otherGroups.isNotEmpty())
        assertTrue(model.isExpanded(FamilyHomeModel.KEY_FAVORITES))
        assertTrue(model.isExpanded(FamilyHomeModel.KEY_CORE))
        model.otherGroups.forEach { assertFalse(model.isExpanded(it.key)) }
        // 11～30 人：至亲不截断
        assertEquals(model.coreTotal, model.visibleCore.size)
        assertFalse(model.canShowAllCore)
        assertFalse(model.isExpanded(FamilyHomeModel.KEY_DECEASED))
    }

    @Test
    fun 五十五人大家庭默认首页至亲预览与其余收起() {
        val ov = FamilyHomeFixtures.large55Overview()
        val model = FamilyHomeModel.build(ov)
        assertEquals(55, model.counts.total)
        assertTrue(model.livingNonSelfCount > 30)
        assertTrue(model.otherGroups.isNotEmpty())
        model.otherGroups.forEach { assertFalse(model.isExpanded(it.key)) }
        assertTrue(model.isExpanded(FamilyHomeModel.KEY_CORE))
        assertTrue(model.coreTotal > FamilyHomeModel.CORE_PREVIEW_LIMIT)
        assertEquals(FamilyHomeModel.CORE_PREVIEW_LIMIT, model.visibleCore.size)
        assertTrue(model.canShowAllCore)
    }

    @Test
    fun 三十人以上默认仅显示前六位至亲并支持查看全部() {
        val ov = FamilyHomeFixtures.large200Overview()
        val model = FamilyHomeModel.build(ov)
        assertEquals(200, model.counts.total)
        assertTrue(model.livingNonSelfCount > 30)
        assertTrue(model.coreTotal > FamilyHomeModel.CORE_PREVIEW_LIMIT)
        assertEquals(FamilyHomeModel.CORE_PREVIEW_LIMIT, model.visibleCore.size)
        assertTrue(model.canShowAllCore)
        // 查看全部后展示完整至亲，按钮消失
        val all = FamilyHomeModel.build(ov, coreShowAll = true)
        assertEquals(all.coreTotal, all.visibleCore.size)
        assertFalse(all.canShowAllCore)
        // 折叠后不展示任何至亲
        val collapsed = FamilyHomeModel.build(
            ov, expandedOverrides = mapOf(FamilyHomeModel.KEY_CORE to false)
        )
        assertTrue(collapsed.visibleCore.isEmpty())
        assertFalse(collapsed.canShowAllCore)
    }

    @Test
    fun 用户折叠覆盖持久生效且不因人数变化重置() {
        val overrides = mapOf(
            FamilyHomeModel.KEY_CORE to false,
            FamilyHomeModel.KEY_DECEASED to true,
            FamilyHomeModel.otherGroupKey(FamilyGrouping.OtherGroup.PATERNAL) to true
        )
        val small = FamilyHomeModel.build(
            FamilyHomeFixtures.fivePersonOverview(), expandedOverrides = overrides)
        assertFalse(small.isExpanded(FamilyHomeModel.KEY_CORE))
        assertTrue(small.isExpanded(FamilyHomeModel.KEY_DECEASED))
        val large = FamilyHomeModel.build(
            FamilyHomeFixtures.large55Overview(), expandedOverrides = overrides)
        assertFalse(large.isExpanded(FamilyHomeModel.KEY_CORE))
        assertTrue(large.isExpanded(FamilyHomeModel.KEY_DECEASED))
        assertTrue(large.isExpanded(
            FamilyHomeModel.otherGroupKey(FamilyGrouping.OtherGroup.PATERNAL)))
        // 未覆盖的其他组仍走大家庭默认收起
        val siblingsKey = FamilyHomeModel.otherGroupKey(FamilyGrouping.OtherGroup.SIBLINGS)
        if (large.otherGroups.any { it.key == siblingsKey }) {
            assertFalse(large.isExpanded(siblingsKey))
        }
    }

    @Test
    fun 空家庭模型所有计数为零() {
        val model = FamilyHomeModel.build(FamilyHomeFixtures.emptyOverview())
        assertEquals(0, model.counts.total)
        assertEquals(0, model.counts.alive)
        assertEquals(0, model.counts.deceased)
        assertTrue(model.favorites.isEmpty())
        assertTrue(model.core.isEmpty())
        assertTrue(model.otherGroups.isEmpty())
        assertTrue(model.deceasedGroups.isEmpty())
    }

    @Test
    fun 五百人家庭分组统计守恒且构建快速() {
        val ov = FamilyHomeFixtures.large500Overview()
        val started = System.nanoTime()
        var model: FamilyHomeModelData? = null
        repeat(5) { model = FamilyHomeModel.build(ov) }
        val elapsedMs = (System.nanoTime() - started) / 1_000_000
        assertNotNull(model)
        val m = model!!
        assertEquals(500, m.counts.total)
        assertEquals(m.counts.alive + m.counts.deceased, m.counts.total)
        assertEquals(500, m.counts.alive + m.counts.deceased)
        val shownElsewhere = m.favorites.size + m.core.size +
            m.otherGroups.sumOf { it.members.size }
        assertEquals(m.counts.alive, shownElsewhere)
        assertEquals(m.counts.deceased, m.deceasedGroups.sumOf { it.members.size })
        // 宽裕的上限：500 人纯模型构建不应成为主线程负担
        assertTrue("500 人模型构建 5 次耗时 ${elapsedMs}ms", elapsedMs < 3000)
        println("FamilyHomeModel 500 人构建 5 次耗时: ${elapsedMs}ms")
    }
}
