package com.rally.tracker.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface PlanDao {
    @Query("SELECT * FROM sessions ORDER BY sortOrder")
    fun observeSessions(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions ORDER BY sortOrder")
    suspend fun getSessions(): List<SessionEntity>

    @Query("SELECT * FROM sessions WHERE id = :id")
    suspend fun getSession(id: String): SessionEntity?

    @Query("SELECT COUNT(*) FROM sessions")
    suspend fun sessionCount(): Int

    @Upsert
    suspend fun upsertSessions(sessions: List<SessionEntity>)

    @Query(
        """
        SELECT e.* FROM exercises e
        JOIN session_exercises se ON se.exerciseId = e.id
        WHERE se.sessionId = :sessionId
        ORDER BY se.sortOrder
        """,
    )
    fun observeSessionExercises(sessionId: String): Flow<List<ExerciseEntity>>

    @Query(
        """
        SELECT e.* FROM exercises e
        JOIN session_exercises se ON se.exerciseId = e.id
        WHERE se.sessionId = :sessionId
        ORDER BY se.sortOrder
        """,
    )
    suspend fun getSessionExercises(sessionId: String): List<ExerciseEntity>

    @Query("SELECT sessionId, COUNT(*) AS count FROM session_exercises GROUP BY sessionId")
    fun observeSessionExerciseCounts(): Flow<List<SessionExerciseCount>>

    @Query("SELECT * FROM exercises WHERE isArchived = 0 ORDER BY name COLLATE NOCASE")
    fun observeActiveExercises(): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercises ORDER BY name COLLATE NOCASE")
    fun observeAllExercises(): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercises WHERE id = :id")
    suspend fun getExercise(id: String): ExerciseEntity?

    @Query("SELECT * FROM exercises WHERE id = :id")
    fun observeExercise(id: String): Flow<ExerciseEntity?>

    @Upsert
    suspend fun upsertExercises(exercises: List<ExerciseEntity>)

    @Upsert
    suspend fun upsertExercise(exercise: ExerciseEntity)

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM session_exercises WHERE sessionId = :sessionId")
    suspend fun maxSortOrder(sessionId: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSessionExercise(link: SessionExerciseEntity)

    @Upsert
    suspend fun upsertSessionExercises(links: List<SessionExerciseEntity>)

    @Query("DELETE FROM session_exercises WHERE sessionId = :sessionId AND exerciseId = :exerciseId")
    suspend fun removeSessionExercise(sessionId: String, exerciseId: String)

    /** Every plan link, for "already in Upper A" badges. */
    @Query("SELECT * FROM session_exercises")
    fun observeSessionLinks(): Flow<List<SessionExerciseEntity>>

    @Query("DELETE FROM session_exercises")
    suspend fun clearSessionExercises()

    @Transaction
    suspend fun reorderSessionExercises(sessionId: String, orderedExerciseIds: List<String>) {
        upsertSessionExercises(
            orderedExerciseIds.mapIndexed { index, id -> SessionExerciseEntity(sessionId, id, index) },
        )
    }

    @Query("SELECT * FROM schedule WHERE id = 0")
    fun observeSchedule(): Flow<ScheduleEntity?>

    @Query("SELECT * FROM schedule WHERE id = 0")
    suspend fun getSchedule(): ScheduleEntity?

    @Upsert
    suspend fun upsertSchedule(schedule: ScheduleEntity)

    @Query(
        """
        SELECT e.* FROM exercises e
        JOIN swap_suggestions s ON s.alternativeExerciseId = e.id
        WHERE s.exerciseId = :exerciseId AND e.isArchived = 0
        ORDER BY e.name COLLATE NOCASE
        """,
    )
    fun observeSwaps(exerciseId: String): Flow<List<ExerciseEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSwaps(swaps: List<SwapSuggestionEntity>)

    @Query("DELETE FROM swap_suggestions")
    suspend fun clearSwaps()
}
