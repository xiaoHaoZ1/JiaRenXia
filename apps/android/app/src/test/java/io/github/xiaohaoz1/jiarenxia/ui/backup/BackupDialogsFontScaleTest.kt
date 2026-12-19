package io.github.xiaohaoz1.jiarenxia.ui.backup

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import io.github.xiaohaoz1.jiarenxia.data.backup.BackupSummary
import io.github.xiaohaoz1.jiarenxia.ui.common.LocalAppFontFactor
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 备份导出成功与备份检查结果弹窗接入 AppDialogFontScale：App 内字号 160% 时文字实际放大。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupDialogsFontScaleTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val summary = BackupSummary(
        createdAt = 1791325200000L,
        appVersion = "2.4.6",
        persons = 55,
        relationships = 54,
        birthdays = 8,
        avatars = 12,
        anniversaries = 5,
        tasks = 6,
        selfName = "杨明"
    )

    private fun assertTextScaled(label: String) {
        composeRule.waitForIdle()
        val height = composeRule
            .onNodeWithText(label, useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot.height
        // 默认 1.0 时单行约 20px；160% 后应高于默认行高（若接入失效则仍约 20px）
        assertTrue("160% 文字高度未放大: $height", height >= 28f)
    }

    @Test
    fun 备份导出成功弹窗跟随应用内字号() {
        composeRule.setContent {
            CompositionLocalProvider(LocalAppFontFactor provides 1.6f) {
                BackupExportDialogs(
                    step = BackupExportStep.Saved(55, "家人侠备份_20261219_1600.jrxb"),
                    onSubmitPassword = {},
                    onDismiss = {}
                )
            }
        }
        assertTextScaled("知道了")
    }

    @Test
    fun 备份检查结果弹窗跟随应用内字号() {
        composeRule.setContent {
            CompositionLocalProvider(LocalAppFontFactor provides 1.6f) {
                BackupCheckDialogs(
                    step = BackupCheckStep.Passed(summary),
                    onSubmitPassword = {},
                    onDismiss = {}
                )
            }
        }
        assertTextScaled("知道了")
    }
}
