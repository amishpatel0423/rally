package com.rally.tracker.data.backup

import androidx.room.withTransaction
import com.rally.tracker.BuildConfig
import com.rally.tracker.data.DataChangeNotifier
import com.rally.tracker.data.DateProvider
import com.rally.tracker.data.db.EntryStatus
import com.rally.tracker.data.db.RallyDatabase
import com.rally.tracker.data.library.ExerciseLibrary
import com.rally.tracker.data.prefs.SettingsRepository
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

data class BackupPreview(
    val entryCount: Int,
    val workoutCount: Int,
    val lastWorkout: LocalDate?,
    val account: String?,
    val exportedAt: Long,
)

data class ImportResult(val entriesAdded: Int, val entriesSkipped: Int)

@Singleton
class BackupRepository @Inject constructor(
    private val db: RallyDatabase,
    private val settings: SettingsRepository,
    private val dates: DateProvider,
    private val notifier: DataChangeNotifier,
) {
    private val dao = db.backupDao()

    suspend fun buildBackup(): BackupFile = db.withTransaction {
        BackupFile(
            schemaVersion = BackupFile.CURRENT_SCHEMA,
            appVersion = BuildConfig.VERSION_NAME,
            exportedAt = dates.nowMillis(),
            account = settings.currentProfile()?.email,
            sessions = dao.sessions().map { it.toBackup() },
            exercises = dao.exercises().map { it.toBackup() },
            sessionExercises = dao.sessionExercises().map { it.toBackup() },
            schedule = dao.schedules().firstOrNull()?.toBackup(),
            swaps = dao.swaps().map { it.toBackup() },
            workoutDays = dao.workoutDays().map { it.toBackup() },
            entries = dao.entries().map { it.toBackup() },
            sets = dao.sets().map { it.toBackup() },
            bodyMetrics = dao.bodyMetrics().map { it.toBackup() },
            physioChecks = dao.physioChecks().map { it.toBackup() },
            physioItems = dao.physioItems().map { it.toBackup() },
            habits = dao.habits().map { it.toBackup() },
            habitChecks = dao.habitChecks().map { it.toBackup() },
            bloodPressure = dao.bloodPressure().map { it.toBackup() },
            settings = settings.exportSettings(),
        )
    }

    fun preview(file: BackupFile): BackupPreview {
        val daysWithWork = file.entries.filter { it.status == EntryStatus.DONE.name }.map { it.workoutDayId }.toSet()
        val dates = file.workoutDays.filter { it.id in daysWithWork }.mapNotNull { runCatching { LocalDate.parse(it.date) }.getOrNull() }
        return BackupPreview(
            entryCount = file.entries.size,
            workoutCount = dates.size,
            lastWorkout = dates.maxOrNull(),
            account = file.account,
            exportedAt = file.exportedAt,
        )
    }

    /**
     * Adds what's missing from [file]. Rows whose UUID already exists are skipped, and so are entries
     * for an exercise already logged on the same date. Your current plan and schedule are kept.
     */
    suspend fun merge(file: BackupFile): ImportResult {
        val result = db.withTransaction {
            dao.insertSessions(file.sessions.map { it.toEntity() })
            dao.insertExercises(file.exercises.map { it.toEntity() })
            dao.insertSwaps(file.swaps.map { it.toEntity() })

            // Days are unique per date: map imported day ids onto existing days with the same date.
            val existingDays = dao.workoutDays().associateBy { it.date }
            val dayIdMap = mutableMapOf<String, String>()
            file.workoutDays.forEach { day ->
                val existing = existingDays[day.date]
                if (existing != null) {
                    dayIdMap[day.id] = existing.id
                } else {
                    dao.insertWorkoutDays(listOf(day.toEntity()))
                    dayIdMap[day.id] = day.id
                }
            }

            val existingEntryIds = dao.entries().map { it.id }.toMutableSet()
            val existingDayExercise = dao.entries().map { it.workoutDayId to it.exerciseId }.toMutableSet()
            var added = 0
            var skipped = 0
            val keptEntryIds = mutableSetOf<String>()
            file.entries.forEach { entry ->
                val dayId = dayIdMap[entry.workoutDayId]
                val key = dayId?.let { it to entry.exerciseId }
                if (key == null || entry.id in existingEntryIds || key in existingDayExercise) {
                    skipped++
                } else {
                    dao.insertEntries(listOf(entry.toEntity().copy(workoutDayId = key.first)))
                    existingEntryIds += entry.id
                    existingDayExercise += key
                    keptEntryIds += entry.id
                    added++
                }
            }
            dao.insertSets(file.sets.filter { it.entryId in keptEntryIds }.map { it.toEntity() })
            dao.insertBodyMetrics(file.bodyMetrics.map { it.toEntity() })
            dao.insertPhysioChecks(file.physioChecks.map { it.toEntity() })
            // Physio exercises and habits this device doesn't have yet are added; existing ones are kept.
            val physioKeys = dao.physioItems().map { it.key }.toSet()
            dao.insertPhysioItems(file.physioItems.orEmpty().filter { it.key !in physioKeys }.map { it.toEntity() })
            dao.insertHabits(file.habits.map { it.toEntity() })
            dao.insertHabitChecks(file.habitChecks.map { it.toEntity() })
            dao.insertBloodPressure(file.bloodPressure.map { it.toEntity() })
            ImportResult(added, skipped)
        }
        notifier.onWorkoutDataChanged()
        return result
    }

    /** Wipes everything and restores exactly what's in [file], including settings. */
    suspend fun replace(file: BackupFile): ImportResult {
        db.withTransaction {
            dao.clearSets()
            dao.clearEntries()
            dao.clearWorkoutDays()
            dao.clearBodyMetrics()
            dao.clearPhysioChecks()
            dao.clearSwaps()
            dao.clearSessionExercises()
            dao.clearSchedule()
            dao.clearExercises()
            dao.clearSessions()
            dao.clearHabitChecks()
            dao.clearHabits()
            dao.clearBloodPressure()
            if (file.physioItems != null) dao.clearPhysioItems()

            dao.insertSessions(file.sessions.map { it.toEntity() })
            dao.insertExercises(file.exercises.map { it.toEntity() })
            dao.insertSessionExercises(file.sessionExercises.map { it.toEntity() })
            file.schedule?.let { dao.insertSchedules(listOf(it.toEntity())) }
            dao.insertSwaps(file.swaps.map { it.toEntity() })
            dao.insertWorkoutDays(file.workoutDays.map { it.toEntity() })
            dao.insertEntries(file.entries.map { it.toEntity() })
            dao.insertSets(file.sets.map { it.toEntity() })
            dao.insertBodyMetrics(file.bodyMetrics.map { it.toEntity() })
            dao.insertPhysioChecks(file.physioChecks.map { it.toEntity() })
            file.physioItems?.let { items -> dao.insertPhysioItems(items.map { it.toEntity() }) }
            dao.insertHabits(file.habits.map { it.toEntity() })
            dao.insertHabitChecks(file.habitChecks.map { it.toEntity() })
            dao.insertBloodPressure(file.bloodPressure.map { it.toEntity() })
        }
        settings.importSettings(file.settings)
        notifier.onWorkoutDataChanged()
        return ImportResult(file.entries.size, 0)
    }

    suspend fun exportCsv(): String = CsvExporter.export(buildBackup())

    /**
     * Imports workout history from a Rally, Strong or Hevy CSV export. Adds only what's missing
     * (an exercise already logged on a date is skipped), so importing the same file twice is safe.
     */
    suspend fun importCsv(text: String): Pair<CsvParseResult, ImportResult> {
        val parsed = CsvImporter.parse(text)
        val plan = db.planDao()
        val file = CsvImporter.toBackup(
            rows = parsed.rows,
            existing = dao.exercises(),
            sessions = plan.getSessions(),
            libraryLookup = { name -> ExerciseLibrary.byName(name)?.toEntity() },
            now = dates.nowMillis(),
            appVersion = BuildConfig.VERSION_NAME,
        )
        return parsed to merge(file)
    }
}
