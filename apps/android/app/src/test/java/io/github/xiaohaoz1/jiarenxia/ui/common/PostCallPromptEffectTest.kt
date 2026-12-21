package io.github.xiaohaoz1.jiarenxia.ui.common

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import io.github.xiaohaoz1.jiarenxia.core.model.Gender
import io.github.xiaohaoz1.jiarenxia.core.model.RelationRole
import io.github.xiaohaoz1.jiarenxia.data.CallQuestionRepositoryImpl
import io.github.xiaohaoz1.jiarenxia.data.ContactPrompt
import io.github.xiaohaoz1.jiarenxia.data.ContactRepositoryImpl
import io.github.xiaohaoz1.jiarenxia.data.IdGenerator
import io.github.xiaohaoz1.jiarenxia.data.PersonDraft
import io.github.xiaohaoz1.jiarenxia.data.RepoTestBase
import io.github.xiaohaoz1.jiarenxia.data.TimeSource
import io.github.xiaohaoz1.jiarenxia.reminder.PostCallNotifier
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 「联系上了吗」弹窗对重复通知正文点开（重复 rearm 同一拨号）的回归：
 * 已有弹窗显示时把重复的待提示收掉，答复后不残留。
 */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PostCallPromptEffectTest : RepoTestBase() {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var notifier: PostCallNotifier

    @Before
    fun setUpNotifier() {
        var seq = 0
        val ids = object : IdGenerator { override fun newId() = "pc-" + (++seq) }
        // 拨号时刻与「联系上了」记录都取真实当前时间（10 分钟窗口也用系统时间判断）
        val clock = object : TimeSource { override fun now() = System.currentTimeMillis() }
        notifier = PostCallNotifier(
            ApplicationProvider.getApplicationContext(),
            ContactRepositoryImpl(db, ids, clock),
            CallQuestionRepositoryImpl(db, ids, clock)
        )
    }

    private suspend fun mom(): String {
        val me = createSelf()
        return repo.createRelative(
            PersonDraft("妈妈", Gender.FEMALE), me, RelationRole.MOTHER).ok()
    }

    @Test
    fun 弹窗已显示时重复rearm同一拨号会收掉待提示不残留() {
        val m = runBlocking { mom() }
        // 普通拨号待提示只在 10 分钟窗口内弹窗，拨号时刻取当前时间
        val p = ContactPrompt(m, "妈妈", System.currentTimeMillis())
        composeRule.setContent {
            PostCallPromptEffect(notifier) { _, _ -> }
        }
        notifier.dialMade(p)
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("联系上了吗？")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("联系上了吗？").assertIsDisplayed()
        assertNull(notifier.pending.value)

        // 重复点通知正文：详情页还在同一页，rearm 又会发一份强制待提示
        runBlocking { notifier.rearm(p) }
        composeRule.waitUntil(5_000) { notifier.pending.value == null }
        composeRule.waitForIdle()
        // 仍只有一个弹窗
        composeRule.onAllNodesWithText("联系上了吗？")
            .fetchSemanticsNodes().size.let { org.junit.Assert.assertEquals(1, it) }

        composeRule.onNodeWithText("没联系上").performClick()
        composeRule.waitForIdle()
        assertNull(notifier.pending.value)
        composeRule.onAllNodesWithText("联系上了吗？")
            .fetchSemanticsNodes().isEmpty().let { org.junit.Assert.assertTrue(it) }
    }

    @Test
    fun 通知栏答复同一拨号会收掉已显示弹窗且不再弹回() {
        val m = runBlocking { mom() }
        val p = ContactPrompt(m, "妈妈", System.currentTimeMillis())
        composeRule.setContent {
            PostCallPromptEffect(notifier) { _, _ -> }
        }
        notifier.dialMade(p)
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("联系上了吗？")
                .fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(runBlocking { notifier.logConnectedFromNotification(m, p.atMillis) })
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("联系上了吗？")
                .fetchSemanticsNodes().isEmpty()
        }
        assertNull(notifier.pending.value)
        // 通知栏已答复后，通知正文即使迟到 rearm 也不再弹旧提示
        runBlocking { notifier.rearm(p) }
        composeRule.waitForIdle()
        assertNull(notifier.pending.value)
        composeRule.onAllNodesWithText("联系上了吗？")
            .fetchSemanticsNodes().isEmpty().let { org.junit.Assert.assertTrue(it) }
        org.junit.Assert.assertEquals(
            1, runBlocking { db.contactLogDao().getAll().size })
    }
}
