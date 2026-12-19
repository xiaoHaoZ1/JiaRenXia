package io.github.xiaohaoz1.jiarenxia.navigation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.xiaohaoz1.jiarenxia.data.ContactPrompt
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 「打完电话记一笔」通知正文深链的时序回归：
 * 清 pending 请求不能取消正在挂起（查库重建「只问一次」）的 rearm。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PostCallDeepLinkEffectTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun 清请求不会取消正在挂起的rearm_落位后才清并弹窗() {
        val prompt = ContactPrompt("p1", "妈妈", 1_000L)
        var pending by mutableStateOf<ContactPrompt?>(prompt)
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var rearmed: ContactPrompt? = null
        var consumed = false

        composeRule.setContent {
            PostCallDeepLinkEffect(
                pending = pending,
                currentRoute = Routes.PERSON,
                currentPersonId = "p1",
                personExists = { true },
                rearm = {
                    started.complete(Unit)
                    release.await()
                    rearmed = it
                },
                onConsumed = {
                    consumed = true
                    pending = null
                }
            )
        }
        composeRule.waitUntil(5_000) { started.isCompleted }
        // rearm 还挂在数据库查询上时，若提前清请求，effect key 变化会取消它
        release.complete(Unit)
        composeRule.waitUntil(5_000) { rearmed != null && consumed }
        assertEquals(prompt, rearmed)
        assertNull(pending)
        assertTrue(consumed)
    }

    @Test
    fun 还没到目标详情页不rearm不消费() {
        val prompt = ContactPrompt("p1", "妈妈", 1_000L)
        var pending by mutableStateOf<ContactPrompt?>(prompt)
        var rearmed = false
        var consumed = false

        composeRule.setContent {
            PostCallDeepLinkEffect(
                pending = pending,
                currentRoute = Routes.MAIN,
                currentPersonId = null,
                personExists = { true },
                rearm = { rearmed = true },
                onConsumed = {
                    consumed = true
                    pending = null
                }
            )
        }
        composeRule.waitForIdle()
        assertEquals(prompt, pending)
        assertTrue(!rearmed)
        assertTrue(!consumed)
    }

    @Test
    fun 人物已删直接消费不rearm() {
        val prompt = ContactPrompt("ghost", "", 1_000L)
        var pending by mutableStateOf<ContactPrompt?>(prompt)
        var rearmed = false
        var consumed = false

        composeRule.setContent {
            PostCallDeepLinkEffect(
                pending = pending,
                currentRoute = Routes.MAIN,
                currentPersonId = null,
                personExists = { false },
                rearm = { rearmed = true },
                onConsumed = {
                    consumed = true
                    pending = null
                }
            )
        }
        composeRule.waitUntil(5_000) { consumed }
        assertNull(pending)
        assertTrue(!rearmed)
    }
}
