package com.rally.tracker.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rally.tracker.data.backup.BackupRepository
import com.rally.tracker.data.backup.drive.DriveBackupRepository
import com.rally.tracker.data.backup.drive.DriveLookup
import com.rally.tracker.data.backup.drive.DriveResult
import com.rally.tracker.data.db.RallyDatabase
import com.rally.tracker.data.prefs.SettingsRepository
import com.rally.tracker.data.repo.PlanRepository
import com.rally.tracker.data.repo.SetInput
import com.rally.tracker.data.repo.WorkoutRepository
import com.rally.tracker.data.seed.SeedPlan
import com.rally.tracker.testutil.CountingNotifier
import com.rally.tracker.testutil.FakeDates
import com.rally.tracker.testutil.FakeDriveApi
import com.rally.tracker.testutil.FakeDriveAuthorizer
import com.rally.tracker.testutil.inMemoryDb
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class DriveBackupRepositoryTest {
    @get:Rule val tmp = TemporaryFolder()

    private val dates = FakeDates()
    private val notifier = CountingNotifier()
    private val api = FakeDriveApi()
    private val authorizer = FakeDriveAuthorizer()
    private val dbs = mutableListOf<RallyDatabase>()

    private inner class Phone(name: String) {
        val db = inMemoryDb().also { dbs += it }
        val settings = SettingsRepository(PreferenceDataStoreFactory.create(produceFile = { tmp.newFile("$name.preferences_pb") }))
        val plan = PlanRepository(db, dates, notifier)
        val workouts = WorkoutRepository(db, dates, notifier)
        val drive = DriveBackupRepository(
            ApplicationProvider.getApplicationContext(),
            BackupRepository(db, settings, dates, notifier),
            api,
            authorizer,
            dates,
        )
    }

    @After fun tearDown() = dbs.forEach { it.close() }

    private val chest = SeedPlan.exerciseId("Chest press (machine)")

    @Test fun newPhoneRestoresWhatTheOldPhoneBackedUp() = runTest {
        val old = Phone("old")
        old.plan.ensureSeeded()
        old.workouts.saveEntry(LocalDate.of(2026, 12, 1), chest, SeedPlan.UPPER_A, listOf(SetInput(80.0, 10, null)), "", false)
        assertEquals(DriveResult.Done, old.drive.backUp())
        assertTrue(old.drive.status.value.lastBackupAt != null)

        val new = Phone("new")
        new.plan.ensureSeeded()
        val found = new.drive.find() as DriveLookup.Found
        assertEquals(1, found.preview.workoutCount)
        new.drive.restore(found.file, replace = true)
        assertEquals(listOf(80.0), new.workouts.entriesForDate(LocalDate.of(2026, 12, 1)).first().single().sets.map { it.weightLb })
    }

    @Test fun backingUpAgainOverwritesTheSameFile() = runTest {
        val phone = Phone("one")
        phone.plan.ensureSeeded()
        phone.drive.backUp()
        phone.drive.backUp()
        assertEquals(1, api.files.size)
        assertEquals(2, api.uploads)
    }

    @Test fun nothingInDriveYet() = runTest {
        assertEquals(DriveLookup.None, Phone("empty").drive.find())
    }

    @Test fun expiredTokenIsRefreshedOnce() = runTest {
        val phone = Phone("expired")
        api.expiredTokens += "token-1"
        assertEquals(DriveResult.Done, phone.drive.backUp())
        assertEquals(listOf("token-1"), authorizer.invalidated)
    }

    @Test fun offlineFailureCanBeRetriedAndIsNotShownAsAnError() = runTest {
        val phone = Phone("offline")
        phone.drive.setEnabled(true)
        api.offline = true
        val result = phone.drive.backUp() as DriveResult.Failed
        assertTrue(result.retryable)
        assertNull(phone.drive.status.value.error)
    }
}
