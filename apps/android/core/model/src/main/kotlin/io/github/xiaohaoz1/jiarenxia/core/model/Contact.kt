package io.github.xiaohaoz1.jiarenxia.core.model

/** 联系方式（联系提醒，FAMILY_AFFAIRS）。 */
enum class ContactMethod(val label: String) {
    /** 电话。 */
    CALL("电话"),
    /** 见面。 */
    VISIT("见面"),
    /** 微信 / 消息。 */
    MESSAGE("微信/消息"),
    /** 视频。 */
    VIDEO("视频"),
    /** 其他。 */
    OTHER("其他")
}

/** 联系记录来源（本机标识，不进共享/碰一碰文件）。 */
enum class ContactLogSource(val label: String) {
    /** 手动记录或 2.4.7 及更早版本的既有记录。 */
    LOCAL("手动记录"),
    /** 「打完电话记一笔」通知/弹窗确认。 */
    POST_CALL("通话确认"),
    /** 原型：系统通话记录同步导入。 */
    CALL_LOG_SYNC("通话记录同步")
}

/** 判定“同一次电话联系”的时间窗（同步、通知确认与手动记录共用）。 */
const val CALL_MATCH_WINDOW_MILLIS: Long = 60_000L

/** 一条联系记录。 */
data class ContactLog(
    val id: String,
    val personId: String,
    /** 联系发生时间（毫秒）。 */
    val atMillis: Long,
    val method: ContactMethod,
    val note: String?,
    /** 来源；旧数据/测试构造缺省为 [ContactLogSource.LOCAL]。 */
    val source: ContactLogSource = ContactLogSource.LOCAL
)
