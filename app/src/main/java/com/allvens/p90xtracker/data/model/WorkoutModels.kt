package com.allvens.p90xtracker.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.LocalDate

/**
 * Represents the status of a workout day
 */
enum class DayStatus {
    PENDING,
    COMPLETED,
    SKIPPED,
    REST_DAY
}

/**
 * Available workout plan types
 */
enum class PlanType(val displayName: String, val description: String, val totalDays: Int) {
    // P90X Plans
    P90X_CLASSIC(
        "P90X Classic",
        "The original 90-day program. Balanced resistance training and cardio for overall fitness.",
        90
    ),
    P90X_LEAN(
        "P90X Lean",
        "More cardio and core work. Great for weight loss and toning.",
        90
    ),
    P90X_DOUBLES(
        "P90X Doubles",
        "Advanced plan with two-a-day workouts. Maximum calorie burn.",
        90
    ),

    // P90X3 Plans
    P90X3_CLASSIC(
        "P90X3 Classic",
        "30-minute workouts. Well-rounded for fat loss and muscle toning.",
        90
    ),
    P90X3_LEAN(
        "P90X3 Lean",
        "30-minute workouts with extra cardio focus. Leaner approach.",
        90
    ),
    P90X3_MASS(
        "P90X3 Mass",
        "30-minute workouts focused on muscle hypertrophy.",
        90
    ),
    P90X3_DOUBLES(
        "P90X3 Doubles",
        "Two 30-minute sessions per day. Elite level.",
        90
    ),

    // Hybrid Plans
    HYBRID_P90X_X3(
        "P90X + X3 Hybrid",
        "P90X strength days with P90X3 cardio. Best of both worlds.",
        90
    )
}

/**
 * Individual workout definition
 */
data class Workout(
    val id: String,
    val name: String,
    val description: String,
    val duration: Int, // minutes
    val category: WorkoutCategory,
    val videoPath: String? = null,
    val hasAbRipper: Boolean = false
)

enum class WorkoutCategory {
    RESISTANCE,
    CARDIO,
    YOGA,
    STRETCH,
    CORE,
    PLYOMETRICS,
    MARTIAL_ARTS,
    RECOVERY
}

/**
 * A scheduled workout for a specific day in the plan
 */
data class ScheduledWorkout(
    val dayNumber: Int, // 1-90
    val week: Int,
    val phase: Int,
    val workout: Workout,
    val isRecoveryWeek: Boolean = false,
    val secondaryWorkout: Workout? = null // For Doubles schedules
)

/**
 * User's progress for a specific day
 */
@Entity(tableName = "day_progress")
data class DayProgress(
    @PrimaryKey
    val dayNumber: Int,
    val planType: PlanType,
    val date: LocalDate,
    val status: DayStatus = DayStatus.PENDING,
    val originalWorkoutId: String,
    val workoutSequenceNumber: Int? = null, // Which workout in the 90-workout sequence (1-90). Null for SKIP/REST days
    val swappedWithDay: Int? = null, // If workout was swapped
    val notes: String? = null,
    val completedDate: LocalDate? = null // Date when workout was actually completed
)

/**
 * User's active plan
 */
@Entity(tableName = "user_plan")
data class UserPlan(
    @PrimaryKey
    val id: Int = 1, // Single active plan
    val planType: PlanType,
    val startDate: LocalDate,
    val currentDay: Int = 1,
    val restDaysThisWeek: Int = 0,
    val weekStartDay: Int = 1 // Track which day the current week started
)

/**
 * Statistics for the user's progress
 */
data class ProgressStats(
    val totalCompleted: Int,
    val totalSkipped: Int,
    val totalRestDays: Int,
    val currentStreak: Int,
    val longestStreak: Int,
    val completionPercentage: Float,
    val currentPhase: Int,
    val currentWeek: Int
)
