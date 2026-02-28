package com.allvens.p90xtracker.widget

import com.allvens.p90xtracker.data.model.DayStatus
import com.allvens.p90xtracker.data.model.WorkoutCategory

data class WidgetDayInfo(
    val status: DayStatus,
    val isToday: Boolean
)

data class WidgetState(
    val recentDays: List<WidgetDayInfo>,
    val currentWeek: Int,
    val completedCount: Int,
    val totalDays: Int,
    val workoutName: String,
    val workoutCategory: WorkoutCategory?,
    val hasAbRipper: Boolean,
    val todayCompleted: Boolean
)
