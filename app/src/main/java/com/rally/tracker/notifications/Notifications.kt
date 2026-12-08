package com.rally.tracker.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.rally.tracker.MainActivity
import com.rally.tracker.R

/** Notification channels and helpers. */
object Notifications {
    const val CHANNEL_REST = "rest_timer"
    const val CHANNEL_REST_DONE = "rest_done"
    const val CHANNEL_REMINDER = "workout_reminder"
    const val CHANNEL_HABITS = "habit_reminders"
    const val CHANNEL_BP = "bp_reminders"

    const val ID_REST = 1001
    const val ID_REMINDER = 1002
    const val ID_BP_REMINDER = 1003

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(CHANNEL_REST, "Rest timer", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Countdown while you rest between exercises"
                    setShowBadge(false)
                },
                NotificationChannel(CHANNEL_REST_DONE, "Rest finished", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Buzzes when your rest is over"
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 250, 120, 250)
                    setShowBadge(false)
                },
                NotificationChannel(CHANNEL_REMINDER, "Workout reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "A nudge on scheduled training days"
                },
                NotificationChannel(CHANNEL_HABITS, "Habit reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Reminders for the habits you build, like meditating or reading"
                },
                NotificationChannel(CHANNEL_BP, "Blood pressure reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "A nudge at the times you check your blood pressure"
                },
            ),
        )
    }

    fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun openAppIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    @Suppress("MissingPermission") // Checked by canPost().
    fun post(context: Context, id: Int, builder: NotificationCompat.Builder) {
        if (canPost(context)) NotificationManagerCompat.from(context).notify(id, builder.build())
    }

    fun cancel(context: Context, id: Int) = NotificationManagerCompat.from(context).cancel(id)

    fun builder(context: Context, channel: String): NotificationCompat.Builder =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF0A84FF.toInt())
            .setContentIntent(openAppIntent(context))
            .setAutoCancel(true)
}
