package com.allvens.p90xtracker.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.allvens.p90xtracker.data.model.DayProgress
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

    @Query("DELETE FROM user_plan")
    suspend fun deleteAllPlans()

    @Query("UPDATE user_plan SET currentDay = :day WHERE id = 1")
    suspend fun updateCurrentDay(day: Int)
    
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

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProgress(progress: DayProgress)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(progressList: List<DayProgress>)

    @Query("DELETE FROM day_progress")
    suspend fun deleteAll()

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
}
