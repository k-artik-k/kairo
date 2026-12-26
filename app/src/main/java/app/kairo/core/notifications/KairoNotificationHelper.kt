package app.kairo.core.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import app.kairo.MainActivity
import app.kairo.R
import app.kairo.core.model.Habit
import app.kairo.core.model.HabitReminder
import java.time.LocalDate

object KairoNotificationHelper {

    const val CHANNEL_SOUND_VIB = "kairo_rem_sound_vib"
    const val CHANNEL_SOUND_ONLY = "kairo_rem_sound_only"
    const val CHANNEL_VIB_ONLY = "kairo_rem_vib_only"
    const val CHANNEL_SILENT = "kairo_rem_silent"
    const val CHANNEL_ONGOING = "kairo_rem_ongoing"
    const val CHANNEL_CALL = "kairo_rem_call"

    const val ACTION_COMPLETE_HABIT = "app.kairo.action.COMPLETE_HABIT"
    const val ACTION_SNOOZE_HABIT = "app.kairo.action.SNOOZE_HABIT"

    const val EXTRA_HABIT_ID = "extra_habit_id"
    const val EXTRA_REMINDER_ID = "extra_reminder_id"
    const val EXTRA_OCCURRENCE_DATE = "extra_occurrence_date"
    const val EXTRA_SNOOZE_MINUTES = "extra_snooze_minutes"
    const val EXTRA_NOTIFICATION_ID = "extra_notification_id"

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val defaultSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val channels = listOf(
            NotificationChannel(
                CHANNEL_SOUND_VIB,
                "Habit Reminders (Sound & Vibration)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                setSound(defaultSound, audioAttrs)
                enableVibration(true)
            },
            NotificationChannel(
                CHANNEL_SOUND_ONLY,
                "Habit Reminders (Sound Only)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                setSound(defaultSound, audioAttrs)
                enableVibration(false)
            },
            NotificationChannel(
                CHANNEL_VIB_ONLY,
                "Habit Reminders (Vibration Only)",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                setSound(null, null)
                enableVibration(true)
            },
            NotificationChannel(
                CHANNEL_SILENT,
                "Habit Reminders (Silent)",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setSound(null, null)
                enableVibration(false)
            },
            NotificationChannel(
                CHANNEL_ONGOING,
                "Ongoing Habit Reminders",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setSound(null, null)
                enableVibration(false)
            },
            NotificationChannel(
                CHANNEL_CALL,
                "Habit Call Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                // Call activity plays looping ringtone when full-screen is permitted; fallback alert remains loud
                setSound(defaultSound, audioAttrs)
                enableVibration(true)
            }
        )
        manager.createNotificationChannels(channels)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun canUseFullScreenCalls(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return manager.canUseFullScreenIntent()
    }

    fun notificationIdForHabit(habitId: String): Int {
        val raw = habitId.hashCode() and 0x7FFFFFFF
        return if (raw == 0) 1001 else raw
    }

    fun channelFor(reminder: HabitReminder): String = when {
        reminder.callEnabled -> CHANNEL_CALL
        reminder.ongoingUntilCompleted -> CHANNEL_ONGOING
        reminder.soundEnabled && reminder.vibrationEnabled -> CHANNEL_SOUND_VIB
        reminder.soundEnabled -> CHANNEL_SOUND_ONLY
        reminder.vibrationEnabled -> CHANNEL_VIB_ONLY
        else -> CHANNEL_SILENT
    }

    fun showReminderNotification(
        context: Context,
        habit: Habit,
        reminder: HabitReminder,
        occurrenceDate: LocalDate,
        currentStreak: Int = 0,
        canCompleteNow: Boolean = true,
        isWeeklyTarget: Boolean = false,
        closesAtMillis: Long? = null,
        closingMinutesLeft: Int? = null
    ): Boolean {
        ensureChannels(context)
        if (!hasNotificationPermission(context)) return false

        val notificationId = notificationIdForHabit(habit.id)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_HABIT_ID, habit.id)
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val completeIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = ACTION_COMPLETE_HABIT
            putExtra(EXTRA_HABIT_ID, habit.id)
            putExtra(EXTRA_OCCURRENCE_DATE, occurrenceDate.toString())
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
        val completePendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId * 31 + 1,
            completeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = ACTION_SNOOZE_HABIT
            putExtra(EXTRA_HABIT_ID, habit.id)
            putExtra(EXTRA_REMINDER_ID, reminder.id)
            putExtra(EXTRA_SNOOZE_MINUTES, reminder.snoozeDurationMinutes)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
        val snoozePendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId * 31 + 2,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cueLine = habit.cue.ifBlank { habit.description }
        val title = reminder.customTitle.ifBlank { habit.name }
        val message = when {
            closingMinutesLeft != null -> "Window closes in ${closingMinutesLeft}m"
            reminder.customMessage.isNotBlank() -> reminder.customMessage
            !canCompleteNow -> "Window opens soon"
            cueLine.isNotBlank() -> cueLine
            else -> "Open window active"
        }

