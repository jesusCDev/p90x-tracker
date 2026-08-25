package com.allvens.p90xtracker.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.allvens.p90xtracker.data.model.DayProgress
import com.allvens.p90xtracker.data.model.DayStatus
import com.allvens.p90xtracker.data.model.PlanType
import com.allvens.p90xtracker.data.model.UserPlan
import java.time.LocalDate

class Converters {
    @TypeConverter
    fun fromLocalDate(date: LocalDate?): String? = date?.toString()

    @TypeConverter
    fun toLocalDate(dateString: String?): LocalDate? = dateString?.let { LocalDate.parse(it) }

    @TypeConverter
    fun fromPlanType(planType: PlanType): String = planType.name

    @TypeConverter
    fun toPlanType(name: String): PlanType = PlanType.valueOf(name)

    @TypeConverter
    fun fromDayStatus(status: DayStatus): String = status.name

    @TypeConverter
    fun toDayStatus(name: String): DayStatus = DayStatus.valueOf(name)
}

@Database(
    entities = [UserPlan::class, DayProgress::class],
    version = 4,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun userPlanDao(): UserPlanDao
    abstract fun dayProgressDao(): DayProgressDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null
        
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Add completedDate column to day_progress table
                db.execSQL(
                    "ALTER TABLE day_progress ADD COLUMN completedDate TEXT"
                )
                // Set completedDate = date for all completed workouts
                db.execSQL(
                    "UPDATE day_progress SET completedDate = date WHERE status = 'COMPLETED'"
                )
            }
        }
        
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Add workoutSequenceNumber column
                db.execSQL(
                    "ALTER TABLE day_progress ADD COLUMN workoutSequenceNumber INTEGER"
                )
                
                // Assign sequence numbers to completed workouts based on completion date order
                // Get all completed workouts ordered by completion date
                db.query(
                    "SELECT dayNumber, planType FROM day_progress WHERE status = 'COMPLETED' " +
                        "ORDER BY completedDate ASC, dayNumber ASC"
                ).use { cursor ->
                    var sequenceNumber = 1
                    while (cursor.moveToNext()) {
                        val dayNumber = cursor.getInt(0)
                        val planType = cursor.getString(1)
                        db.execSQL(
                            "UPDATE day_progress SET workoutSequenceNumber = ? WHERE dayNumber = ? AND planType = ?",
                            arrayOf(sequenceNumber, dayNumber, planType)
                        )
                        sequenceNumber++
                    }
                }
                
                // SKIP/REST/PENDING days keep workoutSequenceNumber as null
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Distinguishes app-filled SKIP days from ones the user set by hand, so that
                // resetting a completion only undoes the app's own gap-fill.
                db.execSQL(
                    "ALTER TABLE day_progress ADD COLUMN autoSkipped INTEGER NOT NULL DEFAULT 0"
                )
                // Existing skips default to 0 (= user's own) on purpose: treating an unknown
                // skip as manual leaves it in place, which is the non-destructive guess.
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "p90x_tracker_database"
                )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
