package io.github.xiaohaoz1.jiarenxia.ui.task

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.xiaohaoz1.jiarenxia.core.model.FamilyTask
import io.github.xiaohaoz1.jiarenxia.core.model.MoneyText
import io.github.xiaohaoz1.jiarenxia.core.model.SharedTaskText
import io.github.xiaohaoz1.jiarenxia.core.model.TASK_OFFSETS
import io.github.xiaohaoz1.jiarenxia.core.model.TaskKind
import io.github.xiaohaoz1.jiarenxia.core.model.TaskRepeat
import io.github.xiaohaoz1.jiarenxia.data.FamilyRepository
import io.github.xiaohaoz1.jiarenxia.data.FamilyResult
import io.github.xiaohaoz1.jiarenxia.data.FamilyTaskRepository
import io.github.xiaohaoz1.jiarenxia.data.TaskDraft
import io.github.xiaohaoz1.jiarenxia.domain.ObserveFamilyOverview
import io.github.xiaohaoz1.jiarenxia.reminder.TaskSchedule
import io.github.xiaohaoz1.jiarenxia.reminder.TaskTemplates
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** 事项编辑页可选人物：全家（null）+ 本人（我的…）+ 其他家人（称谓/姓名）。 */
/** 关联人条目（统一走 PersonPickItem：姓名（称谓））。 */
typealias TaskPersonOption = io.github.xiaohaoz1.jiarenxia.domain.PersonPickItem

/** 重复事项「标记已办」确认框：这一期日期与办完后的下一期日期。 */
data class DoneConfirm(val current: LocalDate, val next: LocalDate)

/** 转发事项在确认前可回看原消息，并标出使用今天兜底的日期。 */
data class SharedTaskSource(val text: String, val needsDateReview: Boolean)

data class TaskEditUiState(
    val taskId: String? = null,
    val kind: TaskKind = TaskKind.CUSTOM,
    val personId: String? = null,
    /** 关联孕期 id（产检事项）；非空时模板/关联人/重复锁定。 */
    val pregnancyId: String? = null,
    val title: String = "",
    /** 用户手动改过标题后，模板/人物变化不再覆盖。 */
    val titleEdited: Boolean = false,
    val anchorDate: LocalDate = LocalDate.now(),
    val repeat: TaskRepeat = TaskRepeat.NONE,
    val offsets: Set<Int> = setOf(0),
    /** 一天内提醒时刻（分钟数）；null = 跟随家事提醒时刻设置。 */
    val remindMinutes: Int? = null,
    /** 金额输入（元，两位小数）。 */
    val amountText: String = "",
    val note: String = "",
    val enabled: Boolean = true,
    val lastDoneDate: LocalDate? = null,
    /** 已办到第几期（载入时取库中值；保存保留旧值，表单不编辑）。 */
    val periodIndex: Int = 0,
    /** 不重复事项是否已办完；重复事项办完靠推进期数，done 恒为 false。 */
    val done: Boolean = false,
    /** 重复事项「标记已办」确认框状态；非空时弹确认。 */
    val doneConfirm: DoneConfirm? = null,
    val persons: List<TaskPersonOption> = emptyList(),
    /** 保存进行中：阻止重复提交（按钮禁用之外的 ViewModel 层保护）。 */
    val saving: Boolean = false,
    val error: String? = null,
    val saved: Boolean = false,
    val deleted: Boolean = false,
    val sharedSource: SharedTaskSource? = null
) {
    val templateHint: String get() = TaskTemplates.of(kind).hint
    /** 「标记已办」入口：仅已有且未办完的事项显示。 */
    val canMarkDone: Boolean get() = taskId != null && !done
    /** 关联人物当前展示名（供选择行显示）。 */
    /** 当前关联人显示名（picker 条目 label）。 */
    fun personLabel(): String =
        persons.firstOrNull { it.personId == personId }?.label ?: "全家（不关联）"
}

