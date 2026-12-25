package app.kairo.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
interface KairoDao {

    @Transaction
    @Query("SELECT * FROM habits ORDER BY sortOrder ASC, createdTimestamp ASC")
    fun observeAllHabitBundles(): Flow<List<HabitBundleRelation>>

    @Transaction
    @Query("SELECT * FROM habits ORDER BY sortOrder ASC, createdTimestamp ASC")
    suspend fun getAllHabitBundles(): List<HabitBundleRelation>

    @Transaction
    @Query("SELECT * FROM habits WHERE id = :habitId LIMIT 1")
    fun observeHabitBundle(habitId: String): Flow<HabitBundleRelation?>

    @Transaction
    @Query("SELECT * FROM habits WHERE id = :habitId LIMIT 1")
    suspend fun getHabitBundle(habitId: String): HabitBundleRelation?

    @Query("SELECT * FROM habits ORDER BY sortOrder ASC, createdTimestamp ASC")
    suspend fun getAllHabits(): List<HabitEntity>

    @Query("SELECT * FROM habits WHERE id = :habitId LIMIT 1")
    suspend fun getHabit(habitId: String): HabitEntity?

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM habits")
    suspend fun getNextSortOrder(): Int

    @Upsert
    suspend fun upsertHabit(habit: HabitEntity)

    @Update
    suspend fun updateHabits(habits: List<HabitEntity>)

    @Query("DELETE FROM habits WHERE id = :habitId")
    suspend fun deleteHabitById(habitId: String)

    // Schedules
    @Query("SELECT * FROM schedules WHERE habitId = :habitId ORDER BY scheduleVersion ASC")
    suspend fun getSchedulesForHabit(habitId: String): List<ScheduleEntity>

    @Upsert
    suspend fun upsertSchedule(schedule: ScheduleEntity)

    @Upsert
    suspend fun upsertSchedules(schedules: List<ScheduleEntity>)

    // Time windows
    @Query("SELECT * FROM time_windows WHERE habitId = :habitId ORDER BY sortOrder ASC")
    suspend fun getTimeWindowsForHabit(habitId: String): List<TimeWindowEntity>

    @Upsert
    suspend fun upsertTimeWindows(windows: List<TimeWindowEntity>)

    @Query("DELETE FROM time_windows WHERE habitId = :habitId")
    suspend fun deleteTimeWindowsForHabit(habitId: String)

    // Pause periods
    @Query("SELECT * FROM pause_periods WHERE habitId = :habitId ORDER BY startDate ASC")
    suspend fun getPausePeriodsForHabit(habitId: String): List<PausePeriodEntity>

    @Upsert
    suspend fun upsertPausePeriod(pausePeriod: PausePeriodEntity)

    @Upsert
    suspend fun upsertPausePeriods(pausePeriods: List<PausePeriodEntity>)

    @Query("DELETE FROM pause_periods WHERE id = :id")
    suspend fun deletePausePeriodById(id: String)

    // Occurrences
    @Query("SELECT * FROM occurrences WHERE habitId = :habitId AND localDate = :date LIMIT 1")
    suspend fun getOccurrence(habitId: String, date: LocalDate): OccurrenceEntity?

    @Query("SELECT * FROM occurrences WHERE id = :occurrenceId LIMIT 1")
    suspend fun getOccurrenceById(occurrenceId: String): OccurrenceEntity?

    @Upsert
    suspend fun upsertOccurrence(occurrence: OccurrenceEntity)

    @Upsert
    suspend fun upsertOccurrences(occurrences: List<OccurrenceEntity>)

    // Completions
    @Query("SELECT * FROM completions WHERE occurrenceId = :occurrenceId ORDER BY completedAt ASC")
    suspend fun getCompletionsForOccurrence(occurrenceId: String): List<CompletionEntity>

