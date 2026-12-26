package app.kairo.core.scheduling

import app.kairo.core.model.FrequencyType
import app.kairo.core.model.Habit
import app.kairo.core.model.HabitBundle
import app.kairo.core.model.HabitCompletion
import app.kairo.core.model.HabitMetrics
import app.kairo.core.model.HabitOccurrence
import app.kairo.core.model.HabitSchedule
import app.kairo.core.model.HabitStatus
import app.kairo.core.model.OccurrenceStatus
import app.kairo.core.model.RestorationPreview
import app.kairo.core.model.StreakBreak
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.min

data class WeeklyProgressSnapshot(
    val weekStart: LocalDate,
    val weekEnd: LocalDate,
    val completedCount: Int,
    val targetCount: Int
)

data class EvaluatedHabitState(
    val habit: Habit,
    val activeDate: LocalDate,
    val activeSchedule: HabitSchedule?,
    val activeStatus: OccurrenceStatus,
    val isScheduledOnActiveDate: Boolean,
    val canCompleteNow: Boolean,
    val canUndoNow: Boolean,
    val actionBlockReason: String?,
    val occurrencesByDate: Map<LocalDate, HabitOccurrence>,
    val streakBreaks: List<StreakBreak>,
    val metrics: HabitMetrics,
    val weeklyProgress: WeeklyProgressSnapshot?,
    val activeExpectedCount: Int = 1,
    val activeActualCount: Int = 0,
    val activeWindowClosesAtMillis: Long? = null
)

object StreakEngine {

