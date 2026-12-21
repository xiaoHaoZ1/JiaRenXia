package io.github.xiaohaoz1.jiarenxia.core.model

import java.time.LocalDate

/**
 * 家庭事项完成历史（family_task_completions，数据库 v25）。
 *
 * 每实际办结一期生成一条记录；所有展示字段都是完成当时的快照：
 * 之后修改事项标题、金额、周期或删除事项都不回写历史。
 *
 * - [scheduledDate]：原定办理日期；旧版本迁移的重复事项无法确定时为空。
 * - [periodIndex]：完成的是模板第几期（从 0 起）；旧版本迁移的重复事项无法确定时为空。
 * - [legacy]：由旧版本 lastDoneDate 迁移/旧备份补出，只确认“最近一次办结”这一条事实。
 */
data class TaskCompletion(
    val id: String,
    val taskId: String,
    val personId: String?,
    val title: String,
    val scheduledDate: LocalDate?,
    val completedDate: LocalDate,
    val kind: TaskKind,
    val repeat: TaskRepeat,
    val periodIndex: Int?,
    val amountFen: Long?,
    val createdAt: Long,
    val legacy: Boolean = false
)
