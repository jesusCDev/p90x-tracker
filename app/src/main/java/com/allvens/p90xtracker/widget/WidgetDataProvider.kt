package com.allvens.p90xtracker.widget

import android.content.Context
import com.allvens.p90xtracker.data.database.AppDatabase
import com.allvens.p90xtracker.data.model.DayStatus
import com.allvens.p90xtracker.data.model.PlanSchedules
import com.allvens.p90xtracker.data.model.dayNumberOn
import com.allvens.p90xtracker.data.model.scheduledWorkoutFor
import com.allvens.p90xtracker.data.model.weekNumberFor

suspend fun loadWidgetState(context: Context): WidgetState? {
    val db = AppDatabase.getDatabase(context)
    val plan = db.userPlanDao().getActivePlanOnce() ?: return null
    val allProgress = db.dayProgressDao().getAllProgressOnce(plan.planType)
    val schedule = PlanSchedules.getSchedule(plan.planType)

    val currentDayNumber = plan.dayNumberOn()

    // Last 9 days of progress (8 previous + today)
    val recentDays = (8 downTo 0).map { daysAgo ->
        val dayNum = currentDayNumber - daysAgo
        if (dayNum < 1) {
            // Before the plan started
            WidgetDayInfo(status = DayStatus.PENDING, isToday = false)
        } else {
            val progress = allProgress.find { it.dayNumber == dayNum }
            WidgetDayInfo(status = progress?.status ?: DayStatus.PENDING, isToday = daysAgo == 0)
        }
    }

    val todayProgress = allProgress.find { it.dayNumber == currentDayNumber }
    val todayWorkout = scheduledWorkoutFor(todayProgress, allProgress, schedule)?.workout

    return WidgetState(
        recentDays = recentDays,
        currentWeek = weekNumberFor(currentDayNumber),
        completedCount = allProgress.count { it.status == DayStatus.COMPLETED },
        totalDays = plan.planType.totalDays,
        workoutName = todayWorkout?.name ?: "Rest Day",
        workoutCategory = todayWorkout?.category,
        hasAbRipper = todayWorkout?.hasAbRipper ?: false,
        todayCompleted = todayProgress?.status == DayStatus.COMPLETED
    )
}
