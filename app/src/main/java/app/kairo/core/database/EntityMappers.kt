package app.kairo.core.database

import app.kairo.core.model.AuditEvent
import app.kairo.core.model.Habit
import app.kairo.core.model.HabitBundle
import app.kairo.core.model.HabitCompletion
import app.kairo.core.model.HabitOccurrence
import app.kairo.core.model.HabitReminder
import app.kairo.core.model.HabitSchedule
import app.kairo.core.model.PausePeriod
import app.kairo.core.model.StreakBreak
import app.kairo.core.model.TimeWindow
import app.kairo.core.model.WeekdayMask
import app.kairo.core.model.WidgetConfig
import java.time.DayOfWeek

fun HabitEntity.toDomain(): Habit = Habit(
    id = id,
    name = name,
    description = description,
    iconName = iconName,
    colorHex = colorHex,
    category = category,
    notes = notes,
    createdAt = createdAt,
    startDate = startDate,
    endDate = endDate,
    status = status,
    sortOrder = sortOrder,
    timezoneMode = timezoneMode,
    timezoneId = timezoneId,
    createdTimestamp = createdTimestamp,
    updatedTimestamp = updatedTimestamp,
    cue = cue,
    closeReminderMinutes = closeReminderMinutes
)

fun Habit.toEntity(): HabitEntity = HabitEntity(
    id = id,
    name = name,
    description = description,
    iconName = iconName,
    colorHex = colorHex,
    category = category,
    notes = notes,
    createdAt = createdAt,
    startDate = startDate,
    endDate = endDate,
    status = status,
    sortOrder = sortOrder,
    timezoneMode = timezoneMode,
    timezoneId = timezoneId,
    createdTimestamp = createdTimestamp,
    updatedTimestamp = updatedTimestamp,
    cue = cue,
    closeReminderMinutes = closeReminderMinutes
)

fun ScheduleEntity.toDomain(): HabitSchedule = HabitSchedule(
    id = id,
    habitId = habitId,
    frequencyType = frequencyType,
    selectedWeekdays = WeekdayMask.decode(selectedWeekdaysMask),
    secondWeekdays = WeekdayMask.decode(secondWeekdaysMask),
    cycleWeeks = cycleWeeks,
    weeklyTarget = weeklyTarget,
    intervalDays = intervalDays,
    dailyTargetCount = dailyTargetCount,
    weekStartDay = DayOfWeek.of(weekStartDay.coerceIn(1, 7)),
    effectiveFrom = effectiveFrom,
    effectiveUntil = effectiveUntil,
    scheduleVersion = scheduleVersion
)

fun HabitSchedule.toEntity(): ScheduleEntity = ScheduleEntity(
    id = id,
    habitId = habitId,
    frequencyType = frequencyType,
    selectedWeekdaysMask = WeekdayMask.encode(selectedWeekdays),
    secondWeekdaysMask = WeekdayMask.encode(secondWeekdays),
    cycleWeeks = cycleWeeks,
    weeklyTarget = weeklyTarget,
    intervalDays = intervalDays,
    dailyTargetCount = dailyTargetCount,
    weekStartDay = weekStartDay.value,
    effectiveFrom = effectiveFrom,
    effectiveUntil = effectiveUntil,
    scheduleVersion = scheduleVersion
)

fun TimeWindowEntity.toDomain(): TimeWindow = TimeWindow(
    id = id,
    habitId = habitId,
    startTime = startTime,
    endTime = endTime,
    strictMode = strictMode,
    enabled = enabled,
    sortOrder = sortOrder
)

fun TimeWindow.toEntity(): TimeWindowEntity = TimeWindowEntity(
    id = id,
    habitId = habitId,
    startTime = startTime,
    endTime = endTime,
    strictMode = strictMode,
    enabled = enabled,
    sortOrder = sortOrder
)

fun PausePeriodEntity.toDomain(): PausePeriod = PausePeriod(
    id = id,
    habitId = habitId,
    startDate = startDate,
    endDate = endDate,
    reason = reason,
    createdAt = createdAt
)

fun PausePeriod.toEntity(): PausePeriodEntity = PausePeriodEntity(
    id = id,
    habitId = habitId,
    startDate = startDate,
    endDate = endDate,
    reason = reason,
    createdAt = createdAt
)

fun OccurrenceEntity.toDomain(): HabitOccurrence = HabitOccurrence(
    id = id,
    habitId = habitId,
    scheduleVersion = scheduleVersion,
    localDate = localDate,
    occurrenceStart = occurrenceStart,
    occurrenceEnd = occurrenceEnd,
    expectedCompletionCount = expectedCompletionCount,
    actualCompletionCount = actualCompletionCount,
    status = status,
    timezoneId = timezoneId,
    wasOriginallyMissed = wasOriginallyMissed,
    note = note
)

fun HabitOccurrence.toEntity(): OccurrenceEntity = OccurrenceEntity(
    id = id,
    habitId = habitId,
    scheduleVersion = scheduleVersion,
    localDate = localDate,
    occurrenceStart = occurrenceStart,
    occurrenceEnd = occurrenceEnd,
    expectedCompletionCount = expectedCompletionCount,
    actualCompletionCount = actualCompletionCount,
    status = status,
    timezoneId = timezoneId,
    wasOriginallyMissed = wasOriginallyMissed,
    note = note
)