    @Query("SELECT * FROM completions WHERE habitId = :habitId AND localDate = :date ORDER BY completedAt ASC")
    suspend fun getCompletionsForDate(habitId: String, date: LocalDate): List<CompletionEntity>

    @Upsert
    suspend fun upsertCompletion(completion: CompletionEntity)

    @Upsert
    suspend fun upsertCompletions(completions: List<CompletionEntity>)

    @Query("DELETE FROM completions WHERE id = :completionId")
    suspend fun deleteCompletionById(completionId: String)

    @Query("DELETE FROM completions WHERE occurrenceId = :occurrenceId")
    suspend fun deleteCompletionsForOccurrence(occurrenceId: String)

    // Streak breaks
    @Query("SELECT * FROM streak_breaks WHERE habitId = :habitId ORDER BY periodDate DESC")
    suspend fun getStreakBreaksForHabit(habitId: String): List<StreakBreakEntity>

    @Query("SELECT * FROM streak_breaks ORDER BY periodDate DESC")
    fun observeAllStreakBreaks(): Flow<List<StreakBreakEntity>>

    @Upsert
    suspend fun upsertStreakBreak(streakBreak: StreakBreakEntity)

    @Upsert
    suspend fun upsertStreakBreaks(streakBreaks: List<StreakBreakEntity>)

    // Reminders
    @Query("SELECT * FROM reminders WHERE habitId = :habitId ORDER BY reminderTime ASC")
    suspend fun getRemindersForHabit(habitId: String): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE enabled = 1")
    suspend fun getAllEnabledReminders(): List<ReminderEntity>

    @Upsert
    suspend fun upsertReminders(reminders: List<ReminderEntity>)

    @Query("DELETE FROM reminders WHERE habitId = :habitId")
    suspend fun deleteRemindersForHabit(habitId: String)

    // Widget configs
    @Query("SELECT * FROM widget_configs ORDER BY androidWidgetId ASC")
    fun observeWidgetConfigs(): Flow<List<WidgetConfigEntity>>

    @Query("SELECT * FROM widget_configs ORDER BY androidWidgetId ASC")
    suspend fun getAllWidgetConfigs(): List<WidgetConfigEntity>

    @Query("SELECT * FROM widget_configs WHERE habitId = :habitId")
    suspend fun getWidgetConfigsForHabit(habitId: String): List<WidgetConfigEntity>

    @Query("SELECT * FROM widget_configs WHERE androidWidgetId = :androidWidgetId LIMIT 1")
    suspend fun getWidgetConfigByAndroidId(androidWidgetId: Int): WidgetConfigEntity?

    @Query("SELECT * FROM widget_configs WHERE androidWidgetId = :androidWidgetId LIMIT 1")
    fun observeWidgetConfigByAndroidId(androidWidgetId: Int): Flow<WidgetConfigEntity?>

    @Upsert
    suspend fun upsertWidgetConfig(config: WidgetConfigEntity)

    @Upsert
    suspend fun upsertWidgetConfigs(configs: List<WidgetConfigEntity>)

    @Query("DELETE FROM widget_configs WHERE androidWidgetId = :androidWidgetId")
    suspend fun deleteWidgetConfigByAndroidId(androidWidgetId: Int)

    // Audit events
    @Query("SELECT * FROM audit_events ORDER BY timestamp DESC LIMIT :limit")
    fun observeAuditEvents(limit: Int): Flow<List<AuditEventEntity>>

    @Query("SELECT * FROM audit_events ORDER BY timestamp DESC")
    suspend fun getAllAuditEvents(): List<AuditEventEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditEvent(event: AuditEventEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditEvents(events: List<AuditEventEntity>)

    // Full clear for replace-import
    @Query("DELETE FROM habits")
    suspend fun deleteAllHabits()

    @Query("DELETE FROM widget_configs")
    suspend fun deleteAllWidgetConfigs()

    @Query("DELETE FROM audit_events")
    suspend fun deleteAllAuditEvents()
}
