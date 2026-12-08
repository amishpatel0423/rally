package com.rally.tracker.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import com.rally.tracker.MainActivity
import com.rally.tracker.MainViewModel
import com.rally.tracker.data.prefs.BpReminderSettings
import com.rally.tracker.data.prefs.SettingsRepository
import com.rally.tracker.data.repo.MetricsRepository
import com.rally.tracker.domain.BpReminders
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Blood pressure reminders. One alarm is kept for the next reminder time; when it fires, a
 * notification is posted unless a check was logged in the last couple of hours, and the alarm moves on.
 */
@Singleton
class BpReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val metrics: MetricsRepository,
) {
    private val prefs = context.getSharedPreferences("bp_reminders", Context.MODE_PRIVATE)
    private val alarms get() = context.getSystemService(AlarmManager::class.java)

    /** Re-arms the alarm for [reminder] (the saved settings when null). Reminders before now count as handled. */
    suspend fun reschedule(reminder: BpReminderSettings? = null) {
        val r = reminder ?: settings.currentSettings().bpReminder
        prefs.edit { putLong(KEY_LAST_CHECK, System.currentTimeMillis()) }
        if (!r.enabled) Notifications.cancel(context, Notifications.ID_BP_REMINDER)
        arm(r, LocalDateTime.now())
    }

    /** Called by the alarm: posts the reminder if one is due, then arms the next one. */
    suspend fun onAlarm() {
        val r = settings.currentSettings().bpReminder
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now()
        // Never look back more than two hours, so a late alarm or a reboot doesn't post a stale reminder.
        val last = prefs.getLong(KEY_LAST_CHECK, 0L).takeIf { it > 0 }
            ?.let { LocalDateTime.ofInstant(Instant.ofEpochMilli(it), zone) }
        val from = listOfNotNull(last, now.minusHours(2)).max()
        prefs.edit { putLong(KEY_LAST_CHECK, System.currentTimeMillis()) }

        if (BpReminders.dueBetween(r, from, now)) {
            val latest = metrics.latestBloodPressureTakenAt()
            val recent = latest != null && System.currentTimeMillis() - latest < BpReminders.RECENT_CHECK_MINUTES * 60_000
            if (!recent) notifyNow()
        }
        arm(r, now)
    }

    private fun arm(r: BpReminderSettings, now: LocalDateTime) {
        val pending = alarmIntent()
        val next = BpReminders.next(r, now)
        if (next == null) {
            alarms.cancel(pending)
            return
        }
        val at = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (HabitReminderScheduler.canExact(context)) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        } else {
            alarms.setWindow(AlarmManager.RTC_WAKEUP, at, INEXACT_WINDOW_MS, pending)
        }
    }

    private fun alarmIntent(): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_ALARM,
        Intent(context, BpAlarmReceiver::class.java).setAction(ACTION_ALARM),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Posts the reminder. Tapping it opens Rally straight into the reading form. */
    fun notifyNow() {
        val open = PendingIntent.getActivity(
            context,
            REQUEST_OPEN,
            Intent(Intent.ACTION_VIEW, "${MainViewModel.DEEP_LINK_SCHEME}://bp".toUri(), context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        Notifications.post(
            context,
            Notifications.ID_BP_REMINDER,
            Notifications.builder(context, Notifications.CHANNEL_BP)
                .setContentTitle("Time to check your blood pressure")
                .setContentText("Sit quietly for 5 minutes, then take up to 3 readings a minute apart.")
                .setStyle(
                    NotificationCompat.BigTextStyle().bigText(
                        "Sit quietly for 5 minutes with your back supported and feet flat, then take up to 3 readings a minute apart.",
                    ),
                )
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setContentIntent(open)
                .addAction(0, "Log reading", open),
        )
    }

    companion object {
        const val ACTION_ALARM = "com.rally.tracker.BP_ALARM"
        private const val KEY_LAST_CHECK = "last_check"
        private const val REQUEST_ALARM = 4300
        private const val REQUEST_OPEN = 4301
        private const val INEXACT_WINDOW_MS = 5 * 60_000L
    }
}

private val bpReceiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/** The blood pressure reminder alarm, plus re-arming after a reboot, an app update or a clock change. */
@AndroidEntryPoint
class BpAlarmReceiver : BroadcastReceiver() {
    @Inject lateinit var scheduler: BpReminderScheduler

    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        bpReceiverScope.launch {
            try {
                if (intent.action == BpReminderScheduler.ACTION_ALARM) scheduler.onAlarm() else scheduler.reschedule()
            } finally {
                result.finish()
            }
        }
    }
}
