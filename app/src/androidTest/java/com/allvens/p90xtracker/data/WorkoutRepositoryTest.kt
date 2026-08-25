package com.allvens.p90xtracker.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.allvens.p90xtracker.data.database.AppDatabase
import com.allvens.p90xtracker.data.model.DayStatus
import com.allvens.p90xtracker.data.model.PlanType
import com.allvens.p90xtracker.data.repository.WorkoutRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/**
 * Room-backed, so these live in androidTest rather than the JVM suite.
 * Run with: ./gradlew connectedDebugAndroidTest
 */
@RunWith(AndroidJUnit4::class)
class WorkoutRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var repo: WorkoutRepository
    private val plan = PlanType.P90X_CLASSIC

    @Before
    fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java
        ).build()
        repo = WorkoutRepository(db)
        repo.startNewPlan(plan, LocalDate.of(2026, 1, 1))
    }

    @After
    fun tearDown() = db.close()

    private suspend fun statusOf(day: Int) =
        db.dayProgressDao().getProgressForDay(day, plan)!!.status

    private suspend fun autoSkippedOf(day: Int) =
        db.dayProgressDao().getProgressForDay(day, plan)!!.autoSkipped

    @Test
    fun completingADayAutoSkipsOnlyThePendingGap() = runBlocking {
        repo.markDayComplete(1, plan)
        repo.markDaySkipped(3, plan)      // the user's own skip
        repo.markDayComplete(5, plan)     // should auto-skip day 4 only

        assertEquals(DayStatus.SKIPPED, statusOf(3))
        assertEquals("day 3 was the user's skip", false, autoSkippedOf(3))
        assertEquals(DayStatus.SKIPPED, statusOf(4))
        assertEquals("day 4 was filled in by the app", true, autoSkippedOf(4))
    }

    /** The bug: reset used to clear every SKIP in the range, including the user's own. */
    @Test
    fun resetUndoesTheAutoSkipButKeepsAManualOne() = runBlocking {
        repo.markDayComplete(1, plan)
        repo.markDaySkipped(3, plan)
        repo.markDayComplete(5, plan)

        repo.resetDayStatus(5, plan)

        assertEquals("manual skip must survive", DayStatus.SKIPPED, statusOf(3))
        assertEquals("auto skip must be undone", DayStatus.PENDING, statusOf(4))
        assertEquals(DayStatus.PENDING, statusOf(5))
    }

    /** A double tap must not burn a second slot and leave a hole in the sequence. */
    @Test
    fun markDayCompleteIsIdempotent() = runBlocking {
        repo.markDayComplete(1, plan)
        repo.markDayComplete(2, plan)
        repo.markDayComplete(2, plan)
        repo.markDayComplete(2, plan)

        val seqs = db.dayProgressDao().getAllProgressOnce(plan)
            .mapNotNull { it.workoutSequenceNumber }
            .sorted()
        assertEquals(listOf(1, 2), seqs)
    }

    @Test
    fun restAndSkipConsumeNoWorkoutSlot() = runBlocking {
        repo.markDayComplete(1, plan)
        repo.markDayAsRest(2, plan, weekStartDay = 1)
        repo.markDaySkipped(3, plan)
        repo.markDayComplete(4, plan)

        val dao = db.dayProgressDao()
        assertEquals(1, dao.getProgressForDay(1, plan)!!.workoutSequenceNumber)
        assertEquals(null, dao.getProgressForDay(2, plan)!!.workoutSequenceNumber)
        assertEquals(null, dao.getProgressForDay(3, plan)!!.workoutSequenceNumber)
        assertEquals(2, dao.getProgressForDay(4, plan)!!.workoutSequenceNumber)
    }

    @Test
    fun startNewPlanReplacesThePreviousPlansRows() = runBlocking {
        repo.markDayComplete(1, plan)
        repo.startNewPlan(PlanType.P90X3_LEAN, LocalDate.of(2026, 2, 1))

        val dao = db.dayProgressDao()
        assertEquals(0, dao.getAllProgressOnce(plan).size)
        assertEquals(
            PlanType.P90X3_LEAN.totalDays,
            dao.getAllProgressOnce(PlanType.P90X3_LEAN).size
        )
    }
}
