package com.rally.tracker.notifications

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.rally.tracker.data.DateProvider
import com.rally.tracker.data.prefs.SettingsRepository
import com.rally.tracker.data.repo.PlanRepository
import com.rally.tracker.data.repo.WorkoutRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton

/** Schedules the daily "time to train" reminder as a one-off job that re-arms itself. */
@Singleton
class ReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun schedule(hour: Int, minute: Int) {
        val now = LocalDateTime.now()
        var next = now.toLocalDate().atTime(LocalTime.of(hour, minute))
        if (!next.isAfter(now)) next = next.plusDays(1)
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(Duration.between(now, next))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
    }

    fun cancel() {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }

    private companion object {
        const val WORK_NAME = "workout-reminder"
    }
}

/** Posts a reminder on scheduled training days when nothing has been logged yet, then schedules tomorrow's. */
@HiltWorker
class ReminderWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val settings: SettingsRepository,
    private val plan: PlanRepository,
    private val workouts: WorkoutRepository,
    private val dates: DateProvider,
    private val scheduler: ReminderScheduler,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val appSettings = settings.currentSettings()
        if (!appSettings.reminderEnabled) return Result.success()

        val today = dates.today()
        val sessionId = workouts.dayByDate(today).first()?.sessionId ?: plan.scheduledSessionId(today)
        val alreadyLogged = workouts.entriesForDate(today).first().isNotEmpty()
        val session = sessionId?.let { plan.getSession(it) }
        if (session != null && !alreadyLogged) {
            Notifications.post(
                applicationContext,
                Notifications.ID_REMINDER,
                Notifications.builder(applicationContext, Notifications.CHANNEL_REMINDER)
                    .setContentTitle("It's ${session.name} day")
                    .setContentText("Warm-up: ${session.warmup}. Tap to start logging."),
            )
        }
        scheduler.schedule(appSettings.reminderHour, appSettings.reminderMinute)
        return Result.success()
    }
}
