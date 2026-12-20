package io.github.xiaohaoz1.jiarenxia.domain.calllog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneNumbersTest {

    @Test
    fun `+86 0086 86 空格连字符括号统一归一`() {
        val cases = listOf(
            "+86 138-0013-8000",
            "0086 138 0013 8000",
            "86 13800138000",
            "13800138000",
            "138-0013-8000",
            "(138) 0013-8000"
        )
        cases.forEach {
            assertEquals(it, "8613800138000", PhoneNumbers.canonical(it))
        }
    }

    @Test
    fun `座机也去掉国内长途0前缀`() {
        assertEquals("861088886666", PhoneNumbers.canonical("010-8888-6666"))
        assertEquals("861088886666", PhoneNumbers.canonical("+86 10 8888 6666"))
        assertEquals("861088886666", PhoneNumbers.canonical("00861088886666"))
        assertEquals("8675512345678", PhoneNumbers.canonical("0755 1234 5678"))
    }

    @Test
    fun `非法号码不参与匹配`() {
        assertNull(PhoneNumbers.canonical(null))
        assertNull(PhoneNumbers.canonical(""))
        assertNull(PhoneNumbers.canonical("12345"))
        assertNull(PhoneNumbers.canonical("1380013800a"))
        assertNull(PhoneNumbers.canonical("12800138000"))
        assertNull(PhoneNumbers.canonical("+86"))
        assertNull(PhoneNumbers.canonical("00000000000"))
        assertFalse(PhoneNumbers.isValid("123"))
        assertTrue(PhoneNumbers.isValid("+86 138 0013 8000"))
    }

    @Test
    fun `国际号码加号与00前缀一致`() {
        assertEquals("14155550100", PhoneNumbers.canonical("+1 415 555 0100"))
        assertEquals("14155550100", PhoneNumbers.canonical("001 415 555 0100"))
    }
}
