package com.allvens.p90xtracker.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `PlanType.totalDays` used to be a hardcoded 90 while every generator emitted 13 weeks = 91,
 * so day 91 was unreachable and completion % used the wrong denominator. These lock the
 * schedule and the reported length together.
 */
class PlanSchedulesTest {

    @Test
    fun `totalDays matches the generated schedule`() {
        for (plan in PlanType.entries) {
            assertEquals(plan.name, PlanSchedules.getSchedule(plan).size, plan.totalDays)
        }
    }

    @Test
    fun `every plan is a whole number of weeks`() {
        for (plan in PlanType.entries) {
            assertEquals(plan.name, 0, plan.totalDays % 7)
            assertEquals(plan.name, 13, plan.totalDays / 7)
        }
    }

    @Test
    fun `day numbers are contiguous and 1-based`() {
        for (plan in PlanType.entries) {
            val days = PlanSchedules.getSchedule(plan).map { it.dayNumber }
            assertEquals(plan.name, (1..plan.totalDays).toList(), days)
        }
    }

    @Test
    fun `every scheduled workout resolves in WorkoutData`() {
        for (plan in PlanType.entries) {
            for (scheduled in PlanSchedules.getSchedule(plan)) {
                assertNotNull(
                    "${plan.name} day ${scheduled.dayNumber}: ${scheduled.workout.id}",
                    WorkoutData.allWorkouts[scheduled.workout.id]
                )
                scheduled.secondaryWorkout?.let {
                    assertNotNull("${plan.name} day ${scheduled.dayNumber}: ${it.id}",
                        WorkoutData.allWorkouts[it.id])
                }
            }
        }
    }

    @Test
    fun `schedules are cached, not rebuilt per call`() {
        for (plan in PlanType.entries) {
            assertTrue(plan.name, PlanSchedules.getSchedule(plan) === PlanSchedules.getSchedule(plan))
        }
    }

    @Test
    fun `doubles plans actually schedule second workouts`() {
        for (plan in listOf(PlanType.P90X_DOUBLES, PlanType.P90X3_DOUBLES)) {
            val doubles = PlanSchedules.getSchedule(plan).count { it.secondaryWorkout != null }
            assertTrue("${plan.name} scheduled no second workouts", doubles > 0)
        }
    }
}
