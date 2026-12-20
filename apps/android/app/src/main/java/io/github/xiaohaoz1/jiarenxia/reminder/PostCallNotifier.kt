package io.github.xiaohaoz1.jiarenxia.reminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.xiaohaoz1.jiarenxia.MainActivity
import io.github.xiaohaoz1.jiarenxia.R
import io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod
import io.github.xiaohaoz1.jiarenxia.data.CallQuestionRepository
import io.github.xiaohaoz1.jiarenxia.data.ContactPrompt
import io.github.xiaohaoz1.jiarenxia.data.ContactRepository
import io.github.xiaohaoz1.jiarenxia.data.FamilyResult
import io.github.xiaohaoz1.jiarenxia.domain.call.CallQuestions
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@EntryPoint
@InstallIn(SingletonComponent::class)
interface PostCallEntryPoint {
    fun postCallNotifier(): PostCallNotifier
}

/**
 * 「打完电话记一笔」：从 App 拨号即记一条待提示并发一条静音通知——
 * App 无通话权限感知不到“挂断”，通知由系统托管，锁屏后、进程被回收都在；
 * 页面回到前台 10 分钟内照旧弹「联系上了吗」对话框，除此之外：
 * - 通知「联系上了」：不进 App 直接按拨号时刻记一条电话联系并划掉要问的事；
 * - 通知「没联系上」/划掉：收掉待提示与通知；
 * - 点通知正文：打开 App 到该人详情页并弹同一个对话框（不受 10 分钟窗口限制）。
 * 通知只有一条（同 id 覆盖），随最新一次拨号更新。
 */