    fun evaluate(
        bundle: HabitBundle,
        now: Instant,
        systemZone: ZoneId
    ): EvaluatedHabitState {
        val habit = bundle.habit
        val zone = habit.resolveZone(systemZone)
        val today = now.atZone(zone).toLocalDate()
        val activeDate = ScheduleEvaluator.resolveActiveOccurrenceDate(
            habit = habit,
            schedules = bundle.schedules,
            windows = bundle.timeWindows,
            now = now,
            systemZone = systemZone
        )

        val upperBoundDate = habit.endDate?.let { end -> minOf(end, maxOf(today, activeDate)) } ?: maxOf(today, activeDate)

        val existingOccByDate = bundle.occurrences.associateBy { it.localDate }
        val existingBreaksByKey = bundle.streakBreaks.associateBy { it.periodKey }
        val computedOccurrences = linkedMapOf<LocalDate, HabitOccurrence>()

        if (!habit.startDate.isAfter(upperBoundDate)) {
            var cursor = habit.startDate
            while (!cursor.isAfter(upperBoundDate)) {
                val schedule = ScheduleEvaluator.scheduleForDate(bundle.schedules, cursor)
                if (schedule != null && ScheduleEvaluator.isScheduledDay(habit, schedule, cursor)) {
                    val persisted = existingOccByDate[cursor]
                    val bounds = ScheduleEvaluator.computeOccurrenceBounds(cursor, bundle.timeWindows, zone)
                    val status = ScheduleEvaluator.evaluateOccurrenceStatus(
                        date = cursor,
                        habit = habit,
                        schedule = schedule,
                        windows = bundle.timeWindows,
                        pausePeriods = bundle.pausePeriods,
                        persisted = persisted,
                        now = now,
                        zoneId = zone
                    )
                    val expected = persisted?.expectedCompletionCount ?: schedule.dailyTargetCount.coerceAtLeast(1)
                    val actual = persisted?.actualCompletionCount ?: 0
                    val wasOriginallyMissed = persisted?.wasOriginallyMissed == true ||
                        (status == OccurrenceStatus.MISSED)
                    computedOccurrences[cursor] = HabitOccurrence(
                        id = persisted?.id ?: "occ_${habit.id}_$cursor",
                        habitId = habit.id,
                        scheduleVersion = persisted?.scheduleVersion ?: schedule.scheduleVersion,
                        localDate = cursor,
                        occurrenceStart = bounds.start.toEpochMilli(),
                        occurrenceEnd = bounds.end.toEpochMilli(),
                        expectedCompletionCount = expected,
                        actualCompletionCount = actual,
                        status = status,
                        timezoneId = persisted?.timezoneId ?: zone.id,
                        wasOriginallyMissed = wasOriginallyMissed,
                        note = persisted?.note.orEmpty()
                    )
                }
                cursor = cursor.plusDays(1)
            }
        }

        val activeSchedule = ScheduleEvaluator.scheduleForDate(bundle.schedules, activeDate)
        val isScheduledOnActiveDate = activeSchedule != null &&
            ScheduleEvaluator.isScheduledDay(habit, activeSchedule, activeDate)
        val activeOccurrence = computedOccurrences[activeDate]

        val isPausedActive = ScheduleEvaluator.isPausedOnDate(habit, bundle.pausePeriods, activeDate) ||
            habit.status == HabitStatus.ARCHIVED
        val activeStatus = when {
            habit.status == HabitStatus.ARCHIVED -> OccurrenceStatus.PAUSED
            activeOccurrence != null -> activeOccurrence.status
            isPausedActive -> OccurrenceStatus.PAUSED
            else -> OccurrenceStatus.UPCOMING
        }

        val activeBounds = ScheduleEvaluator.computeOccurrenceBounds(activeDate, bundle.timeWindows, zone)
        val activeExpected = activeOccurrence?.expectedCompletionCount ?: activeSchedule?.dailyTargetCount ?: 1
        val activeActual = activeOccurrence?.actualCompletionCount ?: 0
        val alreadyDoneToday = activeStatus == OccurrenceStatus.COMPLETED || activeStatus == OccurrenceStatus.RESTORED

        val canUndoNow = !isPausedActive && activeOccurrence != null && activeActual > 0 &&
            activeStatus != OccurrenceStatus.EXCUSED

        var blockReason: String? = null
        val canCompleteNow = when {
            habit.status == HabitStatus.ARCHIVED -> {
                blockReason = "Habit is archived"
                false
            }
            isPausedActive -> {
                blockReason = "Habit is paused"
                false
            }
            !isScheduledOnActiveDate -> {
                blockReason = "Not scheduled today"
                false
            }
            alreadyDoneToday -> false
            activeStatus == OccurrenceStatus.EXCUSED -> {
                blockReason = "Excused for today"
                false
            }
            activeBounds.hasStrictWindow && !ScheduleEvaluator.isInsidePermittedCompletionTime(activeBounds, now) -> {
                blockReason = if (!now.isBefore(activeBounds.end)) {
                    "Completion window closed"
                } else {
                    "Outside completion window"
                }
                false
            }
            else -> true
        }

        val streakResult = computeStreaksAndBreaks(
            habit = habit,
            schedules = bundle.schedules,
            occurrences = computedOccurrences,
            pausePeriods = bundle.pausePeriods,
            existingBreaksByKey = existingBreaksByKey,
            completions = bundle.completions,
            activeDate = activeDate,
            today = today,
            now = now,
            zone = zone
        )

        val currentSchedule = ScheduleEvaluator.scheduleForDate(bundle.schedules, activeDate)
        val isWeeklyTarget = currentSchedule?.frequencyType == FrequencyType.WEEKLY_TARGET
        val weeklyProgress = if (isWeeklyTarget) {
            val scheduleNonNull = currentSchedule!!
            val wStart = ScheduleEvaluator.weekStart(activeDate, currentSchedule.weekStartDay)
            val wEnd = wStart.plusDays(6)
            val completedInWeek = countWeekSuccesses(wStart, wEnd, computedOccurrences)
            val effectiveTarget = computeEffectiveWeeklyTarget(
                habit = habit,
                baseTarget = currentSchedule.weeklyTarget,
                weekStart = wStart,
                weekEnd = wEnd,
                pausePeriods = bundle.pausePeriods,
                occurrences = computedOccurrences
            )
            WeeklyProgressSnapshot(
                weekStart = wStart,
                weekEnd = wEnd,
                completedCount = completedInWeek,
                targetCount = effectiveTarget
            )
        } else null

        val lastCompletionInstant = bundle.completions.maxOfOrNull { it.completedAt }
        val lastBreak = streakResult.breaks.filter { !it.restored }.maxByOrNull { it.periodDate }
            ?: streakResult.breaks.maxByOrNull { it.periodDate }

        val metrics = HabitMetrics(
            currentStreak = streakResult.currentStreak,
            longestStreak = streakResult.longestStreak,
            totalCompletions = streakResult.totalCompletions,
            totalMissed = streakResult.totalMissed,
            totalRestored = streakResult.totalRestored,
            successfulPeriods = streakResult.successfulPeriods,
            completionPercentage = streakResult.completionPercentage,
            lastCompletionInstant = lastCompletionInstant,
            lastStreakBreak = lastBreak,
            currentWeekCompleted = weeklyProgress?.completedCount ?: 0,
            currentWeekTarget = weeklyProgress?.targetCount ?: 0,
            isWeeklyTargetHabit = isWeeklyTarget,
            consistency14d = streakResult.consistency14d
        )

        val openStrictClosesAt = if (canCompleteNow && activeBounds.hasStrictWindow) {
            activeBounds.windowBounds
                .filter { it.window.strictMode && !now.isBefore(it.start) && now.isBefore(it.end) }
                .maxOfOrNull { it.end.toEpochMilli() }
                ?: activeBounds.end.toEpochMilli()
        } else null

        return EvaluatedHabitState(
            habit = habit,
            activeDate = activeDate,
            activeSchedule = activeSchedule,
            activeStatus = activeStatus,
            isScheduledOnActiveDate = isScheduledOnActiveDate,
            canCompleteNow = canCompleteNow,
            canUndoNow = canUndoNow,
            actionBlockReason = blockReason,
            occurrencesByDate = computedOccurrences,
            streakBreaks = streakResult.breaks,
            metrics = metrics,
            weeklyProgress = weeklyProgress,
            activeExpectedCount = activeExpected.coerceAtLeast(1),
            activeActualCount = activeActual,
            activeWindowClosesAtMillis = openStrictClosesAt
        )
    }

