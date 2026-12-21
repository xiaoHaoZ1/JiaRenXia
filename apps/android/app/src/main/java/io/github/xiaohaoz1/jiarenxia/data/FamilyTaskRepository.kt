package io.github.xiaohaoz1.jiarenxia.data

import androidx.room.withTransaction
import io.github.xiaohaoz1.jiarenxia.core.model.FamilyTask
import io.github.xiaohaoz1.jiarenxia.core.model.TASK_OFFSETS
import io.github.xiaohaoz1.jiarenxia.core.model.TaskCompletion
import io.github.xiaohaoz1.jiarenxia.core.model.TaskKind
import io.github.xiaohaoz1.jiarenxia.core.model.TaskRepeat
import io.github.xiaohaoz1.jiarenxia.data.db.AppDatabase
import io.github.xiaohaoz1.jiarenxia.data.db.FamilyTaskCompletionEntity
import io.github.xiaohaoz1.jiarenxia.data.db.FamilyTaskEntity
import io.github.xiaohaoz1.jiarenxia.data.db.FamilyTaskOffsetEntity
import io.github.xiaohaoz1.jiarenxia.reminder.TaskSchedule
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** 家庭事项草稿（新建 id 为 null；offsets 保存时整组替换）。 */
data class TaskDraft(
    val id: String? = null,
    val personId: String? = null,
    val kind: TaskKind,
    val title: String,
    val anchorDate: LocalDate,
    val repeat: TaskRepeat,
    val amountFen: Long? = null,
    val note: String? = null,
    val enabled: Boolean = true,
    val offsets: Set<Int> = setOf(0),
    /** 一天内提醒时刻（分钟数）；null = 跟随家事提醒时刻设置。 */
    val remindMinutes: Int? = null,
    /** 关联孕期 id（产检）；仅新建时生效，编辑时保留旧值。 */
    val pregnancyId: String? = null
)

/**
 * 家庭事项仓库（DATABASE_SCHEMA v4，FAMILY_AFFAIRS 5.5）。
 * 写入统一走 db.withTransaction；offsets 以子表整组替换。
 */
interface FamilyTaskRepository {
    /** 家事页/小部件/提醒/导出用：不含已归档事项。 */
    fun observeTasks(): Flow<List<FamilyTask>>
    fun observeTasksForPerson(personId: String): Flow<List<FamilyTask>>
    suspend fun getTasks(): List<FamilyTask>
    suspend fun getTask(id: String): FamilyTask?
    /**
     * 某次孕期关联的全部事项（含归档与已办），按到期日排序；
     * 供孕期记录/历史展示。
     */
    fun observeTasksForPregnancy(pregnancyId: String): Flow<List<FamilyTask>>
    /** 新建（draft.id == null）或更新；返回事项 id。 */
    suspend fun save(draft: TaskDraft): FamilyResult<String>
    /** “办完”：重复事项推进到 today 之后最近一期；不重复置 done。 */
    suspend fun markDone(id: String, today: LocalDate): FamilyResult<Unit>
    /**
     * 同 [markDone]，但会校验调用方看到的当前期数：若库中事项已推进
     *（重复点击 / 并发两次“已办”），本次视为幂等成功，不重复写历史。
     * 接口默认委托两参数版本，测试桩无需逐个补。
     */
    suspend fun markDone(
        id: String, today: LocalDate, expectedPeriodIndex: Int?
    ): FamilyResult<Unit> = markDone(id, today)
    /**
     * 撤销“已办”：只回滚办完推进的字段（periodIndex/lastDone/done），
     * 并删除本次办结对应的完成历史；期间对标题、金额、提醒时间等其他
     * 字段的修改不被快照覆盖；事项已被删除时返回 TaskNotFound，不会重建。
     */
    suspend fun restore(task: FamilyTask): FamilyResult<Unit>
    suspend fun delete(id: String)
    /** 全部完成历史（回顾/日历/备份）。 */
    fun observeCompletions(): Flow<List<TaskCompletion>> = flowOf(emptyList())
    fun observeCompletionsForPerson(personId: String): Flow<List<TaskCompletion>> =
        flowOf(emptyList())
    suspend fun getCompletions(): List<TaskCompletion> = emptyList()
}

