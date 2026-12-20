package io.github.xiaohaoz1.jiarenxia.ui.calllog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.xiaohaoz1.jiarenxia.data.calllog.CallLogApplyOutcome
import io.github.xiaohaoz1.jiarenxia.data.calllog.CallLogAutoSyncOutcome
import io.github.xiaohaoz1.jiarenxia.data.calllog.CallLogPreviewOutcome
import io.github.xiaohaoz1.jiarenxia.data.calllog.CallLogSyncCounts
import io.github.xiaohaoz1.jiarenxia.data.calllog.CallLogSyncRepository
import io.github.xiaohaoz1.jiarenxia.data.calllog.CallLogSyncScheduler
import io.github.xiaohaoz1.jiarenxia.data.calllog.CallLogSyncStore
import io.github.xiaohaoz1.jiarenxia.domain.calllog.CallLogSyncPreview
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 通话记录同步页状态（原型）。 */
data class CallLogSyncUiState(
    val enabled: Boolean = false,
    val autoSync: Boolean = true,
    val rangeDays: Int = CallLogSyncStore.DEFAULT_RANGE,
    val lastSyncAt: Long? = null,
    val lastCounts: CallLogSyncCounts? = null,
    val firstSyncConfirmed: Boolean = false,
    val permissionGranted: Boolean = false,
    val showPurposeDialog: Boolean = false,
    val loadingPreview: Boolean = false,
    val applying: Boolean = false,
    val preview: CallLogSyncPreview? = null,
    val notice: String? = null,
    val error: String? = null
)

private data class StoreState(
    val enabled: Boolean,
    val autoSync: Boolean,
    val rangeDays: Int,
    val lastSyncAt: Long?,
    val lastCounts: CallLogSyncCounts?,
    val firstConfirmed: Boolean
)

