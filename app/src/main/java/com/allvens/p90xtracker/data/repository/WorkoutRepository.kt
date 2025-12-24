package com.allvens.p90xtracker.data.repository

import com.allvens.p90xtracker.data.BackupManager
import com.allvens.p90xtracker.data.database.DayProgressDao
import com.allvens.p90xtracker.data.database.UserPlanDao
import com.allvens.p90xtracker.data.model.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

class WorkoutRepository(
    private val userPlanDao: UserPlanDao,
    private val dayProgressDao: DayProgressDao,
    private val backupManager: BackupManager? = null
) {
    // ==================== USER PLAN ====================

    fun getActivePlan(): Flow<UserPlan?> = userPlanDao.getActivePlan()

    suspend fun getActivePlanOnce(): UserPlan? = userPlanDao.getActivePlanOnce()

    suspend fun startNewPlan(planType: PlanType, startDate: LocalDate = LocalDate.now()) {
        // Delete existing plan and progress
        userPlanDao.deleteAllPlans()
        dayProgressDao.deleteAllProgressForPlan(planType)

        // Create new plan
        val plan = UserPlan(
            planType = planType,
            startDate = startDate,
            currentDay = 1,
            restDaysThisWeek = 0,
            weekStartDay = 1
        )
        userPlanDao.insertPlan(plan)

        // Initialize all 90 days of progress
        val schedule = PlanSchedules.getSchedule(planType)
        val progressList = schedule.mapIndexed { index, scheduledWorkout ->
            DayProgress(
                dayNumber = index + 1,
                planType = planType,
                date = startDate.plusDays(index.toLong()),
                status = DayStatus.PENDING,
                originalWorkoutId = scheduledWorkout.workout.id
            )
        }
        dayProgressDao.insertAllProgress(progressList)
    }

    suspend fun updateCurrentDay(day: Int) {
        userPlanDao.updateCurrentDay(day)
    }
    
    suspend fun updateStartDate(newStartDate: LocalDate, planType: PlanType) {
        userPlanDao.updateStartDate(newStartDate.toString())
        
        // Recalculate all progress dates based on new start date
        val allProgress = dayProgressDao.getAllProgressOnce(planType)
        val updatedProgress = allProgress.map { progress ->
            progress.copy(date = newStartDate.plusDays(progress.dayNumber - 1L))
        }
        dayProgressDao.insertAllProgress(updatedProgress)
    }
    
    /**
     * Process missed calendar days and return the current workout day.
     * Rule: After a workout, 1 REST day allowed, then ALL SKIP until next workout.
     * REST/SKIP days don't have workouts - only COMPLETED days consume workout slots.
     */
    suspend fun processMissedDaysAndAdvance(calendarDayNumber: Int, planType: PlanType): Int {
        val allProgress = dayProgressDao.getAllProgressOnce(planType)
        var lastCompletedDay: Int? = null
        
        // Find the last completed workout
        for (day in (calendarDayNumber - 1) downTo 1) {
            val progress = allProgress.find { it.dayNumber == day }
            if (progress?.status == DayStatus.COMPLETED) {
                lastCompletedDay = day
                break
            }
        }
        
        // Process all calendar days that have passed
        for (day in 1 until calendarDayNumber) {
            val progress = allProgress.find { it.dayNumber == day } ?: continue
            
            // Skip if already has a status
            if (progress.status != DayStatus.PENDING) {
                continue
            }
            
            // This calendar day was missed (still PENDING but date has passed)
            // Check if this is the day immediately after last workout
            if (lastCompletedDay != null && day == lastCompletedDay + 1) {
                // First day after workout, mark as REST
                dayProgressDao.updateDayStatus(day, planType, DayStatus.REST_DAY)
            } else {
                // All other missed days are SKIP
                dayProgressDao.updateDayStatus(day, planType, DayStatus.SKIPPED)
            }
        }
        
        // Find the next PENDING day for the next workout
        val nextPendingDay = allProgress
            .firstOrNull { it.dayNumber >= calendarDayNumber && it.status == DayStatus.PENDING }
            ?.dayNumber
            ?: calendarDayNumber
        
        return nextPendingDay
    }

    // ==================== DAY PROGRESS ====================

    fun getAllProgress(planType: PlanType): Flow<List<DayProgress>> =
        dayProgressDao.getAllProgress(planType)

    fun getProgressForWeek(planType: PlanType, weekStartDay: Int): Flow<List<DayProgress>> =
        dayProgressDao.getProgressForRange(weekStartDay, weekStartDay + 6, planType)

    suspend fun markDayComplete(dayNumber: Int, planType: PlanType, completedDate: LocalDate = LocalDate.now()) {
        // Get the next workout sequence number
        val nextSequence = (dayProgressDao.getMaxWorkoutSequence(planType) ?: 0) + 1
        
        // Update the day with COMPLETED status and assign workout sequence
        val progress = dayProgressDao.getProgressForDay(dayNumber, planType)
        if (progress != null) {
            dayProgressDao.insertProgress(
                progress.copy(
                    status = DayStatus.COMPLETED,
                    completedDate = completedDate,
                    workoutSequenceNumber = nextSequence
                )
            )
        }
        
        // Trigger automatic backup after completing a workout
        try {
            backupManager?.createBackupAutomatically()
        } catch (e: Exception) {
            e.printStackTrace() // Don't fail the completion if backup fails
        }
    }

    suspend fun markDaySkipped(dayNumber: Int, planType: PlanType) {
        // SKIP days don't get workout sequences - clear it if it exists
        val progress = dayProgressDao.getProgressForDay(dayNumber, planType)
        if (progress != null) {
            dayProgressDao.insertProgress(
                progress.copy(
                    status = DayStatus.SKIPPED,
                    workoutSequenceNumber = null
                )
            )
        }
    }

    suspend fun markDayAsRest(dayNumber: Int, planType: PlanType, weekStartDay: Int): Boolean {
        // Check if max 2 rest days reached this week
        val currentRestDays = dayProgressDao.countRestDaysInWeek(planType, weekStartDay)
        if (currentRestDays >= 2) {
            return false // Can't add more rest days this week
        }
        
        // REST days don't get workout sequences - clear it if it exists
        val progress = dayProgressDao.getProgressForDay(dayNumber, planType)
        if (progress != null) {
            dayProgressDao.insertProgress(
                progress.copy(
                    status = DayStatus.REST_DAY,
                    workoutSequenceNumber = null
                )
            )
        }
        return true
    }

    suspend fun resetDayStatus(dayNumber: Int, planType: PlanType) {
        // Reset also clears workout sequence
        val progress = dayProgressDao.getProgressForDay(dayNumber, planType)
        if (progress != null) {
            dayProgressDao.insertProgress(
                progress.copy(
                    status = DayStatus.PENDING,
                    workoutSequenceNumber = null,
                    completedDate = null
                )
            )
        }
    }

    // ==================== WORKOUT SWAPPING ====================

    suspend fun swapWorkouts(day1: Int, day2: Int, planType: PlanType) {
        val progress1 = dayProgressDao.getProgressForDay(day1, planType) ?: return
        val progress2 = dayProgressDao.getProgressForDay(day2, planType) ?: return

        // Swap the original workout IDs
        dayProgressDao.insertProgress(
            progress1.copy(
                originalWorkoutId = progress2.originalWorkoutId,
                swappedWithDay = day2
            )
        )
        dayProgressDao.insertProgress(
            progress2.copy(
                originalWorkoutId = progress1.originalWorkoutId,
                swappedWithDay = day1
            )
        )
    }

    // ==================== STATISTICS ====================

    suspend fun getProgressStats(planType: PlanType, weekStartDay: Int): ProgressStats {
        val completed = dayProgressDao.countByStatus(planType, DayStatus.COMPLETED)
        val skipped = dayProgressDao.countByStatus(planType, DayStatus.SKIPPED)
        val restDays = dayProgressDao.countByStatus(planType, DayStatus.REST_DAY)

        val totalDays = planType.totalDays
        val percentage = if (totalDays > 0) completed.toFloat() / totalDays else 0f

        // Calculate current week and phase based on completed + skipped + rest
        val totalHandled = completed + skipped + restDays
        val currentWeek = (totalHandled / 7) + 1
        val currentPhase = when {
            currentWeek <= 3 -> 1
            currentWeek == 4 -> 0 // Recovery
            currentWeek <= 7 -> 2
            currentWeek == 8 -> 0 // Recovery
            currentWeek <= 12 -> 3
            else -> 0 // Final recovery
        }

        return ProgressStats(
            totalCompleted = completed,
            totalSkipped = skipped,
            totalRestDays = restDays,
            currentStreak = calculateStreak(planType),
            longestStreak = 0, // Would need to calculate from history
            completionPercentage = percentage,
            currentPhase = currentPhase,
            currentWeek = currentWeek.coerceAtMost(13)
        )
    }

    private suspend fun calculateStreak(planType: PlanType): Int {
        // Simple streak calculation - count consecutive completed days from the end
        // This is a simplified version; could be enhanced
        return 0 // Placeholder
    }

    // ==================== SCHEDULE ACCESS ====================

    fun getSchedule(planType: PlanType): List<ScheduledWorkout> =
        PlanSchedules.getSchedule(planType)

    fun getWorkoutForDay(planType: PlanType, dayNumber: Int): ScheduledWorkout? {
        val schedule = PlanSchedules.getSchedule(planType)
        return schedule.getOrNull(dayNumber - 1)
    }

    fun getWorkoutById(workoutId: String): Workout? =
        WorkoutData.allWorkouts[workoutId]
}
