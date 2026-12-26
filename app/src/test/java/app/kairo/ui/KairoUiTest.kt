package app.kairo.ui

import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import app.kairo.core.designsystem.KairoSwatchUtils
import app.kairo.core.designsystem.KairoTheme
import app.kairo.core.model.CompletionSource
import app.kairo.core.model.FrequencyType
import app.kairo.core.model.Habit
import app.kairo.core.model.HabitBundle
import app.kairo.core.model.HabitCompletion
import app.kairo.core.model.HabitSchedule
import app.kairo.core.scheduling.StreakEngine
import app.kairo.data.HabitDraft
import app.kairo.feature.habits.HabitEditorScreen
import app.kairo.feature.history.HistoryScreen
import app.kairo.feature.insights.InsightsScreen
import app.kairo.feature.today.TodayScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class KairoUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val today = LocalDate.of(2026, 12, 22)
    private val now = ZonedDateTime.of(2026, 12, 22, 10, 0, 0, 0, ZoneOffset.UTC).toInstant()

    @Test
    fun `today screen shows empty state and opens quick-create starter dialog`() {
        var quickCreated: String? = null
        composeRule.setContent {
            KairoTheme(darkTheme = true, userReducedMotion = true) {
                TodayScreen(
                    today = today,
                    evaluatedHabits = emptyList(),
                    bundlesById = emptyMap(),
                    onToggleHabit = {},
                    onOpenHabitDetails = {},
                    onCreateHabit = {},
                    onQuickCreateTemplate = { quickCreated = it },
                    onOpenWidgetStudio = {},
                    onOpenSettings = {},
                    onPreviewRestore = { _, _ -> null },
                    onConfirmRestore = { _, _ -> },
                    onFeedbackMessage = {}
                )
            }
        }
        composeRule.onNodeWithText("Start your first ritual").assertIsDisplayed()
        composeRule.onNodeWithText("Daily \u00B7 4:00 AM - 7:00 AM").performClick()
        composeRule.onNodeWithText("Create").performClick()
        assertEquals("gym", quickCreated)
    }

    @Test
    fun `today screen displays habit and triggers direct completion`() {
        val habit = Habit(
            id = "h1",
            name = "Morning Run",
            createdAt = today,
            startDate = today,
            timezoneId = "UTC",
            createdTimestamp = 1L,
            updatedTimestamp = 1L
        )
        val schedule = HabitSchedule(id = "s1", habitId = "h1", frequencyType = FrequencyType.DAILY, effectiveFrom = today)
        val bundle = HabitBundle(habit, listOf(schedule), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
        val eval = StreakEngine.evaluate(bundle, now, ZoneOffset.UTC)

        var toggledId: String? = null
        composeRule.setContent {
            KairoTheme(darkTheme = true, userReducedMotion = true) {
                TodayScreen(
                    today = today,
                    evaluatedHabits = listOf(eval),
                    bundlesById = mapOf("h1" to bundle),
                    onToggleHabit = { toggledId = it },
                    onOpenHabitDetails = {},
                    onCreateHabit = {},
                    onOpenWidgetStudio = {},
                    onOpenSettings = {},
                    onPreviewRestore = { _, _ -> null },
                    onConfirmRestore = { _, _ -> },
                    onFeedbackMessage = {}
                )
            }
        }
        composeRule.onNodeWithText("Morning Run").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Complete Morning Run").performClick()
        assertEquals("h1", toggledId)
    }

    @Test
    fun `habit editor 4-step create flow walks through steps and exposes Make a call`() {
        var savedDraft: HabitDraft? = null
        composeRule.setContent {
            KairoTheme(darkTheme = true, userReducedMotion = true) {
                HabitEditorScreen(
                    existingBundle = null,
                    presetKey = null,
                    defaultWeekStartDay = DayOfWeek.MONDAY,
                    defaultSnoozeMinutes = 15,
                    today = today,
                    onBack = {},
                    onSave = { savedDraft = it }
                )
            }
        }

        // Step 1: Create Habit button must NOT exist yet to avoid accidental early submit
        composeRule.onNodeWithText("Create Habit").assertDoesNotExist()
        composeRule.onNodeWithText("Name").performTextInput("Hydrate")
        composeRule.onNodeWithText("Next").performClick()

        // Step 2: Schedule
        composeRule.onNodeWithText("Frequency").assertIsDisplayed()
        composeRule.onNodeWithText("Create Habit").assertDoesNotExist()
        composeRule.onNodeWithText("Next").performClick()

        // Step 3: Windows
        composeRule.onNodeWithText("Add Window").assertIsDisplayed()
        composeRule.onNodeWithText("Create Habit").assertDoesNotExist()
        composeRule.onNodeWithText("Next").performClick()

        // Step 4: Reminders + Make a call option + Create Habit
        composeRule.onNodeWithText("Add Reminder").performClick()
        composeRule.onNodeWithText("Make a call").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Make a call").performClick()
        composeRule.onNodeWithText("Create Habit").performClick()

        assertNotNull(savedDraft)
        assertEquals("Hydrate", savedDraft?.name)
        assertEquals(1, savedDraft?.reminders?.size)
        assertTrue(savedDraft?.reminders?.first()?.callEnabled == true)
    }

    @Test
    fun `insights screen renders real habit data without crash`() {
        val habit = Habit(
            id = "h1",
            name = "Deep Work",
            createdAt = today.minusDays(2),
            startDate = today.minusDays(2),
            timezoneId = "UTC",
            createdTimestamp = 1L,
            updatedTimestamp = 1L
        )
        val schedule = HabitSchedule(id = "s1", habitId = "h1", frequencyType = FrequencyType.DAILY, effectiveFrom = today.minusDays(2))
        val bundle = HabitBundle(
            habit = habit,
            schedules = listOf(schedule),
            timeWindows = emptyList(),
            pausePeriods = emptyList(),
            occurrences = emptyList(),
            completions = listOf(
                HabitCompletion("c1", "h1", "occ1", now.toEpochMilli(), today, CompletionSource.WIDGET)
            ),
            streakBreaks = emptyList(),
            reminders = emptyList()
        )
        val eval = StreakEngine.evaluate(bundle, now, ZoneOffset.UTC)

        composeRule.setContent {
            KairoTheme(darkTheme = true, userReducedMotion = true) {
                InsightsScreen(
                    today = today,
                    evaluatedHabits = listOf(eval),
                    bundlesById = mapOf("h1" to bundle),
                    onOpenHabitDetails = {}
                )
            }
        }
        composeRule.onNodeWithText("Deep Work").assertIsDisplayed()
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Widget completions"))
        composeRule.onNodeWithText("Widget completions").assertIsDisplayed()
    }

    @Test
    fun `light theme adapts bright pastel swatches for readable contrast`() {
        val adaptedLime = KairoSwatchUtils.adaptForSurface(0xFFC7E86A, darkTheme = false)
        assertTrue(adaptedLime.luminance() < 0.35f)
        val darkLime = KairoSwatchUtils.adaptForSurface(0xFFC7E86A, darkTheme = true)
        assertTrue(darkLime.luminance() > 0.6f)
    }

    @Test
    fun `history screen renders calendar and streak breaks`() {
        val habit = Habit(
            id = "h1",
            name = "Deep Work",
            createdAt = today.minusDays(2),
            startDate = today.minusDays(2),
            timezoneId = "UTC",
            createdTimestamp = 1L,
            updatedTimestamp = 1L
        )
        val schedule = HabitSchedule(id = "s1", habitId = "h1", frequencyType = FrequencyType.DAILY, effectiveFrom = today.minusDays(2))
        val bundle = HabitBundle(
            habit = habit,
            schedules = listOf(schedule),
            timeWindows = emptyList(),
            pausePeriods = emptyList(),
            occurrences = emptyList(),
            completions = listOf(
                HabitCompletion("c1", "h1", "occ1", now.toEpochMilli(), today, CompletionSource.WIDGET)
            ),
            streakBreaks = emptyList(),
            reminders = emptyList()
        )
        val eval = StreakEngine.evaluate(bundle, now, ZoneOffset.UTC)

        composeRule.setContent {
            KairoTheme(darkTheme = true, userReducedMotion = true) {
                HistoryScreen(
                    today = today,
                    weekStartDay = DayOfWeek.MONDAY,
                    evaluatedHabits = listOf(eval),
                    bundlesById = mapOf("h1" to bundle),
                    allBreaks = eval.streakBreaks.map { habit to it },
                    auditEvents = emptyList(),
                    onPreviewRestore = { _, _ -> null },
                    onConfirmRestore = { _, _ -> },
                    onManualCompleteDate = { _, _ -> },
                    onUndoDate = { _, _ -> },
                    onExcuseDate = { _, _ -> },
                    onFeedbackMessage = {}
                )
            }
        }
        composeRule.onNodeWithText("Streak Breaks").performClick()
        composeRule.onNodeWithText("Deep Work \u00B7 Dec 21, 2026").assertIsDisplayed()
    }
}
