package com.rally.tracker.data.repo

import androidx.room.withTransaction
import com.rally.tracker.data.DataChangeNotifier
import com.rally.tracker.data.DateProvider
import com.rally.tracker.data.db.DatedEntry
import com.rally.tracker.data.db.DaySummary
import com.rally.tracker.data.db.EntryEntity
import com.rally.tracker.data.db.EntryStatus
import com.rally.tracker.data.db.ExerciseType
import com.rally.tracker.data.db.RallyDatabase
import com.rally.tracker.data.db.SetLogEntity
import com.rally.tracker.data.db.WorkoutDayEntity
import com.rally.tracker.domain.PrDetector
import com.rally.tracker.domain.ScheduleResolver
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** One set as entered in the Log sheet. Weight is in lb. */
data class SetInput(val weightLb: Double?, val reps: Int?, val seconds: Int?, val rpe: Double? = null)

data class SaveResult(val entryId: String, val prSetNumbers: List<Int>) {
    val isPr: Boolean get() = prSetNumbers.isNotEmpty()
}

/** Everything needed to undo a delete. */
data class DeletedSnapshot(val day: WorkoutDayEntity, val entries: List<DatedEntry>)

@Singleton
class WorkoutRepository @Inject constructor(
    private val db: RallyDatabase,
    private val dates: DateProvider,
    private val notifier: DataChangeNotifier,
) {
    private val dao = db.workoutDao()
    private val planDao = db.planDao()

    fun dayByDate(date: LocalDate): Flow<WorkoutDayEntity?> = dao.observeDayByDate(date.toString())

    fun day(id: String): Flow<WorkoutDayEntity?> = dao.observeDay(id)

    fun entriesForDate(date: LocalDate): Flow<List<DatedEntry>> = dao.observeEntriesForDate(date.toString())

    fun entriesForDay(dayId: String): Flow<List<DatedEntry>> = dao.observeEntriesForDay(dayId)

    val daySummaries: Flow<List<DaySummary>> = dao.observeDaySummaries()

    /** Exercise ids with completed entries, most recently logged first. */
    val loggedExerciseIds: Flow<List<String>> = dao.observeLoggedExerciseIds()

    /** How earlier workouts of [sessionId] were ordered, for predicting the next exercise. */
    fun sessionLogOrder(sessionId: String, before: LocalDate): Flow<List<com.rally.tracker.domain.PastLog>> =
        dao.observeSessionLogOrder(sessionId, before.toString())

    /** Latest completed entry before [date] for each exercise id. */
    fun lastDoneBefore(exerciseIds: List<String>, date: LocalDate): Flow<Map<String, DatedEntry>> {
        if (exerciseIds.isEmpty()) return flowOf(emptyMap())
        return dao.observeLastDoneBefore(exerciseIds, date.toString()).map { rows ->
            rows.groupBy { it.entry.exerciseId }.mapValues { (_, list) -> list.maxBy { it.entry.createdAt } }
        }
    }

    suspend fun getLastDoneBefore(exerciseId: String, date: LocalDate): DatedEntry? =
        dao.getLastDoneBefore(exerciseId, date.toString())

    suspend fun getEntryFor(date: LocalDate, exerciseId: String): DatedEntry? =
        dao.getEntryFor(date.toString(), exerciseId)

    fun doneEntriesForExercise(exerciseId: String): Flow<List<DatedEntry>> = dao.observeDoneEntriesForExercise(exerciseId)

    /**
     * Records which session was trained on [date] ("Switch session"). For today or a later day, the
     * schedule also shifts so the following training days carry on in sequence from the switch.
     */
    suspend fun setSessionForDate(date: LocalDate, sessionId: String?) {
        db.withTransaction {
            val existing = dao.getDayByDate(date.toString())
            if (existing != null && existing.sessionId == sessionId) return@withTransaction
            val schedule = planDao.getSchedule()
            if (sessionId != null && schedule != null && !date.isBefore(dates.today())) {
                ScheduleResolver.withSwitch(date, sessionId, schedule)?.let { planDao.upsertSchedule(it) }
            }
            if (existing == null) {
                dao.insertDay(WorkoutDayEntity(UUID.randomUUID().toString(), date.toString(), sessionId, ""))
            } else {
                dao.updateDay(existing.copy(sessionId = sessionId))
            }
        }
        notifier.onWorkoutDataChanged()
    }

    /**
     * Saves (or replaces) the entry for [exerciseId] on [date] and returns which sets were PRs.
     * [sessionId] is recorded on the day if none is set yet.
     */
    suspend fun saveEntry(
        date: LocalDate,
        exerciseId: String,
        sessionId: String?,
        sets: List<SetInput>,
        note: String,
        painFlag: Boolean,
    ): SaveResult {
        val result = db.withTransaction {
            val day = getOrCreateDay(date, sessionId)
            val existing = dao.getEntryFor(date.toString(), exerciseId)
            val now = dates.nowMillis()
            val entry = EntryEntity(
                id = existing?.entry?.id ?: UUID.randomUUID().toString(),
                workoutDayId = day.id,
                exerciseId = exerciseId,
                status = EntryStatus.DONE,
                note = note.trim(),
                painFlag = painFlag,
                createdAt = existing?.entry?.createdAt ?: now,
                updatedAt = now,
            )
            val type = planDao.getExercise(exerciseId)?.type
            val prFlags = if (type == ExerciseType.WEIGHT) {
                val prior = dao.getPriorSets(exerciseId, entry.id, date.toString(), entry.createdAt)
                PrDetector.detect(prior, sets.map { it.weightLb to it.reps })
            } else {
                sets.map { false }
            }
            val setEntities = sets.mapIndexed { index, input ->
                SetLogEntity(
                    id = existing?.sets?.getOrNull(index)?.id ?: UUID.randomUUID().toString(),
                    entryId = entry.id,
                    setNumber = index + 1,
                    weightLb = input.weightLb,
                    reps = input.reps,
                    seconds = input.seconds,
                    rpe = input.rpe,
                    isPr = prFlags[index],
                )
            }
            dao.replaceEntry(entry, setEntities)
            SaveResult(entry.id, setEntities.filter { it.isPr }.map { it.setNumber })
        }
        notifier.onWorkoutDataChanged()
        return result
    }

    /** Marks the exercise as skipped on [date], dropping any sets logged for it. */
    suspend fun skip(date: LocalDate, exerciseId: String, sessionId: String?, note: String = "") {
        db.withTransaction {
            val day = getOrCreateDay(date, sessionId)
            val existing = dao.getEntryFor(date.toString(), exerciseId)
            val now = dates.nowMillis()
            dao.replaceEntry(
                EntryEntity(
                    id = existing?.entry?.id ?: UUID.randomUUID().toString(),
                    workoutDayId = day.id,
                    exerciseId = exerciseId,
                    status = EntryStatus.SKIPPED,
                    note = note.trim(),
                    painFlag = false,
                    createdAt = existing?.entry?.createdAt ?: now,
                    updatedAt = now,
                ),
                emptyList(),
            )
        }
        notifier.onWorkoutDataChanged()
    }

    /** Deletes one entry (and its day if it becomes empty). Returns a snapshot for undo. */
    suspend fun deleteEntry(entryId: String): DeletedSnapshot? {
        val snapshot = db.withTransaction {
            val entry = dao.getEntry(entryId) ?: return@withTransaction null
            val day = dao.getDay(entry.entry.workoutDayId) ?: return@withTransaction null
            dao.deleteEntry(entry.entry)
            dao.deleteDayIfEmpty(day.id)
            DeletedSnapshot(day, listOf(entry))
        }
        notifier.onWorkoutDataChanged()
        return snapshot
    }

    /** Deletes a whole day with all of its entries. Returns a snapshot for undo. */
    suspend fun deleteDay(dayId: String, entries: List<DatedEntry>): DeletedSnapshot? {
        val snapshot = db.withTransaction {
            val day = dao.getDay(dayId) ?: return@withTransaction null
            dao.deleteDay(dayId)
            DeletedSnapshot(day, entries)
        }
        notifier.onWorkoutDataChanged()
        return snapshot
    }

    suspend fun restore(snapshot: DeletedSnapshot) {
        db.withTransaction {
            val day = dao.getDayByDate(snapshot.day.date) ?: snapshot.day.also { dao.insertDay(it) }
            snapshot.entries.forEach { dated ->
                dao.replaceEntry(dated.entry.copy(workoutDayId = day.id), dated.sets)
            }
        }
        notifier.onWorkoutDataChanged()
    }

    suspend fun updateDayNotes(dayId: String, notes: String) {
        val day = dao.getDay(dayId) ?: return
        dao.updateDay(day.copy(notes = notes))
    }

    private suspend fun getOrCreateDay(date: LocalDate, sessionId: String?): WorkoutDayEntity {
        val existing = dao.getDayByDate(date.toString())
        if (existing != null) {
            if (existing.sessionId == null && sessionId != null) {
                return existing.copy(sessionId = sessionId).also { dao.updateDay(it) }
            }
            return existing
        }
        val place = currentPlace?.takeIf { it.first == date }?.second
        return WorkoutDayEntity(UUID.randomUUID().toString(), date.toString(), sessionId, "", place).also { dao.insertDay(it) }
    }

    /** Where the phone is today, from the Today screen's location check. Applied to the day's workout. */
    @Volatile private var currentPlace: Pair<LocalDate, String>? = null

    /** Remembers today's place and labels the day's workout with it if it has none yet. */
    suspend fun setPlace(date: LocalDate, label: String) {
        currentPlace = date to label
        val existing = dao.getDayByDate(date.toString()) ?: return
        if (existing.place == null) {
            dao.updateDay(existing.copy(place = label))
            notifier.onWorkoutDataChanged()
        }
    }
}
