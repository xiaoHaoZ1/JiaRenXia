package io.github.xiaohaoz1.jiarenxia.ui.launch

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.xiaohaoz1.jiarenxia.data.FamilyRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/** 启动页 ViewModel：判断是否已创建“我”。 */
@HiltViewModel
class LaunchViewModel @Inject constructor(
    private val repository: FamilyRepository
) : ViewModel() {
    suspend fun hasSelf(): Boolean = repository.observeSelf().first() != null
}
