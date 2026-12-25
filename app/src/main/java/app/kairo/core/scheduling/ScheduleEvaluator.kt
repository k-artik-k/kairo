package app.kairo.core.scheduling

import app.kairo.core.model.FrequencyType
import app.kairo.core.model.Habit
import app.kairo.core.model.HabitOccurrence
import app.kairo.core.model.HabitSchedule
import app.kairo.core.model.HabitStatus
import app.kairo.core.model.OccurrenceStatus
import app.kairo.core.model.PausePeriod
import app.kairo.core.model.TimeWindow
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

data class WindowInstantBounds(
    val window: TimeWindow,
    val start: Instant,
    val end: Instant
)

data class OccurrenceBounds(
    val start: Instant,
    val end: Instant,
    val windowBounds: List<WindowInstantBounds>,
    val hasStrictWindow: Boolean
)

object ScheduleEvaluator {

    fun scheduleForDate(
        schedules: List<HabitSchedule>,
        date: LocalDate
    ): HabitSchedule? {
        return schedules
            .sortedByDescending { it.scheduleVersion }
            .firstOrNull { schedule ->
                !date.isBefore(schedule.effectiveFrom) &&
                    (schedule.effectiveUntil == null || !date.isAfter(schedule.effectiveUntil))
            }
    }

    fun isDateWithinHabitRange(habit: Habit, date: LocalDate): Boolean {
        if (date.isBefore(habit.startDate)) return false
        val endDate = habit.endDate
        return endDate == null || !date.isAfter(endDate)
    }

    fun isScheduledDay(
        habit: Habit,
        schedule: HabitSchedule,
        date: LocalDate
    ): Boolean {
        if (!isDateWithinHabitRange(habit, date)) return false
        return when (schedule.frequencyType) {
            FrequencyType.DAILY -> true
            FrequencyType.SELECTED_WEEKDAYS -> date.dayOfWeek in schedule.selectedWeekdays
            FrequencyType.WEEKLY_TARGET -> true
            FrequencyType.EVERY_X_DAYS -> {
                val anchor = if (schedule.effectiveFrom.isAfter(habit.startDate)) {
                    schedule.effectiveFrom
                } else {
                    habit.startDate
                }
                val daysBetween = ChronoUnit.DAYS.between(anchor, date)
                val step = schedule.intervalDays.coerceAtLeast(1).toLong()
                daysBetween >= 0L && (daysBetween % step == 0L)
            }
            FrequencyType.CUSTOM -> {
                val weeks = schedule.cycleWeeks.coerceIn(1, 2)
                if (weeks == 1) {
                    date.dayOfWeek in schedule.selectedWeekdays
                } else {
                    val anchorWeek = weekStart(habit.startDate, schedule.weekStartDay)
                    val targetWeek = weekStart(date, schedule.weekStartDay)
                    val weekIndex = ChronoUnit.WEEKS.between(anchorWeek, targetWeek)
                    val activeDays = if (weekIndex % 2L == 0L) {
                        schedule.selectedWeekdays
                    } else {
                        schedule.secondWeekdays.ifEmpty { schedule.selectedWeekdays }
                    }
                    date.dayOfWeek in activeDays
                }
            }
        }
    }

    fun weekStart(date: LocalDate, weekStartDay: DayOfWeek): LocalDate {
        return date.with(TemporalAdjusters.previousOrSame(weekStartDay))
    }

    fun weekEnd(date: LocalDate, weekStartDay: DayOfWeek): LocalDate {
        return weekStart(date, weekStartDay).plusDays(6)
    }

    fun computeOccurrenceBounds(
        date: LocalDate,
        windows: List<TimeWindow>,
        zoneId: ZoneId
    ): OccurrenceBounds {
        val enabledWindows = windows.filter { it.enabled }.sortedBy { it.sortOrder }
        val dayStart = ZonedDateTime.of(date, LocalTime.MIDNIGHT, zoneId).toInstant()
        val nextDayStart = ZonedDateTime.of(date.plusDays(1), LocalTime.MIDNIGHT, zoneId).toInstant()

        if (enabledWindows.isEmpty()) {
            return OccurrenceBounds(
                start = dayStart,
                end = nextDayStart,
                windowBounds = emptyList(),
                hasStrictWindow = false
            )
        }

        val resolved = enabledWindows.map { window ->
            val startInstant = ZonedDateTime.of(date, window.startTime, zoneId).toInstant()
            val endDate = if (window.isOvernight) date.plusDays(1) else date
            var endInstant = ZonedDateTime.of(endDate, window.endTime, zoneId).toInstant()
            if (!endInstant.isAfter(startInstant)) {
                endInstant = startInstant.plusSeconds(60)
            }
            WindowInstantBounds(window = window, start = startInstant, end = endInstant)
        }

        val anyStrict = enabledWindows.any { it.strictMode }
        return if (anyStrict) {
            val earliestStart = resolved.minOf { it.start }
            val latestEnd = resolved.maxOf { it.end }
            OccurrenceBounds(
                start = earliestStart,
                end = latestEnd,
                windowBounds = resolved,
                hasStrictWindow = true
            )
        } else {
            val latestWindowEnd = resolved.maxOf { it.end }
            OccurrenceBounds(
                start = dayStart,
                end = maxOf(nextDayStart, latestWindowEnd),
                windowBounds = resolved,
                hasStrictWindow = false
            )
        }
    }

