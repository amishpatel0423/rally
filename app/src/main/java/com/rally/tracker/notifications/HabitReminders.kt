package com.rally.tracker.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import com.rally.tracker.data.db.HabitEntity
import com.rally.tracker.data.repo.HabitRepository
import com.rally.tracker.domain.nextReminder
import com.rally.tracker.domain.remindersDue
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
 * Habit reminders. One alarm is kept for the next reminder across all habits; when it fires, every
 * habit due since the last check gets a notification (unless it's already done today), and the
 * alarm moves on to the next one.
 */
@Singleton
class HabitReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val habits: HabitRepository,
) {
    private val prefs = context.getSharedPreferences("habit_reminders", Context.MODE_PRIVATE)
    private val alarms get() = context.getSystemService(AlarmManager::class.java)

    /** Re-arms the alarm for [list] (all habits when null). Reminders before now count as handled. */
    suspend fun reschedule(list: List<HabitEntity>? = null) {
        val all = list ?: habits.allHabits()
        prefs.edit { putLong(KEY_LAST_CHECK, System.currentTimeMillis()) }
        arm(all, LocalDateTime.now())
    }

    /** Called by the alarm: posts what's due, then arms the next one. */
    suspend fun onAlarm() {
        val all = habits.allHabits()
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now()
        // Never look back more than two hours, so a late alarm or a reboot doesn't flood notifications.
        val last = prefs.getLong(KEY_LAST_CHECK, 0L).takeIf { it > 0 }
            ?.let { LocalDateTime.ofInstant(Instant.ofEpochMilli(it), zone) }
        val from = listOfNotNull(last, now.minusHours(2)).max()
        prefs.edit { putLong(KEY_LAST_CHECK, System.currentTimeMillis()) }

        remindersDue(all, from, now).forEach { habit ->
            val done = habits.count(habit.id)
            if (done < habit.targetPerDay) notify(habit, done)
        }
        arm(all, now)
    }

    private fun arm(all: List<HabitEntity>, now: LocalDateTime) {
        val pending = alarmIntent()
        val next = nextReminder(all, now)
        if (next == null) {
            alarms.cancel(pending)
            return
        }
        val at = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (canExact(context)) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        } else {
            // Without exact alarms, keep the delivery window short: a plain inexact alarm this far
            // ahead can be pushed back by up to an hour.
            alarms.setWindow(AlarmManager.RTC_WAKEUP, at, INEXACT_WINDOW_MS, pending)
        }
    }

    private fun alarmIntent(): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_ALARM,
        Intent(context, HabitAlarmReceiver::class.java).setAction(ACTION_ALARM),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun notify(habit: HabitEntity, done: Int) {
        val id = notificationId(habit.id)
        val multi = habit.targetPerDay > 1
        val text = if (multi) "$done of ${habit.targetPerDay} done today. Keep it going." else "A small step for today. Tap Done when you've finished."
        val doneIntent = PendingIntent.getBroadcast(
            context,
            id,
            Intent(context, HabitActionReceiver::class.java)
                .setAction(ACTION_DONE)
                .putExtra(EXTRA_HABIT_ID, habit.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        Notifications.post(
            context,
            id,
            Notifications.builder(context, Notifications.CHANNEL_HABITS)
                .setContentTitle("${habit.emoji} ${habit.name}".trim())
                .setContentText(text)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .addAction(0, if (multi) "Done one" else "Done", doneIntent),
        )
    }

    companion object {
        const val ACTION_ALARM = "com.rally.tracker.HABIT_ALARM"
        const val ACTION_DONE = "com.rally.tracker.HABIT_DONE"
        const val EXTRA_HABIT_ID = "habit_id"
        private const val KEY_LAST_CHECK = "last_check"
        private const val REQUEST_ALARM = 4200
        private const val INEXACT_WINDOW_MS = 5 * 60_000L

        /** Stable per-habit notification id, clear of Rally's fixed ids. */
        fun notificationId(habitId: String): Int = 10_000 + (habitId.hashCode() and 0x0FFFFFFF)

        fun canExact(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

        /** Opens the system screen where the user lets Rally remind them on the minute. */
        fun requestExact(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:${context.packageName}".toUri())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }
    }
}

private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/** The reminder alarm itself, plus re-arming after a reboot, an app update or a clock change. */
@AndroidEntryPoint
class HabitAlarmReceiver : BroadcastReceiver() {
    @Inject lateinit var scheduler: HabitReminderScheduler

    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        receiverScope.launch {
            try {
                if (intent.action == HabitReminderScheduler.ACTION_ALARM) scheduler.onAlarm() else scheduler.reschedule()
            } finally {
                result.finish()
            }
        }
    }
}

/** "Done" on a habit notification. */
@AndroidEntryPoint
class HabitActionReceiver : BroadcastReceiver() {
    @Inject lateinit var habits: HabitRepository

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(HabitReminderScheduler.EXTRA_HABIT_ID) ?: return
        val result = goAsync()
        receiverScope.launch {
            try {
                habits.addToCount(id, 1)
                NotificationManagerCompat.from(context).cancel(HabitReminderScheduler.notificationId(id))
            } finally {
                result.finish()
            }
        }
    }
}
