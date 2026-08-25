package com.allvens.p90xtracker.data.repository

import androidx.room.withTransaction
import com.allvens.p90xtracker.data.BackupManager
import com.allvens.p90xtracker.data.database.AppDatabase
import com.allvens.p90xtracker.data.model.*
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

class WorkoutRepository(
    private val database: AppDatabase,
    private val backupManager: BackupManager? = null
) {
    private val userPlanDao = database.userPlanDao()
    private val dayProgressDao = database.dayProgressDao()

    // ==================== USER PLAN ====================

    fun getActivePlan(): Flow<UserPlan?> = userPlanDao.getActivePlan()

    suspend fun getActivePlanOnce(): UserPlan? = userPlanDao.getActivePlanOnce()

    suspend fun startNewPlan(planType: PlanType, startDate: LocalDate = LocalDate.now()) {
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

        // dayNumber is the sole primary key, so the table only ever holds one plan's rows.
        // Wipe unconditionally - deleting "for planType" left the previous plan's rows behind.
        database.withTransaction {
            userPlanDao.deleteAllPlans()
            dayProgressDao.deleteAll()
            userPlanDao.insertPlan(
                UserPlan(
                    planType = planType,
                    startDate = startDate,
                    currentDay = 1,
                    restDaysThisWeek = 0,
                    weekStartDay = 1
                )
            )
            dayProgressDao.insertAll(progressList)
        }
    }

    suspend fun updateCurrentDay(day: Int) {
        userPlanDao.updateCurrentDay(day)
    }

    suspend fun updateStartDate(newStartDate: LocalDate, planType: PlanType) {
        val allProgress = dayProgressDao.getAllProgressOnce(planType)
        val updated = allProgress.map { it.copy(date = newStartDate.plusDays(it.dayNumber - 1L)) }
        database.withTransaction {
            userPlanDao.updateStartDate(newStartDate.toString())
            dayProgressDao.insertAll(updated)
        }
    }

    // ==================== DAY PROGRESS ====================

    fun getAllProgress(planType: PlanType): Flow<List<DayProgress>> =
        dayProgressDao.getAllProgress(planType)

    /**
     * Mark [dayNumber] complete, assign it the next workout slot in the program sequence,
     * and fill any PENDING calendar days between it and the previous completed day with SKIP.
     *
     * The gap-fill used to live in HomeScreen, duplicated across three callbacks, each reading
     * a stale Compose snapshot behind a `delay(100)`. It reads fresh rows here instead.
     */
    suspend fun markDayComplete(
        dayNumber: Int,
        planType: PlanType,
        completedDate: LocalDate = LocalDate.now()
    ) {
        database.withTransaction {
            val progress = dayProgressDao.getProgressForDay(dayNumber, planType) ?: return@withTransaction
            // Idempotent. The UI guard reads a Compose snapshot, so a double tap can land two
            // transactions here; without this the second burns another slot and leaves a
            // permanent hole in the workout sequence.
            if (progress.status == DayStatus.COMPLETED && progress.workoutSequenceNumber != null) {
                return@withTransaction
            }
            val nextSequence = (dayProgressDao.getMaxWorkoutSequence(planType) ?: 0) + 1

            dayProgressDao.insertProgress(
                progress.copy(
                    status = DayStatus.COMPLETED,
                    completedDate = completedDate,
                    workoutSequenceNumber = nextSequence
                )
            )

            val previousCompleted = dayProgressDao.getAllProgressOnce(planType)
                .filter { it.status == DayStatus.COMPLETED && it.dayNumber < dayNumber }
                .maxByOrNull { it.dayNumber }
                ?.dayNumber
                ?: return@withTransaction

            for (day in (previousCompleted + 1) until dayNumber) {
                val gap = dayProgressDao.getProgressForDay(day, planType) ?: continue
                if (gap.status == DayStatus.PENDING) {
                    dayProgressDao.insertProgress(
                        gap.copy(
                            status = DayStatus.SKIPPED,
                            workoutSequenceNumber = null,
                            autoSkipped = true
                        )
                    )
                }
            }
        }

        // Best effort - never fail the completion because a backup could not be written.
        try {
            backupManager?.createBackupAutomatically()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /** An explicit skip by the user. [resetDayStatus] must never clear these. */
    suspend fun markDaySkipped(dayNumber: Int, planType: PlanType) {
        // SKIP days don't get workout sequences - clear it if it exists
        val progress = dayProgressDao.getProgressForDay(dayNumber, planType) ?: return
        dayProgressDao.insertProgress(
            progress.copy(
                status = DayStatus.SKIPPED,
                workoutSequenceNumber = null,
                autoSkipped = false
            )
        )
    }

    suspend fun markDayAsRest(dayNumber: Int, planType: PlanType, weekStartDay: Int): Boolean {
        // Max 2 rest days per week
        if (dayProgressDao.countRestDaysInWeek(planType, weekStartDay) >= 2) return false

        val progress = dayProgressDao.getProgressForDay(dayNumber, planType) ?: return false
        dayProgressDao.insertProgress(
            progress.copy(
                status = DayStatus.REST_DAY,
                workoutSequenceNumber = null,
                autoSkipped = false
            )
        )
        return true
    }

    /**
     * Reset [dayNumber] to PENDING and undo the gap-fill [markDayComplete] performed for it.
     *
     * Only SKIP days the app filled in itself are cleared. A skip the user set by hand stays -
     * this used to wipe those too, silently losing the user's own edits.
     */
    suspend fun resetDayStatus(dayNumber: Int, planType: PlanType) {
        database.withTransaction {
            val progress = dayProgressDao.getProgressForDay(dayNumber, planType) ?: return@withTransaction
            dayProgressDao.insertProgress(
                progress.copy(
                    status = DayStatus.PENDING,
                    workoutSequenceNumber = null,
                    completedDate = null,
                    autoSkipped = false
                )
            )

            val previousCompleted = dayProgressDao.getAllProgressOnce(planType)
                .filter { it.status == DayStatus.COMPLETED && it.dayNumber < dayNumber }
                .maxByOrNull { it.dayNumber }
                ?.dayNumber
                ?: return@withTransaction

            for (day in (previousCompleted + 1) until dayNumber) {
                val gap = dayProgressDao.getProgressForDay(day, planType) ?: continue
                if (gap.status == DayStatus.SKIPPED && gap.autoSkipped) {
                    dayProgressDao.insertProgress(
                        gap.copy(status = DayStatus.PENDING, autoSkipped = false)
                    )
                }
            }
        }
    }

    // ==================== SCHEDULE ACCESS ====================

    fun getSchedule(planType: PlanType): List<ScheduledWorkout> =
        PlanSchedules.getSchedule(planType)
}
