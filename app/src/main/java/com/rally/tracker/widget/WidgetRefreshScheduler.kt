package com.rally.tracker.widget

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.time.Duration
import java.time.LocalDateTime

/** Refreshes the widget just after midnight so it shows the new day's session, then re-arms itself. */
class MidnightRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        RallyWidget.refresh(applicationContext)
        WidgetRefreshScheduler.scheduleMidnightRefresh(applicationContext)
        return Result.success()
    }
}

object WidgetRefreshScheduler {
    private const val WORK_NAME = "widget-midnight-refresh"

    fun scheduleMidnightRefresh(context: Context) {
        val now = LocalDateTime.now()
        val nextRun = now.toLocalDate().plusDays(1).atStartOfDay().plusMinutes(1)
        val request = OneTimeWorkRequestBuilder<MidnightRefreshWorker>()
            .setInitialDelay(Duration.between(now, nextRun))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
    }
}
