package com.allvens.p90xtracker.data.model

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Which workout a given calendar day shows, and the slot number it occupies.
 *
 * Progress advances by workout *sequence*, not by calendar day: REST and SKIP days consume a
 * calendar day but no workout slot. A day that has already been completed keeps the slot it was
 * given; any other day shows the next unclaimed slot in the program.
 *
 * HomeScreen and the home-screen widget both used to inline their own version of this and had
 * drifted apart - the widget preferred `originalWorkoutId`, so it named a different workout than
 * the app for the same day.
 */
fun workoutSlotFor(progress: DayProgress?, allProgress: List<DayProgress>): Int {
    progress?.workoutSequenceNumber?.let { return it }
    return (allProgress.mapNotNull { it.workoutSequenceNumber }.maxOrNull() ?: 0) + 1
}

fun scheduledWorkoutFor(
    progress: DayProgress?,
    allProgress: List<DayProgress>,
    schedule: List<ScheduledWorkout>
): ScheduledWorkout? = schedule.getOrNull(workoutSlotFor(progress, allProgress) - 1)

/**
 * 1-based day number for today within [plan], clamped to the program.
 * Both the Home and Journey screens derive "Day N / Week N" from this so they agree.
 */
fun UserPlan.dayNumberOn(date: LocalDate = LocalDate.now()): Int =
    (ChronoUnit.DAYS.between(startDate, date) + 1).toInt().coerceIn(1, planType.totalDays)

fun weekNumberFor(dayNumber: Int): Int = ((dayNumber - 1) / 7) + 1
