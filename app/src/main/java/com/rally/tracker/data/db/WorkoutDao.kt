package com.rally.tracker.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkoutDao {
    // ---- Workout days ----

    @Query("SELECT * FROM workout_days WHERE date = :date")
    suspend fun getDayByDate(date: String): WorkoutDayEntity?

    @Query("SELECT * FROM workout_days WHERE date = :date")
    fun observeDayByDate(date: String): Flow<WorkoutDayEntity?>

    @Query("SELECT * FROM workout_days WHERE id = :id")
    fun observeDay(id: String): Flow<WorkoutDayEntity?>

    @Query("SELECT * FROM workout_days WHERE id = :id")
    suspend fun getDay(id: String): WorkoutDayEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertDay(day: WorkoutDayEntity)

    @Update
    suspend fun updateDay(day: WorkoutDayEntity)

    @Query("DELETE FROM workout_days WHERE id = :id")
    suspend fun deleteDay(id: String)

    /** Deletes days that no longer hold any entries (after an entry delete). */
    @Query("DELETE FROM workout_days WHERE id = :id AND NOT EXISTS (SELECT 1 FROM entries WHERE workoutDayId = :id)")
    suspend fun deleteDayIfEmpty(id: String)

    // ---- Entries ----

    @Transaction
    @Query(
        """
        SELECT e.*, d.date AS date FROM entries e
        JOIN workout_days d ON d.id = e.workoutDayId
        WHERE d.date = :date
        ORDER BY e.createdAt
        """,
    )
    fun observeEntriesForDate(date: String): Flow<List<DatedEntry>>

    @Transaction
    @Query(
        """
        SELECT e.*, d.date AS date FROM entries e
        JOIN workout_days d ON d.id = e.workoutDayId
        WHERE e.workoutDayId = :dayId
        ORDER BY e.createdAt
        """,
    )
    fun observeEntriesForDay(dayId: String): Flow<List<DatedEntry>>

    @Transaction
    @Query(
        """
        SELECT e.*, d.date AS date FROM entries e
        JOIN workout_days d ON d.id = e.workoutDayId
        WHERE d.date = :date AND e.exerciseId = :exerciseId
        LIMIT 1
        """,
    )
    suspend fun getEntryFor(date: String, exerciseId: String): DatedEntry?

    @Transaction
    @Query("SELECT e.*, d.date AS date FROM entries e JOIN workout_days d ON d.id = e.workoutDayId WHERE e.id = :id")
    suspend fun getEntry(id: String): DatedEntry?

    /**
     * Most recent completed entry strictly before [date] for each of [exerciseIds].
     * Can return more than one row per exercise when two entries share a date; callers keep the newest.
     */
    @Transaction
    @Query(
        """
        SELECT e.*, d.date AS date FROM entries e
        JOIN workout_days d ON d.id = e.workoutDayId
        WHERE e.exerciseId IN (:exerciseIds) AND e.status = 'DONE' AND d.date < :date
          AND d.date = (
            SELECT MAX(d2.date) FROM entries e2
            JOIN workout_days d2 ON d2.id = e2.workoutDayId
            WHERE e2.exerciseId = e.exerciseId AND e2.status = 'DONE' AND d2.date < :date
          )
        """,
    )
    fun observeLastDoneBefore(exerciseIds: List<String>, date: String): Flow<List<DatedEntry>>

    @Transaction
    @Query(
        """
        SELECT e.*, d.date AS date FROM entries e
        JOIN workout_days d ON d.id = e.workoutDayId
        WHERE e.exerciseId = :exerciseId AND e.status = 'DONE' AND d.date < :date
        ORDER BY d.date DESC, e.createdAt DESC
        LIMIT 1
        """,
    )
    suspend fun getLastDoneBefore(exerciseId: String, date: String): DatedEntry?

    /** Every completed entry for an exercise, oldest first (for charts and PRs). */
    @Transaction
    @Query(
        """
        SELECT e.*, d.date AS date FROM entries e
        JOIN workout_days d ON d.id = e.workoutDayId
        WHERE e.exerciseId = :exerciseId AND e.status = 'DONE'
        ORDER BY d.date, e.createdAt
        """,
    )
    fun observeDoneEntriesForExercise(exerciseId: String): Flow<List<DatedEntry>>

    /**
     * Sets logged for [exerciseId] before the given entry (by date, then creation time),
     * excluding [excludeEntryId]. Used for PR detection.
     */
    @Query(
        """
        SELECT s.* FROM set_logs s
        JOIN entries e ON e.id = s.entryId
        JOIN workout_days d ON d.id = e.workoutDayId
        WHERE e.exerciseId = :exerciseId AND e.status = 'DONE' AND e.id != :excludeEntryId
          AND (d.date < :date OR (d.date = :date AND e.createdAt < :createdAt))
        """,
    )
    suspend fun getPriorSets(exerciseId: String, excludeEntryId: String, date: String, createdAt: Long): List<SetLogEntity>

    @Upsert
    suspend fun upsertEntry(entry: EntryEntity)

    @Delete
    suspend fun deleteEntry(entry: EntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSets(sets: List<SetLogEntity>)

    @Query("DELETE FROM set_logs WHERE entryId = :entryId")
    suspend fun deleteSetsForEntry(entryId: String)

    /** Replace an entry and all of its sets atomically. */
    @Transaction
    suspend fun replaceEntry(entry: EntryEntity, sets: List<SetLogEntity>) {
        upsertEntry(entry)
        deleteSetsForEntry(entry.id)
        if (sets.isNotEmpty()) insertSets(sets)
    }

    /** Exercises with at least one completed entry, most recently logged first. */
    @Query(
        """
        SELECT e.exerciseId FROM entries e
        JOIN workout_days d ON d.id = e.workoutDayId
        WHERE e.status = 'DONE'
        GROUP BY e.exerciseId
        ORDER BY MAX(d.date) DESC, MAX(e.createdAt) DESC
        """,
    )
    fun observeLoggedExerciseIds(): Flow<List<String>>

    /** Order in which exercises were logged in earlier workouts of a session (for "Up next"). */
    @Query(
        """
        SELECT d.date AS dayKey, e.exerciseId AS exerciseId, e.createdAt AS createdAt FROM entries e
        JOIN workout_days d ON d.id = e.workoutDayId
        WHERE d.sessionId = :sessionId AND d.date < :beforeDate AND e.status = 'DONE'
          AND d.date IN (SELECT date FROM workout_days WHERE sessionId = :sessionId AND date < :beforeDate ORDER BY date DESC LIMIT 8)
        """,
    )
    fun observeSessionLogOrder(sessionId: String, beforeDate: String): Flow<List<com.rally.tracker.domain.PastLog>>

    // ---- History ----

    @Query(
        """
        SELECT d.id, d.date, d.sessionId, s.name AS sessionName, s.colorToken,
          (SELECT COUNT(*) FROM entries e WHERE e.workoutDayId = d.id AND e.status = 'DONE') AS doneCount,
          (SELECT COUNT(*) FROM entries e WHERE e.workoutDayId = d.id AND e.status = 'SKIPPED') AS skippedCount,
          (SELECT COUNT(*) FROM set_logs sl JOIN entries e ON e.id = sl.entryId
             WHERE e.workoutDayId = d.id AND e.status = 'DONE') AS setCount,
          (SELECT COALESCE(SUM(COALESCE(sl.weightLb, 0) * COALESCE(sl.reps, 0)), 0)
             FROM set_logs sl JOIN entries e ON e.id = sl.entryId
             WHERE e.workoutDayId = d.id AND e.status = 'DONE') AS volumeLb
        FROM workout_days d
        LEFT JOIN sessions s ON s.id = d.sessionId
        WHERE EXISTS (SELECT 1 FROM entries e WHERE e.workoutDayId = d.id)
        ORDER BY d.date DESC
        """,
    )
    fun observeDaySummaries(): Flow<List<DaySummary>>
}