    fun previewRestoration(
        bundle: HabitBundle,
        targetDate: LocalDate,
        now: Instant,
        systemZone: ZoneId
    ): RestorationPreview {
        val currentEval = evaluate(bundle, now, systemZone)
        val zone = bundle.habit.resolveZone(systemZone)
        val today = now.atZone(zone).toLocalDate()
        val occ = currentEval.occurrencesByDate[targetDate]

        if (targetDate.isAfter(today)) {
            return RestorationPreview(
                targetDate = targetDate,
                canRestore = false,
                reasonIfBlocked = "Future dates cannot be restored",
                previousStreak = currentEval.metrics.currentStreak,
                projectedStreak = currentEval.metrics.currentStreak,
                previousLongestStreak = currentEval.metrics.longestStreak,
                projectedLongestStreak = currentEval.metrics.longestStreak,
                healedBreakCount = 0
            )
        }
        val schedule = ScheduleEvaluator.scheduleForDate(bundle.schedules, targetDate)
        if (schedule == null || !ScheduleEvaluator.isScheduledDay(bundle.habit, schedule, targetDate)) {
            return RestorationPreview(
                targetDate = targetDate,
                canRestore = false,
                reasonIfBlocked = "Habit was not scheduled on $targetDate",
                previousStreak = currentEval.metrics.currentStreak,
                projectedStreak = currentEval.metrics.currentStreak,
                previousLongestStreak = currentEval.metrics.longestStreak,
                projectedLongestStreak = currentEval.metrics.longestStreak,
                healedBreakCount = 0
            )
        }
        if (occ?.status == OccurrenceStatus.COMPLETED || occ?.status == OccurrenceStatus.RESTORED) {
            return RestorationPreview(
                targetDate = targetDate,
                canRestore = false,
                reasonIfBlocked = "Already completed on $targetDate",
                previousStreak = currentEval.metrics.currentStreak,
                projectedStreak = currentEval.metrics.currentStreak,
                previousLongestStreak = currentEval.metrics.longestStreak,
                projectedLongestStreak = currentEval.metrics.longestStreak,
                healedBreakCount = 0
            )
        }
        if (occ?.status == OccurrenceStatus.PAUSED) {
            return RestorationPreview(
                targetDate = targetDate,
                canRestore = false,
                reasonIfBlocked = "Habit was paused on $targetDate",
                previousStreak = currentEval.metrics.currentStreak,
                projectedStreak = currentEval.metrics.currentStreak,
                previousLongestStreak = currentEval.metrics.longestStreak,
                projectedLongestStreak = currentEval.metrics.longestStreak,
                healedBreakCount = 0
            )
        }

        val simulatedOcc = (occ ?: HabitOccurrence(
            id = "occ_${bundle.habit.id}_$targetDate",
            habitId = bundle.habit.id,
            scheduleVersion = schedule.scheduleVersion,
            localDate = targetDate,
            occurrenceStart = 0L,
            occurrenceEnd = 0L,
            expectedCompletionCount = schedule.dailyTargetCount,
            actualCompletionCount = 0,
            status = OccurrenceStatus.MISSED,
            timezoneId = zone.id,
            wasOriginallyMissed = true
        )).copy(
            actualCompletionCount = schedule.dailyTargetCount,
            status = OccurrenceStatus.RESTORED,
            wasOriginallyMissed = true
        )

        val updatedOccurrences = bundle.occurrences
            .filterNot { it.localDate == targetDate } + simulatedOcc
        val simulatedBundle = bundle.copy(occurrences = updatedOccurrences)
        val projectedEval = evaluate(simulatedBundle, now, systemZone)

        val activeBreaksBefore = currentEval.streakBreaks.count { !it.restored }
        val activeBreaksAfter = projectedEval.streakBreaks.count { !it.restored }
        val healedCount = (activeBreaksBefore - activeBreaksAfter).coerceAtLeast(0)

        return RestorationPreview(
            targetDate = targetDate,
            canRestore = true,
            reasonIfBlocked = null,
            previousStreak = currentEval.metrics.currentStreak,
            projectedStreak = projectedEval.metrics.currentStreak,
            previousLongestStreak = currentEval.metrics.longestStreak,
            projectedLongestStreak = projectedEval.metrics.longestStreak,
            healedBreakCount = healedCount
        )
    }

