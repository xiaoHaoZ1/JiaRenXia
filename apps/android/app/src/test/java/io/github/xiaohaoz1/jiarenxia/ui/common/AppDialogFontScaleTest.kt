package io.github.xiaohaoz1.jiarenxia.ui.common

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 独立窗口的弹窗会重置 LocalDensity，但自定义 CompositionLocal 仍随父组合传入；
 * 弹窗内容须按「系统字号 × 应用内字号系数」缩放，并与主界面同样封顶 2.0。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppDialogFontScaleTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun measureDialogFontScale(
        systemScale: Float,
        appFactor: Float
    ): Density? {
        val res = composeRule.activity.resources
        val cfg = Configuration(res.configuration)
        val oldScale = cfg.fontScale
        cfg.fontScale = systemScale
        res.updateConfiguration(cfg, res.displayMetrics)
        var inside: Density? = null
        try {
            composeRule.setContent {
                CompositionLocalProvider(LocalAppFontFactor provides appFactor) {
                    AlertDialog(
                        onDismissRequest = {},
                        confirmButton = {
                            AppDialogFontScale {
                                inside = LocalDensity.current
                                TextButton(onClick = {}) { Text("确定") }
                            }
                        },
                        text = { AppDialogFontScale { Text("正文") } }
                    )
                }
            }
            composeRule.waitForIdle()
        } finally {
            cfg.fontScale = oldScale
            res.updateConfiguration(cfg, res.displayMetrics)
        }
        return inside
    }

    @Test
    fun 弹窗内容跟随应用内字号() {
        val density = measureDialogFontScale(systemScale = 1.0f, appFactor = 1.6f)
        assertEquals(1.6f, density!!.fontScale, 0.01f)
    }

    @Test
    fun 系统大字号叠应用内字号封顶两倍() {
        val density = measureDialogFontScale(systemScale = 1.3f, appFactor = 1.6f)
        assertEquals(2.0f, density!!.fontScale, 0.01f)
    }
}
