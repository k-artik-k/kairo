package app.kairo.core.scheduling

import app.kairo.core.model.CompletionSource
import app.kairo.core.model.FrequencyType
import app.kairo.core.model.Habit
import app.kairo.core.model.HabitBundle
import app.kairo.core.model.HabitCompletion
import app.kairo.core.model.HabitOccurrence
import app.kairo.core.model.HabitSchedule
import app.kairo.core.model.HabitStatus
import app.kairo.core.model.OccurrenceStatus
import app.kairo.core.model.PausePeriod
import app.kairo.core.model.TimeWindow
import app.kairo.core.model.TimezoneMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class ScheduleAndStreakTest {

    private val nyZone = ZoneId.of("America/New_York")
    private val utcZone = ZoneId.of("UTC")

    private fun baseHabit(
        id: String = "h1",
        startDate: LocalDate = LocalDate.of(2026, 12, 1),
        endDate: LocalDate? = null,
        status: HabitStatus = HabitStatus.ACTIVE,
        timezoneMode: TimezoneMode = TimezoneMode.FOLLOW_SYSTEM,
        timezoneId: String = "UTC"
    ) = Habit(
        id = id,
        name = "Gym",
        createdAt = startDate,
        startDate = startDate,
        endDate = endDate,
        status = status,
        timezoneMode = timezoneMode,
        timezoneId = timezoneId,
        createdTimestamp = 1_000L,
        updatedTimestamp = 1_000L
    )

    private fun completedOccurrence(
        habitId: String = "h1",
        date: LocalDate,
        restored: Boolean = false
    ) = HabitOccurrence(
        id = "occ_${habitId}_$date",
        habitId = habitId,
        scheduleVersion = 1,
        localDate = date,
        occurrenceStart = 0L,
        occurrenceEnd = 1L,
        expectedCompletionCount = 1,
        actualCompletionCount = 1,
        status = if (restored) OccurrenceStatus.RESTORED else OccurrenceStatus.COMPLETED,
        timezoneId = "UTC",
        wasOriginallyMissed = restored
    )

    @Test
    fun `daily schedule tracks consecutive streak and preserves active today`() {
        val start = LocalDate.of(2026, 12, 1)
        val habit = baseHabit(startDate = start)
        val schedule = HabitSchedule(id = "s1", habitId = "h1", frequencyType = FrequencyType.DAILY, effectiveFrom = start)
        val occs = (0L..3L).map { completedOccurrence(date = start.plusDays(it)) }
        val now = ZonedDateTime.of(2026, 12, 5, 10, 0, 0, 0, utcZone).toInstant()

        val state = StreakEngine.evaluate(
            bundle = HabitBundle(habit, listOf(schedule), emptyList(), emptyList(), occs, emptyList(), emptyList(), emptyList()),
            now = now,
            systemZone = utcZone
        )

        assertEquals(OccurrenceStatus.AVAILABLE, state.activeStatus)
        assertTrue(state.canCompleteNow)
        assertEquals(4, state.metrics.currentStreak)
        assertEquals(4, state.metrics.longestStreak)
        assertEquals(0, state.metrics.totalMissed)
    }

    @Test
    fun `selected weekdays skips unscheduled days without breaking streak`() {
        val start = LocalDate.of(2026, 12, 7) // Monday
        val habit = baseHabit(startDate = start)
        val schedule = HabitSchedule(
            id = "s1",
            habitId = "h1",
            frequencyType = FrequencyType.SELECTED_WEEKDAYS,
            selectedWeekdays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
            effectiveFrom = start
        )
        // Complete Mon Dec 7, Wed Dec 9, Fri Dec 11
        val occs = listOf(
            completedOccurrence(date = LocalDate.of(2026, 12, 7)),
            completedOccurrence(date = LocalDate.of(2026, 12, 9)),
            completedOccurrence(date = LocalDate.of(2026, 12, 11))
        )
        // Today is Saturday Dec 12 (unscheduled)
        val now = ZonedDateTime.of(2026, 12, 12, 12, 0, 0, 0, utcZone).toInstant()
        val state = StreakEngine.evaluate(
            bundle = HabitBundle(habit, listOf(schedule), emptyList(), emptyList(), occs, emptyList(), emptyList(), emptyList()),
            now = now,
            systemZone = utcZone
        )

        assertFalse(state.isScheduledOnActiveDate)
        assertFalse(state.canCompleteNow)
        assertEquals(3, state.metrics.currentStreak)
        assertEquals(0, state.metrics.totalMissed)
    }

    @Test
    fun `every X days schedule evaluates exact intervals across month and leap year boundaries`() {
        val start = LocalDate.of(2024, 2, 27) // Leap year 2024
        val habit = baseHabit(startDate = start)
        val schedule = HabitSchedule(
            id = "s1",
            habitId = "h1",
            frequencyType = FrequencyType.EVERY_X_DAYS,
            intervalDays = 2,
            effectiveFrom = start
        )
        assertTrue(ScheduleEvaluator.isScheduledDay(habit, schedule, LocalDate.of(2024, 2, 27)))
        assertFalse(ScheduleEvaluator.isScheduledDay(habit, schedule, LocalDate.of(2024, 2, 28)))
        assertTrue(ScheduleEvaluator.isScheduledDay(habit, schedule, LocalDate.of(2024, 2, 29)))
        assertFalse(ScheduleEvaluator.isScheduledDay(habit, schedule, LocalDate.of(2024, 3, 1)))
        assertTrue(ScheduleEvaluator.isScheduledDay(habit, schedule, LocalDate.of(2024, 3, 2)))
    }

    @Test
    fun `custom 2-week rotating schedule differentiates week A and week B`() {
        val start = LocalDate.of(2026, 12, 7) // Monday
        val habit = baseHabit(startDate = start)
        val schedule = HabitSchedule(
            id = "s1",
            habitId = "h1",
            frequencyType = FrequencyType.CUSTOM,
            selectedWeekdays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY),
            secondWeekdays = setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY),
            cycleWeeks = 2,
            effectiveFrom = start
        )
        // Week 1
        assertTrue(ScheduleEvaluator.isScheduledDay(habit, schedule, LocalDate.of(2026, 12, 7)))
        assertFalse(ScheduleEvaluator.isScheduledDay(habit, schedule, LocalDate.of(2026, 12, 8)))
        // Week 2
        assertFalse(ScheduleEvaluator.isScheduledDay(habit, schedule, LocalDate.of(2026, 12, 14)))
        assertTrue(ScheduleEvaluator.isScheduledDay(habit, schedule, LocalDate.of(2026, 12, 15)))
    }

    @Test
    fun `weekly target streaks count consecutive successful weeks and do not break mid-week`() {
        val start = LocalDate.of(2026, 11, 30) // Monday
        val habit = baseHabit(startDate = start)
        val schedule = HabitSchedule(
            id = "s1",
            habitId = "h1",
            frequencyType = FrequencyType.WEEKLY_TARGET,
            weeklyTarget = 2,
            weekStartDay = DayOfWeek.MONDAY,
            effectiveFrom = start
        )
        // Week 1 (Nov 30..Dec 6): 2 completions -> success
        // Week 2 (Dec 7..Dec 13): 3 completions -> success
        // Week 3 (Dec 14..Dec 20): 1 completion while still Saturday Dec 19 -> not broken yet!
        val occs = listOf(
            completedOccurrence(date = LocalDate.of(2026, 11, 30)),
            completedOccurrence(date = LocalDate.of(2026, 12, 3)),
            completedOccurrence(date = LocalDate.of(2026, 12, 7)),
            completedOccurrence(date = LocalDate.of(2026, 12, 9)),
            completedOccurrence(date = LocalDate.of(2026, 12, 11)),
            completedOccurrence(date = LocalDate.of(2026, 12, 15))
        )
        val midWeek3 = ZonedDateTime.of(2026, 12, 19, 10, 0, 0, 0, utcZone).toInstant()
        val midState = StreakEngine.evaluate(
            bundle = HabitBundle(habit, listOf(schedule), emptyList(), emptyList(), occs, emptyList(), emptyList(), emptyList()),
            now = midWeek3,
            systemZone = utcZone
        )
        assertEquals(2, midState.metrics.currentStreak)
        assertEquals(0, midState.metrics.totalMissed)
        assertEquals(1, midState.weeklyProgress?.completedCount)
        assertEquals(2, midState.weeklyProgress?.targetCount)
        // Ongoing week off-days must not appear as MISSED in calendar
        assertEquals(OccurrenceStatus.UPCOMING, midState.occurrencesByDate[LocalDate.of(2026, 12, 14)]?.status)
        // Succeeded past weeks off-days must not appear as MISSED in calendar
        assertEquals(OccurrenceStatus.UPCOMING, midState.occurrencesByDate[LocalDate.of(2026, 12, 8)]?.status)

        // Now Week 3 finishes (Monday Dec 21) -> Week 3 failed!
        val afterWeek3 = ZonedDateTime.of(2026, 12, 21, 9, 0, 0, 0, utcZone).toInstant()
        val afterState = StreakEngine.evaluate(
            bundle = HabitBundle(habit, listOf(schedule), emptyList(), emptyList(), occs, emptyList(), emptyList(), emptyList()),
            now = afterWeek3,
            systemZone = utcZone
        )
        assertEquals(0, afterState.metrics.currentStreak)
        assertEquals(2, afterState.metrics.longestStreak)
        assertEquals(1, afterState.metrics.totalMissed)
        assertEquals(1, afterState.streakBreaks.size)
        assertFalse(afterState.streakBreaks.first().restored)
    }

    @Test
    fun `partial first week prorates weekly target fairly`() {
        // Started Saturday Dec 19 on Monday-start week (2 days remaining: Sat & Sun) with 4/wk target
        val start = LocalDate.of(2026, 12, 19)
        val habit = baseHabit(startDate = start)
        val schedule = HabitSchedule(
            id = "s1",
            habitId = "h1",
            frequencyType = FrequencyType.WEEKLY_TARGET,
            weeklyTarget = 4,
            weekStartDay = DayOfWeek.MONDAY,
            effectiveFrom = start
        )
        val occs = listOf(
            completedOccurrence(date = LocalDate.of(2026, 12, 19)),
            completedOccurrence(date = LocalDate.of(2026, 12, 20))
        )
        val mondayNext = ZonedDateTime.of(2026, 12, 21, 8, 0, 0, 0, utcZone).toInstant()
        val state = StreakEngine.evaluate(
            bundle = HabitBundle(habit, listOf(schedule), emptyList(), emptyList(), occs, emptyList(), emptyList(), emptyList()),
            now = mondayNext,
            systemZone = utcZone
        )
        assertEquals(1, state.metrics.currentStreak)
        assertEquals(0, state.metrics.totalMissed)
    }

    @Test
    fun `multiple time windows keep occurrence upcoming between windows and missed after final window`() {
        val start = LocalDate.of(2026, 12, 22)
        val habit = baseHabit(startDate = start)
        val schedule = HabitSchedule(id = "s1", habitId = "h1", frequencyType = FrequencyType.DAILY, effectiveFrom = start)
        val windows = listOf(
            TimeWindow("w1", "h1", LocalTime.of(6, 0), LocalTime.of(7, 0), strictMode = true, enabled = true, sortOrder = 0),
            TimeWindow("w2", "h1", LocalTime.of(20, 0), LocalTime.of(21, 0), strictMode = true, enabled = true, sortOrder = 1)
        )
        val bundle = HabitBundle(habit, listOf(schedule), windows, emptyList(), emptyList(), emptyList(), emptyList(), emptyList())

        val beforeFirst = ZonedDateTime.of(2026, 12, 22, 5, 30, 0, 0, utcZone).toInstant()
        assertEquals(OccurrenceStatus.UPCOMING, StreakEngine.evaluate(bundle, beforeFirst, utcZone).activeStatus)

        val inFirst = ZonedDateTime.of(2026, 12, 22, 6, 30, 0, 0, utcZone).toInstant()
        val inFirstEval = StreakEngine.evaluate(bundle, inFirst, utcZone)
        assertEquals(OccurrenceStatus.AVAILABLE, inFirstEval.activeStatus)
        assertTrue(inFirstEval.canCompleteNow)

        val betweenWindows = ZonedDateTime.of(2026, 12, 22, 12, 0, 0, 0, utcZone).toInstant()
        val betweenEval = StreakEngine.evaluate(bundle, betweenWindows, utcZone)
        assertEquals(OccurrenceStatus.UPCOMING, betweenEval.activeStatus)
        assertFalse(betweenEval.canCompleteNow)

        val inSecond = ZonedDateTime.of(2026, 12, 22, 20, 15, 0, 0, utcZone).toInstant()
        assertEquals(OccurrenceStatus.AVAILABLE, StreakEngine.evaluate(bundle, inSecond, utcZone).activeStatus)

        val afterFinal = ZonedDateTime.of(2026, 12, 22, 21, 5, 0, 0, utcZone).toInstant()
        val afterEval = StreakEngine.evaluate(bundle, afterFinal, utcZone)
        assertEquals(OccurrenceStatus.MISSED, afterEval.activeStatus)
        assertEquals(1, afterEval.metrics.totalMissed)
    }

    @Test
    fun `reminder only window allows completion outside window before end of day`() {
        val start = LocalDate.of(2026, 12, 22)
        val habit = baseHabit(startDate = start)
        val schedule = HabitSchedule(id = "s1", habitId = "h1", frequencyType = FrequencyType.DAILY, effectiveFrom = start)
        val windows = listOf(
            TimeWindow("w1", "h1", LocalTime.of(5, 0), LocalTime.of(6, 0), strictMode = false, enabled = true)
        )
        val bundle = HabitBundle(habit, listOf(schedule), windows, emptyList(), emptyList(), emptyList(), emptyList(), emptyList())

        val noon = ZonedDateTime.of(2026, 12, 22, 12, 0, 0, 0, utcZone).toInstant()
        val eval = StreakEngine.evaluate(bundle, noon, utcZone)
        assertEquals(OccurrenceStatus.AVAILABLE, eval.activeStatus)
        assertTrue(eval.canCompleteNow)
    }

    @Test
    fun `overnight window remains active into next morning for previous occurrence date`() {
        val start = LocalDate.of(2026, 12, 21)
        val habit = baseHabit(startDate = start)
        val schedule = HabitSchedule(id = "s1", habitId = "h1", frequencyType = FrequencyType.DAILY, effectiveFrom = start)
        val windows = listOf(
            TimeWindow("w1", "h1", LocalTime.of(22, 0), LocalTime.of(2, 0), strictMode = true, enabled = true)
        )
        val occ21 = completedOccurrence(date = LocalDate.of(2026, 12, 21))
        val bundle = HabitBundle(habit, listOf(schedule), windows, emptyList(), listOf(occ21), emptyList(), emptyList(), emptyList())

        // Dec 23 at 01:15 AM -> active occurrence is Dec 22 (inside Dec 22 22:00 -> Dec 23 02:00)!
        val oneFifteenAm = ZonedDateTime.of(2026, 12, 23, 1, 15, 0, 0, utcZone).toInstant()
        val eval = StreakEngine.evaluate(bundle, oneFifteenAm, utcZone)
        assertEquals(LocalDate.of(2026, 12, 22), eval.activeDate)
        assertEquals(OccurrenceStatus.AVAILABLE, eval.activeStatus)
        assertTrue(eval.canCompleteNow)

        // Dec 23 at 02:05 AM -> Dec 22 missed, active date advances to Dec 23 (UPCOMING until 22:00)
        val twoOhFiveAm = ZonedDateTime.of(2026, 12, 23, 2, 5, 0, 0, utcZone).toInstant()
        val afterClose = StreakEngine.evaluate(bundle, twoOhFiveAm, utcZone)
        assertEquals(LocalDate.of(2026, 12, 23), afterClose.activeDate)
        assertEquals(OccurrenceStatus.UPCOMING, afterClose.activeStatus)
        assertEquals(1, afterClose.metrics.totalMissed)
    }

    @Test
    fun `daylight saving spring-forward and fall-back handle overnight bounds accurately`() {
        // US DST spring forward: 2026-03-08 02:00 -> 03:00 (23-hour day)
        val springDate = LocalDate.of(2026, 3, 7)
        val window = TimeWindow("w1", "h1", LocalTime.of(22, 0), LocalTime.of(4, 0), strictMode = true)
        val springBounds = ScheduleEvaluator.computeOccurrenceBounds(springDate, listOf(window), nyZone)
        // 22:00 EST -> 04:00 EDT is 5 real hours, not 6!
        assertEquals(5L * 3600L * 1000L, springBounds.end.toEpochMilli() - springBounds.start.toEpochMilli())

        // US DST fall back: 2026-11-01 02:00 -> 01:00 (25-hour day)
        val fallDate = LocalDate.of(2026, 10, 31)
        val fallBounds = ScheduleEvaluator.computeOccurrenceBounds(fallDate, listOf(window), nyZone)
        // 22:00 EDT -> 04:00 EST is 7 real hours!
        assertEquals(7L * 3600L * 1000L, fallBounds.end.toEpochMilli() - fallBounds.start.toEpochMilli())
    }

    @Test
    fun `restoring missed occurrence heals streak break and preserves original miss history`() {
        val start = LocalDate.of(2026, 12, 18)
        val habit = baseHabit(startDate = start)
        val schedule = HabitSchedule(id = "s1", habitId = "h1", frequencyType = FrequencyType.DAILY, effectiveFrom = start)
        // Dec 18 done, Dec 19 done, Dec 20 MISSED, Dec 21 done
        val occs = listOf(
            completedOccurrence(date = LocalDate.of(2026, 12, 18)),
            completedOccurrence(date = LocalDate.of(2026, 12, 19)),
            completedOccurrence(date = LocalDate.of(2026, 12, 21))
        )
        val now = ZonedDateTime.of(2026, 12, 22, 9, 0, 0, 0, utcZone).toInstant()
        val bundle = HabitBundle(habit, listOf(schedule), emptyList(), emptyList(), occs, emptyList(), emptyList(), emptyList())

        val before = StreakEngine.evaluate(bundle, now, utcZone)
        assertEquals(1, before.metrics.currentStreak)
        assertEquals(2, before.metrics.longestStreak)
        assertEquals(1, before.metrics.totalMissed)

        val preview = StreakEngine.previewRestoration(bundle, LocalDate.of(2026, 12, 20), now, utcZone)
        assertTrue(preview.canRestore)
        assertEquals(1, preview.previousStreak)
        assertEquals(4, preview.projectedStreak)
        assertEquals(4, preview.projectedLongestStreak)
        assertEquals(1, preview.healedBreakCount)

        // Apply restoration
        val restoredOcc = completedOccurrence(date = LocalDate.of(2026, 12, 20), restored = true)
        val after = StreakEngine.evaluate(bundle.copy(occurrences = occs + restoredOcc), now, utcZone)
        assertEquals(4, after.metrics.currentStreak)
        assertEquals(4, after.metrics.longestStreak)
        assertEquals(1, after.metrics.totalRestored)
        assertEquals(0, after.metrics.totalMissed)
        assertTrue(after.streakBreaks.first { it.periodDate == LocalDate.of(2026, 12, 20) }.restored)
    }

    @Test
    fun `pause period and excused occurrence do not break streak`() {
        val start = LocalDate.of(2026, 12, 15)
        val habit = baseHabit(startDate = start)
        val schedule = HabitSchedule(id = "s1", habitId = "h1", frequencyType = FrequencyType.DAILY, effectiveFrom = start)
        val pauses = listOf(
            PausePeriod("p1", "h1", LocalDate.of(2026, 12, 17), LocalDate.of(2026, 12, 18), "Travel", 100L)
        )
        val occs = listOf(
            completedOccurrence(date = LocalDate.of(2026, 12, 15)),
            completedOccurrence(date = LocalDate.of(2026, 12, 16)),
            HabitOccurrence("occ_exc", "h1", 1, LocalDate.of(2026, 12, 19), 0L, 1L, 1, 0, OccurrenceStatus.EXCUSED, "UTC"),
            completedOccurrence(date = LocalDate.of(2026, 12, 20))
        )
        val now = ZonedDateTime.of(2026, 12, 21, 9, 0, 0, 0, utcZone).toInstant()
        val eval = StreakEngine.evaluate(
            bundle = HabitBundle(habit, listOf(schedule), emptyList(), pauses, occs, emptyList(), emptyList(), emptyList()),
            now = now,
            systemZone = utcZone
        )
        assertEquals(3, eval.metrics.currentStreak)
        assertEquals(0, eval.metrics.totalMissed)
    }

    @Test
    fun `schedule version change preserves historical schedule evaluation`() {
        val start = LocalDate.of(2026, 12, 7) // Monday
        val habit = baseHabit(startDate = start)
        // v1: Mon/Wed/Fri (Dec 7..Dec 13)
        val v1 = HabitSchedule(
            id = "s1",
            habitId = "h1",
            frequencyType = FrequencyType.SELECTED_WEEKDAYS,
            selectedWeekdays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
            effectiveFrom = LocalDate.of(2026, 12, 7),
            effectiveUntil = LocalDate.of(2026, 12, 13),
            scheduleVersion = 1
        )
        // v2: Daily starting Dec 14
        val v2 = HabitSchedule(
            id = "s2",
            habitId = "h1",
            frequencyType = FrequencyType.DAILY,
            effectiveFrom = LocalDate.of(2026, 12, 14),
            effectiveUntil = null,
            scheduleVersion = 2
        )
        val occs = listOf(
            completedOccurrence(date = LocalDate.of(2026, 12, 7)),
            completedOccurrence(date = LocalDate.of(2026, 12, 9)),
            completedOccurrence(date = LocalDate.of(2026, 12, 11)),
            completedOccurrence(date = LocalDate.of(2026, 12, 14)),
            completedOccurrence(date = LocalDate.of(2026, 12, 15))
        )
        val now = ZonedDateTime.of(2026, 12, 16, 8, 0, 0, 0, utcZone).toInstant()
        val eval = StreakEngine.evaluate(
            bundle = HabitBundle(habit, listOf(v1, v2), emptyList(), emptyList(), occs, emptyList(), emptyList(), emptyList()),
            now = now,
            systemZone = utcZone
        )
        assertEquals(5, eval.metrics.currentStreak)
        assertEquals(0, eval.metrics.totalMissed)
        assertNotNull(ScheduleEvaluator.nextBoundaryAfter(habit, listOf(v1, v2), emptyList(), now, utcZone))
    }

    @Test
    fun `timezone change shifts follow-system occurrence window to local time`() {
        val start = LocalDate.of(2026, 12, 22)
        val habit = baseHabit(startDate = start, timezoneMode = TimezoneMode.FOLLOW_SYSTEM, timezoneId = "UTC")
        val schedule = HabitSchedule(id = "s1", habitId = "h1", frequencyType = FrequencyType.DAILY, effectiveFrom = start)
        val windows = listOf(TimeWindow("w1", "h1", LocalTime.of(6, 0), LocalTime.of(7, 0), strictMode = true))
        val bundle = HabitBundle(habit, listOf(schedule), windows, emptyList(), emptyList(), emptyList(), emptyList(), emptyList())

        // 11:30 UTC is 06:30 in America/New_York!
        val instant = ZonedDateTime.of(2026, 12, 22, 11, 30, 0, 0, utcZone).toInstant()
        assertEquals(OccurrenceStatus.MISSED, StreakEngine.evaluate(bundle, instant, utcZone).activeStatus)
        assertEquals(OccurrenceStatus.AVAILABLE, StreakEngine.evaluate(bundle, instant, nyZone).activeStatus)
    }
}