    private data class StreakCalculationResult(
        val currentStreak: Int,
        val longestStreak: Int,
        val totalCompletions: Int,
        val totalMissed: Int,
        val totalRestored: Int,
        val successfulPeriods: Int,
        val completionPercentage: Float,
        val consistency14d: Float,
        val breaks: List<StreakBreak>
    )

    private fun computeStreaksAndBreaks(
        habit: Habit,
        schedules: List<HabitSchedule>,
        occurrences: MutableMap<LocalDate, HabitOccurrence>,
        pausePeriods: List<app.kairo.core.model.PausePeriod>,
        existingBreaksByKey: Map<String, StreakBreak>,
        completions: List<HabitCompletion>,
        activeDate: LocalDate,
        today: LocalDate,
        now: Instant,
        zone: ZoneId
    ): StreakCalculationResult {
        val sortedDates = occurrences.keys.sorted()
        var runningStreak = 0
        var longestStreak = 0
        var totalCompletedOrRestored = 0
        var totalRestored = 0
        var totalMissed = 0
        var successfulPeriods = 0
        val resolvedBreaks = linkedMapOf<String, StreakBreak>()

        // Partition contiguous schedule spans by whether the active schedule is WEEKLY_TARGET or day-based.
        var idx = 0
        while (idx < sortedDates.size) {
            val date = sortedDates[idx]
            val occ = occurrences.getValue(date)
            val schedule = ScheduleEvaluator.scheduleForDate(schedules, date)
            if (schedule?.frequencyType == FrequencyType.WEEKLY_TARGET) {
                val weekStart = ScheduleEvaluator.weekStart(date, schedule.weekStartDay)
                val weekEnd = weekStart.plusDays(6)
                val weekDates = mutableListOf<LocalDate>()
                while (idx < sortedDates.size && !sortedDates[idx].isAfter(weekEnd)) {
                    val candidateSchedule = ScheduleEvaluator.scheduleForDate(schedules, sortedDates[idx])
                    if (candidateSchedule?.frequencyType == FrequencyType.WEEKLY_TARGET) {
                        weekDates += sortedDates[idx]
                        idx++
                    } else {
                        break
                    }
                }

                val weekSuccessCount = weekDates.count { d ->
                    val s = occurrences.getValue(d).status
                    s == OccurrenceStatus.COMPLETED || s == OccurrenceStatus.RESTORED
                }
                val weekRestoredCount = weekDates.count { d ->
                    occurrences.getValue(d).status == OccurrenceStatus.RESTORED
                }
                totalCompletedOrRestored += weekSuccessCount
                totalRestored += weekRestoredCount

                val effectiveTarget = computeEffectiveWeeklyTarget(
                    habit = habit,
                    baseTarget = schedule.weeklyTarget,
                    weekStart = weekStart,
                    weekEnd = weekEnd,
                    pausePeriods = pausePeriods,
                    occurrences = occurrences
                )

                val periodFinished = isWeeklyPeriodFinished(
                    weekEnd = weekEnd,
                    habitEndDate = habit.endDate,
                    today = today,
                    occurrences = occurrences,
                    now = now,
                    zone = zone
                )
                val periodKey = "W:$weekStart..$weekEnd"
                val existingBreak = existingBreaksByKey[periodKey]

                if (effectiveTarget == 0) {
                    for (d in weekDates) {
                        val dayOcc = occurrences[d]
                        if (dayOcc != null && dayOcc.status == OccurrenceStatus.MISSED) {
                            occurrences[d] = dayOcc.copy(status = OccurrenceStatus.UPCOMING, wasOriginallyMissed = false)
                        }
                    }
                    if (existingBreak != null && !existingBreak.restored) {
                        resolvedBreaks[periodKey] = existingBreak.copy(
                            restored = true,
                            restoredAt = existingBreak.restoredAt ?: now.toEpochMilli()
                        )
                    }
                } else if (weekSuccessCount >= effectiveTarget) {
                    for (d in weekDates) {
                        val dayOcc = occurrences[d]
                        if (dayOcc != null && dayOcc.status == OccurrenceStatus.MISSED) {
                            occurrences[d] = dayOcc.copy(status = OccurrenceStatus.UPCOMING, wasOriginallyMissed = false)
                        }
                    }
                    runningStreak += 1
                    successfulPeriods += 1
                    if (runningStreak > longestStreak) longestStreak = runningStreak
                    if (existingBreak != null) {
                        resolvedBreaks[periodKey] = existingBreak.copy(
                            restored = true,
                            restoredAt = existingBreak.restoredAt ?: now.toEpochMilli()
                        )
                    }
                } else if (periodFinished) {
                    runningStreak = 0
                    totalMissed += 1
                    resolvedBreaks[periodKey] = StreakBreak(
                        id = existingBreak?.id ?: UUID.nameUUIDFromBytes("${habit.id}:$periodKey".toByteArray()).toString(),
                        habitId = habit.id,
                        occurrenceId = weekDates.lastOrNull()?.let { occurrences[it]?.id },
                        periodKey = periodKey,
                        periodDate = weekEnd,
                        breakTimestamp = existingBreak?.breakTimestamp ?: occurrences[weekDates.lastOrNull()]?.occurrenceEnd ?: now.toEpochMilli(),
                        reason = "Completed $weekSuccessCount of $effectiveTarget weekly target",
                        targetCount = effectiveTarget,
                        actualCount = weekSuccessCount,
                        restored = false,
                        restoredAt = null
                    )
                } else {
                    for (d in weekDates) {
                        if (d != activeDate) {
                            val dayOcc = occurrences[d]
                            if (dayOcc != null && dayOcc.status == OccurrenceStatus.MISSED) {
                                occurrences[d] = dayOcc.copy(status = OccurrenceStatus.UPCOMING, wasOriginallyMissed = false)
                            }
                        }
                    }
                }
            } else {
                idx++
                val periodKey = date.toString()
                val existingBreak = existingBreaksByKey[periodKey]
                when (occ.status) {
                    OccurrenceStatus.COMPLETED -> {
                        totalCompletedOrRestored += 1
                        successfulPeriods += 1
                        runningStreak += 1
                        if (runningStreak > longestStreak) longestStreak = runningStreak
                        if (existingBreak != null) {
                            resolvedBreaks[periodKey] = existingBreak.copy(
                                restored = true,
                                restoredAt = existingBreak.restoredAt ?: now.toEpochMilli()
                            )
                        }
                    }
                    OccurrenceStatus.RESTORED -> {
                        totalCompletedOrRestored += 1
                        totalRestored += 1
                        successfulPeriods += 1
                        runningStreak += 1
                        if (runningStreak > longestStreak) longestStreak = runningStreak
                        resolvedBreaks[periodKey] = StreakBreak(
                            id = existingBreak?.id ?: UUID.nameUUIDFromBytes("${habit.id}:$periodKey".toByteArray()).toString(),
                            habitId = habit.id,
                            occurrenceId = occ.id,
                            periodKey = periodKey,
                            periodDate = date,
                            breakTimestamp = existingBreak?.breakTimestamp ?: occ.occurrenceEnd,
                            reason = existingBreak?.reason ?: "Missed occurrence",
                            targetCount = occ.expectedCompletionCount,
                            actualCount = existingBreak?.actualCount ?: 0,
                            restored = true,
                            restoredAt = existingBreak?.restoredAt ?: now.toEpochMilli()
                        )
                    }
                    OccurrenceStatus.MISSED -> {
                        totalMissed += 1
                        runningStreak = 0
                        resolvedBreaks[periodKey] = StreakBreak(
                            id = existingBreak?.id ?: UUID.nameUUIDFromBytes("${habit.id}:$periodKey".toByteArray()).toString(),
                            habitId = habit.id,
                            occurrenceId = occ.id,
                            periodKey = periodKey,
                            periodDate = date,
                            breakTimestamp = existingBreak?.breakTimestamp ?: occ.occurrenceEnd,
                            reason = if (occ.expectedCompletionCount > 1) {
                                "Completed ${occ.actualCompletionCount} of ${occ.expectedCompletionCount}"
                            } else {
                                "Completion window expired without completion"
                            },
                            targetCount = occ.expectedCompletionCount,
                            actualCount = occ.actualCompletionCount,
                            restored = false,
                            restoredAt = null
                        )
                    }
                    OccurrenceStatus.PAUSED,
                    OccurrenceStatus.EXCUSED,
                    OccurrenceStatus.UPCOMING,
                    OccurrenceStatus.AVAILABLE -> {
                        // Preserves running streak without incrementing or breaking
                    }
                }
            }
        }

        // Preserve any historical breaks that fell outside current iteration (e.g. if startDate was pushed forward)
        for ((key, brk) in existingBreaksByKey) {
            if (key !in resolvedBreaks) {
                resolvedBreaks[key] = brk
            }
        }

        val denominator = totalCompletedOrRestored + totalMissed
        val completionPct = if (denominator == 0) {
            0f
        } else {
            (totalCompletedOrRestored.toFloat() / denominator.toFloat()).coerceIn(0f, 1f)
        }

        val totalCompletionEvents = maxOf(totalCompletedOrRestored, completions.size)

        val windowStart = today.minusDays(13)
        var recentDone = 0
        var recentMissed = 0
        for ((d, o) in occurrences) {
            if (!d.isBefore(windowStart) && !d.isAfter(today)) {
                when (o.status) {
                    OccurrenceStatus.COMPLETED, OccurrenceStatus.RESTORED -> recentDone++
                    OccurrenceStatus.MISSED -> recentMissed++
                    else -> Unit
                }
            }
        }
        val recentDenom = recentDone + recentMissed
        val consistency14d = if (recentDenom == 0) completionPct else (recentDone.toFloat() / recentDenom.toFloat()).coerceIn(0f, 1f)

        return StreakCalculationResult(
            currentStreak = runningStreak,
            longestStreak = longestStreak,
            totalCompletions = totalCompletionEvents,
            totalMissed = totalMissed,
            totalRestored = totalRestored,
            successfulPeriods = successfulPeriods,
            completionPercentage = completionPct,
            consistency14d = consistency14d,
            breaks = resolvedBreaks.values.sortedByDescending { it.periodDate }
        )
    }

