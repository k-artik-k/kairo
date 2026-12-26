package app.kairo.core.backup

import androidx.room.withTransaction
import app.kairo.core.database.KairoDao
import app.kairo.core.database.KairoDatabase
import app.kairo.core.database.toDomain
import app.kairo.core.database.toEntity
import app.kairo.core.model.AppThemeMode
import app.kairo.core.model.AuditEvent
import app.kairo.core.model.AuditEventType
import app.kairo.core.model.CompletedAppearance
import app.kairo.core.model.CompletionSource
import app.kairo.core.model.FrequencyType
import app.kairo.core.model.Habit
import app.kairo.core.model.HabitCompletion
import app.kairo.core.model.HabitOccurrence
import app.kairo.core.model.HabitReminder
import app.kairo.core.model.HabitSchedule
import app.kairo.core.model.HabitStatus
import app.kairo.core.model.OccurrenceStatus
import app.kairo.core.model.PausePeriod
import app.kairo.core.model.StreakBreak
import app.kairo.core.model.TimeWindow
import app.kairo.core.model.TimezoneMode
import app.kairo.core.model.WidgetConfig
import app.kairo.core.model.WidgetMode
import app.kairo.core.model.WidgetShape
import app.kairo.core.model.WidgetThemePreset
import app.kairo.core.scheduling.StreakEngine
import app.kairo.core.scheduling.TimeProvider
import app.kairo.data.AppPreferences
import app.kairo.data.HabitRepository
import app.kairo.data.SettingsRepository
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

enum class BackupRestoreMode {
    MERGE,
    REPLACE
}

@Serializable
data class KairoBackupEnvelope(
    val formatVersion: Int = 1,
    val appName: String = "Kairo",
    val encrypted: Boolean = false,
    val saltBase64: String? = null,
    val ivBase64: String? = null,
    val payload: String
)

@Serializable
data class KairoBackupPayload(
    val exportedAtMillis: Long,
    val preferences: BackupPreferencesDto,
    val habits: List<BackupHabitDto>,
    val widgetConfigs: List<BackupWidgetConfigDto> = emptyList(),
    val auditEvents: List<BackupAuditEventDto> = emptyList()
)

@Serializable
data class BackupPreferencesDto(
    val themeMode: String,
    val defaultWeekStartDay: String,
    val defaultSnoozeMinutes: Int,
    val reducedMotionOverride: Boolean
)

@Serializable
data class BackupHabitDto(
    val id: String,
    val name: String,
    val description: String,
    val iconName: String,
    val colorHex: Long,
    val category: String,
    val notes: String,
    val createdAt: String,
    val startDate: String,
    val endDate: String?,
    val status: String,
    val sortOrder: Int,
    val timezoneMode: String,
    val timezoneId: String,
    val createdTimestamp: Long,
    val updatedTimestamp: Long,
    val cue: String = "",
    val closeReminderMinutes: Int = 0,
    val schedules: List<BackupScheduleDto>,
    val timeWindows: List<BackupTimeWindowDto>,
    val pausePeriods: List<BackupPausePeriodDto>,
    val occurrences: List<BackupOccurrenceDto>,
    val completions: List<BackupCompletionDto>,
    val streakBreaks: List<BackupStreakBreakDto>,
    val reminders: List<BackupReminderDto>
)

@Serializable
data class BackupScheduleDto(
    val id: String,
    val frequencyType: String,
    val selectedWeekdays: List<String>,
    val secondWeekdays: List<String> = emptyList(),
    val cycleWeeks: Int = 1,
    val weeklyTarget: Int,
    val intervalDays: Int,
    val dailyTargetCount: Int = 1,
    val weekStartDay: String,
    val effectiveFrom: String,
    val effectiveUntil: String?,
    val scheduleVersion: Int
)

@Serializable
data class BackupTimeWindowDto(
    val id: String,
    val startTime: String,
    val endTime: String,
    val strictMode: Boolean,
    val enabled: Boolean,
    val sortOrder: Int
)

@Serializable
data class BackupPausePeriodDto(
    val id: String,
    val startDate: String,
    val endDate: String?,
    val reason: String,
    val createdAt: Long
)

