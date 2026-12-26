package app.kairo.core.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.kairo.KairoApplication
import app.kairo.core.model.HabitReminder
import app.kairo.core.model.HabitStatus
import app.kairo.core.model.OccurrenceStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalTime

class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val habitId = intent.getStringExtra(KairoNotificationHelper.EXTRA_HABIT_ID) ?: return
        val reminderId = intent.getStringExtra(KairoNotificationHelper.EXTRA_REMINDER_ID) ?: return
        val isCloseNudge = intent.getBooleanExtra(KairoAlarmScheduler.EXTRA_IS_CLOSE_NUDGE, false)
        val app = context.applicationContext as? KairoApplication ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val container = app.container
                val bundles = container.habitRepository.getAllBundles()
                val bundle = bundles.firstOrNull { it.habit.id == habitId }
                if (bundle != null && bundle.habit.status == HabitStatus.ACTIVE) {
                    val evaluated = container.habitRepository.getEvaluatedHabit(habitId)
                    if (evaluated != null) {
                        val status = evaluated.activeStatus
                        if (isCloseNudge) {
                            if (evaluated.canCompleteNow) {
                                val synthetic = HabitReminder(
                                    id = reminderId,
                                    habitId = habitId,
                                    reminderTime = LocalTime.now(),
                                    soundEnabled = true,
                                    vibrationEnabled = true,
                                    snoozeDurationMinutes = 10
                                )
                                KairoNotificationHelper.showReminderNotification(
                                    context = context,
                                    habit = bundle.habit,
                                    reminder = synthetic,
                                    occurrenceDate = evaluated.activeDate,
                                    currentStreak = evaluated.metrics.currentStreak,
                                    canCompleteNow = true,
                                    isWeeklyTarget = evaluated.metrics.isWeeklyTargetHabit,
                                    closesAtMillis = evaluated.activeWindowClosesAtMillis,
                                    closingMinutesLeft = bundle.habit.closeReminderMinutes.takeIf { it > 0 }
                                )
                            }
                        } else {
                            val reminder = bundle.reminders.firstOrNull { it.id == reminderId && it.enabled }
                            val shouldNotify = status == OccurrenceStatus.AVAILABLE || status == OccurrenceStatus.UPCOMING
                            if (reminder != null && shouldNotify) {
                                KairoNotificationHelper.showReminderNotification(
                                    context = context,
                                    habit = bundle.habit,
                                    reminder = reminder,
                                    occurrenceDate = evaluated.activeDate,
                                    currentStreak = evaluated.metrics.currentStreak,
                                    canCompleteNow = evaluated.canCompleteNow,
                                    isWeeklyTarget = evaluated.metrics.isWeeklyTargetHabit,
                                    closesAtMillis = evaluated.activeWindowClosesAtMillis
                                )
                            }
                        }
                    }
                }
                KairoAlarmScheduler.rescheduleAll(context, bundles, container.timeProvider)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
