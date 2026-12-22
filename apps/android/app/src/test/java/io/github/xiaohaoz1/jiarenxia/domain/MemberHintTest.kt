package io.github.xiaohaoz1.jiarenxia.domain

import io.github.xiaohaoz1.jiarenxia.core.model.BirthdayValue
import io.github.xiaohaoz1.jiarenxia.core.model.LivingStatus
import io.github.xiaohaoz1.jiarenxia.core.model.PartialDate
import io.github.xiaohaoz1.jiarenxia.testutil.FamilyHomeFixtures
import org.junit.Assert.*
import org.junit.Test

class MemberHintTest {
    private val today = FamilyHomeFixtures.today
    private val lunar = FamilyHomeFixtures.lunar
    private val family = FamilyHomeFixtures.fivePersonOverview()
    private val mom = family.byId.getValue("p2")

    @Test fun 一个人只显示最近生日且优先于联系提醒() {
        val both = mom.copy(birthdays = listOf(
            BirthdayValue(PartialDate(1964, 10, 9)), BirthdayValue(PartialDate(1964, 10, 3))
        ))
        assertEquals("今天生日", memberHint(mom, today, lunar, 32)?.text)
        assertEquals("明天生日", memberHint(both, today, lunar, 32)?.text)
        assertEquals("7 天后生日", memberHint(mom, today.minusDays(7), lunar, null)?.text)
        assertNull(memberHint(mom, today.minusDays(8), lunar, null))
    }

    @Test fun 无历史时不猜测上次联系日期() {
        val dad = family.byId.getValue("p1")
        assertEquals("该联系了", memberHint(dad, today, lunar, 0)?.text)
        assertEquals("32 天未联系", memberHint(dad, today, lunar, 32)?.text)
        assertNull(memberHint(dad, today, lunar, null))
    }

    @Test fun 故去家人与本人不显示提示() {
        val past = mom.copy(person = mom.person.copy(livingStatus = LivingStatus.DECEASED))
        assertNull(memberHint(past, today, lunar, 30))
        assertNull(memberHint(family.self, today, lunar, 30))
    }
}
