package com.rally.tracker.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

class Converters {
    @TypeConverter
    fun fromStringList(value: List<String>): String = value.joinToString(",")

    @TypeConverter
    fun toStringList(value: String): List<String> = if (value.isEmpty()) emptyList() else value.split(",")
}

@Database(
    entities = [
        SessionEntity::class,
        ExerciseEntity::class,
        SessionExerciseEntity::class,
        ScheduleEntity::class,
        WorkoutDayEntity::class,
        EntryEntity::class,
        SetLogEntity::class,
        BodyMetricEntity::class,
        PhysioCheckEntity::class,
        SwapSuggestionEntity::class,
    ],
    version = RallyDatabase.VERSION,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class RallyDatabase : RoomDatabase() {
    abstract fun planDao(): PlanDao
    abstract fun workoutDao(): WorkoutDao
    abstract fun metricsDao(): MetricsDao
    abstract fun backupDao(): BackupDao

    companion object {
        const val VERSION = 2
        const val NAME = "rally.db"

        /**
         * Hand-written migrations, one per schema bump (e.g. `Migration(1, 2) { db -> ... }`).
         * Destructive migration is never enabled, so every version bump must add one here and
         * export a new schema JSON under app/schemas.
         */
        val MIGRATIONS: Array<Migration> = arrayOf(
            // 2: optional place label on workout days.
            object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE workout_days ADD COLUMN place TEXT")
                }
            },
        )
    }
}
