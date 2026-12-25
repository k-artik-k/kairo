package app.kairo.core.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.kairo.KairoApplication
import app.kairo.core.model.HabitStatus
import app.kairo.core.model.OccurrenceStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val habitId = intent.getStringExtra(KairoNotificationHelper.EXTRA_HABIT_ID) ?: return
        val reminderId = intent.getStringExtra(KairoNotificationHelper.EXTRA_REMINDER_ID) ?: return
        val app = context.applicationContext as? KairoApplication ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val container = app.container
                val bundles = container.habitRepository.getAllBundles()
                val bundle = bundles.firstOrNull { it.habit.id == habitId }
                if (bundle != null && bundle.habit.status == HabitStatus.ACTIVE) {
                    val reminder = bundle.reminders.firstOrNull { it.id == reminderId && it.enabled }
                    val evaluated = container.habitRepository.getEvaluatedHabit(habitId)
                    if (reminder != null && evaluated != null) {
                        val status = evaluated.activeStatus
                        val shouldNotify = status == OccurrenceStatus.AVAILABLE || status == OccurrenceStatus.UPCOMING
                        if (shouldNotify) {
                            KairoNotificationHelper.showReminderNotification(
                                context = context,
                                habit = bundle.habit,
                                reminder = reminder,
                                occurrenceDate = evaluated.activeDate,
                                currentStreak = evaluated.metrics.currentStreak
                            )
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