@Singleton
class FamilyTaskRepositoryImpl @Inject constructor(
    private val db: AppDatabase,
    private val ids: IdGenerator,
    private val clock: TimeSource
) : FamilyTaskRepository {

    private val taskDao get() = db.familyTaskDao()
    private val offsetDao get() = db.familyTaskOffsetDao()
    private val completionDao get() = db.familyTaskCompletionDao()

    // 观察与读取都走 @Transaction 的两表快照：
    // 不暴露“新事项配旧 offsets”的中间态，拼装也只有一处；
    // 已归档事项只在 observeTasksForPregnancy / getTask 中可见
    override fun observeTasks(): Flow<List<FamilyTask>> =
        taskDao.observeAllWithOffsets().map { l ->
            l.filter { !it.task.archived }.map { it.toModel() }
        }

    override fun observeTasksForPerson(personId: String): Flow<List<FamilyTask>> =
        // 只读该人物名下事项及其 offsets
        taskDao.observeForPersonWithOffsets(personId).map { l ->
            l.filter { !it.task.archived }.map { it.toModel() }
        }

    override fun observeTasksForPregnancy(pregnancyId: String): Flow<List<FamilyTask>> =
        taskDao.observeForPregnancyWithOffsets(pregnancyId).map { l ->
            l.map { it.toModel() }
                .sortedBy { TaskSchedule.dueDate(it) }
        }

    override suspend fun getTasks(): List<FamilyTask> =
        taskDao.getAllWithOffsets()
            .filter { !it.task.archived }
            .map { it.toModel() }

    override suspend fun getTask(id: String): FamilyTask? =
        taskDao.getWithOffsets(id)?.toModel()

    private fun io.github.xiaohaoz1.jiarenxia.data.db.FamilyTaskWithOffsets.toModel() =
        task.toModel(offsets.map { it.daysBefore }.toSet())

    override suspend fun save(draft: TaskDraft): FamilyResult<String> {
        // 纯输入校验不依赖数据库状态，留在事务外
        val title = draft.title.trim()
        if (title.isEmpty() || title.length > 30) return FamilyResult.Failure(FamilyError.InvalidTaskTitle)
        if (draft.offsets.isEmpty() || !TASK_OFFSETS.containsAll(draft.offsets)) {
            return FamilyResult.Failure(FamilyError.InvalidReminderOffsets)
        }
        if (draft.anchorDate.year !in 1900..2100) {
            return FamilyResult.Failure(FamilyError.InvalidTaskDate)
        }
        if (draft.amountFen != null && draft.amountFen !in 0..99_999_999_999L) {
            return FamilyResult.Failure(FamilyError.InvalidTaskAmount)
        }
        if (draft.note != null && draft.note.length > 200) {
            return FamilyResult.Failure(FamilyError.InvalidTaskNote)
        }
        if (draft.remindMinutes != null && draft.remindMinutes !in 0..1439) {
            return FamilyResult.Failure(FamilyError.InvalidTaskTime)
        }
        val now = clock.now()
        // 旧记录读取、关联校验与写入必须在同一事务：
        // 否则事务外读到的 periodIndex/personId 可能是已被并发修改/删除的旧值
        return db.withTransaction {
            val old = draft.id?.let { taskDao.get(it) }
            // 编辑时记录已被删除：不允许 upsert 静默重建
            if (draft.id != null && old == null) {
                return@withTransaction FamilyResult.Failure(FamilyError.TaskNotFound)
            }
            if (draft.personId != null && db.personDao().getById(draft.personId) == null) {
                return@withTransaction FamilyResult.Failure(FamilyError.PersonNotFound)
            }
            // 新建产检事项：孕期须存在、ACTIVE，且事项挂在孕妈名下；
            // 编辑时 pregnancy_id / archived 保留旧行值（draft 值忽略）
            val pregnancyId: String? = if (old == null) {
                val pid = draft.pregnancyId
                if (pid != null) {
                    val preg = db.pregnancyDao().get(pid)
                    if (preg == null ||
                        preg.status != io.github.xiaohaoz1.jiarenxia.core.model
                            .PregnancyStatus.ACTIVE.name ||
                        preg.personId != draft.personId
                    ) {
                        return@withTransaction FamilyResult.Failure(
                            FamilyError.PregnancyNotFound)
                    }
                }
                pid
            } else old.pregnancyId
            val id = draft.id ?: ids.newId()
            taskDao.upsert(
                FamilyTaskEntity(
                    id = id,
                    personId = draft.personId,
                    kind = draft.kind.name,
                    title = title,
                    anchorEpochDay = draft.anchorDate.toEpochDay(),
                    repeat = draft.repeat.name,
                    periodIndex = old?.periodIndex ?: 0,
                    lastDoneEpochDay = old?.lastDoneEpochDay,
                    done = old?.done ?: false,
                    amountFen = draft.amountFen,
                    note = draft.note?.trim()?.ifEmpty { null },
                    enabled = draft.enabled,
                    remindMinutes = draft.remindMinutes,
                    pregnancyId = pregnancyId,
                    archived = old?.archived ?: false,
                    createdAt = old?.createdAt ?: now,
                    updatedAt = now
                )
            )
            offsetDao.deleteForTask(id)
            offsetDao.insertAll(
                draft.offsets.sorted().map {
                    FamilyTaskOffsetEntity(ids.newId(), id, it)
                }
            )
            FamilyResult.Success(id)
        }
    }

    override suspend fun markDone(id: String, today: LocalDate): FamilyResult<Unit> =
        markDone(id, today, null)

    override suspend fun markDone(
        id: String, today: LocalDate, expectedPeriodIndex: Int?
    ): FamilyResult<Unit> =
        db.withTransaction {
            // 读当前行与写回同事务：与编辑交错时不会用旧 periodIndex 覆盖新值
            val e = taskDao.get(id)
                ?: return@withTransaction FamilyResult.Failure(FamilyError.TaskNotFound)
            val model = e.toModel(emptySet())
            // 重复点击/并发：调用方看到的是旧期，库中已推进 → 幂等成功，不再写第二条历史
            if (expectedPeriodIndex != null && e.periodIndex != expectedPeriodIndex) {
                return@withTransaction FamilyResult.Success(Unit)
            }
            // 不重复事项已办完再点：幂等成功，不重复计数
            if (model.repeat == TaskRepeat.NONE && e.done) {
                return@withTransaction FamilyResult.Success(Unit)
            }
            val now = clock.now()
            val oldPeriod = e.periodIndex
            val scheduled = TaskSchedule.dueDate(
                LocalDate.ofEpochDay(e.anchorEpochDay), model.repeat, oldPeriod)
            val next = TaskSchedule.nextPeriodIndex(model, today)
            taskDao.upsert(
                e.copy(
                    periodIndex = next ?: e.periodIndex,
                    done = next == null,
                    lastDoneEpochDay = today.toEpochDay(),
                    updatedAt = now
                )
            )
            // 一次办理只写一条历史快照：记录完成当时的标题/金额/周期/期数与原定日期；
            // 逾期跳过的中间期不补写（未实际办理，不能伪造完成记录）
            completionDao.insertIgnore(
                FamilyTaskCompletionEntity(
                    id = ids.newId(),
                    taskId = e.id,
                    personId = e.personId,
                    title = e.title,
                    scheduledEpochDay = scheduled.toEpochDay(),
                    completedEpochDay = today.toEpochDay(),
                    kind = e.kind,
                    repeat = e.repeat,
                    periodIndex = oldPeriod,
                    amountFen = e.amountFen,
                    legacy = false,
                    createdAt = now
                )
            )
            FamilyResult.Success(Unit)
        }

    override suspend fun restore(task: FamilyTask): FamilyResult<Unit> =
        db.withTransaction {
            // 以事务内当前行为准：目标已删除不重建；
            // 只把“办完”推进的字段写回，期间的其他编辑保留
            val cur = taskDao.get(task.id)
                ?: return@withTransaction FamilyResult.Failure(FamilyError.TaskNotFound)
            // 撤销对应的完成历史：按提交前快照的期数 + 当前完成日精确匹配
            val completedDay = cur.lastDoneEpochDay ?: return@withTransaction FamilyResult.Success(Unit)
            val expected = TaskSchedule.nextPeriodIndex(task, LocalDate.ofEpochDay(completedDay))
                ?: task.periodIndex
            // 旧的撤销提示可能在下一期办完后仍可点击，不能回退新一期。
            if (cur.periodIndex != expected || completionDao.deleteForUndo(
                    taskId = cur.id,
                    completedEpochDay = completedDay,
                    periodIndex = task.periodIndex
                ) != 1
            ) return@withTransaction FamilyResult.Success(Unit)
            taskDao.upsert(
                cur.copy(
                    periodIndex = task.periodIndex,
                    lastDoneEpochDay = task.lastDoneDate?.toEpochDay(),
                    done = task.done,
                    updatedAt = clock.now()
                )
            )
            FamilyResult.Success(Unit)
        }

    override suspend fun delete(id: String) {
        db.withTransaction {
            // 删除事项保留 family_task_completions 的历史快照（title/amount 等已固化为当时值）
            taskDao.delete(id)
            // 清单「定日期」条目的悬空 task_id 一并清掉（条目回到普通勾选）
            db.checklistItemDao().clearTaskId(id, clock.now())
        }
    }

    override fun observeCompletions(): Flow<List<TaskCompletion>> =
        completionDao.observeAll().map { list -> list.map { it.toModel() } }

    override fun observeCompletionsForPerson(personId: String): Flow<List<TaskCompletion>> =
        completionDao.observeForPerson(personId).map { list -> list.map { it.toModel() } }

    override suspend fun getCompletions(): List<TaskCompletion> =
        completionDao.getAll().map { it.toModel() }

    private fun FamilyTaskCompletionEntity.toModel() = TaskCompletion(
        id = id,
        taskId = taskId,
        personId = personId,
        title = title,
        scheduledDate = scheduledEpochDay?.let(LocalDate::ofEpochDay),
        completedDate = LocalDate.ofEpochDay(completedEpochDay),
        kind = runCatching { TaskKind.valueOf(kind) }.getOrDefault(TaskKind.CUSTOM),
        repeat = runCatching { TaskRepeat.valueOf(repeat) }.getOrDefault(TaskRepeat.NONE),
        periodIndex = periodIndex,
        amountFen = amountFen,
        createdAt = createdAt,
        legacy = legacy
    )

    private fun FamilyTaskEntity.toModel(offsets: Set<Int>) = FamilyTask(
        id = id,
        personId = personId,
        kind = TaskKind.valueOf(kind),
        title = title,
        anchorDate = LocalDate.ofEpochDay(anchorEpochDay),
        repeat = TaskRepeat.valueOf(repeat),
        periodIndex = periodIndex,
        lastDoneDate = lastDoneEpochDay?.let(LocalDate::ofEpochDay),
        done = done,
        amountFen = amountFen,
        note = note,
        enabled = enabled,
        offsets = offsets,
        remindMinutes = remindMinutes,
        pregnancyId = pregnancyId,
        archived = archived
    )
}
