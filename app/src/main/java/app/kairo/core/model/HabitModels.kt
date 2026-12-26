package app.kairo.core.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

enum class HabitStatus {
    ACTIVE,
    PAUSED,
    ARCHIVED
}

enum class TimezoneMode {
    FOLLOW_SYSTEM,
    FIXED
}

enum class FrequencyType {
    DAILY,
    SELECTED_WEEKDAYS,
    WEEKLY_TARGET,
    EVERY_X_DAYS,
    CUSTOM;

    fun displayLabel(): String = when (this) {
        DAILY -> "Daily"
        SELECTED_WEEKDAYS -> "Selected weekdays"
        WEEKLY_TARGET -> "Weekly target"
        EVERY_X_DAYS -> "Every X days"
        CUSTOM -> "Custom"
    }
}

enum class OccurrenceStatus {
    UPCOMING,
    AVAILABLE,
    COMPLETED,
    MISSED,
    RESTORED,
    EXCUSED,
    PAUSED
}

enum class CompletionSource {
    WIDGET,
    APPLICATION,
    NOTIFICATION,
    MANUAL_CORRECTION;

    fun displayLabel(): String = when (this) {
        WIDGET -> "Widget"
        APPLICATION -> "In app"
        NOTIFICATION -> "Notification"
        MANUAL_CORRECTION -> "Manual"
    }
}

enum class AuditEventType {
    HABIT_CREATED,
    HABIT_EDITED,
    HABIT_PAUSED,
    HABIT_RESUMED,
    COMPLETION_ADDED,
    COMPLETION_UNDONE,
    OCCURRENCE_MISSED,
    OCCURRENCE_RESTORED,
    OCCURRENCE_EXCUSED,
    SCHEDULE_CHANGED,
    MANUAL_CORRECTION,
    HABIT_ARCHIVED,
    HABIT_RESTORED_FROM_ARCHIVE,
    HABIT_DELETED,
    BACKUP_EXPORTED,
    BACKUP_IMPORTED
}

enum class WidgetThemePreset(
    val displayName: String,
    val backgroundColor: Long,
    val accentColor: Long,
    val textColor: Long
) {
    LIME("Lime", 0xFF181D19, 0xFFC7E86A, 0xFFF3F1E8),
    TANGERINE("Tangerine", 0xFF1E1916, 0xFFF19A75, 0xFFF6F1EA),
    FOREST("Forest", 0xFF12231A, 0xFF7BE09B, 0xFFEDF7EF),
    MONOCHROME("Monochrome", 0xFF141414, 0xFFF3F1E8, 0xFFF3F1E8),
    CORAL("Coral", 0xFF211618, 0xFFF47B89, 0xFFFCF3F4),
    CITRUS("Citrus", 0xFF1C1C12, 0xFFE9DA63, 0xFFF7F5E6),
    CUSTOM("Custom", 0xFF181D19, 0xFFC7E86A, 0xFFF3F1E8)
}

enum class WidgetShape(val displayName: String, val defaultRadiusDp: Int) {
    PILL("Pill", 28),
    ROUNDED_CARD("Soft Card", 20),
    SQUIRCLE("Squircle", 24),
    SHARP_EDITORIAL("Editorial", 8)
}

enum class WidgetMode(val displayName: String) {
    SINGLE_HABIT("Single Habit"),
    SMART_FOCUS("Auto Focus")
}

enum class CompletedAppearance(val displayName: String) {
    FILLED_ACCENT("Vibrant Fill"),
    CHECK_BADGE("Check Badge"),
    HIGHLIGHT_RING("Accent Ring")
}

enum class AppThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("Follow System")
}

object WeekdayMask {
    const val ALL_DAYS: Int = 0b1111111

    fun encode(days: Set<DayOfWeek>): Int {
        var mask = 0
        for (day in days) {
            mask = mask or (1 shl (day.value - 1))
        }
        return mask
    }

    fun decode(mask: Int): Set<DayOfWeek> {
        val result = linkedSetOf<DayOfWeek>()
        for (day in DayOfWeek.entries) {
            if ((mask and (1 shl (day.value - 1))) != 0) {
                result += day
            }
        }
        return result
    }
}

data class Habit(
    val id: String,
    val name: String,
    val description: String = "",
    val iconName: String = "dumbbell",
    val colorHex: Long = 0xFFC7E86A,
    val category: String = "General",
    val notes: String = "",
    val createdAt: LocalDate,
    val startDate: LocalDate,
    val endDate: LocalDate? = null,
    val status: HabitStatus = HabitStatus.ACTIVE,
    val sortOrder: Int = 0,
    val timezoneMode: TimezoneMode = TimezoneMode.FOLLOW_SYSTEM,
    val timezoneId: String = ZoneId.systemDefault().id,
    val createdTimestamp: Long,
    val updatedTimestamp: Long,
    val cue: String = "",
    val closeReminderMinutes: Int = 0
) {
    fun resolveZone(systemZone: ZoneId): ZoneId {
        return when (timezoneMode) {
            TimezoneMode.FOLLOW_SYSTEM -> systemZone
            TimezoneMode.FIXED -> runCatching { ZoneId.of(timezoneId) }.getOrDefault(systemZone)
        }
    }
}

