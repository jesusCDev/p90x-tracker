package com.allvens.p90xtracker.widget

import android.content.Context
import com.allvens.p90xtracker.data.database.AppDatabase
import com.allvens.p90xtracker.data.model.DayStatus
import com.allvens.p90xtracker.data.model.PlanSchedules
import com.allvens.p90xtracker.data.model.WorkoutData
import java.time.LocalDate
import java.time.temporal.ChronoUnit

suspend fun loadWidgetState(context: Context): WidgetState? {
    val db = AppDatabase.getDatabase(context)
    val plan = db.userPlanDao().getActivePlanOnce() ?: return null
    val allProgress = db.dayProgressDao().getAllProgressOnce(plan.planType)
    val schedule = PlanSchedules.getSchedule(plan.planType)

    val today = LocalDate.now()
    val currentDayNumber = ChronoUnit.DAYS.between(plan.startDate, today).toInt() + 1
    val currentWeek = ((currentDayNumber - 1) / 7) + 1

    // Last 9 days of progress (8 previous + today)
    val recentDays = (8 downTo 0).map { daysAgo ->
        val dayNum = currentDayNumber - daysAgo
        if (dayNum < 1) {
            // Before the plan started
            WidgetDayInfo(status = DayStatus.PENDING, isToday = false)
        } else {
            val progress = allProgress.find { it.dayNumber == dayNum }
            val status = progress?.status ?: DayStatus.PENDING
            WidgetDayInfo(status = status, isToday = daysAgo == 0)
        }
    }

    // Completed count
    val completedCount = allProgress.count { it.status == DayStatus.COMPLETED }

    // Today's workout — match HomeScreen's selectedWorkout logic exactly
    val todayProgress = allProgress.find { it.dayNumber == currentDayNumber }
    val todayCompleted = todayProgress?.status == DayStatus.COMPLETED

    // 1. Use workoutSequenceNumber to index the schedule (same as HomeScreen selectedWorkout)
    val workoutSeq = todayProgress?.workoutSequenceNumber
    val scheduledWorkout = if (workoutSeq != null) {
        schedule.getOrNull(workoutSeq - 1)
    } else {
        val maxSeq = allProgress.mapNotNull { it.workoutSequenceNumber }.maxOrNull() ?: 0
        val nextWorkoutNum = maxSeq + 1
        if (nextWorkoutNum <= plan.planType.totalDays) {
            schedule.getOrNull(nextWorkoutNum - 1)
        } else null
    }

    // 2. Override with originalWorkoutId if a swap happened (same as HomeScreen todayWorkout)
    val todayWorkout = todayProgress?.let { progress ->
        WorkoutData.allWorkouts[progress.originalWorkoutId]
    } ?: scheduledWorkout?.workout

    return WidgetState(
        recentDays = recentDays,
        currentWeek = currentWeek,
        completedCount = completedCount,
        totalDays = plan.planType.totalDays,
        workoutName = todayWorkout?.name ?: "Rest Day",
        workoutCategory = todayWorkout?.category,
        hasAbRipper = todayWorkout?.hasAbRipper ?: false,
        todayCompleted = todayCompleted
    )
}
