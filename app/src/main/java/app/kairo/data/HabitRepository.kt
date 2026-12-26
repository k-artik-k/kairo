package app.kairo.data

import androidx.room.withTransaction
import app.kairo.core.database.AuditEventEntity
import app.kairo.core.database.CompletionEntity
import app.kairo.core.database.KairoDao
import app.kairo.core.database.KairoDatabase
import app.kairo.core.database.OccurrenceEntity
import app.kairo.core.database.PausePeriodEntity
import app.kairo.core.database.toDomain
import app.kairo.core.database.toEntity
import app.kairo.core.model.AuditEvent
import app.kairo.core.model.AuditEventType
import app.kairo.core.model.CompletionSource
import app.kairo.core.model.FrequencyType
import app.kairo.core.model.Habit
import app.kairo.core.model.HabitBundle
import app.kairo.core.model.HabitReminder
import app.kairo.core.model.HabitSchedule
import app.kairo.core.model.HabitStatus
import app.kairo.core.model.OccurrenceStatus
import app.kairo.core.model.RestorationPreview
import app.kairo.core.model.TimeWindow
import app.kairo.core.model.TimezoneMode
import app.kairo.core.model.WidgetConfig
import app.kairo.core.scheduling.EvaluatedHabitState
import app.kairo.core.scheduling.ScheduleEvaluator
import app.kairo.core.scheduling.StreakEngine
import app.kairo.core.scheduling.TimeProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

data class HabitDraft(
    val existingId: String? = null,
    val name: String,
    val description: String = "",
    val iconName: String = "dumbbell",
    val colorHex: Long = 0xFFC7E86A,
    val category: String = "Health",
    val notes: String = "",
    val startDate: LocalDate,
    val endDate: LocalDate? = null,
    val timezoneMode: TimezoneMode = TimezoneMode.FOLLOW_SYSTEM,
    val timezoneId: String,
    val frequencyType: FrequencyType = FrequencyType.DAILY,
    val selectedWeekdays: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
    val secondWeekdays: Set<DayOfWeek> = emptySet(),
    val cycleWeeks: Int = 1,
    val weeklyTarget: Int = 3,
    val intervalDays: Int = 2,
    val dailyTargetCount: Int = 1,
    val weekStartDay: DayOfWeek = DayOfWeek.MONDAY,
    val timeWindows: List<TimeWindowDraft> = emptyList(),
    val reminders: List<ReminderDraft> = emptyList(),
    val cue: String = "",
    val closeReminderMinutes: Int = 0
)

data class TimeWindowDraft(
    val id: String = UUID.randomUUID().toString(),
    val startTime: LocalTime,
    val endTime: LocalTime,
    val strictMode: Boolean = true,
    val enabled: Boolean = true
)

