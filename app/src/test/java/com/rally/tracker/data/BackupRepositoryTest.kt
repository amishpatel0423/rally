package com.rally.tracker.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rally.tracker.data.backup.BackupCodec
import com.rally.tracker.data.backup.BackupFile
import com.rally.tracker.data.backup.BackupFormatException
import com.rally.tracker.data.backup.BackupRepository
import com.rally.tracker.data.backup.CsvExporter
import com.rally.tracker.data.db.RallyDatabase
import com.rally.tracker.data.prefs.SettingsRepository
import com.rally.tracker.data.repo.MetricsRepository
import com.rally.tracker.data.repo.PlanRepository
import com.rally.tracker.data.repo.SetInput
import com.rally.tracker.data.repo.WorkoutRepository
import com.rally.tracker.data.seed.SeedPlan
import com.rally.tracker.domain.WeightUnit
import com.rally.tracker.testutil.CountingNotifier
import com.rally.tracker.testutil.FakeDates
import com.rally.tracker.testutil.inMemoryDb
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import com.rally.tracker.domain.BpReading
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class BackupRepositoryTest {
    @get:Rule val tmp = TemporaryFolder()

    private val dates = FakeDates()
    private val notifier = CountingNotifier()
    private val dbs = mutableListOf<RallyDatabase>()

    private class Stack(
        val db: RallyDatabase,
        val plan: PlanRepository,
        val workouts: WorkoutRepository,
        val metrics: MetricsRepository,
        val settings: SettingsRepository,
        val backups: BackupRepository,
    )

    private fun stack(name: String): Stack {
        val db = inMemoryDb().also { dbs += it }
        val settings = SettingsRepository(PreferenceDataStoreFactory.create(produceFile = { tmp.newFile("$name.preferences_pb") }))
        return Stack(
            db,
            PlanRepository(db, dates, notifier),
            WorkoutRepository(db, dates, notifier),
            MetricsRepository(db, notifier),
            settings,
            BackupRepository(db, settings, dates, notifier),
        )
    }

    @After fun tearDown() = dbs.forEach { it.close() }

    private val chest = SeedPlan.exerciseId("Chest press (machine)")
    private val row = SeedPlan.exerciseId("Seated cable row")

    private suspend fun Stack.logSomeWorkouts() {
        plan.ensureSeeded()
        workouts.saveEntry(LocalDate.of(2026, 11, 30), chest, SeedPlan.UPPER_A, listOf(SetInput(80.0, 10, null), SetInput(90.0, 8, null)), "felt good, \"easy\"", false)
        workouts.saveEntry(LocalDate.of(2026, 12, 3), row, SeedPlan.UPPER_A, listOf(SetInput(70.0, 10, null)), "", true)
        workouts.skip(LocalDate.of(2026, 12, 3), chest, SeedPlan.UPPER_A)
        metrics.addBodyMetric(LocalDate.of(2026, 12, 1), 180.0, 34.0)
        metrics.addBloodPressure(LocalDate.of(2026, 12, 1), 1_000L, listOf(BpReading(128, 82, 70), BpReading(124, 80, null)), "left arm")
        settings.setBirthYear(1990)
        settings.setUnit(WeightUnit.KG)
    }

    @Test fun jsonRoundTripPreservesEverything() = runTest {
        val source = stack("source")
        source.logSomeWorkouts()
        val original = source.backups.buildBackup()

        val decoded = BackupCodec.decode(BackupCodec.encode(original))
        assertEquals(original, decoded)
        assertEquals(BackupFile.CURRENT_SCHEMA, decoded.schemaVersion)
        assertEquals("KG", decoded.settings["unit"])
    }

    @Test fun replaceRestoresIntoAFreshPhone() = runTest {
        val source = stack("source")
        source.logSomeWorkouts()
        val file = BackupCodec.decode(BackupCodec.encode(source.backups.buildBackup()))

        val target = stack("target")
        target.plan.ensureSeeded()
        target.backups.replace(file)

        assertEquals(source.backups.buildBackup().copy(exportedAt = 0), target.backups.buildBackup().copy(exportedAt = 0))
        assertEquals(WeightUnit.KG, target.settings.currentSettings().unit)
        assertEquals(1990, target.settings.currentSettings().birthYear)
        assertEquals(1, target.metrics.bloodPressure.first().size)
        val preview = target.backups.preview(file)
        assertEquals(3, preview.entryCount)
        assertEquals(LocalDate.of(2026, 12, 3), preview.lastWorkout)
    }

    @Test fun mergeSkipsDuplicates() = runTest {
        val source = stack("source")
        source.logSomeWorkouts()
        val file = source.backups.buildBackup()

        val target = stack("target")
        target.plan.ensureSeeded()
        // Same date and exercise already logged on the target phone with a different id.
        target.workouts.saveEntry(LocalDate.of(2026, 11, 30), chest, SeedPlan.UPPER_A, listOf(SetInput(100.0, 5, null)), "", false)

        val first = target.backups.merge(file)
        assertEquals(2, first.entriesAdded)
        assertEquals(1, first.entriesSkipped)
        // Merging the same file again adds nothing.
        val second = target.backups.merge(file)
        assertEquals(0, second.entriesAdded)

        val nov30 = target.workouts.entriesForDate(LocalDate.of(2026, 11, 30)).first()
        assertEquals(listOf(100.0), nov30.single().sets.map { it.weightLb })
        assertEquals(1, target.metrics.bodyMetrics.first().size)
        assertEquals(1, target.metrics.bloodPressure.first().size)
    }

    @Test(expected = BackupFormatException::class)
    fun newerSchemaIsRejected() {
        val text = BackupCodec.encode(
            BackupFile(
                schemaVersion = BackupFile.CURRENT_SCHEMA + 1, appVersion = "9", exportedAt = 0,
                sessions = emptyList(), exercises = emptyList(), sessionExercises = emptyList(),
                workoutDays = emptyList(), entries = emptyList(), sets = emptyList(),
            ),
        )
        BackupCodec.decode(text)
    }

    @Test(expected = BackupFormatException::class)
    fun garbageIsRejected() {
        BackupCodec.decode("{ not json")
    }

    @Test fun csvHasOneRowPerSetAndEscapesNotes() = runTest {
        val source = stack("source")
        source.logSomeWorkouts()
        val lines = CsvExporter.export(source.backups.buildBackup()).trimEnd().lines()
        assertEquals("date,session,exercise,set_number,weight_lb,reps,seconds,rpe,pain,note", lines.first())
        // Two chest sets + one row set; the skipped entry has no sets.
        assertEquals(4, lines.size)
        assertEquals("2026-11-30,Upper A,Chest press (machine),1,80,10,,,false,\"felt good, \"\"easy\"\"\"", lines[1])
        assertTrue(lines[3].startsWith("2026-12-03,Upper A,Seated cable row,1,70,10,,,true,"))
    }
}
