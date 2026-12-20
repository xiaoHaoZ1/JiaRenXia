package io.github.xiaohaoz1.jiarenxia.reminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod
import io.github.xiaohaoz1.jiarenxia.core.model.Gender
import io.github.xiaohaoz1.jiarenxia.core.model.RelationRole
import io.github.xiaohaoz1.jiarenxia.data.CallQuestionRepository
import io.github.xiaohaoz1.jiarenxia.data.db.CallQuestionEntity
import io.github.xiaohaoz1.jiarenxia.data.CallQuestionRepositoryImpl
import io.github.xiaohaoz1.jiarenxia.data.ContactPrompt
import io.github.xiaohaoz1.jiarenxia.data.ContactRepositoryImpl
import io.github.xiaohaoz1.jiarenxia.data.IdGenerator
import io.github.xiaohaoz1.jiarenxia.data.PersonDraft
import io.github.xiaohaoz1.jiarenxia.data.RepoTestBase
import io.github.xiaohaoz1.jiarenxia.data.TimeSource
import io.github.xiaohaoz1.jiarenxia.domain.call.CallQuestionPrompt
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.robolectric.Shadows.shadowOf

/**
 * 「打完电话记一笔」通知器：发通知/收通知与待提示的同步、
 * 通知动作记一笔（去重与「只问一次」划掉）、rearm 强制恢复。
 * 真实内存库 + Robolectric（通知经 ShadowNotificationManager 断言）。
 */
class PostCallNotifierTest : RepoTestBase() {

    private var seq = 0
    private lateinit var contacts: ContactRepositoryImpl
    private lateinit var questions: CallQuestionRepositoryImpl
    private lateinit var notifier: PostCallNotifier
    private lateinit var nm: NotificationManager