fun CompletionEntity.toDomain(): HabitCompletion = HabitCompletion(
    id = id,
    habitId = habitId,
    occurrenceId = occurrenceId,
    completedAt = completedAt,
    localDate = localDate,
    completionSource = completionSource,
    restored = restored,
    restoredAt = restoredAt,
    note = note,
    moodTag = moodTag
)

fun HabitCompletion.toEntity(): CompletionEntity = CompletionEntity(
    id = id,
    habitId = habitId,
    occurrenceId = occurrenceId,
    completedAt = completedAt,
    localDate = localDate,
    completionSource = completionSource,
    restored = restored,
    restoredAt = restoredAt,
    note = note,
    moodTag = moodTag
)

fun StreakBreakEntity.toDomain(): StreakBreak = StreakBreak(
    id = id,
    habitId = habitId,
    occurrenceId = occurrenceId,
    periodKey = periodKey,
    periodDate = periodDate,
    breakTimestamp = breakTimestamp,
    reason = reason,
    targetCount = targetCount,
    actualCount = actualCount,
    restored = restored,
    restoredAt = restoredAt
)

fun StreakBreak.toEntity(): StreakBreakEntity = StreakBreakEntity(
    id = id,
    habitId = habitId,
    occurrenceId = occurrenceId,
    periodKey = periodKey,
    periodDate = periodDate,
    breakTimestamp = breakTimestamp,
    reason = reason,
    targetCount = targetCount,
    actualCount = actualCount,
    restored = restored,
    restoredAt = restoredAt
)

fun ReminderEntity.toDomain(): HabitReminder = HabitReminder(
    id = id,
    habitId = habitId,
    reminderTime = reminderTime,
    reminderDays = WeekdayMask.decode(reminderDaysMask),
    enabled = enabled,
    customTitle = customTitle,
    customMessage = customMessage,
    soundEnabled = soundEnabled,
    vibrationEnabled = vibrationEnabled,
    ongoingUntilCompleted = ongoingUntilCompleted,
    snoozeDurationMinutes = snoozeDurationMinutes,
    callEnabled = callEnabled
)

fun HabitReminder.toEntity(): ReminderEntity = ReminderEntity(
    id = id,
    habitId = habitId,
    reminderTime = reminderTime,
    reminderDaysMask = WeekdayMask.encode(reminderDays),
    enabled = enabled,
    customTitle = customTitle,
    customMessage = customMessage,
    soundEnabled = soundEnabled,
    vibrationEnabled = vibrationEnabled,
    ongoingUntilCompleted = ongoingUntilCompleted,
    snoozeDurationMinutes = snoozeDurationMinutes,
    callEnabled = callEnabled
)

fun WidgetConfigEntity.toDomain(): WidgetConfig = WidgetConfig(
    id = id,
    androidWidgetId = androidWidgetId,
    habitId = habitId,
    preset = preset,
    backgroundColor = backgroundColor,
    accentColor = accentColor,
    textColor = textColor,
    shape = shape,
    cornerRadiusDp = cornerRadiusDp,
    showIcon = showIcon,
    showStreak = showStreak,
    showStatusLabel = showStatusLabel,
    compactMode = compactMode,
    completedAppearance = completedAppearance,
    customSettingsJson = customSettingsJson,
    widgetMode = widgetMode
)

fun WidgetConfig.toEntity(): WidgetConfigEntity = WidgetConfigEntity(
    id = id,
    androidWidgetId = androidWidgetId,
    habitId = habitId,
    preset = preset,
    backgroundColor = backgroundColor,
    accentColor = accentColor,
    textColor = textColor,
    shape = shape,
    cornerRadiusDp = cornerRadiusDp,
    showIcon = showIcon,
    showStreak = showStreak,
    showStatusLabel = showStatusLabel,
    compactMode = compactMode,
    completedAppearance = completedAppearance,
    customSettingsJson = customSettingsJson,
    widgetMode = widgetMode
)

fun AuditEventEntity.toDomain(): AuditEvent = AuditEvent(
    id = id,
    habitId = habitId,
    habitNameSnapshot = habitNameSnapshot,
    eventType = eventType,
    details = details,
    timestamp = timestamp,
    localDate = localDate
)

fun AuditEvent.toEntity(): AuditEventEntity = AuditEventEntity(
    id = id,
    habitId = habitId,
    habitNameSnapshot = habitNameSnapshot,
    eventType = eventType,
    details = details,
    timestamp = timestamp,
    localDate = localDate
)

fun HabitBundleRelation.toDomain(): HabitBundle = HabitBundle(
    habit = habit.toDomain(),
    schedules = schedules.map { it.toDomain() }.sortedBy { it.scheduleVersion },
    timeWindows = timeWindows.map { it.toDomain() }.sortedBy { it.sortOrder },
    pausePeriods = pausePeriods.map { it.toDomain() }.sortedBy { it.startDate },
    occurrences = occurrences.map { it.toDomain() }.sortedBy { it.localDate },
    completions = completions.map { it.toDomain() }.sortedBy { it.completedAt },
    streakBreaks = streakBreaks.map { it.toDomain() }.sortedByDescending { it.periodDate },
    reminders = reminders.map { it.toDomain() }.sortedBy { it.reminderTime }
)
