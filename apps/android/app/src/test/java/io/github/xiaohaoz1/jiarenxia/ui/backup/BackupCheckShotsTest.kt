package io.github.xiaohaoz1.jiarenxia.ui.backup

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.xiaohaoz1.jiarenxia.data.backup.BackupSummary
import io.github.xiaohaoz1.jiarenxia.data.settings.ThemeMode
import io.github.xiaohaoz1.jiarenxia.ui.mine.DataManageContent
import io.github.xiaohaoz1.jiarenxia.ui.theme.JiaRenXiaTheme
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 「检查备份文件」界面走查图：数据管理页（新增入口）与检查结果对话框，
 * 正常字号与大字号（×1.3）各一张，输出到 build/outputs/roborazzi/。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class BackupCheckShotsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val sampleSummary = BackupSummary(
        createdAt = LocalDateTime.of(2026, 12, 18, 21, 30)
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
        appVersion = "2.4.6",
        persons = 55,
        relationships = 54,
        birthdays = 8,
        avatars = 12,
        tasks = 3,
        anniversaries = 5,
        selfName = "杨明"
    )

    private fun shot(
        name: String,
        large: Boolean = false,
        content: @Composable () -> Unit
    ) {
        val res = composeRule.activity.resources
        val cfg = android.content.res.Configuration(res.configuration)
        if (large) cfg.fontScale = 1.3f
        res.updateConfiguration(cfg, res.displayMetrics)
        try {
            composeRule.setContent {
                JiaRenXiaTheme(mode = ThemeMode.LIGHT) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background,
                        contentColor = MaterialTheme.colorScheme.onBackground
                    ) {
                        Box(Modifier.fillMaxSize()) { content() }
                    }
                }
            }
            val suffix = if (large) "_lg" else ""
            composeRule.onRoot().captureRoboImage(
                File("build/outputs/roborazzi/b_${name}$suffix.png").absolutePath
            )
        } finally {
            cfg.fontScale = 1.0f
            res.updateConfiguration(cfg, res.displayMetrics)
        }
    }

    private fun assertTexts(vararg texts: String) {
        texts.forEach { text ->
            check(
                composeRule.onAllNodes(hasText(text, substring = true))
                    .fetchSemanticsNodes().isNotEmpty()
            ) { "未找到包含文本的节点: $text" }
        }
    }

    @Test
    fun dataManageBackupCheck() = shot("data_manage_backup_check") {
        DataManageContent(onBack = {})
    }.also {
        assertTexts(
            "备份与恢复", "备份到文件", "从备份恢复", "检查备份文件",
            "换机前确认密码和文件可用"
        )
    }

    @Test
    fun dataManageBackupCheckLarge() = shot("data_manage_backup_check", large = true) {
        DataManageContent(onBack = {})
    }.also {
        assertTexts("检查备份文件", "换机前确认密码和文件可用", "清空所有数据")
    }

    @Test
    fun backupCheckPassedDialog() = shot("backup_check_dialog_passed") {
        BackupCheckDialogs(
            step = BackupCheckStep.Passed(sampleSummary),
            onSubmitPassword = {},
            onDismiss = {}
        )
    }.also {
        assertTexts(
            "备份文件可用", "备份日期：", "可恢复 55 位家人",
            "当前资料没有被修改", "知道了"
        )
    }

    @Test
    fun backupCheckPassedDialogLarge() = shot("backup_check_dialog_passed", large = true) {
        BackupCheckDialogs(
            step = BackupCheckStep.Passed(sampleSummary),
            onSubmitPassword = {},
            onDismiss = {}
        )
    }.also {
        assertTexts("备份文件可用", "可恢复 55 位家人", "当前资料没有被修改")
    }

    @Test
    fun backupCheckSharedDialog() = shot("backup_check_dialog_shared") {
        BackupCheckDialogs(
            step = BackupCheckStep.SharedFile(sampleSummary),
            onSubmitPassword = {},
            onDismiss = {}
        )
    }.also {
        assertTexts(
            "这是家人共享文件", "不是自己的个人备份",
            "共享与连接", "当前资料没有被修改"
        )
    }

    @Test
    fun backupExportSavedDialog() = shot("backup_export_saved_dialog") {
        BackupExportDialogs(
            step = BackupExportStep.Saved(55, "家人侠备份_20261219_0739.jrxb"),
            onSubmitPassword = {},
            onDismiss = {}
        )
    }.also {
        assertTexts(
            "备份已保存", "已备份 55 位家人",
            "文件名：家人侠备份_20261219_0739.jrxb",
            "请把备份文件留一份到另一台设备", "知道了"
        )
    }

    @Test
    fun backupExportSavedDialogLarge() = shot(
        "backup_export_saved_dialog", large = true
    ) {
        BackupExportDialogs(
            step = BackupExportStep.Saved(55, "家人侠备份_20261219_0739.jrxb"),
            onSubmitPassword = {},
            onDismiss = {}
        )
    }.also {
        assertTexts(
            "备份已保存",
            "文件名：家人侠备份_20261219_0739.jrxb",
            "请把备份文件留一份到另一台设备"
        )
    }

    @Test
    fun backupCheckFailedDialog() = shot("backup_check_dialog_failed") {
        BackupCheckDialogs(
            step = BackupCheckStep.Failed("密码错误或文件已损坏"),
            onSubmitPassword = {},
            onDismiss = {}
        )
    }.also {
        assertTexts(
            "无法检查这个文件", "密码错误或文件已损坏",
            "当前资料没有被修改", "知道了"
        )
    }
}
