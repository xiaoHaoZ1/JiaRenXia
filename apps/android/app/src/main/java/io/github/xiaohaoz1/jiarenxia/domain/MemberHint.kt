package io.github.xiaohaoz1.jiarenxia.domain

import io.github.xiaohaoz1.jiarenxia.core.model.LivingStatus
import io.github.xiaohaoz1.jiarenxia.core.model.Pregnancy
import io.github.xiaohaoz1.jiarenxia.domain.baby.BabyMath
import io.github.xiaohaoz1.jiarenxia.domain.lunar.BirthdayMath
import io.github.xiaohaoz1.jiarenxia.domain.lunar.LunarCalendar
import io.github.xiaohaoz1.jiarenxia.domain.pregnancy.PregnancyMath
import java.time.LocalDate

/** 名单里的单条人物提示，不影响成员的分组或排序。 */
internal data class MemberHint(val text: String, val birthday: Boolean = false, val canCall: Boolean = false)

/** 一周内的生日优先，其次为联系提示；孕周与宝宝月龄仅作为补充资料。 */
internal fun memberHint(
    member: PersonOverview,
    today: LocalDate,
    lunar: LunarCalendar,
    contactDays: Int?,
    pregnancy: Pregnancy? = null
): MemberHint? {
    if (member.person.livingStatus != LivingStatus.ALIVE || member.person.isSelf) return null
    val days = member.birthdays.mapNotNull { BirthdayMath.daysUntil(it, today, lunar) }
        .filter { it in 0..7 }.minOrNull()
    if (days != null) {
        val text = when (days) {
            0 -> "今天生日"
            1 -> "明天生日"
            2 -> "后天生日"
            else -> "$days 天后生日"
        }
        return MemberHint(text, birthday = true, canCall = true)
    }
    if (contactDays != null) {
        return MemberHint(if (contactDays > 0) "$contactDays 天未联系" else "该联系了", canCall = true)
    }
    if (pregnancy != null) return MemberHint(PregnancyMath.familyShortText(pregnancy.dueDate, today))
    return BirthdayMath.resolveBirthDate(member.birthdays, lunar).date
        ?.let { BabyMath.ageText(it, today) }?.let { MemberHint(it) }
}
