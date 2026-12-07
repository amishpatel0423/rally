package com.rally.tracker.data.backup.drive

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.rally.tracker.data.db.RallyDatabase
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Uploads the Drive backup in the background, when there's a connection. */
@HiltWorker
class DriveBackupWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val drive: DriveBackupRepository,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!drive.status.value.enabled) return Result.success()
        return when (val result = drive.backUp()) {
            DriveResult.Done -> Result.success()
            // Needs the user to approve access again; Settings shows that.
            is DriveResult.NeedsConsent -> Result.success()
            is DriveResult.Failed -> if (result.retryable && runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.success()
        }
    }

    private companion object {
        const val MAX_ATTEMPTS = 8
    }
}

/** Schedules a Drive backup a little after data changes, so a burst of logging becomes one upload. */
@Singleton
class DriveBackupScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: RallyDatabase,
    private val drive: DriveBackupRepository,
) {
    fun schedule(delayMinutes: Long = DELAY_MINUTES) {
        val request = OneTimeWorkRequestBuilder<DriveBackupWorker>()
            .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
    }

    fun cancel() = WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)

    /** While Drive backup is on, schedules a backup whenever anything in the database changes. Never returns. */
    suspend fun watchForChanges() {
        drive.status.map { it.enabled }.distinctUntilChanged().collectLatest { enabled ->
            if (!enabled) return@collectLatest
            db.invalidationTracker.createFlow(*TABLES).drop(1).collect { schedule() }
        }
    }

    private companion object {
        const val WORK_NAME = "drive-backup"
        const val DELAY_MINUTES = 2L
        val TABLES = arrayOf(
            "sessions", "exercises", "session_exercises", "schedule", "workout_days", "entries", "set_logs",
            "body_metrics", "physio_checks", "physio_items", "habits", "habit_checks", "swap_suggestions", "bp_checks",
        )
    }
}
