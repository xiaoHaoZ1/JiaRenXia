package io.github.xiaohaoz1.jiarenxia.data.db

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import io.github.xiaohaoz1.jiarenxia.core.model.CalendarType
import io.github.xiaohaoz1.jiarenxia.core.model.Gender
import io.github.xiaohaoz1.jiarenxia.core.model.ImportantDateType
import io.github.xiaohaoz1.jiarenxia.core.model.LivingStatus
import io.github.xiaohaoz1.jiarenxia.core.model.PhoneLabel
import io.github.xiaohaoz1.jiarenxia.core.model.PhoneStatus
import io.github.xiaohaoz1.jiarenxia.core.model.RelationshipType
import io.github.xiaohaoz1.jiarenxia.core.model.RelativeAgeOrder

/** persons 表（DATABASE_SCHEMA 第 5 节）。 */
@Entity(
    tableName = "persons",
    indices = [Index("name"), Index("is_self")]
)
data class PersonEntity(
    @PrimaryKey val id: String,
    val name: String,
    val gender: Gender,
    @ColumnInfo(name = "avatar_path") val avatarPath: String?,
    val note: String?,
    @ColumnInfo(name = "living_status") val livingStatus: LivingStatus,
    @ColumnInfo(name = "is_self") val isSelf: Boolean,
    /** 兄弟姐妹中的排行（1=老大，未知为 null）；v16 新增。 */
    @ColumnInfo(name = "sibling_rank") val siblingRank: Int? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

/** phone_numbers 表（DATABASE_SCHEMA 第 6 节）。person_id 的覆盖由 UNIQUE(person_id, number) 提供。 */
@Entity(
    tableName = "phone_numbers",
    foreignKeys = [ForeignKey(
        entity = PersonEntity::class,
        parentColumns = ["id"],
        childColumns = ["person_id"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [
        Index(value = ["person_id", "number"], unique = true),
        Index("number"),
        Index("person_id", "status")
    ]
)
data class PhoneNumberEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "person_id") val personId: String,
    val number: String,
    val label: PhoneLabel,
    val status: PhoneStatus,
    @ColumnInfo(name = "is_primary") val isPrimary: Boolean,
    val note: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

/** relationships 表（DATABASE_SCHEMA 第 7 节）。 */
@Entity(
    tableName = "relationships",
    foreignKeys = [
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["source_person_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["target_person_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["source_person_id", "target_person_id", "type"], unique = true),
        Index("target_person_id"),
        Index("type")
    ]
)
data class RelationshipEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "source_person_id") val sourcePersonId: String,
    @ColumnInfo(name = "target_person_id") val targetPersonId: String,
    val type: RelationshipType,
    @ColumnInfo(name = "relative_age_order") val relativeAgeOrder: RelativeAgeOrder?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

/** important_dates 表（DATABASE_SCHEMA 第 8 节）。year 可空，表示只知道月日。 */
@Entity(
    tableName = "important_dates",
    foreignKeys = [ForeignKey(
        entity = PersonEntity::class,
        parentColumns = ["id"],
        childColumns = ["person_id"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [
        Index(value = ["person_id", "type"], unique = true),
        Index("month", "day")
    ]
)
data class ImportantDateEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "person_id") val personId: String,
    val type: ImportantDateType,
    val year: Int?,
    val month: Int,
    val day: Int,
    @ColumnInfo(name = "calendar_type") val calendarType: CalendarType,
    @ColumnInfo(name = "is_leap_month", defaultValue = "0") val isLeapMonth: Boolean = false,
    val note: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

/** reminder_preferences 表（DATABASE_SCHEMA 第 9 节）：一个 ImportantDate 最多一条。 */
@Entity(
    tableName = "reminder_preferences",
    foreignKeys = [ForeignKey(
        entity = ImportantDateEntity::class,
        parentColumns = ["id"],
        childColumns = ["important_date_id"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index(value = ["important_date_id"], unique = true)]
)
data class ReminderPreferenceEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "important_date_id") val importantDateId: String,
    val enabled: Boolean,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

/** reminder_offsets 表（DATABASE_SCHEMA 第 10 节）：提醒提前天数集合的规范化存储。 */
@Entity(
    tableName = "reminder_offsets",
    foreignKeys = [ForeignKey(
        entity = ReminderPreferenceEntity::class,
        parentColumns = ["id"],
        childColumns = ["reminder_preference_id"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index(value = ["reminder_preference_id", "days_before"], unique = true)]
)
data class ReminderOffsetEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "reminder_preference_id") val reminderPreferenceId: String,
    @ColumnInfo(name = "days_before") val daysBefore: Int
)

/**
 * custom_titles 表（DATABASE_SCHEMA 25.2）：自定义称呼。
 * 属于“观察者—目标”这对人物，仅覆盖显示，不参与称谓推导。
 */
@Entity(
    tableName = "custom_titles",
    foreignKeys = [
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["observer_person_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["target_person_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["observer_person_id", "target_person_id"], unique = true),
        Index("target_person_id")
    ]
)
data class CustomTitleEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "observer_person_id") val observerPersonId: String,
    @ColumnInfo(name = "target_person_id") val targetPersonId: String,
    val title: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

/**
 * family_tasks 表（DATABASE_SCHEMA v4）：家庭事项。
 * person_id 可空（全家的事）。v13（A6）去掉 policy_id：原挂保单的
 * 缴费事项保留为普通事项，字段与周期不变。
 * v20 +pregnancy_id / archived：产检事项挂在孕期下，孕期结束后
 * 未完成的产检转 archived（不计入家事待办与逾期统计）。
 */
@Entity(
    tableName = "family_tasks",
    foreignKeys = [ForeignKey(
        entity = PersonEntity::class,
        parentColumns = ["id"],
        childColumns = ["person_id"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("person_id"), Index("pregnancy_id")]
)
data class FamilyTaskEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "person_id") val personId: String?,
    val kind: String,
    val title: String,
    /** 首次（第 0 期）日期，epochDay。 */
    @ColumnInfo(name = "anchor_epoch_day") val anchorEpochDay: Long,
    val repeat: String,
    /** 已办到第几期；当前期日期 = 首次日期 + periodIndex × 周期。 */
    @ColumnInfo(name = "period_index") val periodIndex: Int = 0,
    /** 上次办理日期，epochDay。 */
    @ColumnInfo(name = "last_done_epoch_day") val lastDoneEpochDay: Long?,
    /** 仅对不重复事项：已办完置 1。 */
    val done: Boolean = false,
    /** 金额（分），可空。 */
    @ColumnInfo(name = "amount_fen") val amountFen: Long?,
    val note: String?,
    /** 提醒开关。 */
    val enabled: Boolean = true,
    /** 一天内提醒时刻（分钟数）；null = 跟随家事提醒时刻设置。 */
    @ColumnInfo(name = "remind_minutes") val remindMinutes: Int? = null,
    /** 关联孕期 id（产检）；不加外键约束，由仓库维护完整性。 */
    @ColumnInfo(name = "pregnancy_id") val pregnancyId: String? = null,
    /** 已归档（孕期结束/出生后未完成的产检）；不计入待办与逾期。 */
    val archived: Boolean = false,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

/**
 * family_task_completions 表（v25）：事项每次实际办结的历史快照。
 * - task_id 不设外键：删除事项保留历史快照（回顾/已删事项详情不崩溃）；
 * - person_id 随人物级联删除（删除家人同时清理其事项完成历史）；
 * - scheduled_epoch_day / period_index 允许为空：旧版本只保留 lastDoneDate，
 *   无法可靠推算重复事项当期的原定日期与期数，不伪造历史。
 */
@Entity(
    tableName = "family_task_completions",
    foreignKeys = [ForeignKey(
        entity = PersonEntity::class,
        parentColumns = ["id"],
        childColumns = ["person_id"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [
        Index("task_id"),
        Index("person_id"),
        Index("completed_epoch_day")
    ]
)
data class FamilyTaskCompletionEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "task_id") val taskId: String,
    @ColumnInfo(name = "person_id") val personId: String?,
    /** 完成当时的事项标题快照。 */
    val title: String,
    /** 原定办理日期（epochDay）；旧版重复事项无法确定时为空。 */
    @ColumnInfo(name = "scheduled_epoch_day") val scheduledEpochDay: Long?,
    /** 实际完成日期（epochDay）。 */
    @ColumnInfo(name = "completed_epoch_day") val completedEpochDay: Long,
    /** 完成当时的模板类型名。 */
    val kind: String,
    /** 完成当时的重复周期名。 */
    val repeat: String,
    /** 完成的是第几期（从 0 起）；旧版重复事项无法确定时为空。 */
    @ColumnInfo(name = "period_index") val periodIndex: Int?,
    /** 完成时的金额快照（分）。 */
    @ColumnInfo(name = "amount_fen") val amountFen: Long?,
    /** 由旧版本迁移或旧备份补出的记录（只确认最近一次办结）。 */
    val legacy: Boolean = false,
    @ColumnInfo(name = "created_at") val createdAt: Long
)

/** family_task_offsets 表：事项提前提醒天数集合（同 reminder_offsets 规范化）。 */
@Entity(
    tableName = "family_task_offsets",
    foreignKeys = [ForeignKey(
        entity = FamilyTaskEntity::class,
        parentColumns = ["id"],
        childColumns = ["task_id"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index(value = ["task_id", "days_before"], unique = true)]
)
data class FamilyTaskOffsetEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "task_id") val taskId: String,
    @ColumnInfo(name = "days_before") val daysBefore: Int
)

/**
 * 事项 + 提前天数的一次性一致快照（配合 @Transaction 查询）：
 * 不会出现“新事项配旧 offsets”的中间态。
 */
data class FamilyTaskWithOffsets(
    @Embedded val task: FamilyTaskEntity,
    @Relation(parentColumn = "id", entityColumn = "task_id")
    val offsets: List<FamilyTaskOffsetEntity>
)

/**
 * contact_logs：联系记录（FAMILY_AFFAIRS 联系提醒）。method 存枚举名：
 * CALL/VISIT/MESSAGE/VIDEO/OTHER。
 */
@Entity(
    tableName = "contact_logs",
    foreignKeys = [
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["person_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("person_id", "at_millis")]
)
data class ContactLogEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "person_id") val personId: String,
    /** 联系发生时间（毫秒）。 */
    @ColumnInfo(name = "at_millis") val atMillis: Long,
    val method: String,
    /** 备注（可空，≤100 字）。 */
    val note: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long
)

/**
 * contact_plans：联系周期计划（按人一份）。interval_days ∈ {7,14,30,60,90}。
 */
@Entity(
    tableName = "contact_plans",
    foreignKeys = [
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["person_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class ContactPlanEntity(
    @PrimaryKey @ColumnInfo(name = "person_id") val personId: String,
    @ColumnInfo(name = "interval_days") val intervalDays: Int,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

/** person_facts：「关于TA」记录（私密：进备份，不进共享/碰一碰/合并）。category 存枚举名。 */
@Entity(
    tableName = "person_facts",
    foreignKeys = [
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["person_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("person_id")]
)
data class PersonFactEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "person_id") val personId: String,
    val category: String,
    val label: String?,
    val content: String,
    @ColumnInfo(name = "recorded_epoch_day") val recordedEpochDay: Long,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

/**
 * home_visit_plans：回家看看计划（FAMILY_AFFAIRS 20）。
 * 一个“家”= 一组在世家人 + 回家周期；见面记录算回过家。
 */
@Entity(tableName = "home_visit_plans")
data class HomeVisitPlanEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "interval_days") val intervalDays: Int,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

/**
 * home_visit_members：计划 ↔ 成员。plan_id / person_id 两端均级联删除；
 * person_id 建索引（按人反查、级联删除都走它）。
 */
@Entity(
    tableName = "home_visit_members",
    primaryKeys = ["plan_id", "person_id"],
    foreignKeys = [
        ForeignKey(
            entity = HomeVisitPlanEntity::class,
            parentColumns = ["id"],
            childColumns = ["plan_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["person_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("person_id")]
)
data class HomeVisitMemberEntity(
    @ColumnInfo(name = "plan_id") val planId: String,
    @ColumnInfo(name = "person_id") val personId: String
)

/**
 * pregnancies：孕期记录（FAMILY_AFFAIRS 26）。
 * person_id 级联删除（删孕妈人物 → 孕期与关联宝宝行一并消失）；
 * status 存枚举名 ACTIVE / BORN / ENDED；日期均为 epochDay。
 */
@Entity(
    tableName = "pregnancies",
    foreignKeys = [ForeignKey(
        entity = PersonEntity::class,
        parentColumns = ["id"],
        childColumns = ["person_id"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("person_id")]
)
data class PregnancyEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "person_id") val personId: String,
    @ColumnInfo(name = "due_epoch_day") val dueEpochDay: Long,
    /** 末次月经第一天（epochDay），可空。 */
    @ColumnInfo(name = "lmp_epoch_day") val lmpEpochDay: Long?,
    val status: String,
    /** BORN / ENDED 的结束日期（epochDay），ACTIVE 为 null。 */
    @ColumnInfo(name = "ended_epoch_day") val endedEpochDay: Long?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

/**
 * pregnancy_babies：孕期 ↔ 宝宝人物（一对多，双胞胎等）。
 * 两端均级联：删孕期 → 关联行消失；删宝宝人物 → 只删关联行。
 * 本批只建表与备份读写，不提供写入入口。
 */
@Entity(
    tableName = "pregnancy_babies",
    primaryKeys = ["pregnancy_id", "baby_person_id"],
    foreignKeys = [
        ForeignKey(
            entity = PregnancyEntity::class,
            parentColumns = ["id"],
            childColumns = ["pregnancy_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["baby_person_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("baby_person_id")]
)
data class PregnancyBabyEntity(
    @ColumnInfo(name = "pregnancy_id") val pregnancyId: String,
    @ColumnInfo(name = "baby_person_id") val babyPersonId: String,
    /** 出生时刻（0..1439 分钟数）；未填为 null。 */
    @ColumnInfo(name = "birth_minute") val birthMinute: Int? = null
)

/**
 * baby_celebrations：宝宝满月 / 百天的另设庆祝日期（FAMILY_AFFAIRS 26 第 3 批）。
 * 每人每种庆祝至多一条（主键 person_id+kind）；person_id 级联。
 */
@Entity(
    tableName = "baby_celebrations",
    primaryKeys = ["person_id", "kind"],
    foreignKeys = [
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["person_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("person_id")]
)
data class BabyCelebrationEntity(
    @ColumnInfo(name = "person_id") val personId: String,
    /** FULL_MONTH 满月 / HUNDRED_DAYS 百天。 */
    val kind: String,
    @ColumnInfo(name = "epoch_day") val epochDay: Long
)

/**
 * spouse_pairing：碰一碰夫妻配对记录（单行，id 恒 1）。
 * 本机配偶人物被删（含备份恢复/共享导入/清空数据的整表清空）时级联清除——
 * 恢复出来的资料不会被误认为“已配对的另一台手机”。
 * 配对凭据是设备本地状态，不进备份、不随家人共享。
 */
@Entity(
    tableName = "spouse_pairing",
    foreignKeys = [ForeignKey(
        entity = PersonEntity::class,
        parentColumns = ["id"],
        childColumns = ["local_spouse_id"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("local_spouse_id")]
)
data class SpousePairingEntity(
    /** 恒 1：单行约束。 */
    @PrimaryKey val id: Int,
    /** 32 位十六进制配对标识（双方 nonce 推导，两端一致）。 */
    @ColumnInfo(name = "pairing_id") val pairingId: String,
    /** 对方机器上“我”的 personId（远程自报身份）。 */
    @ColumnInfo(name = "peer_self_id") val peerSelfId: String,
    /** 对方在本机对应的人物 id（本机配偶）。 */
    @ColumnInfo(name = "local_spouse_id") val localSpouseId: String,
    /** 对方姓名快照（展示用；身份以 id 为准）。 */
    @ColumnInfo(name = "peer_name") val peerName: String,
    /** 最近成功写入的会话 id（重放/诊断）。 */
    @ColumnInfo(name = "last_session_id") val lastSessionId: Int?,
    /** 最近一次应用的对方资料包 sha256（十六进制）。 */
    @ColumnInfo(name = "last_payload_sha") val lastPayloadSha: String?,
    /** 本机上次成功使用的连接方式：true=主动感应，false=等待感应。 */
    @ColumnInfo(name = "last_role_reader") val lastRoleReader: Boolean?,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

/**
 * tap_person_map：对方来源人物 id → 本机人物 id 的持久映射。
 * 是合并幂等（重放/重连/更新不重复建人）的事实来源；
 * 本机人物被删时对应映射级联作废。
 */
@Entity(
    tableName = "tap_person_map",
    foreignKeys = [ForeignKey(
        entity = PersonEntity::class,
        parentColumns = ["id"],
        childColumns = ["local_person_id"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("local_person_id")]
)
data class TapPersonMapEntity(
    /** 对方机器上的人物 id。 */
    @PrimaryKey @ColumnInfo(name = "remote_person_id") val remotePersonId: String,
    /** 本机对应的人物 id。 */
    @ColumnInfo(name = "local_person_id") val localPersonId: String
)

/**
 * tap_device：设备级碰一碰偏好（单行，id 恒 1），与配对记录无关——
 * 未配对/配对被清除后仍记住上次成功的连接方式；
 * 不进备份，换机/恢复不沿用；“清空所有数据”时一并删除。
 */
@Entity(tableName = "tap_device")
data class TapDeviceEntity(
    @PrimaryKey val id: Int,
    /** 本机偏好的连接方式：true=主动感应(读卡)，false=等待感应(卡片)。 */
    @ColumnInfo(name = "role_reader") val roleReader: Boolean?
)

/**
 * person_alias（v10，FAMILY_AFFAIRS 16.5 第 1 条）：
 * 对方人物 id → 本机人物 id 的对应关系（家人共享合并时保存）。
 * 只存本机，不进备份、不进共享文件；本机人物删除时级联清除；
 * 恢复备份、清空数据时随 persons 一起清掉（clearTables 显式删除）。
 * id 是随机 UUID，不同来源不会冲突；同源资料经别的亲戚转手后仍能认回。
 */
@Entity(
    tableName = "person_alias",
    foreignKeys = [ForeignKey(
        entity = PersonEntity::class,
        parentColumns = ["id"],
        childColumns = ["local_person_id"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("local_person_id")]
)
data class PersonAliasEntity(
    /** 对方（文件里的）人物 id。 */
    @PrimaryKey @ColumnInfo(name = "remote_person_id") val remotePersonId: String,
    /** 本机对应的人物 id。 */
    @ColumnInfo(name = "local_person_id") val localPersonId: String,
    @ColumnInfo(name = "created_at") val createdAt: Long
)

/**
 * checklists：清单（FAMILY_AFFAIRS 26，待产包等）。
 * person_id / pregnancy_id 均可空：孕期删除时 pregnancy_id 经
 * SET NULL 保留清单（为第 3 批做准备）；人物删除时 person_id 级联。
 */
@Entity(
    tableName = "checklists",
    foreignKeys = [
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["person_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = PregnancyEntity::class,
            parentColumns = ["id"],
            childColumns = ["pregnancy_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("person_id"), Index("pregnancy_id")]
)
data class ChecklistEntity(
    @PrimaryKey val id: String,
    val kind: String,
    val title: String,
    @ColumnInfo(name = "person_id") val personId: String?,
    @ColumnInfo(name = "pregnancy_id") val pregnancyId: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

/**
 * checklist_items：清单条目（checklist 级联）。
 * person_id：出生后要办的事按宝宝/孕妈写；待产包条目恒 null。
 */
@Entity(
    tableName = "checklist_items",
    foreignKeys = [
        ForeignKey(
            entity = ChecklistEntity::class,
            parentColumns = ["id"],
            childColumns = ["checklist_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["person_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("checklist_id"), Index("person_id"), Index("task_id")]
)
data class ChecklistItemEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "checklist_id") val checklistId: String,
    @ColumnInfo(name = "group_name") val groupName: String,
    val title: String,
    val note: String?,
    val checked: Boolean,
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
    @ColumnInfo(name = "person_id") val personId: String?,
    /** 条目「定日期」转成的家庭事项；不加外键（事项删除时置 null 由仓库处理）。 */
    @ColumnInfo(name = "task_id") val taskId: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

/**
 * medications：用药记录（FAMILY_AFFAIRS 23，v23）。
 * App 只知道「记录」不知道「实际服用」；各日期列均为 epochDay。
 * usage / meal 存 TEXT（与 checklist.kind 一致），仓库负责枚举转换。
 */
@Entity(
    tableName = "medications",
    foreignKeys = [
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["person_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("person_id")]
)
data class MedicationEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "person_id") val personId: String,
    /** 药名（≤30）。 */
    val name: String,
    /** 每次用量（≤20）；null = 未填。 */
    val dose: String?,
    /** 药品规格（≤20）；null = 未填。 */
    val spec: String?,
    /** BEFORE / AFTER / WITH；null = 不填。 */
    val meal: String?,
    /** SHORT_COURSE / LONG_TERM / AS_NEEDED。 */
    val usage: String,
    /** 仅 SHORT_COURSE（1..365）；null = 疗程待确认。 */
    @ColumnInfo(name = "course_days") val courseDays: Int?,
    @ColumnInfo(name = "start_epoch_day") val startEpochDay: Long,
    /** 治什么（≤30）；null = 未填。 */
    val purpose: String?,
    /** 医嘱备注（≤200）；null = 未填。 */
    val note: String?,
    /** 仅 LONG_TERM：下次拿药日；其他用法恒 null。 */
    @ColumnInfo(name = "refill_epoch_day") val refillEpochDay: Long?,
    /** 记录停用日期；null = 未停用。 */
    @ColumnInfo(name = "stopped_epoch_day") val stoppedEpochDay: Long?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

/**
 * medication_times：每药每天服用时刻（FAMILY_AFFAIRS 23，v23）。
 * 主键 (medication_id, minute_of_day)；medication 级联删除。
 * AS_NEEDED 不存时刻；每药至多 4 个。
 */
@Entity(
    tableName = "medication_times",
    primaryKeys = ["medication_id", "minute_of_day"],
    foreignKeys = [
        ForeignKey(
            entity = MedicationEntity::class,
            parentColumns = ["id"],
            childColumns = ["medication_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("medication_id")]
)
data class MedicationTimeEntity(
    @ColumnInfo(name = "medication_id") val medicationId: String,
    /** 一天内分钟数（0..1439）。 */
    @ColumnInfo(name = "minute_of_day") val minuteOfDay: Int
)

/**
 * medication_person_prefs：用药区按人开关（FAMILY_AFFAIRS 23，v23）。
 * 每人一行；person_id 级联。on_time_enabled 为第 5 批「按时吃」预留，
 * null = 按默认（“我”开、他人关）。
 */
@Entity(
    tableName = "medication_person_prefs",
    primaryKeys = ["person_id"],
    foreignKeys = [
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["person_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class MedicationPersonPrefsEntity(
    @ColumnInfo(name = "person_id") val personId: String,
    @ColumnInfo(name = "course_refill_enabled") val courseRefillEnabled: Boolean,
    @ColumnInfo(name = "on_time_enabled") val onTimeEnabled: Boolean?
)

/**
 * call_questions：「打电话要问的事」（FAMILY_AFFAIRS 26 第 7 批，v24）。
 * person_id 级联；keep = 每次打电话都问（否则只问一次，联系上后可划掉）。
 * 每人至多 10 条、文字 1–40 字，由仓库校验。
 */
@Entity(
    tableName = "call_questions",
    indices = [Index("person_id")],
    foreignKeys = [
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["person_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class CallQuestionEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "person_id") val personId: String,
    val text: String,
    /** 1 = 每次都问；0 = 只问一次（联系上后可在“联系上了吗”里划掉删除）。 */
    val keep: Boolean,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

/** 清单 + 其条目（一致快照查询用）。 */
data class ChecklistWithItems(
    @Embedded val checklist: ChecklistEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "checklist_id"
    )
    val items: List<ChecklistItemEntity>
)

/** 药品照片单独存放，首页和闹钟查询不读取图片。删除药品时级联清除。 */
@Entity(
    tableName = "medication_photos",
    primaryKeys = ["medication_id", "position"],
    foreignKeys = [ForeignKey(entity = MedicationEntity::class,
        parentColumns = ["id"], childColumns = ["medication_id"],
        onDelete = ForeignKey.CASCADE)]
)
class MedicationPhotoEntity(
    @ColumnInfo(name = "medication_id") val medicationId: String,
    val position: Int,
    val jpeg: ByteArray
) {
    companion object {
        const val LIMIT = 4
        const val MAX_BYTES = 384 * 1024
    }
}