data class HabitSchedule(
    val id: String,
    val habitId: String,
    val frequencyType: FrequencyType,
    val selectedWeekdays: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
    val secondWeekdays: Set<DayOfWeek> = emptySet(),
    val cycleWeeks: Int = 1,
    val weeklyTarget: Int = 3,
    val intervalDays: Int = 2,
    val dailyTargetCount: Int = 1,
    val weekStartDay: DayOfWeek = DayOfWeek.MONDAY,
    val effectiveFrom: LocalDate,
    val effectiveUntil: LocalDate? = null,
    val scheduleVersion: Int = 1
)

data class TimeWindow(
    val id: String,
    val habitId: String,
    val startTime: LocalTime,
    val endTime: LocalTime,
    val strictMode: Boolean = true,
    val enabled: Boolean = true,
    val sortOrder: Int = 0
) {
    val isOvernight: Boolean
        get() = !endTime.isAfter(startTime)
}

data class PausePeriod(
    val id: String,
    val habitId: String,
    val startDate: LocalDate,
    val endDate: LocalDate? = null,
    val reason: String = "",
    val createdAt: Long
) {
    fun contains(date: LocalDate): Boolean {
        if (date.isBefore(startDate)) return false
        return endDate == null || !date.isAfter(endDate)
    }
}

data class HabitOccurrence(
    val id: String,
    val habitId: String,
    val scheduleVersion: Int,
    val localDate: LocalDate,
    val occurrenceStart: Long,
    val occurrenceEnd: Long,
    val expectedCompletionCount: Int,
    val actualCompletionCount: Int,
    val status: OccurrenceStatus,
    val timezoneId: String,
    val wasOriginallyMissed: Boolean = false,
    val note: String = ""
)

data class HabitCompletion(
    val id: String,
    val habitId: String,
    val occurrenceId: String,
    val completedAt: Long,
    val localDate: LocalDate,
    val completionSource: CompletionSource,
    val restored: Boolean = false,
    val restoredAt: Long? = null,
    val note: String = "",
    val moodTag: String = ""
)

data class StreakBreak(
    val id: String,
    val habitId: String,
    val occurrenceId: String? = null,
    val periodKey: String,
    val periodDate: LocalDate,
    val breakTimestamp: Long,
    val reason: String,
    val targetCount: Int,
    val actualCount: Int,
    val restored: Boolean = false,
    val restoredAt: Long? = null
)

data class HabitReminder(
    val id: String,
    val habitId: String,
    val reminderTime: LocalTime,
    val reminderDays: Set<DayOfWeek> = emptySet(),
    val enabled: Boolean = true,
    val customTitle: String = "",
    val customMessage: String = "",
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val ongoingUntilCompleted: Boolean = false,
    val snoozeDurationMinutes: Int = 15,
    val callEnabled: Boolean = false
)

data class WidgetConfig(
    val id: String,
    val androidWidgetId: Int,
    val habitId: String?,
    val preset: WidgetThemePreset = WidgetThemePreset.LIME,
    val backgroundColor: Long = WidgetThemePreset.LIME.backgroundColor,
    val accentColor: Long = WidgetThemePreset.LIME.accentColor,
    val textColor: Long = WidgetThemePreset.LIME.textColor,
    val shape: WidgetShape = WidgetShape.ROUNDED_CARD,
    val cornerRadiusDp: Int = WidgetShape.ROUNDED_CARD.defaultRadiusDp,
    val showIcon: Boolean = true,
    val showStreak: Boolean = true,
    val showStatusLabel: Boolean = true,
    val compactMode: Boolean = false,
    val completedAppearance: CompletedAppearance = CompletedAppearance.FILLED_ACCENT,
    val customSettingsJson: String = "{}",
    val widgetMode: WidgetMode = WidgetMode.SINGLE_HABIT
)

data class AuditEvent(
    val id: String,
    val habitId: String?,
    val habitNameSnapshot: String,
    val eventType: AuditEventType,
    val details: String,
    val timestamp: Long,
    val localDate: LocalDate
)

data class HabitMetrics(
    val currentStreak: Int,
    val longestStreak: Int,
    val totalCompletions: Int,
    val totalMissed: Int,
    val totalRestored: Int,
    val successfulPeriods: Int,
    val completionPercentage: Float,
    val lastCompletionInstant: Long?,
    val lastStreakBreak: StreakBreak?,
    val currentWeekCompleted: Int,
    val currentWeekTarget: Int,
    val isWeeklyTargetHabit: Boolean,
    val consistency14d: Float = 0f
)

data class RestorationPreview(
    val targetDate: LocalDate,
    val canRestore: Boolean,
    val reasonIfBlocked: String? = null,
    val previousStreak: Int,
    val projectedStreak: Int,
    val previousLongestStreak: Int,
    val projectedLongestStreak: Int,
    val healedBreakCount: Int
)

data class HabitBundle(
    val habit: Habit,
    val schedules: List<HabitSchedule>,
    val timeWindows: List<TimeWindow>,
    val pausePeriods: List<PausePeriod>,
    val occurrences: List<HabitOccurrence>,
    val completions: List<HabitCompletion>,
    val streakBreaks: List<StreakBreak>,
    val reminders: List<HabitReminder>
)