@Serializable
data class BackupOccurrenceDto(
    val id: String,
    val scheduleVersion: Int,
    val localDate: String,
    val occurrenceStart: Long,
    val occurrenceEnd: Long,
    val expectedCompletionCount: Int,
    val actualCompletionCount: Int,
    val status: String,
    val timezoneId: String,
    val wasOriginallyMissed: Boolean,
    val note: String
)

@Serializable
data class BackupCompletionDto(
    val id: String,
    val occurrenceId: String,
    val completedAt: Long,
    val localDate: String,
    val completionSource: String,
    val restored: Boolean,
    val restoredAt: Long?,
    val note: String = "",
    val moodTag: String = ""
)

@Serializable
data class BackupStreakBreakDto(
    val id: String,
    val occurrenceId: String?,
    val periodKey: String,
    val periodDate: String,
    val breakTimestamp: Long,
    val reason: String,
    val targetCount: Int,
    val actualCount: Int,
    val restored: Boolean,
    val restoredAt: Long?
)

@Serializable
data class BackupReminderDto(
    val id: String,
    val reminderTime: String,
    val reminderDays: List<String>,
    val enabled: Boolean,
    val customTitle: String,
    val customMessage: String,
    val soundEnabled: Boolean,
    val vibrationEnabled: Boolean,
    val ongoingUntilCompleted: Boolean,
    val snoozeDurationMinutes: Int,
    val callEnabled: Boolean = false
)

@Serializable
data class BackupWidgetConfigDto(
    val id: String,
    val androidWidgetId: Int,
    val habitId: String?,
    val preset: String,
    val backgroundColor: Long,
    val accentColor: Long,
    val textColor: Long,
    val shape: String,
    val cornerRadiusDp: Int,
    val showIcon: Boolean,
    val showStreak: Boolean,
    val showStatusLabel: Boolean,
    val compactMode: Boolean,
    val completedAppearance: String = CompletedAppearance.FILLED_ACCENT.name,
    val customSettingsJson: String = "{}",
    val widgetMode: String = WidgetMode.SINGLE_HABIT.name
)

@Serializable
data class BackupAuditEventDto(
    val id: String,
    val habitId: String?,
    val habitNameSnapshot: String,
    val eventType: String,
    val details: String,
    val timestamp: Long,
    val localDate: String
)

data class BackupPreviewSummary(
    val formatVersion: Int,
    val encrypted: Boolean,
    val exportedAtMillis: Long,
    val habitCount: Int,
    val scheduleCount: Int,
    val completionCount: Int,
    val missedCount: Int,
    val restoredCount: Int,
    val streakBreakCount: Int,
    val reminderCount: Int,
    val earliestDate: String?,
    val latestDate: String?
)

sealed interface BackupInspectResult {
    data class NeedsPassword(val formatVersion: Int) : BackupInspectResult
    data class Ready(
        val preview: BackupPreviewSummary,
        val payload: KairoBackupPayload
    ) : BackupInspectResult
    data class Invalid(val reason: String) : BackupInspectResult
}

