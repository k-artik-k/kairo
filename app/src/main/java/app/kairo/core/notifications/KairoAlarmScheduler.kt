package app.kairo.core.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.AlarmManagerCompat
import androidx.core.content.edit
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import app.kairo.core.model.FrequencyType
import app.kairo.core.model.HabitBundle
import app.kairo.core.model.HabitReminder
import app.kairo.core.model.HabitStatus
import app.kairo.core.scheduling.ScheduleEvaluator
import app.kairo.core.scheduling.TimeProvider
import java.time.Instant
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

object KairoAlarmScheduler {

    private const val PREFS_NAME = "kairo_alarm_registry"
    private const val KEY_REMINDER_IDS = "scheduled_reminder_ids"
    private const val KEY_SNOOZE_KEYS = "scheduled_snooze_keys"
    private const val KEY_CLOSE_KEYS = "scheduled_close_keys"
    private const val BOUNDARY_REQUEST_CODE = 800001
    private const val RECONCILE_WORK_NAME = "kairo_periodic_reconcile"

    const val EXTRA_IS_SNOOZE = "extra_is_snooze"
    const val EXTRA_IS_CLOSE_NUDGE = "extra_is_close_nudge"

    private val schedulerLock = Any()

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return alarmManager.canScheduleExactAlarms()
    }

    fun nextReminderTriggerInstant(
        bundle: HabitBundle,
        reminder: HabitReminder,
        now: Instant,
        systemZone: java.time.ZoneId
    ): Instant? {
        if (!reminder.enabled || bundle.habit.status != HabitStatus.ACTIVE) return null
        val zone = bundle.habit.resolveZone(systemZone)
        val today = now.atZone(zone).toLocalDate()

        for (offset in 0L..21L) {
            val date = today.plusDays(offset)
            if (!ScheduleEvaluator.isDateWithinHabitRange(bundle.habit, date)) continue
            if (bundle.pausePeriods.any { it.contains(date) }) continue
            val schedule = ScheduleEvaluator.scheduleForDate(bundle.schedules, date) ?: continue

            val matchesDay = if (reminder.reminderDays.isNotEmpty()) {
                date.dayOfWeek in reminder.reminderDays
            } else {
                when (schedule.frequencyType) {
                    FrequencyType.WEEKLY_TARGET -> true
                    else -> ScheduleEvaluator.isScheduledDay(bundle.habit, schedule, date)
                }
            }
            if (!matchesDay) continue

            val candidate = ZonedDateTime.of(date, reminder.reminderTime, zone).toInstant()
            if (candidate.isAfter(now)) {
                return candidate
            }
        }
        return null
    }

    fun computeEarliestBoundaryInstant(
        bundles: List<HabitBundle>,
        now: Instant,
        systemZone: java.time.ZoneId
    ): Instant {
        val candidates = mutableListOf<Instant>()
        val today = now.atZone(systemZone).toLocalDate()
        candidates += ZonedDateTime.of(today.plusDays(1), LocalTime.MIDNIGHT, systemZone).toInstant()

        for (bundle in bundles) {
            if (bundle.habit.status != HabitStatus.ACTIVE) continue
            ScheduleEvaluator.nextBoundaryAfter(
                habit = bundle.habit,
                schedules = bundle.schedules,
                windows = bundle.timeWindows,
                now = now,
                systemZone = systemZone
            )?.let { candidates += it }
        }
        return candidates.filter { it.isAfter(now) }.minOrNull()
            ?: now.plusSeconds(3600)
    }

    fun rescheduleAll(
        context: Context,
        bundles: List<HabitBundle>,
        timeProvider: TimeProvider
    ) = synchronized(schedulerLock) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val previousIds = prefs.getStringSet(KEY_REMINDER_IDS, emptySet()).orEmpty()
        val previousCloseKeys = prefs.getStringSet(KEY_CLOSE_KEYS, emptySet()).orEmpty()

        for (oldId in previousIds) {
            cancelReminderAlarm(context, alarmManager, oldId)
        }
        for (oldKey in previousCloseKeys) {
            val intent = Intent(context, ReminderAlarmReceiver::class.java)
            val pi = PendingIntent.getBroadcast(
                context,
                closeNudgeRequestCode(oldKey),
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                alarmManager.cancel(pi)
                pi.cancel()
            }
        }

        val now = timeProvider.instant()
        val zone = timeProvider.zoneId()
        val activeIds = linkedSetOf<String>()
        val activeCloseKeys = linkedSetOf<String>()

        for (bundle in bundles) {
            if (bundle.habit.status != HabitStatus.ACTIVE) continue
            for (reminder in bundle.reminders) {
                if (!reminder.enabled) continue
                val triggerAt = nextReminderTriggerInstant(bundle, reminder, now, zone) ?: continue
                val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
                    putExtra(KairoNotificationHelper.EXTRA_HABIT_ID, bundle.habit.id)
                    putExtra(KairoNotificationHelper.EXTRA_REMINDER_ID, reminder.id)
                    putExtra(EXTRA_IS_SNOOZE, false)
                    putExtra(EXTRA_IS_CLOSE_NUDGE, false)
                }
                val pi = PendingIntent.getBroadcast(
                    context,
                    reminderRequestCode(reminder.id),
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                scheduleTrigger(context, alarmManager, triggerAt.toEpochMilli(), pi)
                activeIds += reminder.id
            }

            if (bundle.habit.closeReminderMinutes > 0 && bundle.timeWindows.any { it.enabled }) {
                val closeTrigger = nextCloseNudgeTriggerInstant(bundle, now, zone)
                if (closeTrigger != null) {
                    val closeKey = bundle.habit.id
                    val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
                        putExtra(KairoNotificationHelper.EXTRA_HABIT_ID, bundle.habit.id)
                        putExtra(KairoNotificationHelper.EXTRA_REMINDER_ID, "close_${bundle.habit.id}")
                        putExtra(EXTRA_IS_SNOOZE, false)
                        putExtra(EXTRA_IS_CLOSE_NUDGE, true)
                    }
                    val pi = PendingIntent.getBroadcast(
                        context,
                        closeNudgeRequestCode(closeKey),
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    scheduleTrigger(context, alarmManager, closeTrigger.toEpochMilli(), pi)
                    activeCloseKeys += closeKey
                }
            }
        }
        prefs.edit {
            putStringSet(KEY_REMINDER_IDS, activeIds)
            putStringSet(KEY_CLOSE_KEYS, activeCloseKeys)
        }

        // Coalesced boundary alarm (midnight + window starts/ends)
        val nextBoundary = computeEarliestBoundaryInstant(bundles, now, zone)
        val boundaryIntent = Intent(context, BoundaryAlarmReceiver::class.java)
        val boundaryPi = PendingIntent.getBroadcast(
            context,
            BOUNDARY_REQUEST_CODE,
            boundaryIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleTrigger(context, alarmManager, nextBoundary.toEpochMilli(), boundaryPi)

        // Deferrable periodic safety reconciliation via WorkManager
        val workRequest = PeriodicWorkRequestBuilder<BoundaryReconciliationWorker>(
            6, TimeUnit.HOURS
        ).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            RECONCILE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            workRequest
        )
    }

    fun scheduleSnooze(
        context: Context,
        habitId: String,
        reminderId: String,
        snoozeMinutes: Int,
        now: Instant
    ) = synchronized(schedulerLock) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerAt = now.plusSeconds(snoozeMinutes.coerceIn(1, 180) * 60L)
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            putExtra(KairoNotificationHelper.EXTRA_HABIT_ID, habitId)
            putExtra(KairoNotificationHelper.EXTRA_REMINDER_ID, reminderId)
            putExtra(EXTRA_IS_SNOOZE, true)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            snoozeRequestCode(habitId, reminderId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleTrigger(context, alarmManager, triggerAt.toEpochMilli(), pi)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getStringSet(KEY_SNOOZE_KEYS, emptySet()).orEmpty().toMutableSet()
        existing += "$habitId|$reminderId"
        prefs.edit { putStringSet(KEY_SNOOZE_KEYS, existing) }
    }

    fun cancelSnoozesForHabit(context: Context, habitId: String) = synchronized(schedulerLock) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getStringSet(KEY_SNOOZE_KEYS, emptySet()).orEmpty()
        val remaining = mutableSetOf<String>()
        for (entry in existing) {
            if (entry.startsWith("$habitId|")) {
                val reminderId = entry.substringAfter("|")
                val intent = Intent(context, ReminderAlarmReceiver::class.java)
                val pi = PendingIntent.getBroadcast(
                    context,
                    snoozeRequestCode(habitId, reminderId),
                    intent,
                    PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
                )
                if (pi != null) {
                    alarmManager.cancel(pi)
                    pi.cancel()
                }
            } else {
                remaining += entry
            }
        }
        prefs.edit { putStringSet(KEY_SNOOZE_KEYS, remaining) }
    }

    private fun cancelReminderAlarm(
        context: Context,
        alarmManager: AlarmManager,
        reminderId: String
    ) {
        val intent = Intent(context, ReminderAlarmReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            reminderRequestCode(reminderId),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    private fun scheduleTrigger(
        context: Context,
        alarmManager: AlarmManager,
        triggerAtMillis: Long,
        pendingIntent: PendingIntent
    ) {
        if (canScheduleExactAlarms(context)) {
            try {
                AlarmManagerCompat.setExactAndAllowWhileIdle(
                    alarmManager,
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
                return
            } catch (_: SecurityException) {
                // Fall back gracefully when system revokes exact alarm access
            }
        }
        AlarmManagerCompat.setAndAllowWhileIdle(
            alarmManager,
            AlarmManager.RTC_WAKEUP,
            triggerAtMillis,
            pendingIntent
        )
    }

    private fun reminderRequestCode(reminderId: String): Int {
        val h = reminderId.hashCode() and 0x3FFFFFFF
        return 100000 + (h % 500000)
    }

    fun nextCloseNudgeTriggerInstant(
        bundle: HabitBundle,
        now: Instant,
        systemZone: java.time.ZoneId
    ): Instant? {
        val leadMinutes = bundle.habit.closeReminderMinutes
        if (leadMinutes <= 0 || bundle.habit.status != HabitStatus.ACTIVE) return null
        val enabledWindows = bundle.timeWindows.filter { it.enabled }
        if (enabledWindows.isEmpty()) return null
        val zone = bundle.habit.resolveZone(systemZone)
        val today = now.atZone(zone).toLocalDate()
        val candidates = mutableListOf<Instant>()
        for (offset in 0L..7L) {
            val date = today.plusDays(offset)
            if (!ScheduleEvaluator.isDateWithinHabitRange(bundle.habit, date)) continue
            if (bundle.pausePeriods.any { it.contains(date) }) continue
            val schedule = ScheduleEvaluator.scheduleForDate(bundle.schedules, date) ?: continue
            if (!ScheduleEvaluator.isScheduledDay(bundle.habit, schedule, date)) continue
            val bounds = ScheduleEvaluator.computeOccurrenceBounds(date, enabledWindows, zone)
            for (wb in bounds.windowBounds) {
                val candidate = wb.end.minusSeconds(leadMinutes * 60L)
                if (candidate.isAfter(now) && !candidate.isBefore(wb.start)) {
                    candidates += candidate
                }
            }
        }
        return candidates.minOrNull()
    }

    private fun closeNudgeRequestCode(closeKey: String): Int {
        val h = closeKey.hashCode() and 0x1FFFFFFF
        return 810000 + (h % 180000)
    }

    private fun snoozeRequestCode(habitId: String, reminderId: String): Int {
        val h = ("$habitId:$reminderId").hashCode() and 0x3FFFFFFF
        return 600000 + (h % 190000)
    }
}
