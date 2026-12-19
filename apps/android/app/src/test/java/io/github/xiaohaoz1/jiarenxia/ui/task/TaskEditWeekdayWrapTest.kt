package io.github.xiaohaoz1.jiarenxia.ui.task

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import io.github.xiaohaoz1.jiarenxia.data.settings.ThemeMode
import io.github.xiaohaoz1.jiarenxia.ui.theme.JiaRenXiaTheme
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 「记为家事」的日期补充「· 周四」在大字号下整体换行，不被拆成「周」「四」。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TaskEditWeekdayWrapTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun 记为家事大字号下周四不被拆行() {
        composeRule.setContent {
            JiaRenXiaTheme(mode = ThemeMode.LIGHT) {
                val base = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(base.density, 1.6f)
                ) {
                    TaskEditContent(
                        st = TaskEditUiState(
                            title = "陪姥姥复查",
                            anchorDate = LocalDate.of(2026, 12, 24), // 周四
                            remindMinutes = 15 * 60,
                            sharedSource = SharedTaskSource(
                                "周四下午3点陪姥姥复查",
                                needsDateReview = false
                            )
                        ),
                        cb = TaskEditCallbacks(),
                        onDone = {}
                    )
                }
            }
        }
        composeRule.onNodeWithText("记为家事").assertExists()
        composeRule.onNodeWithText("2026年12月24日").assertExists()
        composeRule.onNodeWithText("· 周四").assertExists()
    }
}
