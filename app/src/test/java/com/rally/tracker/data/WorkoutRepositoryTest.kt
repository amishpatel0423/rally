package com.rally.tracker.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rally.tracker.data.db.EntryStatus
import com.rally.tracker.data.db.REST_DAY_SESSION_ID
import com.rally.tracker.data.db.RallyDatabase
import com.rally.tracker.data.repo.PlanRepository
import com.rally.tracker.data.repo.SetInput
import com.rally.tracker.data.repo.WorkoutRepository
import com.rally.tracker.data.seed.SeedPlan
import com.rally.tracker.testutil.CountingNotifier
import com.rally.tracker.testutil.FakeDates
import com.rally.tracker.testutil.inMemoryDb
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class WorkoutRepositoryTest {
    private lateinit var db: RallyDatabase
    private lateinit var dates: FakeDates
    private lateinit var notifier: CountingNotifier
    private lateinit var plan: PlanRepository
    private lateinit var workouts: WorkoutRepository

    private val chestPress = SeedPlan.exerciseId("Chest press (machine)")
    private val day1 = LocalDate.of(2026, 11, 30)
    private val day2 = LocalDate.of(2026, 12, 7)

    @Before fun setUp() = runTest {
        db = inMemoryDb()
        dates = FakeDates()
        notifier = CountingNotifier()
        plan = PlanRepository(db, dates, notifier)
        workouts = WorkoutRepository(db, dates, notifier)
        plan.ensureSeeded()
    }

    @After fun tearDown() = db.close()

    private fun sets(vararg pairs: Pair<Double, Int>) = pairs.map { SetInput(it.first, it.second, null) }

    @Test fun seedCreatesPlan() = runTest {
        assertEquals(4, plan.sessions.first().size)
        assertEquals(7, plan.sessionExercises(SeedPlan.UPPER_A).first().size)
        assertEquals("Chest press (machine)", plan.sessionExercises(SeedPlan.UPPER_A).first().first().name)
        assertEquals(3, plan.swaps(SeedPlan.exerciseId("Seated cable row")).first().size)
        // Seeding twice does nothing.
        plan.ensureSeeded()
        assertEquals(4, plan.sessions.first().size)
    }

    @Test fun saveAndReadBackLastTime() = runTest {
        workouts.saveEntry(day1, chestPress, SeedPlan.UPPER_A, sets(80.0 to 10, 90.0 to 10, 100.0 to 10), "", false)
        val last = workouts.lastDoneBefore(listOf(chestPress), day2).first()[chestPress]
        assertNotNull(last)
        assertEquals(listOf(80.0, 90.0, 100.0), last!!.sets.map { it.weightLb })
        assertEquals(day1.toString(), last.date)
        // Nothing before day1.
        assertNull(workouts.lastDoneBefore(listOf(chestPress), day1).first()[chestPress])
        assertTrue(notifier.count > 0)
    }

    @Test fun savingTwiceReplacesTheEntry() = runTest {
        workouts.saveEntry(day1, chestPress, SeedPlan.UPPER_A, sets(80.0 to 10, 80.0 to 10, 80.0 to 10), "", false)
        workouts.saveEntry(day1, chestPress, SeedPlan.UPPER_A, sets(85.0 to 10, 85.0 to 10), "edited", true)
        val entries = workouts.entriesForDate(day1).first()
        assertEquals(1, entries.size)
        assertEquals(listOf(85.0, 85.0), entries.single().sets.map { it.weightLb })
        assertEquals("edited", entries.single().entry.note)
        assertTrue(entries.single().entry.painFlag)
    }

    @Test fun prsAreDetectedAgainstHistory() = runTest {
        val first = workouts.saveEntry(day1, chestPress, SeedPlan.UPPER_A, sets(80.0 to 10, 90.0 to 10, 100.0 to 10), "", false)
        assertFalse(first.isPr)
        val second = workouts.saveEntry(day2, chestPress, SeedPlan.UPPER_A, sets(82.5 to 10, 92.5 to 10, 102.5 to 10), "", false)
        assertEquals(listOf(3), second.prSetNumbers)
    }

    @Test fun skipRecordsSkippedStatus() = runTest {
        workouts.skip(day1, chestPress, SeedPlan.UPPER_A)
        val entry = workouts.entriesForDate(day1).first().single()
        assertEquals(EntryStatus.SKIPPED, entry.entry.status)
        assertTrue(entry.sets.isEmpty())
        // A skipped entry is never used as "last time".
        assertNull(workouts.lastDoneBefore(listOf(chestPress), day2).first()[chestPress])
    }

    @Test fun deleteAndUndoRestoresEverything() = runTest {
        val saved = workouts.saveEntry(day1, chestPress, SeedPlan.UPPER_A, sets(80.0 to 10, 90.0 to 10), "note", false)
        val snapshot = workouts.deleteEntry(saved.entryId)!!
        assertTrue(workouts.entriesForDate(day1).first().isEmpty())
        assertTrue(workouts.daySummaries.first().isEmpty())

        workouts.restore(snapshot)
        val restored = workouts.entriesForDate(day1).first().single()
        assertEquals(saved.entryId, restored.entry.id)
        assertEquals(listOf(80.0, 90.0), restored.sets.map { it.weightLb })
    }

    @Test fun historySummariesComputeVolume() = runTest {
        workouts.saveEntry(day1, chestPress, SeedPlan.UPPER_A, sets(100.0 to 10, 100.0 to 10), "", false)
        workouts.skip(day1, SeedPlan.exerciseId("Lat pulldown"), SeedPlan.UPPER_A)
        val summary = workouts.daySummaries.first().single()
        assertEquals("Upper A", summary.sessionName)
        assertEquals(1, summary.doneCount)
        assertEquals(1, summary.skippedCount)
        assertEquals(2, summary.setCount)
        assertEquals(2000.0, summary.volumeLb, 0.0)
    }

    @Test fun switchingTodayShiftsTheRestOfThePlan() = runTest {
        // Today (Fri 2026-12-04) is Full Body; train Lower instead.
        workouts.setSessionForDate(dates.date, SeedPlan.LOWER)
        assertEquals(SeedPlan.UPPER_B, plan.scheduledSessionId(LocalDate.of(2026, 12, 7)))
        assertEquals(SeedPlan.FULL_BODY, plan.scheduledSessionId(LocalDate.of(2026, 12, 8)))
    }

    @Test fun switchingAPastDayLeavesThePlanAlone() = runTest {
        workouts.setSessionForDate(LocalDate.of(2026, 12, 1), SeedPlan.UPPER_B)
        assertEquals(SeedPlan.UPPER_A, plan.scheduledSessionId(LocalDate.of(2026, 12, 7)))
    }

    @Test fun choosingRestTwiceOnlyPushesOnce() = runTest {
        workouts.setSessionForDate(dates.date, REST_DAY_SESSION_ID)
        workouts.setSessionForDate(dates.date, REST_DAY_SESSION_ID)
        assertEquals(SeedPlan.FULL_BODY, plan.scheduledSessionId(LocalDate.of(2026, 12, 7)))
    }

    @Test fun resetPlanKeepsWorkouts() = runTest {
        workouts.saveEntry(day1, chestPress, SeedPlan.UPPER_A, sets(80.0 to 10), "", false)
        plan.removeFromSession(SeedPlan.UPPER_A, chestPress)
        assertEquals(6, plan.sessionExercises(SeedPlan.UPPER_A).first().size)
        plan.resetToDefaultPlan()
        assertEquals(7, plan.sessionExercises(SeedPlan.UPPER_A).first().size)
        assertEquals(1, workouts.entriesForDate(day1).first().size)
    }
}
