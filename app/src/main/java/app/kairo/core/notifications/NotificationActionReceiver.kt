package app.kairo.core.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.kairo.KairoApplication
import app.kairo.core.model.CompletionSource
import app.kairo.data.ToggleResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val habitId = intent.getStringExtra(KairoNotificationHelper.EXTRA_HABIT_ID) ?: return
        val app = context.applicationContext as? KairoApplication ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val container = app.container
                when (action) {
                    KairoNotificationHelper.ACTION_COMPLETE_HABIT -> {
                        val dateStr = intent.getStringExtra(KairoNotificationHelper.EXTRA_OCCURRENCE_DATE)
                        val targetDate = dateStr?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                        when (val res = container.habitRepository.completeHabit(
                            habitId = habitId,
                            source = CompletionSource.NOTIFICATION,
                            targetDate = targetDate
                        )) {
                            is ToggleResult.Completed -> {
                                KairoNotificationHelper.dismissHabitNotification(context, habitId)
                                KairoAlarmScheduler.cancelSnoozesForHabit(context, habitId)
                            }
                            is ToggleResult.Blocked -> {
                                val habit = container.habitRepository.getEvaluatedHabit(habitId)?.habit
                                if (habit != null) {
                                    KairoNotificationHelper.showBlockedCompletionNotice(context, habit, res.reason)
                                }
                            }
                            ToggleResult.NotFound, is ToggleResult.Undone -> {
                                KairoNotificationHelper.dismissHabitNotification(context, habitId)
                            }
                        }
                    }
                    KairoNotificationHelper.ACTION_SNOOZE_HABIT -> {
                        val reminderId = intent.getStringExtra(KairoNotificationHelper.EXTRA_REMINDER_ID) ?: "snooze"
                        val snoozeMins = intent.getIntExtra(KairoNotificationHelper.EXTRA_SNOOZE_MINUTES, 15)
                        KairoNotificationHelper.dismissHabitNotification(context, habitId)
                        KairoAlarmScheduler.scheduleSnooze(
                            context = context,
                            habitId = habitId,
                            reminderId = reminderId,
                            snoozeMinutes = snoozeMins,
                            now = container.timeProvider.instant()
                        )
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
