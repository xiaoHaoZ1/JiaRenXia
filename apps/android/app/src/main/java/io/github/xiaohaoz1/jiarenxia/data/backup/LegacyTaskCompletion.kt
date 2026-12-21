package io.github.xiaohaoz1.jiarenxia.data.backup

import io.github.xiaohaoz1.jiarenxia.core.model.TaskRepeat
import io.github.xiaohaoz1.jiarenxia.data.db.FamilyTaskCompletionEntity
import io.github.xiaohaoz1.jiarenxia.data.db.FamilyTaskEntity

/**
 * 旧版本备份没有 taskCompletions 键时，仅按可靠存在的 last_done_epoch_day
 * 补出一条可确认的“最近一次办结”历史；与数据库 v24→v25 迁移同一口径：
 * 不重复事项可确认原定日期与期数，重复事项的当期日期/期数留空，
 * 不按当前 period_index 倒推伪造历史。已有 taskCompletions 键时绝不调用。
 */
internal fun legacyCompletionOf(task: FamilyTaskEntity): FamilyTaskCompletionEntity? {
    val doneDay = task.lastDoneEpochDay ?: return null
    val nonRepeat = task.repeat == TaskRepeat.NONE.name
    return FamilyTaskCompletionEntity(
        id = "legacy-" + task.id,
        taskId = task.id,
        personId = task.personId,
        title = task.title,
        scheduledEpochDay = if (nonRepeat) task.anchorEpochDay else null,
        completedEpochDay = doneDay,
        kind = task.kind,
        repeat = task.repeat,
        periodIndex = if (nonRepeat) 0 else null,
        amountFen = task.amountFen,
        legacy = true,
        createdAt = task.updatedAt
    )
}
