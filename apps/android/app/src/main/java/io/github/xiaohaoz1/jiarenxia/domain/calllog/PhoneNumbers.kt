package io.github.xiaohaoz1.jiarenxia.domain.calllog

/**
 * 家庭成员号码的本地归一化：只做确定性格式归一（+86 / 0086 / 86 /
 * 国内长途 0 前缀 / 空格 / 连字符 / 括号 / 点），不做末几位等模糊匹配。
 * 无法确认的号码返回 null，一律不参与匹配。
 */
object PhoneNumbers {

    private val ALLOWED = Regex("^[+0-9\\s\\-().]+$")

    /** 归一化为稳定的数字串；中国号码统一为 86 开头（手机 86+11 位，座机 86+区号+号码）。 */
    fun canonical(raw: String?): String? {
        if (raw == null) return null
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || !ALLOWED.matches(trimmed)) return null
        if (trimmed.indexOf('+') > 0 || trimmed.count { it == '+' } > 1) return null
        val hasPlus = trimmed.startsWith("+")
        val digits = trimmed.filter { it.isDigit() }
        if (digits.isEmpty()) return null
        if (digits.all { it == '0' }) return null

        val chinaNational: String? = when {
            hasPlus && digits.startsWith("86") -> digits.removePrefix("86")
            !hasPlus && digits.startsWith("0086") -> digits.removePrefix("0086")
            !hasPlus && digits.startsWith("00") -> null // 其他国家国际冠字，下方统一处理
            // 无加号但带 86 国家码：手机（86+11=13 位）或座机（86+10/11=12/13 位）
            !hasPlus && digits.startsWith("86") && digits.length >= 12 -> digits.removePrefix("86")
            !hasPlus && digits.startsWith("0") -> digits.removePrefix("0")
            !hasPlus && digits.length == 11 && digits.startsWith("1") -> digits
            else -> null
        }
        if (chinaNational != null) {
            if (chinaNational.length == 11 && chinaNational.startsWith("1")) {
                // 中国大陆手机号：1[3-9] + 9 位
                if (!Regex("^1[3-9]\\d{9}$").matches(chinaNational)) return null
            } else {
                // 座机：去掉国内长途前缀 0 后应为 10–11 位区号+号码（北京 10 开头）
                if (!Regex("^[1-9]\\d{9,10}$").matches(chinaNational)) return null
            }
            return "86" + chinaNational
        }

        // 其他国际号码：去掉 00 国际冠字后保留国家码+号码，要求 7–15 位
        val international = if (!hasPlus && digits.startsWith("00")) {
            digits.removePrefix("00")
        } else {
            digits
        }
        if (international.length !in 7..15) return null
        return international
    }

    /** 归一化后的号码是否是可接受的有效号码。 */
    fun isValid(raw: String?): Boolean = canonical(raw) != null
}
