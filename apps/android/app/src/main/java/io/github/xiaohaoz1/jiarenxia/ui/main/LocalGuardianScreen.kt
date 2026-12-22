package io.github.xiaohaoz1.jiarenxia.ui.main

import android.content.Context
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.xiaohaoz1.jiarenxia.core.model.LivingStatus
import io.github.xiaohaoz1.jiarenxia.core.model.PhoneStatus
import io.github.xiaohaoz1.jiarenxia.data.db.PersonDao
import io.github.xiaohaoz1.jiarenxia.data.db.PhoneNumberDao
import io.github.xiaohaoz1.jiarenxia.guardian.ui.GuardianHomeOptions
import io.github.xiaohaoz1.jiarenxia.guardian.ui.GuardianTabContent
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow

/** 导航偏好只保存在本机，不参与家庭资料备份。 */
internal object GuardianNavigation {
    private var prefs: android.content.SharedPreferences? = null
    val visible = MutableStateFlow(true)

    fun init(context: Context) {
        prefs = context.createDeviceProtectedStorageContext()
            .getSharedPreferences("guardian_navigation", Context.MODE_PRIVATE)
        visible.value = prefs?.getBoolean("visible", true) ?: true
    }

    fun setVisible(show: Boolean) {
        visible.value = show
        prefs?.edit()?.putBoolean("visible", show)?.apply()
    }
}

/** 仅在用户主动打开选择框时读取名册。守护运行时只用已复制的号码。 */
@HiltViewModel
internal class GuardianFamilyPicker @Inject constructor(
    private val people: PersonDao,
    private val phones: PhoneNumberDao
) : ViewModel() {
    suspend fun choices(): List<Pair<String, String>> {
        val family = people.getAll().filter { !it.isSelf && it.livingStatus == LivingStatus.ALIVE }
            .associateBy { it.id }
        return phones.getAll().filter { it.status == PhoneStatus.ACTIVE && it.number.isNotBlank() }
            .mapNotNull { phone -> family[phone.personId]?.let { it.name to phone.number } }
            .distinct().sortedBy { it.first }
    }
}

@Composable
internal fun LocalGuardianScreen(openSettings: () -> Unit) {
    GuardianTabContent(onOpenAppSettings = openSettings, options = GuardianHomeOptions(
        title = "本机守护",
        familyPicker = { pick, dismiss ->
            val model = hiltViewModel<GuardianFamilyPicker>()
            val choices by produceState<List<Pair<String, String>>?>(null, model) {
                value = model.choices()
            }
            AlertDialog(
                onDismissRequest = dismiss,
                title = { Text("复制紧急联系人") },
                text = {
                    LazyColumn {
                        item { Text("只复制姓名和号码。名册变更后，请在守护里手动更新。") }
                        if (choices == null) item { Text("正在读取名册…") }
                        else if (choices.isNullOrEmpty()) item { Text("名册中没有可用的家人号码") }
                        items(choices.orEmpty()) { (name, number) ->
                            TextButton(onClick = { pick(name, number) }) { Text("$name  $number") }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = dismiss) { Text("取消") } }
            )
        }
    ))
}