        if (reminder.callEnabled) {
            val callIntent = Intent(context, HabitCallActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_HABIT_ID, habit.id)
                putExtra(EXTRA_REMINDER_ID, reminder.id)
                putExtra(EXTRA_OCCURRENCE_DATE, occurrenceDate.toString())
                putExtra(EXTRA_SNOOZE_MINUTES, reminder.snoozeDurationMinutes)
                putExtra(HabitCallActivity.EXTRA_HABIT_NAME, title)
                putExtra(HabitCallActivity.EXTRA_HABIT_ICON, habit.iconName)
                putExtra(HabitCallActivity.EXTRA_HABIT_COLOR, habit.colorHex)
                putExtra(HabitCallActivity.EXTRA_STREAK, currentStreak)
                putExtra(HabitCallActivity.EXTRA_SOUND_ON, reminder.soundEnabled)
                putExtra(HabitCallActivity.EXTRA_VIBRATION_ON, reminder.vibrationEnabled)
                putExtra(HabitCallActivity.EXTRA_HABIT_CUE, message)
                putExtra(HabitCallActivity.EXTRA_CLOSES_AT_MILLIS, closesAtMillis ?: -1L)
                putExtra(HabitCallActivity.EXTRA_IS_WEEKLY_TARGET, isWeeklyTarget)
                putExtra(HabitCallActivity.EXTRA_CAN_COMPLETE_NOW, canCompleteNow)
            }
            val callPendingIntent = PendingIntent.getActivity(
                context,
                notificationId * 31 + 3,
                callIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val caller = Person.Builder().setName(title).build()
            val answerAction = if (canCompleteNow) completePendingIntent else openPendingIntent
            val callBuilder = NotificationCompat.Builder(context, CHANNEL_CALL)
                .setSmallIcon(R.drawable.ic_stat_kairo)
                .setContentTitle(title)
                .setContentText(message)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setFullScreenIntent(callPendingIntent, true)
                .setContentIntent(callPendingIntent)
                .setOngoing(true)
                .setAutoCancel(false)
                .setStyle(
                    NotificationCompat.CallStyle.forIncomingCall(
                        caller,
                        snoozePendingIntent,
                        answerAction
                    )
                )

            return try {
                NotificationManagerCompat.from(context).notify(notificationId, callBuilder.build())
                true
            } catch (_: SecurityException) {
                false
            }
        }

        val builder = NotificationCompat.Builder(context, channelFor(reminder))
            .setSmallIcon(R.drawable.ic_stat_kairo)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(openPendingIntent)
            .setOngoing(reminder.ongoingUntilCompleted)
            .setAutoCancel(!reminder.ongoingUntilCompleted)
            .setOnlyAlertOnce(reminder.ongoingUntilCompleted)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(
                if (reminder.soundEnabled) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT
            )
            .apply {
                if (canCompleteNow) {
                    addAction(0, "Done", completePendingIntent)
                }
            }
            .addAction(0, "Snooze ${reminder.snoozeDurationMinutes}m", snoozePendingIntent)
            .addAction(0, "Open", openPendingIntent)

        return try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun showBlockedCompletionNotice(
        context: Context,
        habit: Habit,
        reason: String
    ) {
        ensureChannels(context)
        if (!hasNotificationPermission(context)) return
        val notificationId = notificationIdForHabit(habit.id)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_HABIT_ID, habit.id)
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_SOUND_VIB)
            .setSmallIcon(R.drawable.ic_stat_kairo)
            .setContentTitle("${habit.name}: Not recorded")
            .setContentText(reason)
            .setContentIntent(openPendingIntent)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "Open", openPendingIntent)

        try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        } catch (_: SecurityException) {
            // Permission revoked mid-flight; ignore safely
        }
    }

    fun launchTestCall(
        context: Context,
        habitName: String,
        habitIcon: String,
        habitColor: Long,
        cue: String,
        snoozeMinutes: Int,
        soundOn: Boolean,
        vibrationOn: Boolean
    ) {
        val intent = Intent(context, HabitCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_HABIT_ID, "__preview__")
            putExtra(HabitCallActivity.EXTRA_IS_PREVIEW, true)
            putExtra(HabitCallActivity.EXTRA_HABIT_NAME, habitName.ifBlank { "Morning Habit" })
            putExtra(HabitCallActivity.EXTRA_HABIT_ICON, habitIcon)
            putExtra(HabitCallActivity.EXTRA_HABIT_COLOR, habitColor)
            putExtra(HabitCallActivity.EXTRA_HABIT_CUE, cue.ifBlank { "Sample habit call" })
            putExtra(HabitCallActivity.EXTRA_STREAK, 5)
            putExtra(EXTRA_SNOOZE_MINUTES, snoozeMinutes)
            putExtra(HabitCallActivity.EXTRA_SOUND_ON, soundOn)
            putExtra(HabitCallActivity.EXTRA_VIBRATION_ON, vibrationOn)
            putExtra(HabitCallActivity.EXTRA_CAN_COMPLETE_NOW, true)
        }
        context.startActivity(intent)
    }

    fun dismissHabitNotification(context: Context, habitId: String) {
        NotificationManagerCompat.from(context).cancel(notificationIdForHabit(habitId))
    }
}
