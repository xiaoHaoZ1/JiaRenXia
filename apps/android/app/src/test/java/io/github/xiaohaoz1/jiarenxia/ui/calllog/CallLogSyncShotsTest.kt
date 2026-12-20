package io.github.xiaohaoz1.jiarenxia.ui.calllog

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.xiaohaoz1.jiarenxia.data.calllog.CallLogSyncCounts
import io.github.xiaohaoz1.jiarenxia.domain.calllog.CallDirection
import io.github.xiaohaoz1.jiarenxia.domain.calllog.CallLogSyncCandidate
import io.github.xiaohaoz1.jiarenxia.domain.calllog.CallLogSyncPreview
import io.github.xiaohaoz1.jiarenxia.ui.mine.MineContent
import io.github.xiaohaoz1.jiarenxia.ui.theme.JiaRenXiaTheme
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 通话记录同步原型界面截图（合成数据，不读取系统通话记录）：
 * 输出到 app/build/outputs/roborazzi/calllog_*.png，供文档引用。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class CallLogSyncShotsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun at(hour: Int, minute: Int): Long =
        LocalDateTime.of(2026, 10, 2, hour, minute)
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun shot(name: String, content: @Composable () -> Unit) {
        composeRule.setContent {
            JiaRenXiaTheme(
                mode = io.github.xiaohaoz1.jiarenxia.data.settings.ThemeMode.LIGHT,
                style = io.github.xiaohaoz1.jiarenxia.ui.theme.JrxStyle.JIASHU
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.fillMaxSize()
                ) { content() }
            }
        }
        composeRule.onRoot().captureRoboImage(
            File("build/outputs/roborazzi/" + name + ".png").absolutePath
        )
    }

    private fun samplePreview() = CallLogSyncPreview(
        rangeDays = 30,
        generatedAt = at(20, 0),
        newEvents = listOf(
            CallLogSyncCandidate("k1", "mom", "妈妈", at(9, 12), CallDirection.INCOMING, 185),
            CallLogSyncCandidate("k2", "dad", "爸爸", at(13, 40), CallDirection.OUTGOING, 63),
            CallLogSyncCandidate("k3", "mom", "妈妈", at(18, 5), CallDirection.OUTGOING, 12)
        ),
        duplicateLinks = emptyList(),
        duplicateCount = 2,
        unmatchedCount = 4,
        ambiguousCount = 1,
        ignoredCount = 3
    )

    @Test
    fun 主设置与同步预览界面截图() {
        shot("calllog_main") {
            CallLogSyncContent(
                state = CallLogSyncUiState(
                    enabled = true,
                    autoSync = true,
                    rangeDays = 30,
                    lastSyncAt = at(10, 0),
                    lastCounts = CallLogSyncCounts(3, 2, 4, 1, 3),
                    firstSyncConfirmed = true,
                    permissionGranted = true,
                    notice = "同步完成：新增 3 条，重复 2 条，未匹配 4 条，存在歧义 1 条。"
                ),
                onBack = {}
            )
        }
        composeRule.onNodeWithText("通话记录同步").assertExists()
        composeRule.onNodeWithText("立即同步").assertExists()
    }

    @Test
    fun 同步预览界面截图() {
        shot("calllog_preview") {
            CallLogSyncContent(
                state = CallLogSyncUiState(
                    enabled = true,
                    permissionGranted = true,
                    preview = samplePreview()
                ),
                onBack = {}
            )
        }
        composeRule.onNodeWithText("同步预览").assertExists()
        composeRule.onNodeWithText("确认导入 3 条").assertExists()
        assertTrue(
            composeRule.onAllNodesWithText("妈妈").fetchSemanticsNodes().isNotEmpty()
        )
    }

    @Test
    fun 权限被拒绝界面截图() {
        shot("calllog_permission_denied") {
            CallLogSyncContent(
                state = CallLogSyncUiState(
                    enabled = false,
                    permissionGranted = false,
                    notice = "未授予通话记录权限，功能保持关闭；仍可在人物详情页手动记一条联系。"
                ),
                onBack = {}
            )
        }
        assertTrue(
            composeRule.onAllNodesWithText("未授予通话记录权限", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        )
    }

    @Test
    fun 我的页原型入口截图() {
        shot("calllog_mine_entry") {
            MineContent(
                self = null,
                showCallLogSyncEntry = true
            )
        }
        composeRule.onNodeWithText("通话记录同步").assertExists()
    }
}
