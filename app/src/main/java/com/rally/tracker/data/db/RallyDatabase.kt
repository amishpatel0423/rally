package com.rally.tracker.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.rally.tracker.data.seed.SeedPlan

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
        PhysioItemEntity::class,
        HabitEntity::class,
        HabitCheckEntity::class,
        BloodPressureEntity::class,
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
    abstract fun habitDao(): HabitDao

    companion object {
        const val VERSION = 5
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
            // 3: editable physio exercises, and habits with reminders.
            object : Migration(2, 3) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `physio_items` (`key` TEXT NOT NULL, `title` TEXT NOT NULL, " +
                            "`detail` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL, PRIMARY KEY(`key`))",
                    )
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `habits` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `emoji` TEXT NOT NULL, " +
                            "`colorToken` TEXT NOT NULL, `days` INTEGER NOT NULL, `targetPerDay` INTEGER NOT NULL, " +
                            "`reminderMode` TEXT NOT NULL, `reminderTimes` TEXT NOT NULL, `intervalMinutes` INTEGER NOT NULL, " +
                            "`windowStart` TEXT NOT NULL, `windowEnd` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL, " +
                            "`archived` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                    )
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `habit_checks` (`habitId` TEXT NOT NULL, `date` TEXT NOT NULL, " +
                            "`count` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`habitId`, `date`))",
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_habit_checks_date` ON `habit_checks` (`date`)")
                    seedPhysio(db)
                }
            },
            // 4: switching a day's session shifts the rest of the plan along the sequence.
            object : Migration(3, 4) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE schedule ADD COLUMN shiftFromDate TEXT")
                    db.execSQL("ALTER TABLE schedule ADD COLUMN shiftOffset INTEGER NOT NULL DEFAULT 0")
                }
            },
            // 5: blood pressure checks.
            object : Migration(4, 5) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `bp_checks` (`id` TEXT NOT NULL, `date` TEXT NOT NULL, `takenAt` INTEGER NOT NULL, " +
                            "`sys1` INTEGER NOT NULL, `dia1` INTEGER NOT NULL, `pulse1` INTEGER, `sys2` INTEGER, `dia2` INTEGER, " +
                            "`pulse2` INTEGER, `sys3` INTEGER, `dia3` INTEGER, `pulse3` INTEGER, `note` TEXT NOT NULL, PRIMARY KEY(`id`))",
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_bp_checks_date` ON `bp_checks` (`date`)")
                }
            },
        )

        /** Adds the default physio exercises (from the original plan). */
        fun seedPhysio(db: SupportSQLiteDatabase) {
            SeedPlan.physioItems.forEachIndexed { i, item ->
                db.execSQL(
                    "INSERT OR IGNORE INTO physio_items (`key`, title, detail, sortOrder) VALUES (?, ?, ?, ?)",
                    arrayOf<Any>(item.key, item.title, item.detail, i),
                )
            }
        }

        /** Seeds the default physio exercises when the database is first created. */
        val CALLBACK = object : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) = seedPhysio(db)
        }
    }
}
