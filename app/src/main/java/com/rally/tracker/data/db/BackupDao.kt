package com.rally.tracker.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/** Bulk reads and writes used by backup export/import. */
@Dao
interface BackupDao {
    @Query("SELECT * FROM sessions") suspend fun sessions(): List<SessionEntity>
    @Query("SELECT * FROM exercises") suspend fun exercises(): List<ExerciseEntity>
    @Query("SELECT * FROM session_exercises") suspend fun sessionExercises(): List<SessionExerciseEntity>
    @Query("SELECT * FROM schedule") suspend fun schedules(): List<ScheduleEntity>
    @Query("SELECT * FROM workout_days") suspend fun workoutDays(): List<WorkoutDayEntity>
    @Query("SELECT * FROM entries") suspend fun entries(): List<EntryEntity>
    @Query("SELECT * FROM set_logs") suspend fun sets(): List<SetLogEntity>
    @Query("SELECT * FROM body_metrics") suspend fun bodyMetrics(): List<BodyMetricEntity>
    @Query("SELECT * FROM physio_checks") suspend fun physioChecks(): List<PhysioCheckEntity>
    @Query("SELECT * FROM swap_suggestions") suspend fun swaps(): List<SwapSuggestionEntity>
    @Query("SELECT * FROM physio_items") suspend fun physioItems(): List<PhysioItemEntity>
    @Query("SELECT * FROM habits") suspend fun habits(): List<HabitEntity>
    @Query("SELECT * FROM habit_checks") suspend fun habitChecks(): List<HabitCheckEntity>
    @Query("SELECT * FROM bp_checks") suspend fun bloodPressure(): List<BloodPressureEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertSessions(items: List<SessionEntity>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertExercises(items: List<ExerciseEntity>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertSessionExercises(items: List<SessionExerciseEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertSchedules(items: List<ScheduleEntity>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertWorkoutDays(items: List<WorkoutDayEntity>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertEntries(items: List<EntryEntity>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertSets(items: List<SetLogEntity>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertBodyMetrics(items: List<BodyMetricEntity>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertPhysioChecks(items: List<PhysioCheckEntity>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertSwaps(items: List<SwapSuggestionEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertPhysioItems(items: List<PhysioItemEntity>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertHabits(items: List<HabitEntity>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertHabitChecks(items: List<HabitCheckEntity>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertBloodPressure(items: List<BloodPressureEntity>)

    @Query("DELETE FROM set_logs") suspend fun clearSets()
    @Query("DELETE FROM entries") suspend fun clearEntries()
    @Query("DELETE FROM workout_days") suspend fun clearWorkoutDays()
    @Query("DELETE FROM body_metrics") suspend fun clearBodyMetrics()
    @Query("DELETE FROM physio_checks") suspend fun clearPhysioChecks()
    @Query("DELETE FROM swap_suggestions") suspend fun clearSwaps()
    @Query("DELETE FROM session_exercises") suspend fun clearSessionExercises()
    @Query("DELETE FROM schedule") suspend fun clearSchedule()
    @Query("DELETE FROM exercises") suspend fun clearExercises()
    @Query("DELETE FROM sessions") suspend fun clearSessions()
    @Query("DELETE FROM physio_items") suspend fun clearPhysioItems()
    @Query("DELETE FROM habit_checks") suspend fun clearHabitChecks()
    @Query("DELETE FROM habits") suspend fun clearHabits()
    @Query("DELETE FROM bp_checks") suspend fun clearBloodPressure()
}