@HiltViewModel
class CallLogSyncViewModel @Inject constructor(
    private val repository: CallLogSyncRepository,
    private val store: CallLogSyncStore,
    private val scheduler: CallLogSyncScheduler
) : ViewModel() {

    private val _ui = MutableStateFlow(CallLogSyncUiState())
    val ui: StateFlow<CallLogSyncUiState> = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                store.enabled, store.autoSync, store.rangeDays,
                store.lastSyncAt, store.lastCounts
            ) { enabled, auto, range, lastAt, counts ->
                StoreState(enabled, auto, range, lastAt, counts, false)
            }.combine(store.firstSyncConfirmed) { s, confirmed ->
                s.copy(firstConfirmed = confirmed)
            }.collect { s ->
                _ui.update {
                    it.copy(
                        enabled = s.enabled,
                        autoSync = s.autoSync,
                        rangeDays = s.rangeDays,
                        lastSyncAt = s.lastSyncAt,
                        lastCounts = s.lastCounts,
                        firstSyncConfirmed = s.firstConfirmed
                    )
                }
            }
        }
        refreshPermissionAndSchedule()
    }

    /** 页面回到前台时刷新权限（系统设置里可能已撤回）。 */
    fun refreshPermissionAndSchedule() {
        viewModelScope.launch {
            val granted = repository.hasPermission()
            val wasEnabled = _ui.value.enabled
            if (wasEnabled && !granted) {
                store.setEnabled(false)
                scheduler.cancel()
                _ui.update {
                    it.copy(
                        permissionGranted = false,
                        enabled = false,
                        preview = null,
                        loadingPreview = false,
                        notice = "通话记录权限已被收回，自动同步已暂停；仍可在人物详情页手动记联系。"
                    )
                }
            } else {
                _ui.update { it.copy(permissionGranted = granted) }
                scheduler.reconcile()
            }
        }
    }

    /** 用户拨动总开关：开启前先展示用途说明。 */
    fun onEnabledToggle(wantsEnabled: Boolean) {
        if (!wantsEnabled) {
            viewModelScope.launch {
                store.setEnabled(false)
                scheduler.cancel()
                _ui.update {
                    it.copy(
                        enabled = false,
                        showPurposeDialog = false,
                        preview = null,
                        loadingPreview = false,
                        notice = null,
                        error = null
                    )
                }
            }
        } else {
            _ui.update { it.copy(showPurposeDialog = true, error = null) }
        }
    }

    fun onPurposeDialogDismissed() {
        _ui.update { it.copy(showPurposeDialog = false) }
    }

    /** 用户同意用途说明：已有权限可直接开启；否则由界面请求权限后再回调。 */
    fun onPurposeAgreed(permissionAlreadyGranted: Boolean) {
        _ui.update { it.copy(showPurposeDialog = false) }
        if (permissionAlreadyGranted) onPermissionRequestResult(true)
    }

    fun onPermissionRequestResult(granted: Boolean) {
        viewModelScope.launch {
            if (!granted) {
                _ui.update {
                    it.copy(
                        permissionGranted = false,
                        enabled = false,
                        showPurposeDialog = false,
                        notice = "未授予通话记录权限，功能保持关闭；仍可在人物详情页手动记一条联系。"
                    )
                }
                return@launch
            }
            store.setEnabled(true)
            scheduler.reconcile()
            _ui.update {
                it.copy(
                    permissionGranted = true,
                    enabled = true,
                    showPurposeDialog = false,
                    notice = null,
                    error = null
                )
            }
        }
    }

    fun onAutoSyncToggle(enabled: Boolean) {
        if (!_ui.value.enabled || !_ui.value.permissionGranted) return
        viewModelScope.launch {
            store.setAutoSync(enabled)
            scheduler.reconcile()
        }
    }

    fun onRangeSelected(days: Int) {
        viewModelScope.launch {
            store.setRangeDays(days)
            _ui.update { it.copy(error = null) }
        }
    }

    /** 立即同步：先只生成预览，不写入任何联系记录。 */
    fun requestPreview() {
        val s = _ui.value
        if (!s.enabled || !s.permissionGranted) {
            _ui.update {
                it.copy(notice = "请先开启通话记录同步并授予权限；未授权时仍可手动记录联系。")
            }
            return
        }
        if (s.loadingPreview || s.applying) return
        _ui.update { it.copy(loadingPreview = true, error = null, notice = null) }
        viewModelScope.launch {
            try {
                when (val r = repository.preview(s.rangeDays)) {
                    is CallLogPreviewOutcome.Ready -> _ui.update {
                        it.copy(loadingPreview = false, preview = r.preview)
                    }
                    CallLogPreviewOutcome.PermissionMissing -> {
                        scheduler.cancel()
                        _ui.update {
                            it.copy(
                                loadingPreview = false,
                                permissionGranted = false,
                                enabled = false,
                                notice = "通话记录权限不可用，功能已暂停；仍可手动记录联系。"
                            )
                        }
                    }
                    is CallLogPreviewOutcome.Failed -> _ui.update {
                        it.copy(loadingPreview = false, error = r.message)
                    }
                }
            } catch (_: Exception) {
                _ui.update {
                    it.copy(loadingPreview = false, error = "读取通话记录失败，请稍后重试。")
                }
            }
        }
    }

    fun cancelPreview() {
        if (_ui.value.applying) return
        _ui.update { it.copy(preview = null, error = null) }
    }

    /** 用户确认预览：事务写入；重复点击/失败的预览不会重复写入。 */
    fun confirmPreview() {
        val preview = _ui.value.preview ?: return
        if (_ui.value.applying) return
        _ui.update { it.copy(applying = true, error = null) }
        viewModelScope.launch {
            try {
                val outcome: CallLogApplyOutcome = repository.applyPreview(preview)
                scheduler.reconcile()
                _ui.update {
                    it.copy(
                        applying = false,
                        preview = null,
                        lastSyncAt = outcome.syncedAt,
                        notice = applyNotice(outcome)
                    )
                }
            } catch (_: SecurityException) {
                scheduler.cancel()
                _ui.update {
                    it.copy(
                        applying = false,
                        preview = null,
                        permissionGranted = false,
                        enabled = false,
                        notice = "通话记录权限不可用，已取消本次导入；仍可手动记录联系。"
                    )
                }
            } catch (_: Exception) {
                _ui.update {
                    it.copy(applying = false, error = "导入失败，请稍后重试。")
                }
            }
        }
    }

    fun clearError() {
        _ui.update { it.copy(error = null) }
    }

    private fun applyNotice(o: CallLogApplyOutcome): String =
        "同步完成：新增 " + o.imported + " 条，重复 " + o.duplicate +
            " 条，未匹配 " + o.unmatched + " 条，存在歧义 " + o.ambiguous +
            " 条。"
}
