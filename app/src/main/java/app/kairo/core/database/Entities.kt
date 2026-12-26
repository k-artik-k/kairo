package app.kairo.core.database

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import app.kairo.core.model.AuditEventType
import app.kairo.core.model.CompletedAppearance
import app.kairo.core.model.CompletionSource
import app.kairo.core.model.FrequencyType
import app.kairo.core.model.HabitStatus
import app.kairo.core.model.OccurrenceStatus
import app.kairo.core.model.TimezoneMode
import app.kairo.core.model.WidgetMode
import app.kairo.core.model.WidgetShape
import app.kairo.core.model.WidgetThemePreset
import java.time.LocalDate
import java.time.LocalTime

@Entity(
    tableName = "habits",
    indices = [
        Index(value = ["status", "sortOrder"])
    ]
)
data class HabitEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val iconName: String,
    val colorHex: Long,
    val category: String,
    val notes: String,
    val createdAt: LocalDate,
    val startDate: LocalDate,
    val endDate: LocalDate?,
    val status: HabitStatus,
    val sortOrder: Int,
    val timezoneMode: TimezoneMode,
    val timezoneId: String,
    val createdTimestamp: Long,
    val updatedTimestamp: Long,
    val cue: String = "",
    val closeReminderMinutes: Int = 0
)