@Singleton
class PostCallNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val contactRepository: ContactRepository,
    private val callQuestionRepository: CallQuestionRepository
) {

    private val _pending = MutableStateFlow<PostCallPending?>(null)

    /** 拨号后待提示（页面弹窗与通知共用同一份负载）。 */
    val pending: StateFlow<PostCallPending?> = _pending

    /** 上面几个待提示状态与答复去重的复合读写都走这把锁（答复在 IO 线程）。 */
    private val stateLock = Any()

    /** 通知正文点开后、目标详情页落位前暂存的拨号快照（不暴露给离场页面消费）。 */
    private var heldForOpen: ContactPrompt? = null

    /** 当前正在显示/等待显示的拨号 key：答复时用来通知页面收掉同拨号弹窗。 */
    private var activeKey: PostCallKey? = null

    /** 本进程最近一次拨号 key（答复清掉 activeKey 后仍能识别迟到的旧 rearm）。 */
    private var lastDialKey: PostCallKey? = null

    /** 已答复过的拨号（保留最近几条）：延迟完成的 rearm/答复据此识别旧拨号。 */
    private val answeredKeys = ArrayDeque<PostCallKey>()

    private val _answeredKey = MutableStateFlow<PostCallKey?>(null)

    /** 最近一次答复的拨号（弹窗/通知动作/划掉共用），页面据此收掉陈旧弹窗。 */
    val answeredKey: StateFlow<PostCallKey?> = _answeredKey

    /** 同一次拨号的多个答复入口（弹窗/通知动作/重复点击）串行化去重。 */
    private val logMutex = Mutex()

    /** 仅测试用：在真正 cancel 通知前插入等待，用来确定性复现发布/取消交错。 */
    internal var beforeCancelHook: (() -> Unit)? = null

    private fun keyOf(prompt: ContactPrompt) = PostCallKey(prompt.personId, prompt.atMillis)

    /**
     * 是否已有同一次联系：同一拨号时刻精确命中，或已有同步导入的同一通电话
     * （拨号时刻与系统通话记录时间可相差数秒）。不合并本地两次不同的真实拨号。
     */
    private fun isSameCall(
        log: io.github.xiaohaoz1.jiarenxia.core.model.ContactLog,
        personId: String,
        atMillis: Long
    ): Boolean = log.personId == personId && log.method == ContactMethod.CALL &&
        (log.atMillis == atMillis ||
            (log.source == io.github.xiaohaoz1.jiarenxia.core.model.ContactLogSource.CALL_LOG_SYNC &&
                kotlin.math.abs(log.atMillis - atMillis) <=
                io.github.xiaohaoz1.jiarenxia.core.model.CALL_MATCH_WINDOW_MILLIS))

    private fun currentKeyLocked(): PostCallKey? =
        _pending.value?.prompt?.let(::keyOf)
            ?: heldForOpen?.let(::keyOf)
            ?: activeKey

    private fun markAnsweredLocked(key: PostCallKey) {
        _answeredKey.value = key
        if (key !in answeredKeys) {
            if (answeredKeys.size >= 8) answeredKeys.removeFirst()
            answeredKeys.addLast(key)
        }
    }

    private fun isStaleRearmLocked(key: PostCallKey): Boolean {
        if (key in answeredKeys) return true
        val active = activeKey
        if (active != null && active != key) return true
        val last = lastDialKey
        return last != null && last != key
    }

    /** 拨给家人：记待提示 + 发通知（无通知权限时只留待提示，弹窗照旧）。 */
    fun dialMade(prompt: ContactPrompt) {
        synchronized(stateLock) {
            val key = keyOf(prompt)
            _answeredKey.value = null
            activeKey = key
            lastDialKey = key
            heldForOpen = null
            _pending.value = PostCallPending(prompt)
            // 发布与取消共用同一把锁，按同一顺序执行，旧拨号的迟到取消删不到新通知
            post(prompt)
        }
    }

    /**
     * 通知正文点开：先把内存待提示收起（保留拨号时的「只问一次」快照），
     * 避免回到前台时离场页面先把它消费掉；等目标详情页落位再 rearm 强制态。
     */
    fun holdForOpen(prompt: ContactPrompt) {
        synchronized(stateLock) {
            val cur = _pending.value?.prompt
            if (cur != null && cur.personId == prompt.personId &&
                cur.atMillis == prompt.atMillis
            ) {
                heldForOpen = cur
                _pending.value = null
            } else {
                heldForOpen = null
            }
        }
    }

    /** 放弃等待中的通知正文落位（如人物已删）：清掉暂存快照。 */
    fun discardHeldOpen() {
        synchronized(stateLock) { heldForOpen = null }
    }

    /** 对话框已展示：待提示一次性消费掉；通知保留（仍可动作记一笔或再点进来）。 */
    fun consumeForDisplay() {
        synchronized(stateLock) { _pending.value = null }
    }

    /** 已答复（对话框两键 / 通知「没联系上」/ 划掉通知）：待提示与通知一起收掉。 */
    fun answered() {
        val key = synchronized(stateLock) { currentKeyLocked() }
        answeredFor(key)
    }

    /** 按弹窗携带的拨号答复，避免上一通延迟答复误清下一通的通知。 */
    fun answered(prompt: ContactPrompt) = answeredFor(keyOf(prompt))

    /** 通知动作携带的拨号答复，同上。 */
    fun answered(personId: String, callAtMillis: Long) =
        answeredFor(PostCallKey(personId, callAtMillis))

    private fun answeredFor(key: PostCallKey?) {
        synchronized(stateLock) {
            if (key != null) markAnsweredLocked(key)
            val current = currentKeyLocked()
            // key=null（旧调用方）或当前没有跟踪中的拨号（冷启动通知动作）时直接收掉；
            // 旧拨号 A 的答复在当前已切到拨号 B 时不能动 B 的待提示与通知。
            if (key == null || current == null || current == key) {
                activeKey = null
                heldForOpen = null
                _pending.value = null
                beforeCancelHook?.invoke()
                NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
            }
        }
    }

    /**
     * 「联系上了」归口：按拨号时刻记一条电话联系，
     * 删勾选的「只问一次」要问的事（“每次都问”永不在列），收掉通知。
     * 同一拨号时刻已有记录则不再插入（弹窗与通知动作可能并发答复）。
     */
    suspend fun logConnected(
        prompt: ContactPrompt,
        checkedQuestionIds: Set<String>
    ) = logMutex.withLock {
        val dup = contactRepository.getLogs().any { isSameCall(it, prompt.personId, prompt.atMillis) }
        if (!dup) {
            contactRepository.logContact(
                prompt.personId, ContactMethod.CALL, null, prompt.atMillis,
                io.github.xiaohaoz1.jiarenxia.core.model.ContactLogSource.POST_CALL)
        }
        val ids = CallQuestions.deletionIds(
            prompt.oneTimeQuestions, checkedQuestionIds)
        if (ids.isNotEmpty()) callQuestionRepository.deleteIds(ids)
        answeredFor(keyOf(prompt))
    }

    /**
     * 通知「联系上了」动作：不开 App 直接记。
     * 同一拨号时刻已有联系记录则跳过（页面/通知重复答复不重复记）；
     * 要删的「只问一次」优先用待提示快照，快照没了（进程被回收等）
     * 退化为该人当前「只问一次」全删——它们拨号前都弹过，语义一致。
     * @return true 新记一条；false 已记过或人物已不存在
     */
    suspend fun logConnectedFromNotification(
        personId: String,
        callAtMillis: Long
    ): Boolean = logMutex.withLock {
        val key = PostCallKey(personId, callAtMillis)
        val dup = contactRepository.getLogs().any { isSameCall(it, personId, callAtMillis) }
        if (dup) {
            answeredFor(key)
            return@withLock false
        }
        val snapshot = synchronized(stateLock) {
            _pending.value?.prompt ?: heldForOpen
        }
        val once = snapshot
            ?.takeIf { it.personId == personId && it.atMillis == callAtMillis }
            ?.oneTimeQuestions
            ?: CallQuestions.onceQuestions(
                callQuestionRepository.getForPerson(personId))
        val r = contactRepository.logCallIfAbsent(
            personId, callAtMillis,
            io.github.xiaohaoz1.jiarenxia.core.model.ContactLogSource.POST_CALL)
        if (r is FamilyResult.Success && r.value) {
            callQuestionRepository.deleteIds(once.map { it.id })
            answeredFor(key)
            return@withLock true
        }
        if (r is FamilyResult.Success) {
            answeredFor(key)
            return@withLock false
        }
        false
    }

    /**
     * 通知正文点开：待提示恢复为强制态（force=true，不受 10 分钟窗口限制）。
     * 内存里的待提示对得上就沿用（保住拨号时的「只问一次」快照），
     * 否则按该人当前「只问一次」重建。
     */
    suspend fun rearm(prompt: ContactPrompt) {
        val key = keyOf(prompt)
        val cur = synchronized(stateLock) {
            if (isStaleRearmLocked(key)) return
            (_pending.value?.prompt ?: heldForOpen)?.takeIf {
                it.personId == prompt.personId && it.atMillis == prompt.atMillis
            }
        }
        val merged = if (cur != null) {
            cur
        } else {
            prompt.copy(
                oneTimeQuestions = CallQuestions.onceQuestions(
                    callQuestionRepository.getForPerson(prompt.personId)))
        }
        synchronized(stateLock) {
            // 查库期间可能已完成答复（或已换了下一通拨号）：不能再写回待提示
            if (isStaleRearmLocked(key)) return
            activeKey = key
            heldForOpen = null
            _pending.value = PostCallPending(merged, force = true)
        }
    }

    private fun post(prompt: ContactPrompt) {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        if (!ensureChannelEnabled()) return
        runCatching {
            NotificationManagerCompat.from(context).notify(
                NOTIFICATION_ID, build(prompt))
        }
    }

    private fun build(prompt: ContactPrompt): android.app.Notification {
        // 三处 PendingIntent 共用同一组 extra：人物 + 拨号时刻 + 称呼
        val extras = Intent()
            .putExtra(MainActivity.EXTRA_PERSON_ID, prompt.personId)
            .putExtra(MainActivity.EXTRA_POSTCALL_AT, prompt.atMillis)
            .putExtra(MainActivity.EXTRA_POSTCALL_LABEL, prompt.label)
        // 正文：打开 App 到该人详情页并弹「联系上了吗」
        val open = PendingIntent.getActivity(
            context, REQ_OPEN,
            Intent(context, MainActivity::class.java).putExtras(extras)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        fun action(req: Int, act: String) = PendingIntent.getBroadcast(
            context, req,
            Intent(context, PostCallReceiver::class.java).setAction(act)
                .putExtras(extras),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        // 锁屏公开版：不露家人称呼，但保留正文/两个答复按钮与划掉，
        // 安全锁屏上也能点正文进详情、直接答复（与主通知同组 PendingIntent）
        val publicVersion = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle("家人侠")
            .setContentText("有联系待记录")
            .setWhen(prompt.atMillis)
            .setShowWhen(true)
            .setAutoCancel(false)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open)
            .addAction(0, "联系上了", action(REQ_CONNECTED, ACTION_CONNECTED))
            .addAction(0, "没联系上", action(REQ_NOT_CONNECTED, ACTION_NOT_CONNECTED))
            .setDeleteIntent(action(REQ_DISMISSED, ACTION_DISMISSED))
            .build()
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle("家人侠")
            .setContentText("刚才给" + prompt.label + "打了电话，联系上了吗")
            .setWhen(prompt.atMillis)
            .setShowWhen(true)
            // 点开只算“开始处理”：不 autoCancel，答复后才由 answered() 收掉
            .setAutoCancel(false)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setContentIntent(open)
            .addAction(0, "联系上了", action(REQ_CONNECTED, ACTION_CONNECTED))
            .addAction(0, "没联系上", action(REQ_NOT_CONNECTED, ACTION_NOT_CONNECTED))
            .setDeleteIntent(action(REQ_DISMISSED, ACTION_DISMISSED))
            .build()
    }

    /**
     * 新渠道可用性 + 一次性从旧渠道迁移用户的关闭选择：
     * 2.4.6 的旧 postcall 渠道若被用户关闭，不创建/启用新渠道；
     * 旧渠道存在但没关（或新渠道已创建）才允许发通知。
     */
    private fun ensureChannelEnabled(): Boolean {
        val nm = context.getSystemService(NotificationManager::class.java)
        val current = nm.getNotificationChannel(CHANNEL_ID)
        if (current != null) {
            return current.importance != NotificationManager.IMPORTANCE_NONE
        }
        val legacy = nm.getNotificationChannel(LEGACY_CHANNEL_ID)
        if (legacy != null &&
            legacy.importance == NotificationManager.IMPORTANCE_NONE
        ) return false
        // 静音通知（无声音、无振动），但用 DEFAULT 优先级：Android 16 低优先级
        // 静音通知不上锁屏；锁屏上要能点正文和两个答复按钮。
        val channel = NotificationChannel(
            CHANNEL_ID, "打完电话记一笔", NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            setSound(null, null)
            enableVibration(false)
        }
        nm.createNotificationChannel(channel)
        return true
    }

    companion object {
        // 旧 ID "postcall" 是 IMPORTANCE_LOW（仅用于升级时读取用户关闭状态）；
        // 渠道重要性创建后不可由 App 改，升级到默认优先级用新 ID。
        const val LEGACY_CHANNEL_ID = "postcall"
        const val CHANNEL_ID = "postcall_v2"
        val NOTIFICATION_ID = "postcall".hashCode()
        const val ACTION_CONNECTED =
            "io.github.xiaohaoz1.jiarenxia.POSTCALL_CONNECTED"
        const val ACTION_NOT_CONNECTED =
            "io.github.xiaohaoz1.jiarenxia.POSTCALL_NOT_CONNECTED"
        const val ACTION_DISMISSED =
            "io.github.xiaohaoz1.jiarenxia.POSTCALL_DISMISSED"
        private const val REQ_OPEN = 0
        private const val REQ_CONNECTED = 1
        private const val REQ_NOT_CONNECTED = 2
        private const val REQ_DISMISSED = 3
    }
}

/**
 * 待提示负载：拨号留下的 [ContactPrompt] + 是否越过 10 分钟窗口。
 * force=true 仅由通知点进产生——用户明确要求记这次，不再限窗口。
 */
data class PostCallPending(
    val prompt: ContactPrompt,
    val force: Boolean = false
)

/** 一次拨号的唯一标识（人物 + 拨号时刻）：用于答复与弹窗归属判定。 */
data class PostCallKey(
    val personId: String,
    val atMillis: Long
)