/** 事项编辑：新建（kind/personId 预填）或按 taskId 载入已有事项。 */
@HiltViewModel
class TaskEditViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val taskRepository: FamilyTaskRepository,
    private val repository: FamilyRepository,
    private val observeOverview: ObserveFamilyOverview
) : ViewModel() {

    private val _ui = MutableStateFlow(TaskEditUiState())
    val ui: StateFlow<TaskEditUiState> = _ui

    init {
        val taskId = savedState.get<String>("taskId")?.takeIf { it.isNotEmpty() }
        val kindName = savedState.get<String>("kind")?.takeIf { it.isNotEmpty() }
        val personId = savedState.get<String>("personId")?.takeIf { it.isNotEmpty() }
        val pregnancyId = savedState.get<String>("pregnancyId")
            ?.takeIf { it.isNotEmpty() }
        // 文本分享预填（微信等 → 记为家事）
        val shared = savedState.get<String>("shared")?.trim()?.takeIf { it.isNotEmpty() }
        // 家庭日历新建事项：默认使用日历选中的日期
        val datePrefill = savedState.get<String>("date")?.toLongOrNull()
            ?.let { runCatching { LocalDate.ofEpochDay(it) }.getOrNull() }
        if (datePrefill != null && taskId == null && shared == null) {
            _ui.value = _ui.value.copy(anchorDate = datePrefill)
        }
        val parsed = shared?.takeIf { taskId == null }?.let {
            SharedTaskText.parse(it, LocalDate.now())
        }
        if (shared != null && parsed != null) {
            val template = TaskTemplates.of(TaskKind.CUSTOM)
            _ui.value = TaskEditUiState(
                title = parsed.title,
                titleEdited = true,
                anchorDate = parsed.anchorDate,
                repeat = template.repeat,
                offsets = template.offsets,
                remindMinutes = parsed.remindMinutes,
                note = parsed.note.orEmpty(),
                sharedSource = SharedTaskSource(shared, needsDateReview = !parsed.foundDate)
            )
        }
        viewModelScope.launch {
            val overview = observeOverview().first()
            val options = io.github.xiaohaoz1.jiarenxia.domain.PersonPickList
                .build(overview)
            val existing = taskId?.let { taskRepository.getTask(it) }
            if (existing != null) {
                _ui.value = TaskEditUiState(
                    taskId = existing.id,
                    kind = existing.kind,
                    personId = existing.personId,
                    pregnancyId = existing.pregnancyId,
                    title = existing.title,
                    titleEdited = true,
                    anchorDate = existing.anchorDate,
                    repeat = existing.repeat,
                    offsets = existing.offsets,
                    remindMinutes = existing.remindMinutes,
                    amountText = existing.amountFen?.let { MoneyText.formatYuanInput(it) } ?: "",
                    note = existing.note ?: "",
                    enabled = existing.enabled,
                    lastDoneDate = existing.lastDoneDate,
                    periodIndex = existing.periodIndex,
                    done = existing.done,
                    persons = options
                )
            } else {
                // 产检新建：kind=CHECKUP、关联孕妈、不重复、offsets={1,0}
                val isPrenatal = pregnancyId != null
                val kind = if (isPrenatal) TaskKind.CHECKUP
                    else kindName?.let { runCatching { TaskKind.valueOf(it) }.getOrNull() }
                        ?: TaskKind.CUSTOM
                val tpl = TaskTemplates.of(kind)
                if (parsed != null) {
                    // 先显示预填内容；加载关联人期间保留用户已经改过的字段。
                    _ui.value = _ui.value.copy(persons = options)
                    return@launch
                }
                val prenatalTitle = if (isPrenatal) {
                    val po = personId?.let { overview?.byId?.get(it) }
                    TaskTemplates.prenatalTitle(
                        po?.displayTitle?.ifEmpty { null } ?: po?.person?.name,
                        personId != null &&
                            personId == overview?.self?.person?.id
                    )
                } else null
                _ui.value = TaskEditUiState(
                    taskId = null,
                    kind = kind,
                    personId = personId,
                    pregnancyId = pregnancyId,
                    title = prenatalTitle ?: defaultTitle(kind, personId, overview),
                    titleEdited = isPrenatal,
                    anchorDate = datePrefill ?: LocalDate.now(),
                    repeat = if (isPrenatal) TaskRepeat.NONE else tpl.repeat,
                    offsets = if (isPrenatal) setOf(1, 0) else tpl.offsets,
                    persons = options
                )
            }
        }
    }

    /** 默认标题：称谓/“我的” + 模板显示名；CUSTOM 恒空。 */
    private fun defaultTitle(kind: TaskKind, personId: String?, overview: io.github.xiaohaoz1.jiarenxia.domain.FamilyOverview?): String {
        if (personId == null || overview == null) {
            return TaskTemplates.defaultTitle(kind, null, null, false)
        }
        val po = overview.byId[personId] ?: return TaskTemplates.defaultTitle(kind, null, null, false)
        return TaskTemplates.defaultTitle(
            kind, po.person.name, po.displayTitle.ifEmpty { null },
            personId == overview.self.person.id
        )
    }

    private fun refreshTitle(kind: TaskKind, personId: String?) {
        val cur = _ui.value
        if (cur.titleEdited) return
        viewModelScope.launch {
            val overview = observeOverview().first()
            _ui.value = _ui.value.copy(title = defaultTitle(kind, personId, overview))
        }
    }

    fun setKind(kind: TaskKind) {
        val tpl = TaskTemplates.of(kind)
        _ui.value = _ui.value.copy(kind = kind, repeat = tpl.repeat, offsets = tpl.offsets)
        refreshTitle(kind, _ui.value.personId)
    }

    fun setPerson(personId: String?) {
        _ui.value = _ui.value.copy(personId = personId)
        refreshTitle(_ui.value.kind, personId)
    }

    fun setTitle(v: String) {
        _ui.value = _ui.value.copy(title = v, titleEdited = true)
    }

    fun setDate(d: LocalDate) {
        val st = _ui.value
        _ui.value = st.copy(
            anchorDate = d,
            sharedSource = st.sharedSource?.copy(needsDateReview = false)
        )
    }

    fun setRepeat(r: TaskRepeat) {
        _ui.value = _ui.value.copy(repeat = r)
    }

    fun toggleOffset(d: Int) {
        val cur = _ui.value.offsets
        _ui.value = _ui.value.copy(offsets = if (d in cur) cur - d else cur + d)
    }

    /** null 表示跟随家事提醒时刻设置。 */
    fun setRemindMinutes(v: Int?) {
        _ui.value = _ui.value.copy(remindMinutes = v)
    }

    fun setAmount(v: String) {
        _ui.value = _ui.value.copy(amountText = v.filter { it.isDigit() || it == '.' })
    }

    fun setNote(v: String) {
        _ui.value = _ui.value.copy(note = v.take(200))
    }

    fun setEnabled(v: Boolean) {
        _ui.value = _ui.value.copy(enabled = v)
    }

    /** 保存：金额元转分（十进制），校验失败显示中文错误；进行中与成功后拒绝重复提交。 */
    fun save() {
        val st = _ui.value
        // 保存成功即终态：导航完成前再次调用不允许把新建记录写两遍
        if (st.saving || st.saved) return
        submit(false)
    }

    /**
     * 「标记已办」（仅已有且未办完的事项）：与保存同一套输入校验；
     * 不重复直接保存表单改动后办完；每月/每年先弹确认框说明本期与下一期日期。
     */
    fun markDone() {
        val st = _ui.value
        if (st.saving || st.saved || !st.canMarkDone) return
        // 校验失败只写 error：不弹确认框、不写库
        if (validateInput(st) == null) return
        if (st.repeat == TaskRepeat.NONE) {
            submit(true)
            return
        }
        val today = LocalDate.now()
        // repeat != NONE 时必有下一期；兜底按“至少推进一期”给日期
        val nextIndex = TaskSchedule.nextPeriodIndex(
            st.anchorDate, st.repeat, st.periodIndex, today
        ) ?: (st.periodIndex + 1)
        _ui.value = st.copy(
            doneConfirm = DoneConfirm(
                current = TaskSchedule.dueDate(st.anchorDate, st.repeat, st.periodIndex),
                next = TaskSchedule.dueDate(st.anchorDate, st.repeat, nextIndex)
            )
        )
    }

    /** 确认「标记已办」：先保存表单改动，再把事项办完。 */
    fun confirmMarkDone() {
        _ui.value = _ui.value.copy(doneConfirm = null)
        submit(true)
    }

    /** 取消「标记已办」确认框：什么都不写。 */
    fun dismissDoneConfirm() {
        _ui.value = _ui.value.copy(doneConfirm = null)
    }

    /**
     * 保存/标记已办共用的输入校验：金额非法 → error「金额不正确」，
     * 提前提醒为空 → error「提醒时间无效」。
     * @return 金额解析结果（[MoneyText.Result.Empty] 表示未填）；校验失败返回 null（error 已写）。
     */
    private fun validateInput(st: TaskEditUiState): MoneyText.Result? {
        val amount = MoneyText.parse(st.amountText)
        if (amount == MoneyText.Result.Invalid) {
            _ui.value = st.copy(error = "金额不正确")
            return null
        }
        if (st.offsets.isEmpty()) {
            _ui.value = st.copy(error = "提醒时间无效")
            return null
        }
        return amount
    }

    /**
     * 写库主体：先校验，失败只更新 error；通过后置 saving 并在协程里保存。
     * [markDone] 为 true 时保存成功后接 `markDone`，两步都成功才置 saved。
     */
    private fun submit(markDone: Boolean) {
        val st = _ui.value
        if (st.saving || st.saved) return
        val amount = validateInput(st) ?: return
        val amountFen = (amount as? MoneyText.Result.Fen)?.value
        _ui.value = st.copy(saving = true)
        viewModelScope.launch {
            try {
                val res = taskRepository.save(
                    TaskDraft(
                        id = st.taskId, personId = st.personId, kind = st.kind,
                        title = st.title, anchorDate = st.anchorDate,
                        repeat = st.repeat, amountFen = amountFen,
                        note = st.note, enabled = st.enabled,
                        offsets = st.offsets,
                        remindMinutes = st.remindMinutes,
                        pregnancyId = st.pregnancyId
                    )
                )
                when {
                    res is FamilyResult.Failure ->
                        _ui.value = _ui.value.copy(error = res.error.message)
                    !markDone ->
                        _ui.value = _ui.value.copy(saved = true, error = null)
                    else -> {
                        // 「标记已办」：保存成功后再办完，两步都成功才算 saved
                        val id = st.taskId
                        if (id == null) {
                            _ui.value = _ui.value.copy(saved = true, error = null)
                        } else {
                            when (val done = taskRepository.markDone(
                                id, LocalDate.now(), st.periodIndex)) {
                                is FamilyResult.Success ->
                                    _ui.value = _ui.value.copy(saved = true, error = null)
                                is FamilyResult.Failure ->
                                    _ui.value = _ui.value.copy(error = done.error.message)
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.value = _ui.value.copy(error = "保存失败，请重试")
            } finally {
                // 成功/失败/异常/取消都要放行下一次提交
                _ui.value = _ui.value.copy(saving = false)
            }
        }
    }

    fun delete() {
        val id = _ui.value.taskId ?: return
        viewModelScope.launch {
            taskRepository.delete(id)
            _ui.value = _ui.value.copy(deleted = true)
        }
    }

    fun dismissError() {
        _ui.value = _ui.value.copy(error = null)
    }
}