    @Before
    fun setUpNotifier() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        contacts = ContactRepositoryImpl(
            db, ids(), object : TimeSource { override fun now() = now })
        questions = CallQuestionRepositoryImpl(
            db, ids(), object : TimeSource { override fun now() = now })
        notifier = PostCallNotifier(context, contacts, questions)
        nm = context.getSystemService(NotificationManager::class.java)
    }

    private fun ids() = object : IdGenerator { override fun newId() = "n-" + (++seq) }

    private fun posted() = shadowOf(nm).getNotification(
        null, PostCallNotifier.NOTIFICATION_ID)

    /** “我” + 妈妈；返回妈妈 id。 */
    private suspend fun mom(): String {
        val me = createSelf()
        return repo.createRelative(
            PersonDraft("妈妈", Gender.FEMALE), me, RelationRole.MOTHER).ok()
    }

    private fun prompt(personId: String, at: Long = now) =
        ContactPrompt(personId, "妈妈", at)

    @Test
    fun 拨号写待提示并发通知_展示消费后通知仍在() = runTest {
        val m = mom()
        notifier.dialMade(prompt(m))
        assertEquals(m, notifier.pending.value?.prompt?.personId)
        assertFalse(notifier.pending.value!!.force)
        assertNotNull(posted())

        notifier.consumeForDisplay()
        assertNull(notifier.pending.value)
        assertNotNull("弹窗展示后通知要留着，仍可动作记一笔", posted())
    }

    @Test
    fun 答复后待提示与通知一起收掉() = runTest {
        notifier.dialMade(prompt(mom()))
        notifier.answered()
        assertNull(notifier.pending.value)
        assertNull(posted())
    }

    @Test
    fun logConnected按拨号时刻记电话_只删勾选的只问一次() = runTest {
        val m = mom()
        val q1 = questions.add(m, "吃药了吗", keep = false).ok()
        val q2 = questions.add(m, "复查去了吗", keep = false).ok()
        val q3 = questions.add(m, "血压量了吗", keep = true).ok()
        val p = prompt(m, at = now - 5_000).copy(
            oneTimeQuestions = listOf(
                CallQuestionPrompt(q1, "吃药了吗"),
                CallQuestionPrompt(q2, "复查去了吗")))

        notifier.logConnected(p, checkedQuestionIds = setOf(q1))

        val log = contacts.getLogs().single()
        assertEquals(m, log.personId)
        assertEquals(ContactMethod.CALL, log.method)
        assertEquals(now - 5_000, log.atMillis)
        val rest = questions.getForPerson(m).map { it.id }
        assertEquals(listOf(q2, q3), rest)
        assertNull(notifier.pending.value)
    }

    @Test
    fun 通知联系上了_有待提示按快照删() = runTest {
        val m = mom()
        val asked = questions.add(m, "问过的那条", keep = false).ok()
        questions.add(m, "每次都问", keep = true)
        notifier.dialMade(prompt(m).copy(
            oneTimeQuestions = listOf(CallQuestionPrompt(asked, "问过的那条"))))

        assertTrue(notifier.logConnectedFromNotification(m, now))

        val log = contacts.getLogs().single()
        assertEquals(ContactMethod.CALL, log.method)
        assertEquals(now, log.atMillis)
        // 快照里的只问一次删了，每次都问保留
        assertTrue(questions.getForPerson(m).all { it.keep })
        assertNull(notifier.pending.value)
        assertNull(posted())
    }

    @Test
    fun 通知联系上了_无快照按当前只问一次删() = runTest {
        val m = mom()
        questions.add(m, "只问一次甲", keep = false)
        questions.add(m, "每次都问乙", keep = true)
        // 进程被回收：待提示已丢，但通知还在 → 动作仍能记

        assertTrue(notifier.logConnectedFromNotification(m, now))

        assertEquals(1, contacts.getLogs().size)
        val rest = questions.getForPerson(m)
        assertEquals(1, rest.size)
        assertTrue(rest.single().keep)
    }

    @Test
    fun logConnected同时刻已有记录不再重复插() = runTest {
        val m = mom()
        val p = prompt(m)
        notifier.logConnected(p, emptySet())
        notifier.logConnected(p, emptySet())
        assertEquals(1, contacts.getLogs().size)
    }

    @Test
    fun 通知联系上了_已记过不再重复记() = runTest {
        val m = mom()
        notifier.dialMade(prompt(m))
        assertTrue(notifier.logConnectedFromNotification(m, now))

        assertFalse(notifier.logConnectedFromNotification(m, now))
        assertEquals(1, contacts.getLogs().size)
    }

    @Test
    fun 通知联系上了_人物已删不记() = runTest {
        assertFalse(notifier.logConnectedFromNotification("ghost", now))
        assertTrue(contacts.getLogs().isEmpty())
    }

    @Test
    fun 通知渠道静音但默认优先级_锁屏可见且公开版带操作() = runTest {
        notifier.dialMade(prompt(mom()))
        val channel = nm.getNotificationChannel(PostCallNotifier.CHANNEL_ID)
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, channel.importance)
        assertNull(channel.sound)
        assertFalse(channel.shouldVibrate())
        val n = posted()
        assertEquals(2, n.publicVersion.actions.size)
    }

    @Test
    fun 旧渠道被用户关闭时_升级后不创建新渠道也不发通知_待提示仍保留() = runTest {
        val m = mom()
        nm.createNotificationChannel(NotificationChannel(
            PostCallNotifier.LEGACY_CHANNEL_ID, "打完电话记一笔",
            NotificationManager.IMPORTANCE_NONE))

        notifier.dialMade(prompt(m))

        assertNull("旧渠道关闭，不能在新渠道突然弹通知", posted())
        assertNull(
            "旧渠道关闭时不应创建新渠道",
            nm.getNotificationChannel(PostCallNotifier.CHANNEL_ID))
        assertEquals(
            NotificationManager.IMPORTANCE_NONE,
            nm.getNotificationChannel(PostCallNotifier.LEGACY_CHANNEL_ID)?.importance)
        assertEquals(m, notifier.pending.value?.prompt?.personId)
    }

    @Test
    fun 新渠道被用户关闭后不再发通知_待提示仍留() = runTest {
        val m = mom()
        nm.createNotificationChannel(NotificationChannel(
            PostCallNotifier.CHANNEL_ID, "打完电话记一笔",
            NotificationManager.IMPORTANCE_NONE))

        notifier.dialMade(prompt(m))

        assertNull(posted())
        assertEquals(m, notifier.pending.value?.prompt?.personId)
    }

    @Test
    fun 查库期间已答复_rearm返回后不复活提示且只记一条() = runTest {
        val m = mom()
        val p = prompt(m, at = now - 1_000)
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var queryCount = 0
        val gatedQuestions = object : CallQuestionRepository by questions {
            override suspend fun getForPerson(personId: String): List<CallQuestionEntity> {
                if (queryCount++ == 0) {
                    started.complete(Unit)
                    release.await()
                }
                return questions.getForPerson(personId)
            }
        }
        val gated = PostCallNotifier(
            ApplicationProvider.getApplicationContext(), contacts, gatedQuestions)
        gated.dialMade(p)
        gated.consumeForDisplay() // 快照已被页面消费，rearm 必须查库重建

        val rearmJob = async { gated.rearm(p) }
        started.await()
        // 查库挂起期间通知按钮完成答复并记一条联系
        assertTrue(gated.logConnectedFromNotification(m, p.atMillis))
        release.complete(Unit)
        rearmJob.await()

        assertNull("答复后 rearm 恢复不能把待提示写回来", gated.pending.value)
        assertEquals(1, contacts.getLogs().size)
        assertEquals(p.atMillis, gated.answeredKey.value?.atMillis)
    }

    @Test
    fun A准备取消时B发出新通知_A迟到取消不会删掉B() = runTest {
        val m = mom()
        val pA = ContactPrompt(m, "妈妈A", now - 10_000)
        val pB = ContactPrompt(m, "妈妈B", now)
        notifier.dialMade(pA)
        assertNotNull(posted())

        val aReachedCancel = CountDownLatch(1)
        val releaseA = CountDownLatch(1)
        val bDone = CountDownLatch(1)
        notifier.beforeCancelHook = {
            aReachedCancel.countDown()
            releaseA.await(5, TimeUnit.SECONDS)
        }
        var aWorker: Thread? = null
        var bWorker: Thread? = null
        try {
            aWorker = thread(name = "answer-old-call") {
                notifier.answered(m, pA.atMillis)
            }
            assertTrue("A 应走到取消通知前", aReachedCancel.await(5, TimeUnit.SECONDS))

            bWorker = thread(name = "dial-new-call") {
                try {
                    notifier.dialMade(pB)
                } finally {
                    bDone.countDown()
                }
            }
            // 放行 A 之前让 B 尝试发布：新实现与取消共用 stateLock 会等待，
            // 旧实现此时已发完 B 通知，随后放行 A 的迟到 cancel 会把它删掉。
            bDone.await(300, TimeUnit.MILLISECONDS)
            releaseA.countDown()
            aWorker.join(5_000)
            bWorker.join(5_000)
        } finally {
            releaseA.countDown()
            notifier.beforeCancelHook = null
            aWorker?.join(1_000)
            bWorker?.join(1_000)
        }

        assertFalse(aWorker?.isAlive == true)
        assertFalse(bWorker?.isAlive == true)
        assertEquals(pB.atMillis, notifier.pending.value?.prompt?.atMillis)
        assertEquals("妈妈B", notifier.pending.value?.prompt?.label)
        val notification = posted()
        assertNotNull("A 的迟到 cancel 不能删掉 B 的通知", notification)
        val text = notification!!.extras
            .getCharSequence(android.app.Notification.EXTRA_TEXT)?.toString()
        assertTrue("B 的通知内容应保留：$text", text?.contains("妈妈B") == true)
    }

    @Test
    fun 上一通延迟完成的答复不清掉下一通的通知与待提示() = runTest {
        val m = mom()
        val p1 = prompt(m, at = now - 10_000)
        val p2 = prompt(m, at = now)
        notifier.dialMade(p1)
        notifier.dialMade(p2)

        // 上一通「联系上了」迟到：记 p1 的联系，但不能清掉 p2
        assertTrue(notifier.logConnectedFromNotification(m, p1.atMillis))

        assertEquals(p2.atMillis, notifier.pending.value?.prompt?.atMillis)
        assertNotNull("下一通的通知不能被上一通的答复收掉", posted())
        assertEquals(listOf(p1.atMillis), contacts.getLogs().map { it.atMillis })

        // 下一通仍可正常答复并只记一条
        assertTrue(notifier.logConnectedFromNotification(m, p2.atMillis))
        assertNull(notifier.pending.value)
        assertNull(posted())
        assertEquals(
            listOf(p1.atMillis, p2.atMillis),
            contacts.getLogs().map { it.atMillis }.sorted())
    }

    @Test
    fun 同步导入的同一通电话_通知与弹窗确认均不再重复记() = runTest {
        val m = mom()
        val systemAt = now - 1_000
        assertTrue(contacts.logContact(
            m, ContactMethod.CALL, null, systemAt,
            io.github.xiaohaoz1.jiarenxia.core.model.ContactLogSource.CALL_LOG_SYNC
        ) is io.github.xiaohaoz1.jiarenxia.data.FamilyResult.Success)
        // 拨号时刻与系统通话记录时间差 15 秒：同一通电话，通知「联系上了」不应重复
        assertFalse(notifier.logConnectedFromNotification(m, systemAt + 15_000))
        assertEquals(1, contacts.getLogs().size)
        // 弹窗确认路径同样不重复
        notifier.logConnected(prompt(m, at = systemAt + 20_000), emptySet())
        assertEquals(1, contacts.getLogs().size)
        assertEquals(
            io.github.xiaohaoz1.jiarenxia.core.model.ContactLogSource.CALL_LOG_SYNC,
            contacts.getLogs().single().source
        )
    }

    @Test
    fun 上一通延迟的没联系上不清下一通通知与待提示() = runTest {
        val m = mom()
        val p1 = prompt(m, at = now - 10_000)
        val p2 = prompt(m, at = now)
        notifier.dialMade(p1)
        notifier.dialMade(p2)

        notifier.answered(m, p1.atMillis)

        assertEquals(p2.atMillis, notifier.pending.value?.prompt?.atMillis)
        assertNotNull(posted())
        assertTrue(notifier.logConnectedFromNotification(m, p2.atMillis))
        assertNull(notifier.pending.value)
        assertNull(posted())
    }

    @Test
    fun 通知正文点开先收起待提示_rearm沿用快照并带force() = runTest {
        val m = mom()
        val snapshot = questions.add(m, "拨号时的只问一次", keep = false).ok()
        notifier.dialMade(prompt(m).copy(
            oneTimeQuestions = listOf(CallQuestionPrompt(snapshot, "拨号时的只问一次"))))
        // 点通知正文时离场页面还在前台：先把待提示收起，避免被它先消费
        notifier.holdForOpen(prompt(m))
        assertNull(notifier.pending.value)

        // 等待落位期间库里又新增了「只问一次」，仍沿用拨号时的快照
        questions.add(m, "拨号后新增的只问一次", keep = false)
        notifier.rearm(prompt(m))
        val restored = notifier.pending.value!!
        assertTrue(restored.force)
        assertEquals(
            listOf(CallQuestionPrompt(snapshot, "拨号时的只问一次")),
            restored.prompt.oneTimeQuestions)
    }

    @Test
    fun 冷启动无待提示_rearm按库重建并带force() = runTest {
        val m = mom()
        val q = questions.add(m, "冷启动后重建", keep = false).ok()
        notifier.holdForOpen(prompt(m))
        notifier.rearm(prompt(m))
        val restored = notifier.pending.value!!
        assertTrue(restored.force)
        assertEquals(listOf(q), restored.prompt.oneTimeQuestions.map { it.id })
    }

    @Test
    fun 同一次拨号多处并发答复只记一条() = runTest {
        val m = mom()
        val p = prompt(m)
        // 模拟弹窗与通知动作（含重复点击）同时答复：去重逻辑须串行
        val delayed = object : io.github.xiaohaoz1.jiarenxia.data.ContactRepository
            by contacts {
            override suspend fun getLogs():
                List<io.github.xiaohaoz1.jiarenxia.core.model.ContactLog> {
                delay(20)
                return contacts.getLogs()
            }
        }
        val concurrent = PostCallNotifier(
            ApplicationProvider.getApplicationContext(),
            delayed, questions)
        concurrent.dialMade(p)
        val jobs = listOf(
            async { concurrent.logConnected(p, emptySet()) },
            async { concurrent.logConnectedFromNotification(m, now) },
            async { concurrent.logConnectedFromNotification(m, now) }
        )
        jobs.forEach { it.await() }
        assertEquals(1, contacts.getLogs().size)
        assertNull(concurrent.pending.value)
    }

    @Test
    fun rearm匹配沿用快照_不匹配按当前只问一次重建并带force() = runTest {
        val m = mom()
        questions.add(m, "现在的只问一次", keep = false)
        // 匹配：内存快照优先（哪怕与库里不同也沿用拨号时的条目）
        notifier.dialMade(prompt(m).copy(
            oneTimeQuestions = listOf(CallQuestionPrompt("s1", "快照条目"))))
        notifier.rearm(ContactPrompt(m, "妈妈", now))
        assertEquals(
            listOf(CallQuestionPrompt("s1", "快照条目")),
            notifier.pending.value?.prompt?.oneTimeQuestions)
        assertTrue(notifier.pending.value!!.force)

        // 不匹配：待提示没了 → 按该人当前「只问一次」重建
        notifier.consumeForDisplay()
        notifier.rearm(ContactPrompt(m, "妈妈", now))
        val rebuilt = notifier.pending.value?.prompt
        assertTrue(rebuilt!!.oneTimeQuestions.single().text == "现在的只问一次")
        assertTrue(notifier.pending.value!!.force)
    }
}
