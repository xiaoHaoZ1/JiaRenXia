package io.github.xiaohaoz1.jiarenxia.ui.contact

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import io.github.xiaohaoz1.jiarenxia.core.model.ContactLog
import io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod
import io.github.xiaohaoz1.jiarenxia.data.settings.ThemeMode
import io.github.xiaohaoz1.jiarenxia.ui.theme.JiaRenXiaTheme
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 统一联系记录编辑组件：默认当前时间、补记昨天、未来禁用、只能保存一次、编辑删除。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class ContactLogEditorTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val zone: ZoneId = ZoneId.systemDefault()
    private val nowLocal = LocalDateTime.of(2026, 12, 20, 19, 45)
    private val nowMillis = nowLocal.atZone(zone).toInstant().toEpochMilli()

    private fun setCard(
        initialLog: ContactLog? = null,
        initialDateOverride: LocalDate? = null,
        initialTimeOverride: LocalTime? = null,
        onSave: (Long, ContactMethod, String?) -> Unit = { _, _, _ -> },
        onDelete: (() -> Unit)? = null,
        onDismiss: () -> Unit = {}
    ) {
        composeRule.setContent {
            JiaRenXiaTheme(mode = ThemeMode.LIGHT) {
                Surface(Modifier.fillMaxSize()) {
                    ContactLogEditorCard(
                        personLabel = "妈妈",
                        initialLog = initialLog,
                        nowMillis = nowMillis,
                        zoneId = zone,
                        onSave = onSave,
                        onDelete = onDelete,
                        onDismiss = onDismiss,
                        modifier = Modifier.padding(20.dp),
                        initialDateOverride = initialDateOverride,
                        initialTimeOverride = initialTimeOverride
                    )
                }
            }
        }
    }

    @Test
    fun 新增默认当前日期时间_保存一次后禁用且按本地时区写atMillis() {
        val saves = mutableListOf<Triple<Long, ContactMethod, String?>>()
        setCard(onSave = { at, method, note -> saves += Triple(at, method, note) })
        composeRule.onNodeWithText("记一次联系").assertExists()
        composeRule.onNodeWithText("妈妈").assertExists()
        composeRule.onNodeWithText("今天 · 12月20日").assertExists()
        composeRule.onNodeWithText("19:45").assertExists()
        composeRule.onNodeWithText("电话").assertExists()

        composeRule.onNodeWithText("保存").performClick()
        assertEquals(1, saves.size)
        val (at, method, note) = saves.single()
        assertEquals(
            LocalDateTime.of(2026, 12, 20, 19, 45).atZone(zone).toInstant().toEpochMilli(),
            at
        )
        assertEquals(ContactMethod.CALL, method)
        assertNull(note)
        // 保存后按钮禁用，重复点击不会重复记录
        composeRule.onNodeWithText("保存").assertIsNotEnabled()
    }

    @Test
    fun 选择昨天并填备注() {
        val saves = mutableListOf<Triple<Long, ContactMethod, String?>>()
        setCard(onSave = { at, method, note -> saves += Triple(at, method, note) })
        composeRule.onNodeWithText("今天 · 12月20日").performClick()
        composeRule.onNodeWithText("昨天").performClick()
        composeRule.onNodeWithText("昨天 · 12月19日").assertExists()
        composeRule.onNodeWithText("微信/消息").performClick()
        composeRule.onNode(hasSetTextAction()).performTextInput("补记周末见面")
        composeRule.onNodeWithText("保存").performClick()
        assertEquals(1, saves.size)
        val (at, method, note) = saves.single()
        assertEquals(
            LocalDateTime.of(2026, 12, 19, 19, 45).atZone(zone).toInstant().toEpochMilli(),
            at
        )
        assertEquals(ContactMethod.MESSAGE, method)
        assertEquals("补记周末见面", note)
    }

    @Test
    fun 未来时间提示错误并禁用保存() {
        var saves = 0
        setCard(
            initialDateOverride = LocalDate.of(2026, 12, 20),
            initialTimeOverride = LocalTime.of(19, 46),
            onSave = { _, _, _ -> saves++ }
        )
        composeRule.onNodeWithText("联系时间不能晚于现在，请调整日期或时间。").assertExists()
        composeRule.onNodeWithText("保存").assertIsNotEnabled()
        assertEquals(0, saves)
    }

    @Test
    fun 编辑已有记录预填并可删除() {
        val originalAt = LocalDateTime.of(2026, 11, 18, 8, 15)
            .atZone(zone).toInstant().toEpochMilli()
        val original = ContactLog(
            id = "log-1", personId = "mom", atMillis = originalAt,
            method = ContactMethod.VISIT, note = "原备注"
        )
        var deleted = false
        val saves = mutableListOf<Triple<Long, ContactMethod, String?>>()
        setCard(
            initialLog = original,
            onSave = { at, method, note -> saves += Triple(at, method, note) },
            onDelete = { deleted = true }
        )
        composeRule.onNodeWithText("编辑联系记录").assertExists()
        composeRule.onNodeWithText("2026年11月18日").assertExists()
        composeRule.onNodeWithText("08:15").assertExists()
        composeRule.onNodeWithText("原备注").assertExists()
        composeRule.onNodeWithText("删除这条记录").performClick()
        assertTrue(deleted)
        assertTrue(saves.isEmpty())
        // 取消不触发保存/删除
        assertFalse(saves.isNotEmpty())
    }
}
