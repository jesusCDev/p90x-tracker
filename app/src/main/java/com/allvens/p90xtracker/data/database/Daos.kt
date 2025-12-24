package com.allvens.p90xtracker.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.allvens.p90xtracker.data.model.DayProgress
import com.allvens.p90xtracker.data.model.DayStatus
import com.allvens.p90xtracker.data.model.PlanType
import com.allvens.p90xtracker.data.model.UserPlan
import kotlinx.coroutines.flow.Flow

@Dao
interface UserPlanDao {

    @Query("SELECT * FROM user_plan WHERE id = 1")
    fun getActivePlan(): Flow<UserPlan?>

    @Query("SELECT * FROM user_plan WHERE id = 1")
    suspend fun getActivePlanOnce(): UserPlan?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlan(plan: UserPlan)

    @Update
    suspend fun updatePlan(plan: UserPlan)

    @Query("DELETE FROM user_plan")
    suspend fun deleteAllPlans()

    @Query("UPDATE user_plan SET currentDay = :day WHERE id = 1")
    suspend fun updateCurrentDay(day: Int)

    @Query("UPDATE user_plan SET restDaysThisWeek = :count WHERE id = 1")
    suspend fun updateRestDaysThisWeek(count: Int)

    @Query("UPDATE user_plan SET weekStartDay = :day WHERE id = 1")
    suspend fun updateWeekStartDay(day: Int)
    
    @Query("UPDATE user_plan SET startDate = :startDate WHERE id = 1")
    suspend fun updateStartDate(startDate: String)
}

@Dao
interface DayProgressDao {

    @Query("SELECT * FROM day_progress WHERE planType = :planType ORDER BY dayNumber ASC")
    fun getAllProgress(planType: PlanType): Flow<List<DayProgress>>

    @Query("SELECT * FROM day_progress WHERE planType = :planType ORDER BY dayNumber ASC")
    suspend fun getAllProgressOnce(planType: PlanType): List<DayProgress>

    @Query("SELECT * FROM day_progress WHERE dayNumber = :dayNumber AND planType = :planType")
    suspend fun getProgressForDay(dayNumber: Int, planType: PlanType): DayProgress?

    @Query("SELECT * FROM day_progress WHERE dayNumber BETWEEN :startDay AND :endDay AND planType = :planType")
    fun getProgressForRange(startDay: Int, endDay: Int, planType: PlanType): Flow<List<DayProgress>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProgress(progress: DayProgress)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllProgress(progressList: List<DayProgress>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(progressList: List<DayProgress>)

    @Update
    suspend fun updateProgress(progress: DayProgress)

    @Query("UPDATE day_progress SET status = :status WHERE dayNumber = :dayNumber AND planType = :planType")
    suspend fun updateDayStatus(dayNumber: Int, planType: PlanType, status: DayStatus)
    
    @Query("UPDATE day_progress SET status = :status, completedDate = :completedDate WHERE dayNumber = :dayNumber AND planType = :planType")
    suspend fun updateDayStatusWithDate(dayNumber: Int, planType: PlanType, status: DayStatus, completedDate: String?)

    @Query("UPDATE day_progress SET swappedWithDay = :swapDay WHERE dayNumber = :dayNumber AND planType = :planType")
    suspend fun updateSwappedDay(dayNumber: Int, planType: PlanType, swapDay: Int?)

    @Query("DELETE FROM day_progress WHERE planType = :planType")
    suspend fun deleteAllProgressForPlan(planType: PlanType)

    @Query("SELECT COUNT(*) FROM day_progress WHERE planType = :planType AND status = :status")
    suspend fun countByStatus(planType: PlanType, status: DayStatus): Int

    @Query("""
        SELECT COUNT(*) FROM day_progress 
        WHERE planType = :planType 
        AND status = 'REST_DAY' 
        AND dayNumber >= :weekStartDay 
        AND dayNumber < :weekStartDay + 7
    """)
    suspend fun countRestDaysInWeek(planType: PlanType, weekStartDay: Int): Int
    
    @Query("SELECT MAX(workoutSequenceNumber) FROM day_progress WHERE planType = :planType")
    suspend fun getMaxWorkoutSequence(planType: PlanType): Int?
    
    @Query("SELECT * FROM day_progress WHERE planType = :planType AND workoutSequenceNumber IS NOT NULL ORDER BY workoutSequenceNumber ASC")
    fun getCompletedWorkouts(planType: PlanType): Flow<List<DayProgress>>
    
    @Query("SELECT * FROM day_progress WHERE planType = :planType AND workoutSequenceNumber IS NOT NULL ORDER BY workoutSequenceNumber ASC")
    suspend fun getCompletedWorkoutsOnce(planType: PlanType): List<DayProgress>
}
