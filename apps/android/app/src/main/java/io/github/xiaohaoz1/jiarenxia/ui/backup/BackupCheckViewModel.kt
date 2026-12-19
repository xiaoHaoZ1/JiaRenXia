package io.github.xiaohaoz1.jiarenxia.ui.backup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.xiaohaoz1.jiarenxia.data.backup.BackupManager
import javax.inject.Inject

/** 数据管理页专用的「检查备份文件」ViewModel（不影响我的页/关系图共用流程）。 */
@HiltViewModel
class BackupCheckViewModel @Inject constructor(
    backup: BackupManager
) : ViewModel() {
    val check = BackupCheckFlow(viewModelScope, backup)
}
