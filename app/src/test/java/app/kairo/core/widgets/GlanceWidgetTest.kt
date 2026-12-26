package app.kairo.core.widgets

import android.content.Context
import android.content.Intent
import androidx.glance.GlanceId
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.testing.unit.hasRunCallbackClickAction
import androidx.glance.appwidget.testing.unit.hasStartActivityClickAction
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasContentDescriptionEqualTo
import androidx.glance.testing.unit.hasText
import androidx.glance.testing.unit.hasTextEqualTo
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import app.kairo.KairoApplication
import app.kairo.MainActivity
import app.kairo.core.model.FrequencyType
import app.kairo.core.model.OccurrenceStatus
import app.kairo.core.model.WidgetConfig
import app.kairo.core.model.WidgetMode
import app.kairo.core.model.WidgetThemePreset
import app.kairo.data.HabitDraft
import app.kairo.data.TimeWindowDraft
import app.kairo.data.ToggleResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GlanceWidgetTest {

    @Before
    fun setupWorkManager() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
    }

    @Test
    fun `compact widget displays habit name streak and completion action`() = runGlanceAppWidgetUnitTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val state = WidgetRenderState(
            androidWidgetId = 101,
            config = WidgetStateMapper.defaultConfig(101, "h1").copy(preset = WidgetThemePreset.LIME),
            habitId = "h1",
            habitName = "Gym",
            habitIconName = "dumbbell",
            currentStreak = 7,
            status = OccurrenceStatus.AVAILABLE,
            canCompleteNow = true,
            canUndoNow = false,
            isConfigured = true,
            isHabitMissing = false
        )
        val toggleParams = actionParametersOf(
            KairoWidgetKeys.PARAM_HABIT_ID to "h1",
            KairoWidgetKeys.PARAM_WIDGET_ID to 101
        )
        val toggleAction = actionRunCallback<ToggleHabitCompletionAction>(toggleParams)
        val openAction = actionStartActivity(Intent(context, MainActivity::class.java))

        setAppWidgetSize(KairoWidgetKeys.COMPACT_SIZE)
        provideComposable {
            KairoGlanceWidgetContent(
                state = state,
                size = KairoWidgetKeys.COMPACT_SIZE,
                onPrimaryAction = toggleAction,
                onOpenHabitAction = openAction
            )
        }
        onNode(hasTextEqualTo("Gym")).assertExists()
        onNode(hasText("7d")).assertExists()
        onNode(hasContentDescriptionEqualTo("Complete Gym"))
            .assertExists()
            .assert(hasRunCallbackClickAction<ToggleHabitCompletionAction>(toggleParams))
    }

    @Test
    fun `large widget renders streak status and completion action without weekly progress`() = runGlanceAppWidgetUnitTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val state = WidgetRenderState(
            androidWidgetId = 104,
            config = WidgetStateMapper.defaultConfig(104, "h1").copy(preset = WidgetThemePreset.LIME),
            habitId = "h1",
            habitName = "Gym",
            habitIconName = "dumbbell",
            currentStreak = 7,
            status = OccurrenceStatus.AVAILABLE,
            canCompleteNow = true,
            canUndoNow = false,
            isConfigured = true,
            isHabitMissing = false
        )
        val toggleParams = actionParametersOf(
            KairoWidgetKeys.PARAM_HABIT_ID to "h1",
            KairoWidgetKeys.PARAM_WIDGET_ID to 104
        )
        val toggleAction = actionRunCallback<ToggleHabitCompletionAction>(toggleParams)
        val openAction = actionStartActivity(Intent(context, MainActivity::class.java))

        setAppWidgetSize(KairoWidgetKeys.LARGE_SIZE)
        provideComposable {
            KairoGlanceWidgetContent(
                state = state,
                size = KairoWidgetKeys.LARGE_SIZE,
                onPrimaryAction = toggleAction,
                onOpenHabitAction = openAction
            )
        }
        onNode(hasTextEqualTo("Gym")).assertExists()
        onNode(hasTextEqualTo("7")).assertExists()
        onNode(hasTextEqualTo("Ready")).assertExists()
        onNode(hasTextEqualTo("Complete")).assertExists()
    }

    @Test
    fun `completed widget exposes undo state and action`() = runGlanceAppWidgetUnitTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val state = WidgetRenderState(
            androidWidgetId = 102,
            config = WidgetStateMapper.defaultConfig(102, "h1"),
            habitId = "h1",
            habitName = "Meditation",
            habitIconName = "lotus",
            currentStreak = 12,
            status = OccurrenceStatus.COMPLETED,
            canCompleteNow = false,
            canUndoNow = true,
            isConfigured = true,
            isHabitMissing = false
        )
        val toggleAction = actionRunCallback<ToggleHabitCompletionAction>()
        val openAction = actionStartActivity(Intent(context, MainActivity::class.java))

        setAppWidgetSize(KairoWidgetKeys.MEDIUM_SIZE)
        provideComposable {
            KairoGlanceWidgetContent(
                state = state,
                size = KairoWidgetKeys.MEDIUM_SIZE,
                onPrimaryAction = toggleAction,
                onOpenHabitAction = openAction
            )
        }
        onNode(hasTextEqualTo("Meditation")).assertExists()
        onNode(hasTextEqualTo("Done")).assertExists()
        onNode(hasTextEqualTo("12 day streak")).assertExists()
        onNode(hasContentDescriptionEqualTo("Completed, tap to undo")).assertExists()
    }

    @Test
    fun `unconfigured widget prompts setup via config activity`() = runGlanceAppWidgetUnitTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val state = WidgetStateMapper.map(103, null, null)
        val configIntent = Intent(context, WidgetConfigActivity::class.java)
        val configAction = actionStartActivity(configIntent)

        setAppWidgetSize(KairoWidgetKeys.SMALL_SIZE)
        provideComposable {
            KairoGlanceWidgetContent(
                state = state,
                size = KairoWidgetKeys.SMALL_SIZE,
                onPrimaryAction = configAction,
                onOpenHabitAction = configAction
            )
        }
        onNode(hasTextEqualTo("Tap to setup")).assertExists()
        onNode(hasContentDescriptionEqualTo("Set up widget"))
            .assertExists()
            .assert(hasStartActivityClickAction(configIntent))
    }

    @Test
    fun `multiple widgets observe reactive live state across complete and undo callbacks`() = runTest {
        val app = ApplicationProvider.getApplicationContext<KairoApplication>()
        val repo = app.container.habitRepository
        val today = app.container.timeProvider.localDate()

        val habitId = repo.saveHabit(
            HabitDraft(
                name = "Hydrate",
                startDate = today,
                timezoneId = "UTC",
                frequencyType = FrequencyType.DAILY
            )
        )

        val widgetId1 = 501
        val widgetId2 = 502

        val w1 = WidgetConfig(
            id = "w1",
            androidWidgetId = widgetId1,
            habitId = habitId,
            preset = WidgetThemePreset.LIME,
            backgroundColor = WidgetThemePreset.LIME.backgroundColor,
            accentColor = WidgetThemePreset.LIME.accentColor
        )
        val w2 = WidgetConfig(
            id = "w2",
            androidWidgetId = widgetId2,
            habitId = habitId,
            preset = WidgetThemePreset.CORAL,
            backgroundColor = WidgetThemePreset.CORAL.backgroundColor,
            accentColor = WidgetThemePreset.CORAL.accentColor
        )
        repo.saveWidgetConfig(w1)
        repo.saveWidgetConfig(w2)

        val initialRender1 = repo.observeWidgetRenderState(widgetId1).first()
        assertEquals(OccurrenceStatus.AVAILABLE, initialRender1.status)
        assertFalse(initialRender1.isDone)
        assertTrue(initialRender1.canCompleteNow)

        val testGlanceId = object : GlanceId {}
        val params1 = actionParametersOf(
            KairoWidgetKeys.PARAM_HABIT_ID to habitId,
            KairoWidgetKeys.PARAM_WIDGET_ID to widgetId1
        )
        ToggleHabitCompletionAction().onAction(app, testGlanceId, params1)

        val completedRender1 = repo.observeWidgetRenderState(widgetId1).first()
        val completedRender2 = repo.observeWidgetRenderState(widgetId2).first()
        assertEquals(OccurrenceStatus.COMPLETED, completedRender1.status)
        assertTrue(completedRender1.isDone)
        assertTrue(completedRender1.canUndoNow)
        assertEquals(1, completedRender1.currentStreak)
        assertEquals(OccurrenceStatus.COMPLETED, completedRender2.status)
        assertEquals(WidgetThemePreset.LIME, completedRender1.config.preset)
        assertEquals(WidgetThemePreset.CORAL, completedRender2.config.preset)

        // Second tap from second widget undoes the completion
        val params2 = actionParametersOf(
            KairoWidgetKeys.PARAM_HABIT_ID to habitId,
            KairoWidgetKeys.PARAM_WIDGET_ID to widgetId2
        )
        ToggleHabitCompletionAction().onAction(app, testGlanceId, params2)

        val undoneRender1 = repo.observeWidgetRenderState(widgetId1).first()
        assertEquals(OccurrenceStatus.AVAILABLE, undoneRender1.status)
        assertFalse(undoneRender1.isDone)
        assertTrue(undoneRender1.canCompleteNow)
        assertEquals(0, undoneRender1.currentStreak)

        // Direct toggle API matches expected ToggleResult transitions
        assertTrue(repo.toggleCompletionFromWidget(habitId) is ToggleResult.Completed)
        assertTrue(repo.toggleCompletionFromWidget(habitId) is ToggleResult.Undone)

        // Deleting one widget preserves habit and remaining widget
        repo.deleteWidgetConfigs(intArrayOf(widgetId1))
        assertNull(repo.getWidgetConfig(widgetId1))
        assertNotNull(repo.getWidgetConfig(widgetId2))
        assertNotNull(repo.getEvaluatedHabit(habitId))
    }

    @Test
    fun `smart focus widget prioritizes urgent strict window and rotates on completion`() = runTest {
        val app = ApplicationProvider.getApplicationContext<KairoApplication>()
        val repo = app.container.habitRepository
        val now = app.container.timeProvider.instant()
        val zone = app.container.timeProvider.zoneId()
        val localNow = now.atZone(zone)
        val today = localNow.toLocalDate()
        val currentTime = localNow.toLocalTime()

        val anytimeId = repo.saveHabit(
            HabitDraft(
                name = "Read Anytime",
                startDate = today,
                timezoneId = zone.id,
                frequencyType = FrequencyType.DAILY
            )
        )
        val urgentId = repo.saveHabit(
            HabitDraft(
                name = "Urgent Stretch",
                startDate = today,
                timezoneId = zone.id,
                frequencyType = FrequencyType.DAILY,
                timeWindows = listOf(
                    TimeWindowDraft(
                        startTime = currentTime.minusMinutes(10),
                        endTime = currentTime.plusMinutes(25),
                        strictMode = true
                    )
                )
            )
        )

        val smartWidget = WidgetConfig(
            id = "w_smart",
            androidWidgetId = 707,
            habitId = null,
            widgetMode = WidgetMode.SMART_FOCUS
        )
        repo.saveWidgetConfig(smartWidget)

        // Strict closing-soon window must win spotlight first
        val firstState = repo.observeWidgetRenderState(707).first()
        assertTrue(firstState.isSmartFocus)
        assertEquals(urgentId, firstState.habitId)

        // Completing the urgent habit rotates Smart Focus automatically to the next open habit
        repo.toggleCompletionFromWidget(urgentId)
        val rotatedState = repo.observeWidgetRenderState(707).first()
        assertEquals(anytimeId, rotatedState.habitId)
    }

    @Test
    fun `weekly target widget exposes week streak unit w instead of d`() = runGlanceAppWidgetUnitTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val state = WidgetRenderState(
            androidWidgetId = 109,
            config = WidgetStateMapper.defaultConfig(109, "h_w"),
            habitId = "h_w",
            habitName = "Yoga",
            habitIconName = "lotus",
            currentStreak = 3,
            isWeeklyTarget = true,
            status = OccurrenceStatus.COMPLETED,
            canCompleteNow = false,
            canUndoNow = true,
            isConfigured = true,
            isHabitMissing = false
        )
        val toggleAction = actionRunCallback<ToggleHabitCompletionAction>()
        val openAction = actionStartActivity(Intent(context, MainActivity::class.java))

        setAppWidgetSize(KairoWidgetKeys.MEDIUM_SIZE)
        provideComposable {
            KairoGlanceWidgetContent(
                state = state,
                size = KairoWidgetKeys.MEDIUM_SIZE,
                onPrimaryAction = toggleAction,
                onOpenHabitAction = openAction
            )
        }
        onNode(hasTextEqualTo("3 wk streak")).assertExists()
    }
}
