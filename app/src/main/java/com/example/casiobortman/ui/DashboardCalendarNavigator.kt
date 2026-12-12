package com.example.casiobortman.ui

import com.example.casiobortman.protocol.DecodedWorkout
import com.example.casiobortman.protocol.LifelogDailyDigest
import java.time.LocalDate

/**
 * Pure calendar-day navigation and strict per-day lookup logic for the Dashboard.
 *
 * - `<` (previous day) is always enabled and steps back 1 calendar day regardless of stored dumps.
 * - `>` (next day) steps forward 1 calendar day while `selectedDate < maxDate`
 *   where `maxDate = maxOf(today, latestAvailableDate)`.
 * - Lifelog and Workout lookups strictly match `selectedDate` and never substitute another day's data.
 */
object DashboardCalendarNavigator {

    fun latestAvailableDate(
        lifelogDates: Set<LocalDate>,
        workoutDates: Set<LocalDate>
    ): LocalDate? = (lifelogDates + workoutDates).maxOrNull()

    fun resolveDefaultDate(
        lifelogDates: Set<LocalDate>,
        workoutDates: Set<LocalDate>,
        today: LocalDate = LocalDate.now()
    ): LocalDate = latestAvailableDate(lifelogDates, workoutDates) ?: today

    fun resolveMaxDate(
        lifelogDates: Set<LocalDate>,
        workoutDates: Set<LocalDate>,
        today: LocalDate = LocalDate.now()
    ): LocalDate {
        val latest = latestAvailableDate(lifelogDates, workoutDates)
        return if (latest != null && latest.isAfter(today)) latest else today
    }

    fun canStepPrevious(): Boolean = true

    fun stepPrevious(selectedDate: LocalDate): LocalDate = selectedDate.minusDays(1)

    fun canStepNext(selectedDate: LocalDate, maxDate: LocalDate): Boolean =
        selectedDate.isBefore(maxDate)

    fun stepNext(selectedDate: LocalDate, maxDate: LocalDate): LocalDate =
        if (canStepNext(selectedDate, maxDate)) selectedDate.plusDays(1) else selectedDate

    fun strictLifelogReportForDate(
        reportsByDate: Map<LocalDate, LifelogDailyDigest>,
        selectedDate: LocalDate
    ): LifelogDailyDigest? = reportsByDate[selectedDate]

    fun strictWorkoutsForDate(
        allWorkouts: List<DecodedWorkout>,
        selectedDate: LocalDate
    ): List<DecodedWorkout> = allWorkouts.filter { it.workoutDate == selectedDate }
}