    private fun countWeekSuccesses(
        weekStart: LocalDate,
        weekEnd: LocalDate,
        occurrences: Map<LocalDate, HabitOccurrence>
    ): Int {
        var count = 0
        var d = weekStart
        while (!d.isAfter(weekEnd)) {
            val status = occurrences[d]?.status
            if (status == OccurrenceStatus.COMPLETED || status == OccurrenceStatus.RESTORED) {
                count++
            }
            d = d.plusDays(1)
        }
        return count
    }

    fun computeEffectiveWeeklyTarget(
        habit: Habit,
        baseTarget: Int,
        weekStart: LocalDate,
        weekEnd: LocalDate,
        pausePeriods: List<app.kairo.core.model.PausePeriod>,
        occurrences: Map<LocalDate, HabitOccurrence>
    ): Int {
        val clippedStart = maxOf(weekStart, habit.startDate)
        val clippedEnd = habit.endDate?.let { minOf(weekEnd, it) } ?: weekEnd
        if (clippedStart.isAfter(clippedEnd)) return 0

        var activeDays = 0
        var excusedDays = 0
        var d = clippedStart
        while (!d.isAfter(clippedEnd)) {
            val isPaused = pausePeriods.any { it.contains(d) } ||
                (habit.status == HabitStatus.PAUSED && pausePeriods.isEmpty() && !d.isBefore(habit.createdAt))
            val occStatus = occurrences[d]?.status
            if (!isPaused && occStatus != OccurrenceStatus.PAUSED) {
                if (occStatus == OccurrenceStatus.EXCUSED) {
                    excusedDays++
                } else {
                    activeDays++
                }
            }
            d = d.plusDays(1)
        }
        if (activeDays == 0) return 0
        val totalEligibleBeforeExcuse = activeDays + excusedDays
        val prorated = if (totalEligibleBeforeExcuse < 7) {
            min(baseTarget, ceil(baseTarget * totalEligibleBeforeExcuse / 7.0).toInt().coerceAtLeast(1))
        } else {
            baseTarget
        }
        return (prorated - excusedDays).coerceIn(0, activeDays)
    }

    private fun isWeeklyPeriodFinished(
        weekEnd: LocalDate,
        habitEndDate: LocalDate?,
        today: LocalDate,
        occurrences: Map<LocalDate, HabitOccurrence>,
        now: Instant,
        zone: ZoneId
    ): Boolean {
        val effectiveEnd = habitEndDate?.let { minOf(weekEnd, it) } ?: weekEnd
        if (today.isAfter(effectiveEnd)) {
            // Check whether effectiveEnd's occurrence (possibly overnight) has fully ended
            val endOcc = occurrences[effectiveEnd]
            return if (endOcc != null) {
                now.toEpochMilli() >= endOcc.occurrenceEnd
            } else {
                val endDayClose = effectiveEnd.plusDays(1).atStartOfDay(zone).toInstant()
                !now.isBefore(endDayClose)
            }
        }
        return false
    }
}