    fun isInsidePermittedCompletionTime(
        bounds: OccurrenceBounds,
        now: Instant
    ): Boolean {
        if (!bounds.hasStrictWindow) {
            return !now.isBefore(bounds.start) && now.isBefore(bounds.end)
        }
        return bounds.windowBounds.any { wb ->
            if (wb.window.strictMode) {
                !now.isBefore(wb.start) && now.isBefore(wb.end)
            } else {
                !now.isBefore(bounds.start) && now.isBefore(bounds.end)
            }
        }
    }

    fun isPausedOnDate(
        habit: Habit,
        pausePeriods: List<PausePeriod>,
        date: LocalDate
    ): Boolean {
        if (pausePeriods.any { it.contains(date) }) return true
        // Fallback if habit was marked PAUSED without an explicit PausePeriod row
        return habit.status == HabitStatus.PAUSED && pausePeriods.isEmpty() && !date.isBefore(habit.createdAt)
    }

    fun evaluateOccurrenceStatus(
        date: LocalDate,
        habit: Habit,
        schedule: HabitSchedule,
        windows: List<TimeWindow>,
        pausePeriods: List<PausePeriod>,
        persisted: HabitOccurrence?,
        now: Instant,
        zoneId: ZoneId
    ): OccurrenceStatus {
        if (isPausedOnDate(habit, pausePeriods, date)) {
            return OccurrenceStatus.PAUSED
        }
        if (persisted?.status == OccurrenceStatus.EXCUSED) {
            return OccurrenceStatus.EXCUSED
        }
        val expected = persisted?.expectedCompletionCount ?: schedule.dailyTargetCount.coerceAtLeast(1)
        val actual = persisted?.actualCompletionCount ?: 0
        if (actual >= expected) {
            return if (persisted?.status == OccurrenceStatus.RESTORED || persisted?.wasOriginallyMissed == true) {
                OccurrenceStatus.RESTORED
            } else {
                OccurrenceStatus.COMPLETED
            }
        }

        val effectiveZone = persisted?.timezoneId?.let {
            if (habit.timezoneMode == app.kairo.core.model.TimezoneMode.FIXED) {
                runCatching { ZoneId.of(it) }.getOrDefault(zoneId)
            } else {
                zoneId
            }
        } ?: zoneId

        val bounds = computeOccurrenceBounds(date, windows, effectiveZone)

        if (!bounds.hasStrictWindow) {
            return when {
                now.isBefore(bounds.start) -> OccurrenceStatus.UPCOMING
                now.isBefore(bounds.end) -> OccurrenceStatus.AVAILABLE
                else -> OccurrenceStatus.MISSED
            }
        }

        if (isInsidePermittedCompletionTime(bounds, now)) {
            return OccurrenceStatus.AVAILABLE
        }
        if (!now.isBefore(bounds.end)) {
            return OccurrenceStatus.MISSED
        }
        return OccurrenceStatus.UPCOMING
    }

    /**
     * Resolves the occurrence date the home-screen widget and Today dashboard should act upon.
     * Supports overnight windows seamlessly (e.g., 10 PM -> 2 AM stays active until 2 AM next day).
     */
    fun resolveActiveOccurrenceDate(
        habit: Habit,
        schedules: List<HabitSchedule>,
        windows: List<TimeWindow>,
        now: Instant,
        systemZone: ZoneId
    ): LocalDate {
        val zone = habit.resolveZone(systemZone)
        val today = now.atZone(zone).toLocalDate()
        val yesterday = today.minusDays(1)
        val yesterdaySchedule = scheduleForDate(schedules, yesterday)
        if (yesterdaySchedule != null && isScheduledDay(habit, yesterdaySchedule, yesterday)) {
            val yesterdayBounds = computeOccurrenceBounds(yesterday, windows, zone)
            val hasOvernightWindow = yesterdayBounds.windowBounds.any { it.window.isOvernight }
            if (hasOvernightWindow && now.isBefore(yesterdayBounds.end)) {
                val todaySchedule = scheduleForDate(schedules, today)
                val todayBounds = if (todaySchedule != null && isScheduledDay(habit, todaySchedule, today)) {
                    computeOccurrenceBounds(today, windows, zone)
                } else null
                if (todayBounds == null || now.isBefore(todayBounds.start)) {
                    return yesterday
                }
            }
        }
        return today
    }

    fun nextBoundaryAfter(
        habit: Habit,
        schedules: List<HabitSchedule>,
        windows: List<TimeWindow>,
        now: Instant,
        systemZone: ZoneId
    ): Instant? {
        if (habit.status != HabitStatus.ACTIVE) return null
        val zone = habit.resolveZone(systemZone)
        val today = now.atZone(zone).toLocalDate()
        val candidates = mutableListOf<Instant>()

        for (offset in -1L..14L) {
            val date = today.plusDays(offset)
            val schedule = scheduleForDate(schedules, date) ?: continue
            if (!isScheduledDay(habit, schedule, date)) continue
            val bounds = computeOccurrenceBounds(date, windows, zone)
            if (bounds.start.isAfter(now)) candidates += bounds.start
            if (bounds.end.isAfter(now)) candidates += bounds.end
            for (wb in bounds.windowBounds) {
                if (wb.start.isAfter(now)) candidates += wb.start
                if (wb.end.isAfter(now)) candidates += wb.end
            }
        }
        return candidates.minOrNull()
    }
}
