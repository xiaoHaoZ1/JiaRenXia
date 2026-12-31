package io.github.xiaohaoz1.jiarenxia.screenshots

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.xiaohaoz1.jiarenxia.data.*
import io.github.xiaohaoz1.jiarenxia.data.db.*
import io.github.xiaohaoz1.jiarenxia.data.settings.ThemeMode
import io.github.xiaohaoz1.jiarenxia.ui.main.MainBottomBar
import io.github.xiaohaoz1.jiarenxia.ui.med.*
import io.github.xiaohaoz1.jiarenxia.ui.theme.*
import java.io.File
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 工具页、用药记录与编辑页的合成数据走查。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-mdpi")
class DiaryScreenShotsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val date = LocalDate.now()
    private val day = date.toEpochDay()
    private val data = DiaryDay("me", date, listOf("示例咀嚼片", "乙片", "丙胶囊", "示例维生素", "戊片").mapIndexed { i, name ->
        DiaryRow(MedPlan("$i", day, name, null, day, null, if (i < 2) 2 else 1, ""), day,
            if (i < 4) listOf(MedEntry("$i", day, 0, 510 + i)) else emptyList(), true)
    })

    private fun shot(name: String, content: @Composable () -> Unit) {
        rule.setContent {
            JiaRenXiaTheme(mode = ThemeMode.LIGHT, style = JrxStyle.JIASHU) {
                Surface(Modifier.fillMaxSize()) { content() }
            }
        }
        rule.onRoot().captureRoboImage(File("build/outputs/roborazzi/diary_$name.png").absolutePath)
    }

    @Test fun tools() = shot("tools") {
        Column {
            Box(Modifier.weight(1f)) { DiaryContent(data) }
            MainBottomBar("tools") {}
        }
    }
    @Test fun toolsWithGuardian() = shot("guard") {
        Column {
            Box(Modifier.weight(1f)) { DiaryContent(data) }
            MainBottomBar("tools", true) {}
        }
    }
    @Test fun pregnancy() = shot("pregnancy") {
        DiaryContent(data.copy(rows = emptyList()), pregnancies = mapOf("me" to "我"))
    }
    @Test fun diary() = shot("day") { DiaryContent(data, back = {}) }
    @Test fun edit() = shot("edit") {
        MedEditContent(MedEditUiState(loaded = true, name = "乙片", dailyCount = 2,
            usage = io.github.xiaohaoz1.jiarenxia.core.model.MedUsage.LONG_TERM), date, MedEditCallbacks()) {}
    }
}
