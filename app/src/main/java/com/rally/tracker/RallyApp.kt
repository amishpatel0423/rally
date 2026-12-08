package com.rally.tracker

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.rally.tracker.data.backup.drive.DriveBackupScheduler
import com.rally.tracker.data.library.ExerciseLibrary
import com.rally.tracker.data.prefs.SettingsRepository
import com.rally.tracker.data.repo.PlanRepository
import com.rally.tracker.di.ApplicationScope
import com.rally.tracker.notifications.Notifications
import com.rally.tracker.notifications.BpReminderScheduler
import com.rally.tracker.notifications.HabitReminderScheduler
import com.rally.tracker.notifications.ReminderScheduler
import com.rally.tracker.data.repo.HabitRepository
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.rally.tracker.widget.WidgetRefreshScheduler
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class RallyApp : Application(), Configuration.Provider {
    @Inject lateinit var planRepository: PlanRepository

    @Inject lateinit var settingsRepository: SettingsRepository

    @Inject lateinit var reminderScheduler: ReminderScheduler

    @Inject lateinit var workerFactory: HiltWorkerFactory

    @Inject lateinit var habitRepository: HabitRepository

    @Inject lateinit var habitReminders: HabitReminderScheduler

    @Inject lateinit var bpReminders: BpReminderScheduler

    @Inject lateinit var driveBackupScheduler: DriveBackupScheduler

    @Inject @ApplicationScope
    lateinit var appScope: CoroutineScope

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        ExerciseLibrary.init(this)
        Notifications.createChannels(this)
        WidgetRefreshScheduler.scheduleMidnightRefresh(this)
        appScope.launch {
            planRepository.ensureSeeded()
            // Re-arm the daily reminder (e.g. after a restore or an app update).
            val settings = settingsRepository.currentSettings()
            if (settings.reminderEnabled) reminderScheduler.schedule(settings.reminderHour, settings.reminderMinute)
        }
        // Back up to Google Drive shortly after data changes, when that's switched on.
        appScope.launch { driveBackupScheduler.watchForChanges() }
        // Keep the habit reminder alarm in step with the habits (edits, deletes and restores).
        appScope.launch {
            habitRepository.habits.distinctUntilChanged().collect { habitReminders.reschedule(it) }
        }
        // Same for blood pressure reminders: re-armed whenever their settings change, restores included.
        appScope.launch {
            settingsRepository.settings.map { it.bpReminder }.distinctUntilChanged().collect { bpReminders.reschedule(it) }
        }
    }
}
