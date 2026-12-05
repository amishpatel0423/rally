package com.rally.tracker.data.repo

import androidx.room.withTransaction
import com.rally.tracker.data.DataChangeNotifier
import com.rally.tracker.data.DateProvider
import com.rally.tracker.data.db.ExerciseEntity
import com.rally.tracker.data.db.ExerciseType
import com.rally.tracker.data.db.RallyDatabase
import com.rally.tracker.data.db.ScheduleEntity
import com.rally.tracker.data.db.SessionEntity
import com.rally.tracker.data.db.SessionExerciseEntity
import com.rally.tracker.data.library.LibraryExercise
import com.rally.tracker.data.seed.SeedPlan
import com.rally.tracker.domain.ScheduleResolver
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlanRepository @Inject constructor(
    private val db: RallyDatabase,
    private val dates: DateProvider,
    private val notifier: DataChangeNotifier,
) {
    private val dao = db.planDao()

    val sessions: Flow<List<SessionEntity>> = dao.observeSessions()
    val schedule: Flow<ScheduleEntity?> = dao.observeSchedule()
    val activeExercises: Flow<List<ExerciseEntity>> = dao.observeActiveExercises()
    val allExercises: Flow<List<ExerciseEntity>> = dao.observeAllExercises()
    val sessionExerciseCounts: Flow<Map<String, Int>> =
        dao.observeSessionExerciseCounts().map { rows -> rows.associate { it.sessionId to it.count } }

    fun sessionExercises(sessionId: String): Flow<List<ExerciseEntity>> = dao.observeSessionExercises(sessionId)

    fun exercise(id: String): Flow<ExerciseEntity?> = dao.observeExercise(id)

    fun swaps(exerciseId: String): Flow<List<ExerciseEntity>> = dao.observeSwaps(exerciseId)

    suspend fun getExercise(id: String): ExerciseEntity? = dao.getExercise(id)

    suspend fun getSession(id: String): SessionEntity? = dao.getSession(id)

    suspend fun getSessions(): List<SessionEntity> = dao.getSessions()

    suspend fun getSessionExercises(sessionId: String): List<ExerciseEntity> = dao.getSessionExercises(sessionId)

    suspend fun getSchedule(): ScheduleEntity? = dao.getSchedule()

    /** The session planned for [date] by the schedule (ignores manual switches). */
    suspend fun scheduledSessionId(date: LocalDate): String? =
        dao.getSchedule()?.let { ScheduleResolver.sessionIdFor(date, it) }

    /** Seeds the default plan on first launch. Safe to call on every start. */
    suspend fun ensureSeeded() {
        if (dao.sessionCount() > 0) return
        db.withTransaction {
            if (dao.sessionCount() > 0) return@withTransaction
            dao.upsertSessions(SeedPlan.sessions)
            dao.upsertExercises(SeedPlan.exercises)
            dao.upsertSessionExercises(SeedPlan.sessionExercises)
            dao.insertSwaps(SeedPlan.swaps)
            if (dao.getSchedule() == null) dao.upsertSchedule(SeedPlan.defaultSchedule(dates.today().toString()))
        }
        notifier.onWorkoutDataChanged()
    }

    /** Restores the seeded sessions, exercises, swaps and schedule. Logged workouts are kept. */
    suspend fun resetToDefaultPlan() {
        db.withTransaction {
            dao.upsertSessions(SeedPlan.sessions)
            dao.upsertExercises(SeedPlan.exercises)
            dao.clearSessionExercises()
            dao.upsertSessionExercises(SeedPlan.sessionExercises)
            dao.clearSwaps()
            dao.insertSwaps(SeedPlan.swaps)
            dao.upsertSchedule(SeedPlan.defaultSchedule(dates.today().toString()))
        }
        notifier.onWorkoutDataChanged()
    }

    suspend fun updateSession(session: SessionEntity) {
        dao.upsertSessions(listOf(session))
        notifier.onWorkoutDataChanged()
    }

    suspend fun updateExercise(exercise: ExerciseEntity) {
        dao.upsertExercise(exercise)
        notifier.onWorkoutDataChanged()
    }

    suspend fun createExercise(name: String, type: ExerciseType): ExerciseEntity {
        val exercise = ExerciseEntity(
            id = UUID.randomUUID().toString(),
            name = name.trim(),
            type = type,
            perSide = false,
            sideLabel = null,
            defaultSets = if (type == ExerciseType.CARDIO) 1 else 3,
            targetReps = if (type == ExerciseType.WEIGHT || type == ExerciseType.BODYWEIGHT) 10 else null,
            targetSeconds = when (type) {
                ExerciseType.TIMED -> 30
                ExerciseType.CARDIO -> 10 * 60
                else -> null
            },
            formTip = null,
            safetyNote = null,
            progressionStepLb = 2.5,
            isArchived = false,
        )
        dao.upsertExercise(exercise)
        return exercise
    }

    /** Session ids each exercise belongs to. */
    val sessionMembership: Flow<Map<String, Set<String>>> = dao.observeSessionLinks()
        .map { links -> links.groupBy({ it.exerciseId }, { it.sessionId }).mapValues { it.value.toSet() } }

    /** Makes sure a database exercise exists in "My exercises" (un-archiving it if needed) and returns it. */
    suspend fun ensureLibraryExercise(item: LibraryExercise): ExerciseEntity {
        val existing = dao.getExercise(item.exerciseId)
        val exercise = when {
            existing == null -> item.toEntity()
            existing.isArchived -> existing.copy(isArchived = false)
            else -> return existing
        }
        dao.upsertExercise(exercise)
        notifier.onWorkoutDataChanged()
        return exercise
    }

    /** Adds a database exercise to a session, creating it first if needed. */
    suspend fun addLibraryExerciseToSession(sessionId: String, item: LibraryExercise) {
        val exercise = ensureLibraryExercise(item)
        addToSession(sessionId, exercise.id)
    }

    suspend fun addToSession(sessionId: String, exerciseId: String) {
        dao.insertSessionExercise(SessionExerciseEntity(sessionId, exerciseId, dao.maxSortOrder(sessionId) + 1))
        notifier.onWorkoutDataChanged()
    }

    suspend fun removeFromSession(sessionId: String, exerciseId: String) {
        dao.removeSessionExercise(sessionId, exerciseId)
        notifier.onWorkoutDataChanged()
    }

    suspend fun reorderSession(sessionId: String, orderedExerciseIds: List<String>) {
        dao.reorderSessionExercises(sessionId, orderedExerciseIds)
        notifier.onWorkoutDataChanged()
    }

    suspend fun updateSchedule(schedule: ScheduleEntity) {
        dao.upsertSchedule(schedule)
        notifier.onWorkoutDataChanged()
    }
}