data class ReminderDraft(
    val id: String = UUID.randomUUID().toString(),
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

sealed interface ToggleResult {
    data class Completed(val state: EvaluatedHabitState) : ToggleResult
    data class Undone(val state: EvaluatedHabitState) : ToggleResult
    data class Blocked(val status: OccurrenceStatus, val reason: String) : ToggleResult
    data object NotFound : ToggleResult
}

interface KairoSyncListener {
    suspend fun onHabitMutated(habitId: String, completedJustNow: Boolean = false)
    suspend fun onAllWidgetsAndAlarmsRefreshNeeded()
}

class HabitRepository(
    private val database: KairoDatabase,
    private val dao: KairoDao,
    private val timeProvider: TimeProvider
) {
    private val writeMutex = Mutex()
    private val uiClockTick = MutableStateFlow(timeProvider.instant().toEpochMilli())
    private var syncListener: KairoSyncListener? = null

    fun setSyncListener(listener: KairoSyncListener?) {
        syncListener = listener
    }

    fun refreshClockTick() {
        uiClockTick.value = timeProvider.instant().toEpochMilli()
    }

    fun observeAllEvaluatedHabits(): Flow<List<EvaluatedHabitState>> {
        return combine(dao.observeAllHabitBundles(), uiClockTick) { list, _ ->
            val now = timeProvider.instant()
            val zone = timeProvider.zoneId()
            list.map { relation ->
                StreakEngine.evaluate(relation.toDomain(), now, zone)
            }
        }
    }

    fun observeAllBundles(): Flow<List<HabitBundle>> {
        return dao.observeAllHabitBundles().map { list -> list.map { it.toDomain() } }
    }

    fun observeEvaluatedHabit(habitId: String): Flow<EvaluatedHabitState?> {
        return dao.observeHabitBundle(habitId).map { relation ->
            relation?.let {
                StreakEngine.evaluate(it.toDomain(), timeProvider.instant(), timeProvider.zoneId())
            }
        }
    }

    fun observeHabitBundle(habitId: String): Flow<HabitBundle?> {
        return dao.observeHabitBundle(habitId).map { it?.toDomain() }
    }

    fun observeWidgetConfigs(): Flow<List<WidgetConfig>> {
        return dao.observeWidgetConfigs().map { list -> list.map { it.toDomain() } }
    }

    fun observeWidgetRenderState(androidWidgetId: Int): Flow<app.kairo.core.widgets.WidgetRenderState> {
        return combine(
            dao.observeWidgetConfigByAndroidId(androidWidgetId),
            dao.observeAllHabitBundles(),
            uiClockTick
        ) { configEntity, bundleRelations, _ ->
            val config = configEntity?.toDomain()
            val now = timeProvider.instant()
            val zone = timeProvider.zoneId()
            if (config?.widgetMode == app.kairo.core.model.WidgetMode.SMART_FOCUS) {
                val evaluatedAll = bundleRelations.map { StreakEngine.evaluate(it.toDomain(), now, zone) }
                val spotlight = app.kairo.core.widgets.WidgetStateMapper.selectSmartFocusHabit(evaluatedAll)
                app.kairo.core.widgets.WidgetStateMapper.map(androidWidgetId, config, spotlight)
            } else {
                val bundle = config?.habitId?.let { targetId ->
                    bundleRelations.firstOrNull { it.habit.id == targetId }?.toDomain()
                }
                val evaluated = bundle?.let {
                    StreakEngine.evaluate(it, now, zone)
                }
                app.kairo.core.widgets.WidgetStateMapper.map(androidWidgetId, config, evaluated)
            }
        }
    }

    fun observeAuditEvents(limit: Int = 200): Flow<List<AuditEvent>> {
        return dao.observeAuditEvents(limit).map { list -> list.map { it.toDomain() } }
    }

    fun observeAllStreakBreaksWithHabit(): Flow<List<Pair<Habit, app.kairo.core.model.StreakBreak>>> {
        return combine(
            dao.observeAllHabitBundles(),
            dao.observeAllStreakBreaks()
        ) { bundles, breaks ->
            val habitsById = bundles.associate { it.habit.id to it.habit.toDomain() }
            breaks.mapNotNull { brk ->
                val habit = habitsById[brk.habitId] ?: return@mapNotNull null
                habit to brk.toDomain()
            }
        }
    }

    suspend fun getAllBundles(): List<HabitBundle> = dao.getAllHabitBundles().map { it.toDomain() }

    suspend fun getEvaluatedHabit(habitId: String): EvaluatedHabitState? {
        val bundle = dao.getHabitBundle(habitId)?.toDomain() ?: return null
        return StreakEngine.evaluate(bundle, timeProvider.instant(), timeProvider.zoneId())
    }

    suspend fun getAllEvaluatedHabits(): List<EvaluatedHabitState> {
        val now = timeProvider.instant()
        val zone = timeProvider.zoneId()
        return dao.getAllHabitBundles().map { StreakEngine.evaluate(it.toDomain(), now, zone) }
    }

    suspend fun getWidgetConfig(androidWidgetId: Int): WidgetConfig? {
        return dao.getWidgetConfigByAndroidId(androidWidgetId)?.toDomain()
    }

    suspend fun getAllWidgetConfigs(): List<WidgetConfig> {
        return dao.getAllWidgetConfigs().map { it.toDomain() }
    }

    suspend fun getWidgetConfigsForHabit(habitId: String): List<WidgetConfig> {
        return dao.getWidgetConfigsForHabit(habitId).map { it.toDomain() }
    }

    suspend fun saveWidgetConfig(config: WidgetConfig) {
        writeMutex.withLock {
            database.withTransaction {
                dao.upsertWidgetConfig(config.toEntity())
            }
        }
        syncListener?.onAllWidgetsAndAlarmsRefreshNeeded()
    }

    suspend fun deleteWidgetConfigs(androidWidgetIds: IntArray) {
        writeMutex.withLock {
            database.withTransaction {
                for (id in androidWidgetIds) {
                    dao.deleteWidgetConfigByAndroidId(id)
                }
            }
        }
    }

    suspend fun saveHabit(draft: HabitDraft): String {
        val now = timeProvider.instant()
        val zone = timeProvider.zoneId()
        val today = now.atZone(zone).toLocalDate()
        val nowMillis = now.toEpochMilli()

        val habitId = writeMutex.withLock {
            database.withTransaction {
                val id = draft.existingId ?: UUID.randomUUID().toString()
                val existing = if (draft.existingId != null) dao.getHabit(id) else null
                val sortOrder = existing?.sortOrder ?: dao.getNextSortOrder()

                val habit = Habit(
                    id = id,
                    name = draft.name.trim(),
                    description = draft.description.trim(),
                    iconName = draft.iconName,
                    colorHex = draft.colorHex,
                    category = draft.category.trim().ifBlank { "General" },
                    notes = draft.notes.trim(),
                    createdAt = existing?.createdAt ?: today,
                    startDate = draft.startDate,
                    endDate = draft.endDate,
                    status = existing?.status ?: HabitStatus.ACTIVE,
                    sortOrder = sortOrder,
                    timezoneMode = draft.timezoneMode,
                    timezoneId = draft.timezoneId,
                    createdTimestamp = existing?.createdTimestamp ?: nowMillis,
                    updatedTimestamp = nowMillis,
                    cue = draft.cue.trim(),
                    closeReminderMinutes = draft.closeReminderMinutes.coerceIn(0, 120)
                )
                dao.upsertHabit(habit.toEntity())

                if (existing == null) {
                    val schedule = HabitSchedule(
                        id = UUID.randomUUID().toString(),
                        habitId = id,
                        frequencyType = draft.frequencyType,
                        selectedWeekdays = draft.selectedWeekdays,
                        secondWeekdays = draft.secondWeekdays,
                        cycleWeeks = draft.cycleWeeks,
                        weeklyTarget = draft.weeklyTarget,
                        intervalDays = draft.intervalDays,
                        dailyTargetCount = draft.dailyTargetCount.coerceAtLeast(1),
                        weekStartDay = draft.weekStartDay,
                        effectiveFrom = draft.startDate,
                        effectiveUntil = null,
                        scheduleVersion = 1
                    )
                    dao.upsertSchedule(schedule.toEntity())
                    dao.insertAuditEvent(
                        AuditEventEntity(
                            id = UUID.randomUUID().toString(),
                            habitId = id,
                            habitNameSnapshot = habit.name,
                            eventType = AuditEventType.HABIT_CREATED,
                            details = "Created ${draft.frequencyType.name.lowercase().replace('_', ' ')} habit",
                            timestamp = nowMillis,
                            localDate = today
                        )
                    )
                } else {
                    val existingSchedules = dao.getSchedulesForHabit(id).map { it.toDomain() }
                    val latest = existingSchedules.maxByOrNull { it.scheduleVersion }
                    val scheduleChanged = latest == null ||
                        latest.frequencyType != draft.frequencyType ||
                        latest.selectedWeekdays != draft.selectedWeekdays ||
                        latest.secondWeekdays != draft.secondWeekdays ||
                        latest.cycleWeeks != draft.cycleWeeks ||
                        latest.weeklyTarget != draft.weeklyTarget ||
                        latest.intervalDays != draft.intervalDays ||
                        latest.dailyTargetCount != draft.dailyTargetCount.coerceAtLeast(1) ||
                        latest.weekStartDay != draft.weekStartDay

                    if (scheduleChanged) {
                        if (latest != null && latest.effectiveFrom.isBefore(today)) {
                            dao.upsertSchedule(
                                latest.copy(effectiveUntil = today.minusDays(1)).toEntity()
                            )
                            val nextVersion = latest.scheduleVersion + 1
                            dao.upsertSchedule(
                                HabitSchedule(
                                    id = UUID.randomUUID().toString(),
                                    habitId = id,
                                    frequencyType = draft.frequencyType,
                                    selectedWeekdays = draft.selectedWeekdays,
                                    secondWeekdays = draft.secondWeekdays,
                                    cycleWeeks = draft.cycleWeeks,
                                    weeklyTarget = draft.weeklyTarget,
                                    intervalDays = draft.intervalDays,
                                    dailyTargetCount = draft.dailyTargetCount.coerceAtLeast(1),
                                    weekStartDay = draft.weekStartDay,
                                    effectiveFrom = today,
                                    effectiveUntil = null,
                                    scheduleVersion = nextVersion
                                ).toEntity()
                            )
                        } else {
                            val updatedSchedule = (latest ?: HabitSchedule(
                                id = UUID.randomUUID().toString(),
                                habitId = id,
                                frequencyType = draft.frequencyType,
                                effectiveFrom = draft.startDate,
                                scheduleVersion = 1
                            )).copy(
                                frequencyType = draft.frequencyType,
                                selectedWeekdays = draft.selectedWeekdays,
                                secondWeekdays = draft.secondWeekdays,
                                cycleWeeks = draft.cycleWeeks,
                                weeklyTarget = draft.weeklyTarget,
                                intervalDays = draft.intervalDays,
                                dailyTargetCount = draft.dailyTargetCount.coerceAtLeast(1),
                                weekStartDay = draft.weekStartDay,
                                effectiveFrom = if (latest == null) draft.startDate else minOf(latest.effectiveFrom, draft.startDate)
                            )
                            dao.upsertSchedule(updatedSchedule.toEntity())
                        }
                        dao.insertAuditEvent(
                            AuditEventEntity(
                                id = UUID.randomUUID().toString(),
                                habitId = id,
                                habitNameSnapshot = habit.name,
                                eventType = AuditEventType.SCHEDULE_CHANGED,
                                details = "Updated schedule to ${draft.frequencyType.name.lowercase().replace('_', ' ')}",
                                timestamp = nowMillis,
                                localDate = today
                            )
                        )
                    } else {
                        dao.insertAuditEvent(
                            AuditEventEntity(
                                id = UUID.randomUUID().toString(),
                                habitId = id,
                                habitNameSnapshot = habit.name,
                                eventType = AuditEventType.HABIT_EDITED,
                                details = "Updated habit details",
                                timestamp = nowMillis,
                                localDate = today
                            )
                        )
                    }
                }

                dao.deleteTimeWindowsForHabit(id)
                val windowEntities = draft.timeWindows.mapIndexed { idx, w ->
                    TimeWindow(
                        id = w.id,
                        habitId = id,
                        startTime = w.startTime,
                        endTime = w.endTime,
                        strictMode = w.strictMode,
                        enabled = w.enabled,
                        sortOrder = idx
                    ).toEntity()
                }
                if (windowEntities.isNotEmpty()) {
                    dao.upsertTimeWindows(windowEntities)
                }

                dao.deleteRemindersForHabit(id)
                val reminderEntities = draft.reminders.map { r ->
                    HabitReminder(
                        id = r.id,
                        habitId = id,
                        reminderTime = r.reminderTime,
                        reminderDays = r.reminderDays,
                        enabled = r.enabled,
                        customTitle = r.customTitle.trim(),
                        customMessage = r.customMessage.trim(),
                        soundEnabled = r.soundEnabled,
                        vibrationEnabled = r.vibrationEnabled,
                        ongoingUntilCompleted = r.ongoingUntilCompleted,
                        snoozeDurationMinutes = r.snoozeDurationMinutes.coerceIn(5, 120),
                        callEnabled = r.callEnabled
                    ).toEntity()
                }
                if (reminderEntities.isNotEmpty()) {
                    dao.upsertReminders(reminderEntities)
                }

                id
            }
        }
        syncListener?.onHabitMutated(habitId, completedJustNow = false)
        return habitId
    }

    suspend fun duplicateHabit(habitId: String): String? {
        val bundle = dao.getHabitBundle(habitId)?.toDomain() ?: return null
        val today = timeProvider.localDate()
        val latestSchedule = bundle.schedules.maxByOrNull { it.scheduleVersion } ?: return null
        val draft = HabitDraft(
            name = "${bundle.habit.name} (Copy)",
            description = bundle.habit.description,
            iconName = bundle.habit.iconName,
            colorHex = bundle.habit.colorHex,
            category = bundle.habit.category,
            notes = bundle.habit.notes,
            startDate = today,
            endDate = bundle.habit.endDate,
            timezoneMode = bundle.habit.timezoneMode,
            timezoneId = bundle.habit.timezoneId,
            frequencyType = latestSchedule.frequencyType,
            selectedWeekdays = latestSchedule.selectedWeekdays,
            secondWeekdays = latestSchedule.secondWeekdays,
            cycleWeeks = latestSchedule.cycleWeeks,
            weeklyTarget = latestSchedule.weeklyTarget,
            intervalDays = latestSchedule.intervalDays,
            dailyTargetCount = latestSchedule.dailyTargetCount,
            weekStartDay = latestSchedule.weekStartDay,
            cue = bundle.habit.cue,
            closeReminderMinutes = bundle.habit.closeReminderMinutes,
            timeWindows = bundle.timeWindows.map {
                TimeWindowDraft(
                    startTime = it.startTime,
                    endTime = it.endTime,
                    strictMode = it.strictMode,
                    enabled = it.enabled
                )
            },
            reminders = bundle.reminders.map {
                ReminderDraft(
                    reminderTime = it.reminderTime,
                    reminderDays = it.reminderDays,
                    enabled = it.enabled,
                    customTitle = it.customTitle,
                    customMessage = it.customMessage,
                    soundEnabled = it.soundEnabled,
                    vibrationEnabled = it.vibrationEnabled,
                    ongoingUntilCompleted = it.ongoingUntilCompleted,
                    snoozeDurationMinutes = it.snoozeDurationMinutes,
                    callEnabled = it.callEnabled
                )
            }
        )
        return saveHabit(draft)
    }

    suspend fun toggleCompletionFromWidget(habitId: String): ToggleResult {
        return toggleCompletion(habitId, CompletionSource.WIDGET)
    }

    suspend fun toggleCompletion(
        habitId: String,
        source: CompletionSource
    ): ToggleResult {
        val now = timeProvider.instant()
        val zone = timeProvider.zoneId()
        val result = writeMutex.withLock {
            database.withTransaction {
                val bundle = dao.getHabitBundle(habitId)?.toDomain() ?: return@withTransaction ToggleResult.NotFound
                val eval = StreakEngine.evaluate(bundle, now, zone)
                if (eval.canUndoNow && !eval.canCompleteNow) {
                    val undone = performUndoLocked(bundle, eval.activeDate, now.toEpochMilli(), zone)
                    ToggleResult.Undone(undone)
                } else if (eval.canCompleteNow) {
                    val completed = performCompleteLocked(
                        bundle = bundle,
                        date = eval.activeDate,
                        source = source,
                        restored = false,
                        nowMillis = now.toEpochMilli(),
                        systemZone = zone
                    )
                    ToggleResult.Completed(completed)
                } else {
                    ToggleResult.Blocked(
                        status = eval.activeStatus,
                        reason = eval.actionBlockReason ?: "Unavailable right now"
                    )
                }
            }
        }
        when (result) {
            is ToggleResult.Completed -> syncListener?.onHabitMutated(habitId, completedJustNow = true)
            is ToggleResult.Undone -> syncListener?.onHabitMutated(habitId, completedJustNow = false)
            else -> Unit
        }
        return result
    }

    suspend fun completeHabit(
        habitId: String,
        source: CompletionSource,
        targetDate: LocalDate? = null,
        allowHistoricalCorrection: Boolean = false
    ): ToggleResult {
        val now = timeProvider.instant()
        val zone = timeProvider.zoneId()
        val result = writeMutex.withLock {
            database.withTransaction {
                val bundle = dao.getHabitBundle(habitId)?.toDomain() ?: return@withTransaction ToggleResult.NotFound
                val eval = StreakEngine.evaluate(bundle, now, zone)
                val date = targetDate ?: eval.activeDate
                if (!allowHistoricalCorrection) {
                    if (date != eval.activeDate) {
                        return@withTransaction ToggleResult.Blocked(
                            status = eval.activeStatus,
                            reason = "Completion window expired"
                        )
                    }
                    if (!eval.canCompleteNow) {
                        return@withTransaction ToggleResult.Blocked(
                            status = eval.activeStatus,
                            reason = eval.actionBlockReason ?: "Cannot complete right now"
                        )
                    }
                } else {
                    val today = now.atZone(zone).toLocalDate()
                    if (date.isAfter(today)) {
                        return@withTransaction ToggleResult.Blocked(OccurrenceStatus.UPCOMING, "Future date")
                    }
                    val schedule = ScheduleEvaluator.scheduleForDate(bundle.schedules, date)
                    if (schedule == null || !ScheduleEvaluator.isScheduledDay(bundle.habit, schedule, date)) {
                        return@withTransaction ToggleResult.Blocked(OccurrenceStatus.UPCOMING, "Not scheduled on $date")
                    }
                    val existingOcc = eval.occurrencesByDate[date]
                    if (existingOcc != null && existingOcc.actualCompletionCount >= existingOcc.expectedCompletionCount) {
                        return@withTransaction ToggleResult.Blocked(existingOcc.status, "Already completed")
                    }
                }
                val updated = performCompleteLocked(
                    bundle = bundle,
                    date = date,
                    source = source,
                    restored = false,
                    nowMillis = now.toEpochMilli(),
                    systemZone = zone
                )
                ToggleResult.Completed(updated)
            }
        }
        if (result is ToggleResult.Completed) {
            syncListener?.onHabitMutated(habitId, completedJustNow = true)
        }
        return result
    }

    suspend fun undoCompletion(habitId: String, targetDate: LocalDate? = null): ToggleResult {
        val now = timeProvider.instant()
        val zone = timeProvider.zoneId()
        val result = writeMutex.withLock {
            database.withTransaction {
                val bundle = dao.getHabitBundle(habitId)?.toDomain() ?: return@withTransaction ToggleResult.NotFound
                val eval = StreakEngine.evaluate(bundle, now, zone)
                val date = targetDate ?: eval.activeDate
                val completions = dao.getCompletionsForDate(habitId, date)
                if (completions.isEmpty()) {
                    return@withTransaction ToggleResult.Blocked(eval.activeStatus, "Nothing to undo")
                }
                val updated = performUndoLocked(bundle, date, now.toEpochMilli(), zone)
                ToggleResult.Undone(updated)
            }
        }
        if (result is ToggleResult.Undone) {
            syncListener?.onHabitMutated(habitId, completedJustNow = false)
        }
        return result
    }

    suspend fun previewRestoration(habitId: String, targetDate: LocalDate): RestorationPreview? {
        val bundle = dao.getHabitBundle(habitId)?.toDomain() ?: return null
        return StreakEngine.previewRestoration(bundle, targetDate, timeProvider.instant(), timeProvider.zoneId())
    }

    suspend fun restoreMissedOccurrence(habitId: String, targetDate: LocalDate): Result<EvaluatedHabitState> {
        val now = timeProvider.instant()
        val zone = timeProvider.zoneId()
        val result = writeMutex.withLock {
            database.withTransaction {
                val bundle = dao.getHabitBundle(habitId)?.toDomain()
                    ?: return@withTransaction Result.failure(IllegalArgumentException("Habit not found"))
                val preview = StreakEngine.previewRestoration(bundle, targetDate, now, zone)
                if (!preview.canRestore) {
                    return@withTransaction Result.failure(
                        IllegalStateException(preview.reasonIfBlocked ?: "Cannot restore occurrence")
                    )
                }
                val updated = performCompleteLocked(
                    bundle = bundle,
                    date = targetDate,
                    source = CompletionSource.MANUAL_CORRECTION,
                    restored = true,
                    nowMillis = now.toEpochMilli(),
                    systemZone = zone
                )
                Result.success(updated)
            }
        }
        if (result.isSuccess) {
            syncListener?.onHabitMutated(habitId, completedJustNow = true)
        }
        return result
    }

    suspend fun updateLatestCompletionReflection(
        habitId: String,
        localDate: LocalDate,
        note: String,
        moodTag: String
    ) {
        writeMutex.withLock {
            database.withTransaction {
                val latest = dao.getCompletionsForDate(habitId, localDate)
                    .maxByOrNull { it.completedAt } ?: return@withTransaction
                dao.upsertCompletion(
                    latest.copy(
                        note = note.trim(),
                        moodTag = moodTag.trim()
                    )
                )
            }
        }
    }

    suspend fun excuseOccurrence(habitId: String, targetDate: LocalDate, note: String = "") {
        val now = timeProvider.instant()
        val zone = timeProvider.zoneId()
        writeMutex.withLock {
            database.withTransaction {
                val bundle = dao.getHabitBundle(habitId)?.toDomain() ?: return@withTransaction
                val habitZone = bundle.habit.resolveZone(zone)
                val schedule = ScheduleEvaluator.scheduleForDate(bundle.schedules, targetDate) ?: return@withTransaction
                val bounds = ScheduleEvaluator.computeOccurrenceBounds(targetDate, bundle.timeWindows, habitZone)
                val existing = dao.getOccurrence(habitId, targetDate)
                dao.deleteCompletionsForOccurrence(existing?.id ?: "occ_${habitId}_$targetDate")
                val occ = OccurrenceEntity(
                    id = existing?.id ?: "occ_${habitId}_$targetDate",
                    habitId = habitId,
                    scheduleVersion = existing?.scheduleVersion ?: schedule.scheduleVersion,
                    localDate = targetDate,
                    occurrenceStart = bounds.start.toEpochMilli(),
                    occurrenceEnd = bounds.end.toEpochMilli(),
                    expectedCompletionCount = existing?.expectedCompletionCount ?: schedule.dailyTargetCount,
                    actualCompletionCount = 0,
                    status = OccurrenceStatus.EXCUSED,
                    timezoneId = habitZone.id,
                    wasOriginallyMissed = existing?.wasOriginallyMissed ?: false,
                    note = note.trim()
                )
                dao.upsertOccurrence(occ)
                val refreshed = dao.getHabitBundle(habitId)!!.toDomain()
                val eval = StreakEngine.evaluate(refreshed, now, zone)
                if (eval.streakBreaks.isNotEmpty()) {
                    dao.upsertStreakBreaks(eval.streakBreaks.map { it.toEntity() })
                }
                dao.insertAuditEvent(
                    AuditEventEntity(
                        id = UUID.randomUUID().toString(),
                        habitId = habitId,
                        habitNameSnapshot = bundle.habit.name,
                        eventType = AuditEventType.OCCURRENCE_EXCUSED,
                        details = "Excused occurrence on $targetDate",
                        timestamp = now.toEpochMilli(),
                        localDate = now.atZone(zone).toLocalDate()
                    )
                )
            }
        }
        syncListener?.onHabitMutated(habitId, completedJustNow = false)
    }

    suspend fun pauseHabit(
        habitId: String,
        startDate: LocalDate,
        endDate: LocalDate?,
        reason: String = ""
    ) {
        val now = timeProvider.instant()
        val zone = timeProvider.zoneId()
        val today = now.atZone(zone).toLocalDate()
        writeMutex.withLock {
            database.withTransaction {
                val habit = dao.getHabit(habitId) ?: return@withTransaction
                dao.upsertPausePeriod(
                    PausePeriodEntity(
                        id = UUID.randomUUID().toString(),
                        habitId = habitId,
                        startDate = startDate,
                        endDate = endDate,
                        reason = reason.trim(),
                        createdAt = now.toEpochMilli()
                    )
                )
                if (!today.isBefore(startDate) && (endDate == null || !today.isAfter(endDate))) {
                    dao.upsertHabit(
                        habit.copy(
                            status = HabitStatus.PAUSED,
                            updatedTimestamp = now.toEpochMilli()
                        )
                    )
                }
                dao.insertAuditEvent(
                    AuditEventEntity(
                        id = UUID.randomUUID().toString(),
                        habitId = habitId,
                        habitNameSnapshot = habit.name,
                        eventType = AuditEventType.HABIT_PAUSED,
                        details = if (endDate == null) "Paused indefinitely from $startDate" else "Paused from $startDate to $endDate",
                        timestamp = now.toEpochMilli(),
                        localDate = today
                    )
                )
            }
        }
        syncListener?.onHabitMutated(habitId, completedJustNow = false)
    }

    suspend fun resumeHabit(habitId: String) {
        val now = timeProvider.instant()
        val zone = timeProvider.zoneId()
        val today = now.atZone(zone).toLocalDate()
        writeMutex.withLock {
            database.withTransaction {
                val habit = dao.getHabit(habitId) ?: return@withTransaction
                val pauses = dao.getPausePeriodsForHabit(habitId)
                for (p in pauses) {
                    if (p.endDate == null || !p.endDate.isBefore(today)) {
                        if (!p.startDate.isBefore(today)) {
                            dao.deletePausePeriodById(p.id)
                        } else {
                            dao.upsertPausePeriod(p.copy(endDate = today.minusDays(1)))
                        }
                    }
                }
                if (habit.status == HabitStatus.PAUSED) {
                    dao.upsertHabit(
                        habit.copy(
                            status = HabitStatus.ACTIVE,
                            updatedTimestamp = now.toEpochMilli()
                        )
                    )
                }
                dao.insertAuditEvent(
                    AuditEventEntity(
                        id = UUID.randomUUID().toString(),
                        habitId = habitId,
                        habitNameSnapshot = habit.name,
                        eventType = AuditEventType.HABIT_RESUMED,
                        details = "Resumed habit",
                        timestamp = now.toEpochMilli(),
                        localDate = today
                    )
                )
            }
        }
        syncListener?.onHabitMutated(habitId, completedJustNow = false)
    }

    suspend fun archiveHabit(habitId: String) {
        val now = timeProvider.instant()
        val today = now.atZone(timeProvider.zoneId()).toLocalDate()
        writeMutex.withLock {
            database.withTransaction {
                val habit = dao.getHabit(habitId) ?: return@withTransaction
                dao.upsertHabit(habit.copy(status = HabitStatus.ARCHIVED, updatedTimestamp = now.toEpochMilli()))
                dao.insertAuditEvent(
                    AuditEventEntity(
                        id = UUID.randomUUID().toString(),
                        habitId = habitId,
                        habitNameSnapshot = habit.name,
                        eventType = AuditEventType.HABIT_ARCHIVED,
                        details = "Archived habit (history preserved)",
                        timestamp = now.toEpochMilli(),
                        localDate = today
                    )
                )
            }
        }
        syncListener?.onHabitMutated(habitId, completedJustNow = false)
    }

    suspend fun restoreFromArchive(habitId: String) {
        val now = timeProvider.instant()
        val today = now.atZone(timeProvider.zoneId()).toLocalDate()
        writeMutex.withLock {
            database.withTransaction {
                val habit = dao.getHabit(habitId) ?: return@withTransaction
                dao.upsertHabit(habit.copy(status = HabitStatus.ACTIVE, updatedTimestamp = now.toEpochMilli()))
                dao.insertAuditEvent(
                    AuditEventEntity(
                        id = UUID.randomUUID().toString(),
                        habitId = habitId,
                        habitNameSnapshot = habit.name,
                        eventType = AuditEventType.HABIT_RESTORED_FROM_ARCHIVE,
                        details = "Restored habit from archive",
                        timestamp = now.toEpochMilli(),
                        localDate = today
                    )
                )
            }
        }
        syncListener?.onHabitMutated(habitId, completedJustNow = false)
    }

    suspend fun deleteHabitPermanently(habitId: String) {
        val now = timeProvider.instant()
        val today = now.atZone(timeProvider.zoneId()).toLocalDate()
        writeMutex.withLock {
            database.withTransaction {
                val habit = dao.getHabit(habitId) ?: return@withTransaction
                dao.deleteHabitById(habitId)
                dao.insertAuditEvent(
                    AuditEventEntity(
                        id = UUID.randomUUID().toString(),
                        habitId = null,
                        habitNameSnapshot = habit.name,
                        eventType = AuditEventType.HABIT_DELETED,
                        details = "Permanently deleted habit and its history",
                        timestamp = now.toEpochMilli(),
                        localDate = today
                    )
                )
            }
        }
        syncListener?.onAllWidgetsAndAlarmsRefreshNeeded()
    }

    suspend fun moveHabitOrder(habitId: String, moveUp: Boolean) {
        writeMutex.withLock {
            database.withTransaction {
                val activeHabits = dao.getAllHabits()
                    .filter { it.status != HabitStatus.ARCHIVED }
                    .sortedWith(compareBy({ it.sortOrder }, { it.createdTimestamp }))
                val index = activeHabits.indexOfFirst { it.id == habitId }
                if (index == -1) return@withTransaction
                val swapIndex = if (moveUp) index - 1 else index + 1
                if (swapIndex !in activeHabits.indices) return@withTransaction

                val mutable = activeHabits.toMutableList()
                val tmp = mutable[index]
                mutable[index] = mutable[swapIndex]
                mutable[swapIndex] = tmp
                val reindexed = mutable.mapIndexed { idx, entity -> entity.copy(sortOrder = idx) }
                dao.updateHabits(reindexed)
            }
        }
    }

    /**
     * Reconciles newly expired occurrences and pause period expirations up to current time,
     * persisting MISSED occurrences and StreakBreaks cleanly without polling every minute.
     */
    suspend fun reconcileExpiredOccurrences(): List<String> {
        val now = timeProvider.instant()
        val zone = timeProvider.zoneId()
        val today = now.atZone(zone).toLocalDate()
        val changedHabits = mutableListOf<String>()

        writeMutex.withLock {
            database.withTransaction {
                val bundles = dao.getAllHabitBundles().map { it.toDomain() }
                for (bundle in bundles) {
                    if (bundle.habit.status == HabitStatus.ARCHIVED) continue
                    // Auto-resume if all pause periods covering today have ended
                    if (bundle.habit.status == HabitStatus.PAUSED &&
                        bundle.pausePeriods.isNotEmpty() &&
                        bundle.pausePeriods.none { it.contains(today) }
                    ) {
                        dao.upsertHabit(
                            bundle.habit.copy(
                                status = HabitStatus.ACTIVE,
                                updatedTimestamp = now.toEpochMilli()
                            ).toEntity()
                        )
                    }

                    val eval = StreakEngine.evaluate(bundle, now, zone)
                    val existingOccMap = bundle.occurrences.associateBy { it.localDate }
                    val existingBreakMap = bundle.streakBreaks.associateBy { it.periodKey }

                    val newlyMissedOccs = mutableListOf<OccurrenceEntity>()
                    for ((date, occ) in eval.occurrencesByDate) {
                        val existing = existingOccMap[date]
                        val schedule = ScheduleEvaluator.scheduleForDate(bundle.schedules, date)
                        val isWeeklyTarget = schedule?.frequencyType == FrequencyType.WEEKLY_TARGET
                        if (occ.status == OccurrenceStatus.MISSED && !isWeeklyTarget && existing?.status != OccurrenceStatus.MISSED) {
                            newlyMissedOccs += occ.toEntity()
                            dao.insertAuditEvent(
                                AuditEventEntity(
                                    id = UUID.randomUUID().toString(),
                                    habitId = bundle.habit.id,
                                    habitNameSnapshot = bundle.habit.name,
                                    eventType = AuditEventType.OCCURRENCE_MISSED,
                                    details = "Missed scheduled occurrence on $date",
                                    timestamp = now.toEpochMilli(),
                                    localDate = date
                                )
                            )
                        }
                    }
                    if (newlyMissedOccs.isNotEmpty()) {
                        dao.upsertOccurrences(newlyMissedOccs)
                        changedHabits += bundle.habit.id
                    }

                    val newOrUpdatedBreaks = eval.streakBreaks.filter { computed ->
                        val prev = existingBreakMap[computed.periodKey]
                        prev == null || prev != computed
                    }
                    if (newOrUpdatedBreaks.isNotEmpty()) {
                        dao.upsertStreakBreaks(newOrUpdatedBreaks.map { it.toEntity() })
                        if (bundle.habit.id !in changedHabits) changedHabits += bundle.habit.id
                    }
                }
            }
        }
        return changedHabits
    }

    suspend fun logAuditEvent(
        habitId: String?,
        habitNameSnapshot: String,
        eventType: AuditEventType,
        details: String
    ) {
        val now = timeProvider.instant()
        val today = now.atZone(timeProvider.zoneId()).toLocalDate()
        dao.insertAuditEvent(
            AuditEventEntity(
                id = UUID.randomUUID().toString(),
                habitId = habitId,
                habitNameSnapshot = habitNameSnapshot,
                eventType = eventType,
                details = details,
                timestamp = now.toEpochMilli(),
                localDate = today
            )
        )
    }

    private suspend fun performCompleteLocked(
        bundle: HabitBundle,
        date: LocalDate,
        source: CompletionSource,
        restored: Boolean,
        nowMillis: Long,
        systemZone: java.time.ZoneId
    ): EvaluatedHabitState {
        val zone = bundle.habit.resolveZone(systemZone)
        val schedule = ScheduleEvaluator.scheduleForDate(bundle.schedules, date)
            ?: bundle.schedules.maxBy { it.scheduleVersion }
        val bounds = ScheduleEvaluator.computeOccurrenceBounds(date, bundle.timeWindows, zone)
        val existingOcc = dao.getOccurrence(bundle.habit.id, date)
        val occId = existingOcc?.id ?: "occ_${bundle.habit.id}_$date"
        val expected = existingOcc?.expectedCompletionCount ?: schedule.dailyTargetCount.coerceAtLeast(1)
        val newActual = ((existingOcc?.actualCompletionCount ?: 0) + 1).coerceAtMost(expected)
        val wasOriginallyMissed = restored ||
            (existingOcc?.wasOriginallyMissed == true) ||
            (existingOcc?.status == OccurrenceStatus.MISSED)

        val newStatus = when {
            newActual >= expected && (restored || wasOriginallyMissed) -> OccurrenceStatus.RESTORED
            newActual >= expected -> OccurrenceStatus.COMPLETED
            else -> OccurrenceStatus.AVAILABLE
        }

        val updatedOcc = OccurrenceEntity(
            id = occId,
            habitId = bundle.habit.id,
            scheduleVersion = existingOcc?.scheduleVersion ?: schedule.scheduleVersion,
            localDate = date,
            occurrenceStart = bounds.start.toEpochMilli(),
            occurrenceEnd = bounds.end.toEpochMilli(),
            expectedCompletionCount = expected,
            actualCompletionCount = newActual,
            status = newStatus,
            timezoneId = zone.id,
            wasOriginallyMissed = wasOriginallyMissed,
            note = existingOcc?.note.orEmpty()
        )
        dao.upsertOccurrence(updatedOcc)

        dao.upsertCompletion(
            CompletionEntity(
                id = UUID.randomUUID().toString(),
                habitId = bundle.habit.id,
                occurrenceId = occId,
                completedAt = nowMillis,
                localDate = date,
                completionSource = source,
                restored = restored,
                restoredAt = if (restored) nowMillis else null
            )
        )

        val updatedBundle = dao.getHabitBundle(bundle.habit.id)!!.toDomain()
        val evaluated = StreakEngine.evaluate(updatedBundle, java.time.Instant.ofEpochMilli(nowMillis), systemZone)
        if (evaluated.streakBreaks.isNotEmpty()) {
            dao.upsertStreakBreaks(evaluated.streakBreaks.map { it.toEntity() })
        }

        dao.insertAuditEvent(
            AuditEventEntity(
                id = UUID.randomUUID().toString(),
                habitId = bundle.habit.id,
                habitNameSnapshot = bundle.habit.name,
                eventType = when {
                    restored -> AuditEventType.OCCURRENCE_RESTORED
                    source == CompletionSource.MANUAL_CORRECTION -> AuditEventType.MANUAL_CORRECTION
                    else -> AuditEventType.COMPLETION_ADDED
                },
                details = when {
                    restored -> "Restored missed occurrence on $date"
                    else -> "Completed on $date via ${source.name.lowercase().replace('_', ' ')}"
                },
                timestamp = nowMillis,
                localDate = nowMillis.let { java.time.Instant.ofEpochMilli(it).atZone(systemZone).toLocalDate() }
            )
        )

        return evaluated
    }

    private suspend fun performUndoLocked(
        bundle: HabitBundle,
        date: LocalDate,
        nowMillis: Long,
        systemZone: java.time.ZoneId
    ): EvaluatedHabitState {
        val zone = bundle.habit.resolveZone(systemZone)
        val existingOcc = dao.getOccurrence(bundle.habit.id, date)
        val completions = dao.getCompletionsForDate(bundle.habit.id, date).sortedByDescending { it.completedAt }
        val latestCompletion = completions.firstOrNull()
        if (latestCompletion != null) {
            dao.deleteCompletionById(latestCompletion.id)
        }

        if (existingOcc != null) {
            val newActual = (existingOcc.actualCompletionCount - 1).coerceAtLeast(0)
            val schedule = ScheduleEvaluator.scheduleForDate(bundle.schedules, date)
                ?: bundle.schedules.maxBy { it.scheduleVersion }
            val provisionalOcc = existingOcc.toDomain().copy(
                actualCompletionCount = newActual,
                status = if (newActual >= existingOcc.expectedCompletionCount) existingOcc.status else OccurrenceStatus.AVAILABLE
            )
            val recomputedStatus = ScheduleEvaluator.evaluateOccurrenceStatus(
                date = date,
                habit = bundle.habit,
                schedule = schedule,
                windows = bundle.timeWindows,
                pausePeriods = bundle.pausePeriods,
                persisted = provisionalOcc,
                now = java.time.Instant.ofEpochMilli(nowMillis),
                zoneId = zone
            )
            dao.upsertOccurrence(
                existingOcc.copy(
                    actualCompletionCount = newActual,
                    status = recomputedStatus
                )
            )
        }

        val updatedBundle = dao.getHabitBundle(bundle.habit.id)!!.toDomain()
        val evaluated = StreakEngine.evaluate(updatedBundle, java.time.Instant.ofEpochMilli(nowMillis), systemZone)
        if (evaluated.streakBreaks.isNotEmpty()) {
            dao.upsertStreakBreaks(evaluated.streakBreaks.map { it.toEntity() })
        }

        dao.insertAuditEvent(
            AuditEventEntity(
                id = UUID.randomUUID().toString(),
                habitId = bundle.habit.id,
                habitNameSnapshot = bundle.habit.name,
                eventType = AuditEventType.COMPLETION_UNDONE,
                details = "Undid completion on $date",
                timestamp = nowMillis,
                localDate = java.time.Instant.ofEpochMilli(nowMillis).atZone(systemZone).toLocalDate()
            )
        )

        return evaluated
    }
}