class KairoBackupManager(
    private val database: KairoDatabase,
    private val dao: KairoDao,
    private val habitRepository: HabitRepository,
    private val settingsRepository: SettingsRepository,
    private val timeProvider: TimeProvider
) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
        encodeDefaults = true
    }

    suspend fun exportBackupBytes(
        preferences: AppPreferences,
        password: String?
    ): ByteArray {
        val bundles = dao.getAllHabitBundles().map { it.toDomain() }
        val widgets = dao.getAllWidgetConfigs().map { it.toDomain() }
        val audits = dao.getAllAuditEvents().map { it.toDomain() }
        val nowMillis = timeProvider.instant().toEpochMilli()

        val payload = KairoBackupPayload(
            exportedAtMillis = nowMillis,
            preferences = BackupPreferencesDto(
                themeMode = preferences.themeMode.name,
                defaultWeekStartDay = preferences.defaultWeekStartDay.name,
                defaultSnoozeMinutes = preferences.defaultSnoozeMinutes,
                reducedMotionOverride = preferences.reducedMotionOverride
            ),
            habits = bundles.map { b ->
                BackupHabitDto(
                    id = b.habit.id,
                    name = b.habit.name,
                    description = b.habit.description,
                    iconName = b.habit.iconName,
                    colorHex = b.habit.colorHex,
                    category = b.habit.category,
                    notes = b.habit.notes,
                    createdAt = b.habit.createdAt.toString(),
                    startDate = b.habit.startDate.toString(),
                    endDate = b.habit.endDate?.toString(),
                    status = b.habit.status.name,
                    sortOrder = b.habit.sortOrder,
                    timezoneMode = b.habit.timezoneMode.name,
                    timezoneId = b.habit.timezoneId,
                    createdTimestamp = b.habit.createdTimestamp,
                    updatedTimestamp = b.habit.updatedTimestamp,
                    cue = b.habit.cue,
                    closeReminderMinutes = b.habit.closeReminderMinutes,
                    schedules = b.schedules.map { s ->
                        BackupScheduleDto(
                            id = s.id,
                            frequencyType = s.frequencyType.name,
                            selectedWeekdays = s.selectedWeekdays.map { it.name },
                            secondWeekdays = s.secondWeekdays.map { it.name },
                            cycleWeeks = s.cycleWeeks,
                            weeklyTarget = s.weeklyTarget,
                            intervalDays = s.intervalDays,
                            dailyTargetCount = s.dailyTargetCount,
                            weekStartDay = s.weekStartDay.name,
                            effectiveFrom = s.effectiveFrom.toString(),
                            effectiveUntil = s.effectiveUntil?.toString(),
                            scheduleVersion = s.scheduleVersion
                        )
                    },
                    timeWindows = b.timeWindows.map { w ->
                        BackupTimeWindowDto(
                            id = w.id,
                            startTime = w.startTime.toString(),
                            endTime = w.endTime.toString(),
                            strictMode = w.strictMode,
                            enabled = w.enabled,
                            sortOrder = w.sortOrder
                        )
                    },
                    pausePeriods = b.pausePeriods.map { p ->
                        BackupPausePeriodDto(
                            id = p.id,
                            startDate = p.startDate.toString(),
                            endDate = p.endDate?.toString(),
                            reason = p.reason,
                            createdAt = p.createdAt
                        )
                    },
                    occurrences = b.occurrences.map { o ->
                        BackupOccurrenceDto(
                            id = o.id,
                            scheduleVersion = o.scheduleVersion,
                            localDate = o.localDate.toString(),
                            occurrenceStart = o.occurrenceStart,
                            occurrenceEnd = o.occurrenceEnd,
                            expectedCompletionCount = o.expectedCompletionCount,
                            actualCompletionCount = o.actualCompletionCount,
                            status = o.status.name,
                            timezoneId = o.timezoneId,
                            wasOriginallyMissed = o.wasOriginallyMissed,
                            note = o.note
                        )
                    },
                    completions = b.completions.map { c ->
                        BackupCompletionDto(
                            id = c.id,
                            occurrenceId = c.occurrenceId,
                            completedAt = c.completedAt,
                            localDate = c.localDate.toString(),
                            completionSource = c.completionSource.name,
                            restored = c.restored,
                            restoredAt = c.restoredAt,
                            note = c.note,
                            moodTag = c.moodTag
                        )
                    },
                    streakBreaks = b.streakBreaks.map { sb ->
                        BackupStreakBreakDto(
                            id = sb.id,
                            occurrenceId = sb.occurrenceId,
                            periodKey = sb.periodKey,
                            periodDate = sb.periodDate.toString(),
                            breakTimestamp = sb.breakTimestamp,
                            reason = sb.reason,
                            targetCount = sb.targetCount,
                            actualCount = sb.actualCount,
                            restored = sb.restored,
                            restoredAt = sb.restoredAt
                        )
                    },
                    reminders = b.reminders.map { r ->
                        BackupReminderDto(
                            id = r.id,
                            reminderTime = r.reminderTime.toString(),
                            reminderDays = r.reminderDays.map { it.name },
                            enabled = r.enabled,
                            customTitle = r.customTitle,
                            customMessage = r.customMessage,
                            soundEnabled = r.soundEnabled,
                            vibrationEnabled = r.vibrationEnabled,
                            ongoingUntilCompleted = r.ongoingUntilCompleted,
                            snoozeDurationMinutes = r.snoozeDurationMinutes,
                            callEnabled = r.callEnabled
                        )
                    }
                )
            },
            widgetConfigs = widgets.map { w ->
                BackupWidgetConfigDto(
                    id = w.id,
                    androidWidgetId = w.androidWidgetId,
                    habitId = w.habitId,
                    preset = w.preset.name,
                    backgroundColor = w.backgroundColor,
                    accentColor = w.accentColor,
                    textColor = w.textColor,
                    shape = w.shape.name,
                    cornerRadiusDp = w.cornerRadiusDp,
                    showIcon = w.showIcon,
                    showStreak = w.showStreak,
                    showStatusLabel = w.showStatusLabel,
                    compactMode = w.compactMode,
                    completedAppearance = w.completedAppearance.name,
                    customSettingsJson = w.customSettingsJson,
                    widgetMode = w.widgetMode.name
                )
            },
            auditEvents = audits.map { a ->
                BackupAuditEventDto(
                    id = a.id,
                    habitId = a.habitId,
                    habitNameSnapshot = a.habitNameSnapshot,
                    eventType = a.eventType.name,
                    details = a.details,
                    timestamp = a.timestamp,
                    localDate = a.localDate.toString()
                )
            }
        )

        val payloadJson = json.encodeToString(payload)
        val envelope = if (!password.isNullOrBlank()) {
            encryptPayload(payloadJson, password)
        } else {
            KairoBackupEnvelope(
                formatVersion = 1,
                encrypted = false,
                payload = payloadJson
            )
        }
        habitRepository.logAuditEvent(
            habitId = null,
            habitNameSnapshot = "Backup",
            eventType = AuditEventType.BACKUP_EXPORTED,
            details = if (password.isNullOrBlank()) "Exported local JSON backup" else "Exported AES-GCM encrypted local backup"
        )
        return json.encodeToString(envelope).toByteArray(StandardCharsets.UTF_8)
    }

    fun inspectBackup(rawBytes: ByteArray): BackupInspectResult {
        return try {
            val rawString = rawBytes.toString(StandardCharsets.UTF_8)
            val envelope = json.decodeFromString<KairoBackupEnvelope>(rawString)
            if (envelope.appName != "Kairo") {
                return BackupInspectResult.Invalid("File is not a Kairo backup")
            }
            if (envelope.formatVersion !in 1..CURRENT_FORMAT_VERSION) {
                return BackupInspectResult.Invalid("Unsupported backup format version ${envelope.formatVersion}")
            }
            if (envelope.encrypted) {
                BackupInspectResult.NeedsPassword(envelope.formatVersion)
            } else {
                val payload = json.decodeFromString<KairoBackupPayload>(envelope.payload)
                validatePayload(payload)
                BackupInspectResult.Ready(buildPreview(envelope.formatVersion, false, payload), payload)
            }
        } catch (t: Throwable) {
            BackupInspectResult.Invalid(t.message ?: "Invalid or corrupt backup file")
        }
    }

    fun unlockEncryptedBackup(rawBytes: ByteArray, password: String): BackupInspectResult {
        if (password.isBlank()) {
            return BackupInspectResult.Invalid("Password cannot be empty")
        }
        return try {
            val rawString = rawBytes.toString(StandardCharsets.UTF_8)
            val envelope = json.decodeFromString<KairoBackupEnvelope>(rawString)
            if (!envelope.encrypted) {
                return inspectBackup(rawBytes)
            }
            val decryptedJson = decryptPayload(envelope, password)
            val payload = json.decodeFromString<KairoBackupPayload>(decryptedJson)
            validatePayload(payload)
            BackupInspectResult.Ready(buildPreview(envelope.formatVersion, true, payload), payload)
        } catch (_: AEADBadTagException) {
            BackupInspectResult.Invalid("Incorrect password or tampered backup file")
        } catch (t: Throwable) {
            BackupInspectResult.Invalid(t.message ?: "Unable to decrypt backup")
        }
    }

    suspend fun restoreBackup(
        payload: KairoBackupPayload,
        mode: BackupRestoreMode
    ) {
        database.withTransaction {
            if (mode == BackupRestoreMode.REPLACE) {
                dao.deleteAllWidgetConfigs()
                dao.deleteAllAuditEvents()
                dao.deleteAllHabits()
            }

            val existingBundles = dao.getAllHabitBundles().map { it.toDomain() }
            val existingHabitIds = existingBundles.map { it.habit.id }.toSet()
            val existingCompletionIds = existingBundles.flatMap { it.completions }.map { it.id }.toSet()
            val existingOccByNaturalKey = existingBundles.flatMap { it.occurrences }
                .associateBy { it.habitId to it.localDate }
            val existingBreakKeys = existingBundles.flatMap { it.streakBreaks }
                .map { it.habitId to it.periodKey }.toSet()
            val existingScheduleVersions = existingBundles.flatMap { it.schedules }
                .map { it.habitId to it.scheduleVersion }.toSet()

            for (h in payload.habits) {
                val habit = Habit(
                    id = h.id,
                    name = h.name,
                    description = h.description,
                    iconName = h.iconName,
                    colorHex = h.colorHex,
                    category = h.category,
                    notes = h.notes,
                    createdAt = LocalDate.parse(h.createdAt),
                    startDate = LocalDate.parse(h.startDate),
                    endDate = h.endDate?.let(LocalDate::parse),
                    status = HabitStatus.valueOf(h.status),
                    sortOrder = h.sortOrder,
                    timezoneMode = TimezoneMode.valueOf(h.timezoneMode),
                    timezoneId = h.timezoneId,
                    createdTimestamp = h.createdTimestamp,
                    updatedTimestamp = h.updatedTimestamp,
                    cue = h.cue,
                    closeReminderMinutes = h.closeReminderMinutes
                )

                if (mode == BackupRestoreMode.REPLACE || h.id !in existingHabitIds) {
                    dao.upsertHabit(habit.toEntity())
                }

                val schedulesToInsert = h.schedules.mapNotNull { s ->
                    if (mode == BackupRestoreMode.MERGE && (h.id to s.scheduleVersion) in existingScheduleVersions) {
                        null
                    } else {
                        HabitSchedule(
                            id = s.id,
                            habitId = h.id,
                            frequencyType = FrequencyType.valueOf(s.frequencyType),
                            selectedWeekdays = s.selectedWeekdays.map(DayOfWeek::valueOf).toSet(),
                            secondWeekdays = s.secondWeekdays.map(DayOfWeek::valueOf).toSet(),
                            cycleWeeks = s.cycleWeeks,
                            weeklyTarget = s.weeklyTarget,
                            intervalDays = s.intervalDays,
                            dailyTargetCount = s.dailyTargetCount,
                            weekStartDay = DayOfWeek.valueOf(s.weekStartDay),
                            effectiveFrom = LocalDate.parse(s.effectiveFrom),
                            effectiveUntil = s.effectiveUntil?.let(LocalDate::parse),
                            scheduleVersion = s.scheduleVersion
                        ).toEntity()
                    }
                }
                if (schedulesToInsert.isNotEmpty()) dao.upsertSchedules(schedulesToInsert)

                if (mode == BackupRestoreMode.REPLACE || h.id !in existingHabitIds) {
                    val windows = h.timeWindows.map { w ->
                        TimeWindow(
                            id = w.id,
                            habitId = h.id,
                            startTime = LocalTime.parse(w.startTime),
                            endTime = LocalTime.parse(w.endTime),
                            strictMode = w.strictMode,
                            enabled = w.enabled,
                            sortOrder = w.sortOrder
                        ).toEntity()
                    }
                    if (windows.isNotEmpty()) dao.upsertTimeWindows(windows)

                    val pauses = h.pausePeriods.map { p ->
                        PausePeriod(
                            id = p.id,
                            habitId = h.id,
                            startDate = LocalDate.parse(p.startDate),
                            endDate = p.endDate?.let(LocalDate::parse),
                            reason = p.reason,
                            createdAt = p.createdAt
                        ).toEntity()
                    }
                    if (pauses.isNotEmpty()) dao.upsertPausePeriods(pauses)

                    val reminders = h.reminders.map { r ->
                        HabitReminder(
                            id = r.id,
                            habitId = h.id,
                            reminderTime = LocalTime.parse(r.reminderTime),
                            reminderDays = r.reminderDays.map(DayOfWeek::valueOf).toSet(),
                            enabled = r.enabled,
                            customTitle = r.customTitle,
                            customMessage = r.customMessage,
                            soundEnabled = r.soundEnabled,
                            vibrationEnabled = r.vibrationEnabled,
                            ongoingUntilCompleted = r.ongoingUntilCompleted,
                            snoozeDurationMinutes = r.snoozeDurationMinutes,
                            callEnabled = r.callEnabled
                        ).toEntity()
                    }
                    if (reminders.isNotEmpty()) dao.upsertReminders(reminders)
                }

                // Remap occurrence IDs when merging so natural key (habitId, localDate) never collides
                val occIdRemap = mutableMapOf<String, String>()
                val occEntities = mutableListOf<app.kairo.core.database.OccurrenceEntity>()
                for (o in h.occurrences) {
                    val date = LocalDate.parse(o.localDate)
                    val existingOcc = existingOccByNaturalKey[h.id to date]
                    if (mode == BackupRestoreMode.MERGE && existingOcc != null) {
                        occIdRemap[o.id] = existingOcc.id
                        if (o.actualCompletionCount > existingOcc.actualCompletionCount) {
                            occEntities += existingOcc.copy(
                                actualCompletionCount = o.actualCompletionCount,
                                status = OccurrenceStatus.valueOf(o.status),
                                wasOriginallyMissed = existingOcc.wasOriginallyMissed || o.wasOriginallyMissed
                            ).toEntity()
                        }
                    } else {
                        occIdRemap[o.id] = o.id
                        occEntities += HabitOccurrence(
                            id = o.id,
                            habitId = h.id,
                            scheduleVersion = o.scheduleVersion,
                            localDate = date,
                            occurrenceStart = o.occurrenceStart,
                            occurrenceEnd = o.occurrenceEnd,
                            expectedCompletionCount = o.expectedCompletionCount,
                            actualCompletionCount = o.actualCompletionCount,
                            status = OccurrenceStatus.valueOf(o.status),
                            timezoneId = o.timezoneId,
                            wasOriginallyMissed = o.wasOriginallyMissed,
                            note = o.note
                        ).toEntity()
                    }
                }
                if (occEntities.isNotEmpty()) dao.upsertOccurrences(occEntities)

                val completionEntities = h.completions.mapNotNull { c ->
                    if (mode == BackupRestoreMode.MERGE && c.id in existingCompletionIds) {
                        null
                    } else {
                        val targetOccId = occIdRemap[c.occurrenceId] ?: c.occurrenceId
                        HabitCompletion(
                            id = c.id,
                            habitId = h.id,
                            occurrenceId = targetOccId,
                            completedAt = c.completedAt,
                            localDate = LocalDate.parse(c.localDate),
                            completionSource = CompletionSource.valueOf(c.completionSource),
                            restored = c.restored,
                            restoredAt = c.restoredAt,
                            note = c.note,
                            moodTag = c.moodTag
                        ).toEntity()
                    }
                }
                if (completionEntities.isNotEmpty()) dao.upsertCompletions(completionEntities)

                val breakEntities = h.streakBreaks.mapNotNull { sb ->
                    if (mode == BackupRestoreMode.MERGE && (h.id to sb.periodKey) in existingBreakKeys) {
                        null
                    } else {
                        StreakBreak(
                            id = sb.id,
                            habitId = h.id,
                            occurrenceId = sb.occurrenceId?.let { occIdRemap[it] ?: it },
                            periodKey = sb.periodKey,
                            periodDate = LocalDate.parse(sb.periodDate),
                            breakTimestamp = sb.breakTimestamp,
                            reason = sb.reason,
                            targetCount = sb.targetCount,
                            actualCount = sb.actualCount,
                            restored = sb.restored,
                            restoredAt = sb.restoredAt
                        ).toEntity()
                    }
                }
                if (breakEntities.isNotEmpty()) dao.upsertStreakBreaks(breakEntities)
            }

            if (mode == BackupRestoreMode.REPLACE) {
                val widgets = payload.widgetConfigs.map { w ->
                    WidgetConfig(
                        id = w.id,
                        androidWidgetId = w.androidWidgetId,
                        habitId = w.habitId,
                        preset = WidgetThemePreset.valueOf(w.preset),
                        backgroundColor = w.backgroundColor,
                        accentColor = w.accentColor,
                        textColor = w.textColor,
                        shape = WidgetShape.valueOf(w.shape),
                        cornerRadiusDp = w.cornerRadiusDp,
                        showIcon = w.showIcon,
                        showStreak = w.showStreak,
                        showStatusLabel = w.showStatusLabel,
                        compactMode = w.compactMode,
                        completedAppearance = CompletedAppearance.valueOf(w.completedAppearance),
                        customSettingsJson = w.customSettingsJson,
                        widgetMode = runCatching { WidgetMode.valueOf(w.widgetMode) }
                            .getOrDefault(WidgetMode.SINGLE_HABIT)
                    ).toEntity()
                }
                if (widgets.isNotEmpty()) dao.upsertWidgetConfigs(widgets)

                val audits = payload.auditEvents.map { a ->
                    AuditEvent(
                        id = a.id,
                        habitId = a.habitId,
                        habitNameSnapshot = a.habitNameSnapshot,
                        eventType = AuditEventType.valueOf(a.eventType),
                        details = a.details,
                        timestamp = a.timestamp,
                        localDate = LocalDate.parse(a.localDate)
                    ).toEntity()
                }
                if (audits.isNotEmpty()) dao.insertAuditEvents(audits)
            }
        }

        if (mode == BackupRestoreMode.REPLACE) {
            settingsRepository.applyImportedPreferences(
                AppPreferences(
                    themeMode = runCatching { AppThemeMode.valueOf(payload.preferences.themeMode) }
                        .getOrDefault(AppThemeMode.DARK),
                    defaultWeekStartDay = runCatching { DayOfWeek.valueOf(payload.preferences.defaultWeekStartDay) }
                        .getOrDefault(DayOfWeek.MONDAY),
                    defaultSnoozeMinutes = payload.preferences.defaultSnoozeMinutes,
                    reducedMotionOverride = payload.preferences.reducedMotionOverride
                )
            )
        }

        habitRepository.logAuditEvent(
            habitId = null,
            habitNameSnapshot = "Backup",
            eventType = AuditEventType.BACKUP_IMPORTED,
            details = "Imported ${payload.habits.size} habits (${if (mode == BackupRestoreMode.MERGE) "Merge" else "Replace"})"
        )
    }

    suspend fun exportStatisticsCsv(): String {
        val bundles = dao.getAllHabitBundles().map { it.toDomain() }
        val now = timeProvider.instant()
        val zone = timeProvider.zoneId()
        val sb = StringBuilder()
        sb.appendLine(
            "habit_id,habit_name,category,habit_status,local_date,occurrence_status,expected_count,actual_count,was_originally_missed,completion_sources,current_streak,longest_streak,completion_rate_pct"
        )
        for (bundle in bundles) {
            val eval = StreakEngine.evaluate(bundle, now, zone)
            val sourcesByDate = bundle.completions.groupBy { it.localDate }
            val ratePct = "%.1f".format(eval.metrics.completionPercentage * 100f)
            val dates = eval.occurrencesByDate.keys.sorted()
            if (dates.isEmpty()) {
                sb.appendLine(
                    listOf(
                        csvCell(bundle.habit.id),
                        csvCell(bundle.habit.name),
                        csvCell(bundle.habit.category),
                        bundle.habit.status.name,
                        "",
                        "NO_DATA",
                        "0",
                        "0",
                        "false",
                        "",
                        eval.metrics.currentStreak.toString(),
                        eval.metrics.longestStreak.toString(),
                        ratePct
                    ).joinToString(",")
                )
            } else {
                for (date in dates) {
                    val occ = eval.occurrencesByDate.getValue(date)
                    val sources = sourcesByDate[date].orEmpty().joinToString("|") { it.completionSource.name }
                    sb.appendLine(
                        listOf(
                            csvCell(bundle.habit.id),
                            csvCell(bundle.habit.name),
                            csvCell(bundle.habit.category),
                            bundle.habit.status.name,
                            date.toString(),
                            occ.status.name,
                            occ.expectedCompletionCount.toString(),
                            occ.actualCompletionCount.toString(),
                            occ.wasOriginallyMissed.toString(),
                            csvCell(sources),
                            eval.metrics.currentStreak.toString(),
                            eval.metrics.longestStreak.toString(),
                            ratePct
                        ).joinToString(",")
                    )
                }
            }
        }
        return sb.toString()
    }

    private fun csvCell(raw: String): String {
        val escaped = raw.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    private fun validatePayload(payload: KairoBackupPayload) {
        for (h in payload.habits) {
            require(h.id.isNotBlank() && h.name.isNotBlank()) { "Habit entry missing id or name" }
            LocalDate.parse(h.createdAt)
            LocalDate.parse(h.startDate)
            h.endDate?.let(LocalDate::parse)
            HabitStatus.valueOf(h.status)
            TimezoneMode.valueOf(h.timezoneMode)
            require(h.schedules.isNotEmpty()) { "Habit ${h.name} missing schedule" }
            h.schedules.forEach {
                FrequencyType.valueOf(it.frequencyType)
                LocalDate.parse(it.effectiveFrom)
            }
        }
    }

    private fun buildPreview(
        version: Int,
        encrypted: Boolean,
        payload: KairoBackupPayload
    ): BackupPreviewSummary {
        val allDates = payload.habits.flatMap { h ->
            h.occurrences.map { it.localDate } + h.completions.map { it.localDate }
        }.sorted()

        return BackupPreviewSummary(
            formatVersion = version,
            encrypted = encrypted,
            exportedAtMillis = payload.exportedAtMillis,
            habitCount = payload.habits.size,
            scheduleCount = payload.habits.sumOf { it.schedules.size },
            completionCount = payload.habits.sumOf { it.completions.size },
            missedCount = payload.habits.sumOf { h ->
                h.occurrences.count { it.status == OccurrenceStatus.MISSED.name }
            },
            restoredCount = payload.habits.sumOf { h ->
                h.occurrences.count { it.status == OccurrenceStatus.RESTORED.name }
            },
            streakBreakCount = payload.habits.sumOf { it.streakBreaks.size },
            reminderCount = payload.habits.sumOf { it.reminders.size },
            earliestDate = allDates.firstOrNull(),
            latestDate = allDates.lastOrNull()
        )
    }

    private fun encryptPayload(plainJson: String, password: String): KairoBackupEnvelope {
        val random = SecureRandom()
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val key = deriveAesKey(password, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val cipherBytes = cipher.doFinal(plainJson.toByteArray(StandardCharsets.UTF_8))

        val encoder = Base64.getEncoder()
        return KairoBackupEnvelope(
            formatVersion = CURRENT_FORMAT_VERSION,
            encrypted = true,
            saltBase64 = encoder.encodeToString(salt),
            ivBase64 = encoder.encodeToString(iv),
            payload = encoder.encodeToString(cipherBytes)
        )
    }

    private fun decryptPayload(envelope: KairoBackupEnvelope, password: String): String {
        val decoder = Base64.getDecoder()
        val salt = decoder.decode(requireNotNull(envelope.saltBase64) { "Missing salt" })
        val iv = decoder.decode(requireNotNull(envelope.ivBase64) { "Missing IV" })
        val cipherBytes = decoder.decode(envelope.payload)

        val key = deriveAesKey(password, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        val plainBytes = cipher.doFinal(cipherBytes)
        return String(plainBytes, StandardCharsets.UTF_8)
    }

    private fun deriveAesKey(password: String, salt: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        val secret = factory.generateSecret(spec)
        return SecretKeySpec(secret.encoded, "AES")
    }

    companion object {
        const val CURRENT_FORMAT_VERSION = 1
        private const val PBKDF2_ITERATIONS = 120_000
    }
}
