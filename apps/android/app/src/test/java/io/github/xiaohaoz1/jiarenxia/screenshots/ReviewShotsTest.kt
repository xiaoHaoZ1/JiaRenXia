package io.github.xiaohaoz1.jiarenxia.screenshots

import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.xiaohaoz1.jiarenxia.core.model.*
import io.github.xiaohaoz1.jiarenxia.data.settings.ThemeMode
import io.github.xiaohaoz1.jiarenxia.domain.*
import io.github.xiaohaoz1.jiarenxia.domain.lunar.TableLunarCalendar
import io.github.xiaohaoz1.jiarenxia.ui.review.*
import io.github.xiaohaoz1.jiarenxia.ui.theme.JiaRenXiaTheme
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 四个入口的合成家庭截图。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class ReviewShotsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun capture(mode: String) {
        val f = ContactStatsFixtures
        val task = FamilyTask("t", "mom", TaskKind.CHECKUP, "体检", f.today.plusDays(5), TaskRepeat.MONTHLY, lastDoneDate = f.today.minusDays(10))
        val data = ReviewSource(f.graph().persons, f.familyLogs(), listOf(task), emptyList(), emptyList())
        val review = buildReview(data, if (mode == "recent") "mom" else null, mode == "year",
            0, f.nowMillis(), f.zone, TableLunarCalendar())
        rule.setContent {
            JiaRenXiaTheme(mode = if (mode == "year") ThemeMode.DARK else ThemeMode.LIGHT) {
                if (mode == "care") Surface { CareCard(CareSuggestion("mom", "周婉清", 18, 7), {}, {}, {}, {}) }
                else ReviewContent(review, {}, {})
            }
        }
        rule.onRoot().captureRoboImage(File("build/outputs/roborazzi/review_$mode.png").absolutePath)
    }

    @Test fun 月度() = capture("month")
    @Test fun 年度() = capture("year")
    @Test fun 近况() = capture("recent")
    @Test fun 关怀() = capture("care")
}
