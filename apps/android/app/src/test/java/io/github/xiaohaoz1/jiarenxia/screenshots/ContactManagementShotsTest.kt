package io.github.xiaohaoz1.jiarenxia.screenshots

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.xiaohaoz1.jiarenxia.core.model.ContactLog
import io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod
import io.github.xiaohaoz1.jiarenxia.data.settings.ThemeMode
import io.github.xiaohaoz1.jiarenxia.domain.CareSuggestion
import io.github.xiaohaoz1.jiarenxia.ui.common.LocalAppFontFactor
import io.github.xiaohaoz1.jiarenxia.ui.contact.ContactLogEditorCard
import io.github.xiaohaoz1.jiarenxia.ui.person.PersonContactCard
import io.github.xiaohaoz1.jiarenxia.ui.person.PersonDetailUiState
import io.github.xiaohaoz1.jiarenxia.ui.review.CareCard
import io.github.xiaohaoz1.jiarenxia.ui.review.CareDeferOptionsCard
import io.github.xiaohaoz1.jiarenxia.ui.theme.JiaRenXiaTheme
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 联系记录完善与主动关怀优化验收截图（合成数据，输出到 build/outputs/roborazzi/，
 * 交付时复制到 runtime/contact-management/）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h960dp-xxhdpi")
class ContactManagementShotsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val zone: ZoneId = ZoneId.systemDefault()
    private val today: LocalDate = LocalDate.of(2026, 12, 20)
    private val nowMillis: Long = LocalDateTime.of(2026, 12, 20, 19, 30)
        .atZone(zone).toInstant().toEpochMilli()

    private fun at(date: LocalDate, hour: Int, minute: Int = 0): Long =
        date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    private val recentLogs = listOf(
        ContactLog(
            "cl-1", "mom", at(today.minusDays(3), 19),
            ContactMethod.CALL, "打电话问了降压药还有没有"
        ),
        ContactLog(
            "cl-2", "mom", at(today.minusDays(6), 10),
            ContactMethod.VISIT, "周末回家一起吃了午饭"
        )
    )

    private fun momState(
        planDays: Int? = null,
        excluded: Boolean = false,
        logs: List<ContactLog> = recentLogs
    ): PersonDetailUiState {
        val base = Demo.detailOf("mom")
        return base.copy(
            contactPlanDays = planDays,
            contactCareExcluded = excluded,
            nextContactDate = if (planDays != null) today.plusDays(4) else null,
            contactLogs = logs,
            contactMonthCount = logs.size,
            contactYearCount = logs.size,
            contactTotalCount = logs.size
        )
    }

    private fun capture(
        name: String,
        dark: Boolean = false,
        appFontScale: Float = 1f,
        systemFontScale: Float = 1f,
        content: @Composable () -> Unit
    ) {
        val res = composeRule.activity.resources
        val cfg = Configuration(res.configuration)
        if (systemFontScale != 1f) {
            cfg.fontScale = systemFontScale
            res.updateConfiguration(cfg, res.displayMetrics)
        }
        try {
            composeRule.setContent {
                val base = LocalDensity.current
                CompositionLocalProvider(
                    LocalAppFontFactor provides appFontScale,
                    LocalDensity provides Density(
                        base.density,
                        (base.fontScale * appFontScale).coerceAtMost(2.0f)
                    )
                ) {
                    JiaRenXiaTheme(
                        mode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = MaterialTheme.colorScheme.background,
                            contentColor = MaterialTheme.colorScheme.onBackground
                        ) { content() }
                    }
                }
            }
            composeRule.onRoot().captureRoboImage(
                File("build/outputs/roborazzi/$name.png").absolutePath
            )
        } finally {
            if (systemFontScale != 1f) {
                cfg.fontScale = 1f
                res.updateConfiguration(cfg, res.displayMetrics)
            }
        }
    }

    @Composable
    private fun DialogPreview(content: @Composable () -> Unit) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.32f))
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp
            ) {
                content()
            }
        }
    }

    @Test
    fun shot01NewContact() = capture("01_new_contact") {
        DialogPreview {
            ContactLogEditorCard(
                personLabel = "妈妈 · 王秀兰",
                nowMillis = nowMillis,
                zoneId = zone,
                onSave = { _, _, _ -> },
                onDismiss = {},
                modifier = Modifier.padding(24.dp)
            )
        }
    }

    @Test
    fun shot02BackfillHistory() = capture("02_backfill_history") {
        DialogPreview {
            ContactLogEditorCard(
                personLabel = "妈妈 · 王秀兰",
                nowMillis = nowMillis,
                zoneId = zone,
                initialDateOverride = LocalDate.of(2025, 12, 18),
                initialTimeOverride = LocalTime.of(9, 20),
                onSave = { _, _, _ -> },
                onDismiss = {},
                modifier = Modifier.padding(24.dp)
            )
        }
    }

    @Test
    fun shot03EditContact() = capture("03_edit_contact") {
        DialogPreview {
            ContactLogEditorCard(
                personLabel = "妈妈 · 王秀兰",
                initialLog = ContactLog(
                    id = "cl-edit",
                    personId = "mom",
                    atMillis = at(today.minusDays(5), 18, 40),
                    method = ContactMethod.VISIT,
                    note = "周末回家一起吃饭"
                ),
                nowMillis = nowMillis,
                zoneId = zone,
                onSave = { _, _, _ -> },
                onDelete = {},
                onDismiss = {},
                modifier = Modifier.padding(24.dp)
            )
        }
    }

    @Test
    fun shot04DeleteUndo() = capture("04_delete_undo") {
        Box(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().padding(16.dp)
            ) {
                PersonContactCard(
                    st = momState(logs = recentLogs.take(1)),
                    today = today,
                    onOpenStats = {},
                    onSetContactPlan = {},
                    onLogContact = { _, _ -> },
                    onDeleteContactLog = {}
                )
            }
            Box(
                Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)
                    .navigationBarsPadding(),
                contentAlignment = Alignment.BottomCenter
            ) {
                Snackbar(
                    action = {
                        TextButton(onClick = {}) {
                            Text("撤销", color = MaterialTheme.colorScheme.inversePrimary)
                        }
                    }
                ) {
                    Text("已删除这条联系记录")
                }
            }
        }
    }

    @Test
    fun shot05SmartCareSetting() = capture("05_smart_care_setting") {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            PersonContactCard(
                st = momState(),
                today = today,
                onOpenStats = {},
                onSetContactPlan = {},
                onLogContact = { _, _ -> },
                onDeleteContactLog = {}
            )
        }
    }

    @Test
    fun shot06ScheduledSetting() = capture("06_scheduled_setting") {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            PersonContactCard(
                st = momState(planDays = 7),
                today = today,
                onOpenStats = {},
                onSetContactPlan = {},
                onLogContact = { _, _ -> },
                onDeleteContactLog = {}
            )
        }
    }

    @Test
    fun shot07NoRemindSetting() = capture("07_no_remind_setting") {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            PersonContactCard(
                st = momState(excluded = true),
                today = today,
                onOpenStats = {},
                onSetContactPlan = {},
                onLogContact = { _, _ -> },
                onDeleteContactLog = {}
            )
        }
    }

    @Test
    fun shot08CareSuggestion() = capture("08_care_suggestion") {
        Column(Modifier.fillMaxSize().padding(top = 16.dp)) {
            CareCard(
                suggestion = CareSuggestion("mom", "妈妈", 18, 7),
                onDial = {},
                onLog = {},
                onRecent = {},
                onSkip = {},
                onDeferDays = {},
                onStopForPerson = {}
            )
        }
    }

    @Test
    fun shot09DeferOptions() = capture("09_defer_options") {
        Box(
            Modifier.fillMaxSize().padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            CareDeferOptionsCard()
        }
    }

    @Test
    @Config(sdk = [34], qualifiers = "w412dp-h1200dp-xxhdpi")
    fun shot10LargeText() = capture("10_large_text", appFontScale = 1.6f) {
        DialogPreview {
            ContactLogEditorCard(
                personLabel = "妈妈 · 王秀兰",
                nowMillis = nowMillis,
                zoneId = zone,
                onSave = { _, _, _ -> },
                onDismiss = {},
                modifier = Modifier.padding(24.dp)
            )
        }
    }

    @Test
    @Config(sdk = [34], qualifiers = "w412dp-h1100dp-xxhdpi")
    fun shot10DarkMode() = capture("10_dark_mode", dark = true) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            PersonContactCard(
                st = momState(planDays = 14),
                today = today,
                onOpenStats = {},
                onSetContactPlan = {},
                onLogContact = { _, _ -> },
                onDeleteContactLog = {}
            )
        }
    }
}
