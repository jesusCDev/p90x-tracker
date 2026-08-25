package com.allvens.p90xtracker.data.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/**
 * The widget and the Home screen each had their own copy of this rule and had drifted, so the
 * widget named a different workout than the app for the same day.
 */
class WorkoutSelectionTest {

    private val plan = PlanType.P90X_CLASSIC
    private val schedule = PlanSchedules.getSchedule(plan)

    private fun day(n: Int, status: DayStatus, seq: Int? = null) = DayProgress(
        dayNumber = n,
        planType = plan,
        date = LocalDate.of(2026, 1, 1).plusDays(n - 1L),
        status = status,
        originalWorkoutId = schedule[n - 1].workout.id,
        workoutSequenceNumber = seq
    )

    @Test
    fun `a completed day keeps the slot it was given`() {
        val progress = listOf(day(1, DayStatus.COMPLETED, seq = 1))
        assertEquals(1, workoutSlotFor(progress[0], progress))
        assertEquals(schedule[0], scheduledWorkoutFor(progress[0], progress, schedule))
    }

    @Test
    fun `rest and skip days do not consume a workout slot`() {
        val progress = listOf(
            day(1, DayStatus.COMPLETED, seq = 1),
            day(2, DayStatus.REST_DAY),
            day(3, DayStatus.SKIPPED),
            day(4, DayStatus.PENDING)
        )
        // Day 4 is the 4th calendar day but only the 2nd workout.
        assertEquals(2, workoutSlotFor(progress[3], progress))
        assertEquals(schedule[1], scheduledWorkoutFor(progress[3], progress, schedule))
    }

    @Test
    fun `an untouched plan starts at slot 1`() {
        assertEquals(1, workoutSlotFor(null, emptyList()))
    }

    @Test
    fun `past the last workout there is nothing left to schedule`() {
        val progress = listOf(day(1, DayStatus.COMPLETED, seq = schedule.size))
        assertEquals(null, scheduledWorkoutFor(null, progress, schedule))
    }

    @Test
    fun `day number is derived from the start date and clamped to the plan`() {
        val start = LocalDate.of(2026, 1, 1)
        val userPlan = UserPlan(planType = plan, startDate = start)

        assertEquals(1, userPlan.dayNumberOn(start))
        assertEquals(8, userPlan.dayNumberOn(start.plusDays(7)))
        assertEquals(1, userPlan.dayNumberOn(start.minusDays(30)))
        assertEquals(plan.totalDays, userPlan.dayNumberOn(start.plusDays(500)))
    }

    @Test
    fun `week number tracks the day number`() {
        assertEquals(1, weekNumberFor(1))
        assertEquals(1, weekNumberFor(7))
        assertEquals(2, weekNumberFor(8))
        assertEquals(13, weekNumberFor(91))
    }
}
