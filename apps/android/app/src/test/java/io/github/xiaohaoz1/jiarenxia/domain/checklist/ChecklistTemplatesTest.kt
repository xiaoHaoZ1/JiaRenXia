package io.github.xiaohaoz1.jiarenxia.domain.checklist

import org.junit.Assert.assertTrue
import org.junit.Test

class ChecklistTemplatesTest {
    @Test
    fun `出生后清单各组标题有效且不重复`() {
        listOf(ChecklistTemplates.POSTNATAL_BABY_ITEMS, ChecklistTemplates.POSTNATAL_MOM_ITEMS)
            .forEach { items ->
                val titles = items.map { it.title }
                assertTrue(titles.isNotEmpty())
                assertTrue(titles.all { it.isNotBlank() && it.length <= 30 })
                assertTrue(titles.distinct() == titles)
            }
    }
}
