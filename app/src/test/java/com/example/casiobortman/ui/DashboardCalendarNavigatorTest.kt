package com.example.casiobortman.ui

import com.example.casiobortman.protocol.DecodedWorkout
import com.example.casiobortman.protocol.LifelogDailyDigest
import com.example.casiobortman.protocol.WorkoutSportType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class DashboardCalendarNavigatorTest {

    @Test
    fun defaultDate_usesLatestAvailableLifelogOrWorkoutDateOrToday() {
        val today = LocalDate.of(2026, 12, 12)
        val dec10 = LocalDate.of(2026, 12, 10)
        val dec11 = LocalDate.of(2026, 12, 11)

        assertEquals(
            today,
            DashboardCalendarNavigator.resolveDefaultDate(
                lifelogDates = emptySet(),
                workoutDates = emptySet(),
                today = today
            )
        )
        assertEquals(
            dec11,
            DashboardCalendarNavigator.resolveDefaultDate(
                lifelogDates = setOf(dec10),
                workoutDates = setOf(dec11),
                today = today
            )
        )
    }

    @Test
    fun calendarStepping_previousAlwaysEnabledAndNextBoundedByMaxDate() {
        val today = LocalDate.of(2026, 12, 12)
        val dec10 = LocalDate.of(2026, 12, 10)
        val maxDate = DashboardCalendarNavigator.resolveMaxDate(
            lifelogDates = setOf(dec10),
            workoutDates = emptySet(),
            today = today
        )
        assertEquals(today, maxDate)
        assertTrue(DashboardCalendarNavigator.canStepPrevious())

        // Stepping back from a single dump day always moves 1 calendar day back even with no dump
        val dec09 = DashboardCalendarNavigator.stepPrevious(dec10)
        assertEquals(LocalDate.of(2026, 12, 9), dec09)

        // Stepping forward moves 1 calendar day at a time up to today (maxDate)
        assertTrue(DashboardCalendarNavigator.canStepNext(dec09, maxDate))
        assertEquals(dec10, DashboardCalendarNavigator.stepNext(dec09, maxDate))
        assertTrue(DashboardCalendarNavigator.canStepNext(dec10, maxDate))
        assertEquals(LocalDate.of(2026, 12, 11), DashboardCalendarNavigator.stepNext(dec10, maxDate))
        assertFalse(DashboardCalendarNavigator.canStepNext(today, maxDate))
        assertEquals(today, DashboardCalendarNavigator.stepNext(today, maxDate))
    }

    @Test
    fun strictLookups_returnNullLifelogAndEmptyWorkoutsOnEmptyDay() {
        val dec12 = LocalDate.of(2026, 12, 12)
        val dec11 = LocalDate.of(2026, 12, 11)

        val digestDec12 = makeDigest(dec12, steps = 6400)
        val reportsByDate = mapOf(dec12 to digestDec12)

        val workoutDec12 = makeWorkout(dec12, dumpId = "slot_0")
        val allWorkouts = listOf(workoutDec12)

        // Selected day with data returns exact records
        assertNotNull(DashboardCalendarNavigator.strictLifelogReportForDate(reportsByDate, dec12))
        assertEquals(6400, DashboardCalendarNavigator.strictLifelogReportForDate(reportsByDate, dec12)?.totalSteps)
        assertEquals(1, DashboardCalendarNavigator.strictWorkoutsForDate(allWorkouts, dec12).size)

        // Empty day must strictly return null / empty list (never another day's data)
        assertNull(DashboardCalendarNavigator.strictLifelogReportForDate(reportsByDate, dec11))
        assertTrue(DashboardCalendarNavigator.strictWorkoutsForDate(allWorkouts, dec11).isEmpty())
    }

    private fun makeDigest(date: LocalDate, steps: Int): LifelogDailyDigest = LifelogDailyDigest(
        date = date,
        totalSteps = steps,
        totalCaloriesKcal = 2100,
        activeMinutes = 45,
        minHeartRateBpm = 50,
        avgHeartRateBpm = 72,
        maxHeartRateBpm = 132,
        restingHeartRateBpm = 54,
        hourlySteps = List(24) { 0 },
        stepSamples = emptyList(),
        calorieSamples = emptyList(),
        heartRateSamples = emptyList(),
        activitySamples = emptyList(),
        zoneDurations = emptyList(),
        sleep = null,
        nightlyRecharge = null,
        cardioStatus = null
    )

    private fun makeWorkout(date: LocalDate, dumpId: String): DecodedWorkout = DecodedWorkout(
        workoutUid = "DW-H5600-1_${date}T10:00:00+03:00",
        slotBit = 0,
        dumpId = dumpId,
        workoutDate = date,
        startLocalTime = LocalDateTime.of(date.year, date.monthValue, date.dayOfMonth, 10, 0),
        endLocalTime = LocalDateTime.of(date.year, date.monthValue, date.dayOfMonth, 10, 40),
        timezoneOffsetMinutes = 180,
        sportType = WorkoutSportType.GYM_WORKOUT,
        rawActivityTypeCode = 0x8B,
        title = "Тренировка в спортзале",
        durationSeconds = 2400,
        caloriesKcal = 220
    )
}
