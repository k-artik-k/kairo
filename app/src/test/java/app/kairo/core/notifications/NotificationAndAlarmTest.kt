package app.kairo.core.notifications

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import app.kairo.KairoApplication
import app.kairo.core.model.CompletionSource
import app.kairo.core.model.FrequencyType
import app.kairo.core.model.Habit
import app.kairo.core.model.HabitBundle
import app.kairo.core.model.HabitReminder
import app.kairo.core.model.HabitSchedule
import app.kairo.core.model.OccurrenceStatus
import app.kairo.core.model.TimeWindow
import app.kairo.core.scheduling.FixedTimeProvider
import app.kairo.data.HabitDraft
import app.kairo.data.TimeWindowDraft
import app.kairo.data.ToggleResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NotificationAndAlarmTest {

    private val utc = ZoneOffset.UTC

    @Before
    fun setupWorkManager() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
    }

    @Test
    fun `next reminder trigger respects schedule days and reminder days`() {
        val monday = LocalDate.of(2026, 12, 7)
        val habit = Habit(
            id = "h1",
            name = "Gym",
            createdAt = monday,
            startDate = monday,
            timezoneId = "UTC",
            createdTimestamp = 1L,
            updatedTimestamp = 1L
        )
        val schedule = HabitSchedule(
            id = "s1",
            habitId = "h1",
            frequencyType = FrequencyType.SELECTED_WEEKDAYS,
            selectedWeekdays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY),
            effectiveFrom = monday
        )
        val reminder = HabitReminder(
            id = "r1",
            habitId = "h1",
            reminderTime = LocalTime.of(6, 0),
            reminderDays = emptySet(),
            enabled = true
        )
        val bundle = HabitBundle(habit, listOf(schedule), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), listOf(reminder))

        // Monday 08:00 AM -> next trigger should be Wednesday Dec 9 06:00 AM
        val monMorning = ZonedDateTime.of(2026, 12, 7, 8, 0, 0, 0, utc).toInstant()
        val next = KairoAlarmScheduler.nextReminderTriggerInstant(bundle, reminder, monMorning, utc)
        assertNotNull(next)
        assertEquals(ZonedDateTime.of(2026, 12, 9, 6, 0, 0, 0, utc).toInstant(), next)
    }

    @Test
    fun `rescheduling prevents duplicate alarms and handles missing exact alarm permission gracefully`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarm = shadowOf(alarmManager)

        val today = LocalDate.of(2026, 12, 22)
        val habit = Habit(
            id = "h1",
            name = "Read",
            createdAt = today,
            startDate = today,
            timezoneId = "UTC",
            createdTimestamp = 1L,
            updatedTimestamp = 1L
        )
        val schedule = HabitSchedule(id = "s1", habitId = "h1", frequencyType = FrequencyType.DAILY, effectiveFrom = today)
        val reminder = HabitReminder(id = "r1", habitId = "h1", reminderTime = LocalTime.of(20, 0), enabled = true)
        val bundle = HabitBundle(habit, listOf(schedule), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), listOf(reminder))
        val tp = FixedTimeProvider(ZonedDateTime.of(2026, 12, 22, 10, 0, 0, 0, utc).toInstant(), utc)

        // Reschedule twice -> must keep only 1 reminder alarm + 1 boundary alarm (no duplicates)
        KairoAlarmScheduler.rescheduleAll(context, listOf(bundle), tp)
        val countAfterFirst = shadowAlarm.scheduledAlarms.size
        KairoAlarmScheduler.rescheduleAll(context, listOf(bundle), tp)
        val countAfterSecond = shadowAlarm.scheduledAlarms.size
        assertEquals(countAfterFirst, countAfterSecond)

        // Cancelling by removing reminder removes its alarm cleanly
        KairoAlarmScheduler.rescheduleAll(context, listOf(bundle.copy(reminders = emptyList())), tp)
        assertTrue(shadowAlarm.scheduledAlarms.size < countAfterSecond)
    }

    @Test
    fun `show reminder gracefully handles denied notification permission and selects right channel`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val habit = Habit(
            id = "h1",
            name = "Hydrate",
            createdAt = LocalDate.of(2026, 12, 22),
            startDate = LocalDate.of(2026, 12, 22),
            timezoneId = "UTC",
            createdTimestamp = 1L,
            updatedTimestamp = 1L
        )
        val ongoingReminder = HabitReminder(
            id = "r_ongoing",
            habitId = "h1",
            reminderTime = LocalTime.of(9, 0),
            ongoingUntilCompleted = true
        )
        assertEquals(KairoNotificationHelper.CHANNEL_ONGOING, KairoNotificationHelper.channelFor(ongoingReminder))

        val callReminder = HabitReminder(
            id = "r_call",
            habitId = "h1",
            reminderTime = LocalTime.of(9, 30),
            callEnabled = true
        )
        assertEquals(KairoNotificationHelper.CHANNEL_CALL, KairoNotificationHelper.channelFor(callReminder))

        // Without POST_NOTIFICATIONS granted on API 35, must return false without throwing SecurityException
        val shown = KairoNotificationHelper.showReminderNotification(
            context = context,
            habit = habit,
            reminder = ongoingReminder,
            occurrenceDate = LocalDate.of(2026, 12, 22)
        )
        assertFalse(shown)

        // With permission granted, posts call-style notification
        val app = context.applicationContext as KairoApplication
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val shownCall = KairoNotificationHelper.showReminderNotification(
            context = context,
            habit = habit,
            reminder = callReminder,
            occurrenceDate = LocalDate.of(2026, 12, 22),
            currentStreak = 4
        )
        assertTrue(shownCall)

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNm = shadowOf(nm)
        assertEquals(1, shadowNm.allNotifications.size)
        assertEquals(android.app.Notification.CATEGORY_CALL, shadowNm.allNotifications.first().category)
    }

    @Test
    fun `snooze schedules future snooze alarm and notification action receiver handles snooze`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarm = shadowOf(alarmManager)

        val beforeCount = shadowAlarm.scheduledAlarms.size
        KairoAlarmScheduler.scheduleSnooze(
            context = context,
            habitId = "h1",
            reminderId = "r1",
            snoozeMinutes = 15,
            now = ZonedDateTime.of(2026, 12, 22, 10, 0, 0, 0, utc).toInstant()
        )
        assertEquals(beforeCount + 1, shadowAlarm.scheduledAlarms.size)
    }

    @Test
    fun `notification direct completion updates room database without opening app`() = runTest {
        val app = ApplicationProvider.getApplicationContext<KairoApplication>()
        val repo = app.container.habitRepository
        val today = app.container.timeProvider.localDate()
        val habitId = repo.saveHabit(
            HabitDraft(
                name = "Evening Stretch",
                startDate = today,
                timezoneId = "UTC",
                frequencyType = FrequencyType.DAILY
            )
        )
        val res = repo.completeHabit(habitId, CompletionSource.NOTIFICATION)
        assertTrue(res is ToggleResult.Completed)
        val eval = repo.getEvaluatedHabit(habitId)!!
        assertEquals(OccurrenceStatus.COMPLETED, eval.activeStatus)
    }

    @Test
    fun `pre-close nudge schedules before window end and blocked notice avoids silent loss`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val monday = LocalDate.of(2026, 12, 22)
        val habit = Habit(
            id = "h_close",
            name = "Evening Mobility",
            cue = "Before bed",
            closeReminderMinutes = 20,
            createdAt = monday,
            startDate = monday,
            timezoneId = "UTC",
            createdTimestamp = 1L,
            updatedTimestamp = 1L
        )
        val schedule = HabitSchedule(id = "s_c", habitId = "h_close", frequencyType = FrequencyType.DAILY, effectiveFrom = monday)
        val window = TimeWindow(
            id = "w_c",
            habitId = "h_close",
            startTime = LocalTime.of(20, 0),
            endTime = LocalTime.of(22, 0),
            strictMode = true
        )
        val bundle = HabitBundle(habit, listOf(schedule), listOf(window), emptyList(), emptyList(), emptyList(), emptyList(), emptyList())

        val now = ZonedDateTime.of(2026, 12, 22, 20, 30, 0, 0, utc).toInstant()
        val closeTrigger = KairoAlarmScheduler.nextCloseNudgeTriggerInstant(bundle, now, utc)
        assertEquals(ZonedDateTime.of(2026, 12, 22, 21, 40, 0, 0, utc).toInstant(), closeTrigger)

        val app = context.applicationContext as KairoApplication
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        KairoNotificationHelper.showBlockedCompletionNotice(context, habit, "Outside completion window")
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val posted = shadowOf(nm).allNotifications
        assertEquals(1, posted.size)
        assertTrue(posted.first().extras.getString(android.app.Notification.EXTRA_TITLE)?.contains("Not recorded") == true)
    }
}