@Entity(
    tableName = "schedules",
    foreignKeys = [
        ForeignKey(
            entity = HabitEntity::class,
            parentColumns = ["id"],
            childColumns = ["habitId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["habitId", "scheduleVersion"], unique = true),
        Index(value = ["habitId", "effectiveFrom"])
    ]
)
data class ScheduleEntity(
    @PrimaryKey val id: String,
    val habitId: String,
    val frequencyType: FrequencyType,
    val selectedWeekdaysMask: Int,
    val secondWeekdaysMask: Int,
    val cycleWeeks: Int,
    val weeklyTarget: Int,
    val intervalDays: Int,
    val dailyTargetCount: Int,
    val weekStartDay: Int,
    val effectiveFrom: LocalDate,
    val effectiveUntil: LocalDate?,
    val scheduleVersion: Int
)

@Entity(
    tableName = "time_windows",
    foreignKeys = [
        ForeignKey(
            entity = HabitEntity::class,
            parentColumns = ["id"],
            childColumns = ["habitId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["habitId", "sortOrder"])]
)
data class TimeWindowEntity(
    @PrimaryKey val id: String,
    val habitId: String,
    val startTime: LocalTime,
    val endTime: LocalTime,
    val strictMode: Boolean,
    val enabled: Boolean,
    val sortOrder: Int
)

@Entity(
    tableName = "pause_periods",
    foreignKeys = [
        ForeignKey(
            entity = HabitEntity::class,
            parentColumns = ["id"],
            childColumns = ["habitId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["habitId", "startDate"])]
)
data class PausePeriodEntity(
    @PrimaryKey val id: String,
    val habitId: String,
    val startDate: LocalDate,
    val endDate: LocalDate?,
    val reason: String,
    val createdAt: Long
)

@Entity(
    tableName = "occurrences",
    foreignKeys = [
        ForeignKey(
            entity = HabitEntity::class,
            parentColumns = ["id"],
            childColumns = ["habitId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["habitId", "localDate"], unique = true),
        Index(value = ["localDate"])
    ]
)
data class OccurrenceEntity(
    @PrimaryKey val id: String,
    val habitId: String,
    val scheduleVersion: Int,
    val localDate: LocalDate,
    val occurrenceStart: Long,
    val occurrenceEnd: Long,
    val expectedCompletionCount: Int,
    val actualCompletionCount: Int,
    val status: OccurrenceStatus,
    val timezoneId: String,
    val wasOriginallyMissed: Boolean,
    val note: String
)

@Entity(
    tableName = "completions",
    foreignKeys = [
        ForeignKey(
            entity = HabitEntity::class,
            parentColumns = ["id"],
            childColumns = ["habitId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = OccurrenceEntity::class,
            parentColumns = ["id"],
            childColumns = ["occurrenceId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["habitId", "localDate"]),
        Index(value = ["occurrenceId"])
    ]
)
data class CompletionEntity(
    @PrimaryKey val id: String,
    val habitId: String,
    val occurrenceId: String,
    val completedAt: Long,
    val localDate: LocalDate,
    val completionSource: CompletionSource,
    val restored: Boolean,
    val restoredAt: Long?,
    val note: String = "",
    val moodTag: String = ""
)

@Entity(
    tableName = "streak_breaks",
    foreignKeys = [
        ForeignKey(
            entity = HabitEntity::class,
            parentColumns = ["id"],
            childColumns = ["habitId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["habitId", "periodKey"], unique = true),
        Index(value = ["periodDate"])
    ]
)
data class StreakBreakEntity(
    @PrimaryKey val id: String,
    val habitId: String,
    val occurrenceId: String?,
    val periodKey: String,
    val periodDate: LocalDate,
    val breakTimestamp: Long,
    val reason: String,
    val targetCount: Int,
    val actualCount: Int,
    val restored: Boolean,
    val restoredAt: Long?
)

@Entity(
    tableName = "reminders",
    foreignKeys = [
        ForeignKey(
            entity = HabitEntity::class,
            parentColumns = ["id"],
            childColumns = ["habitId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["habitId"])]
)
data class ReminderEntity(
    @PrimaryKey val id: String,
    val habitId: String,
    val reminderTime: LocalTime,
    val reminderDaysMask: Int,
    val enabled: Boolean,
    val customTitle: String,
    val customMessage: String,
    val soundEnabled: Boolean,
    val vibrationEnabled: Boolean,
    val ongoingUntilCompleted: Boolean,
    val snoozeDurationMinutes: Int,
    val callEnabled: Boolean = false
)

@Entity(
    tableName = "widget_configs",
    foreignKeys = [
        ForeignKey(
            entity = HabitEntity::class,
            parentColumns = ["id"],
            childColumns = ["habitId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["androidWidgetId"], unique = true),
        Index(value = ["habitId"])
    ]
)
data class WidgetConfigEntity(
    @PrimaryKey val id: String,
    val androidWidgetId: Int,
    val habitId: String?,
    val preset: WidgetThemePreset,
    val backgroundColor: Long,
    val accentColor: Long,
    val textColor: Long,
    val shape: WidgetShape,
    val cornerRadiusDp: Int,
    val showIcon: Boolean,
    val showStreak: Boolean,
    val showStatusLabel: Boolean,
    val compactMode: Boolean,
    val completedAppearance: CompletedAppearance,
    val customSettingsJson: String,
    val widgetMode: WidgetMode = WidgetMode.SINGLE_HABIT
)

@Entity(
    tableName = "audit_events",
    indices = [
        Index(value = ["habitId", "timestamp"]),
        Index(value = ["timestamp"])
    ]
)
data class AuditEventEntity(
    @PrimaryKey val id: String,
    val habitId: String?,
    val habitNameSnapshot: String,
    val eventType: AuditEventType,
    val details: String,
    val timestamp: Long,
    val localDate: LocalDate
)

data class HabitBundleRelation(
    @Embedded val habit: HabitEntity,
    @Relation(parentColumn = "id", entityColumn = "habitId")
    val schedules: List<ScheduleEntity>,
    @Relation(parentColumn = "id", entityColumn = "habitId")
    val timeWindows: List<TimeWindowEntity>,
    @Relation(parentColumn = "id", entityColumn = "habitId")
    val pausePeriods: List<PausePeriodEntity>,
    @Relation(parentColumn = "id", entityColumn = "habitId")
    val occurrences: List<OccurrenceEntity>,
    @Relation(parentColumn = "id", entityColumn = "habitId")
    val completions: List<CompletionEntity>,
    @Relation(parentColumn = "id", entityColumn = "habitId")
    val streakBreaks: List<StreakBreakEntity>,
    @Relation(parentColumn = "id", entityColumn = "habitId")
    val reminders: List<ReminderEntity>
)
