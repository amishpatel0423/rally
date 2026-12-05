package com.rally.tracker.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.rally.tracker.di.ApplicationScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** A running rest countdown. Times are [SystemClock.elapsedRealtime] millis. */
data class RestTimerState(val endsAt: Long, val totalMillis: Long) {
    fun remainingMillis(now: Long = SystemClock.elapsedRealtime()): Long = (endsAt - now).coerceAtLeast(0)
}

/**
 * Rest timer shared by the whole app. In the foreground it shows as a pill and buzzes when done;
 * when the app goes to the background it becomes a countdown notification, and an alarm posts a
 * "rest's up" notification (which vibrates) at the end.
 */
@Singleton
class RestTimerController @Inject constructor(
    @ApplicationContext private val context: Context,
    @ApplicationScope private val scope: CoroutineScope,
) : DefaultLifecycleObserver {
    private val _state = MutableStateFlow<RestTimerState?>(null)
    val state: StateFlow<RestTimerState?> = _state.asStateFlow()

    private var finishJob: Job? = null
    private var inForeground = true

    init {
        scope.launch(Dispatchers.Main) { ProcessLifecycleOwner.get().lifecycle.addObserver(this@RestTimerController) }
    }

    fun start(seconds: Int) {
        val total = seconds * 1000L
        _state.value = RestTimerState(SystemClock.elapsedRealtime() + total, total)
        scheduleFinish()
    }

    fun addTime(seconds: Int) {
        val current = _state.value ?: return
        _state.value = current.copy(endsAt = current.endsAt + seconds * 1000L, totalMillis = current.totalMillis + seconds * 1000L)
        scheduleFinish()
        if (!inForeground) showCountdownNotification()
    }

    fun stop() {
        finishJob?.cancel()
        _state.value = null
        cancelBackgroundWork()
    }

    private fun scheduleFinish() {
        finishJob?.cancel()
        val timer = _state.value ?: return
        finishJob = scope.launch {
            delay(timer.remainingMillis())
            if (_state.value == timer) {
                _state.value = null
                if (inForeground) vibrate()
            }
        }
    }

    override fun onStart(owner: LifecycleOwner) {
        inForeground = true
        cancelBackgroundWork()
    }

    override fun onStop(owner: LifecycleOwner) {
        inForeground = false
        if (_state.value != null) {
            showCountdownNotification()
            scheduleAlarm()
        }
    }

    private fun showCountdownNotification() {
        val timer = _state.value ?: return
        val remaining = timer.remainingMillis()
        Notifications.post(
            context,
            Notifications.ID_REST,
            Notifications.builder(context, Notifications.CHANNEL_REST)
                .setContentTitle("Resting")
                .setContentText("Next set when the timer ends")
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setWhen(System.currentTimeMillis() + remaining)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setTimeoutAfter(remaining),
        )
    }

    private fun scheduleAlarm() {
        val timer = _state.value ?: return
        val alarms = context.getSystemService(AlarmManager::class.java)
        val pending = finishedIntent()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, timer.endsAt, pending)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, timer.endsAt, pending)
        }
    }

    private fun cancelBackgroundWork() {
        context.getSystemService(AlarmManager::class.java).cancel(finishedIntent())
        Notifications.cancel(context, Notifications.ID_REST)
    }

    private fun finishedIntent(): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, RestFinishedReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun vibrate() {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }
        vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 250, 120, 250), -1))
    }
}

/** Fires at the end of a rest that ran in the background. */
class RestFinishedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Notifications.cancel(context, Notifications.ID_REST)
        Notifications.post(
            context,
            Notifications.ID_REST,
            Notifications.builder(context, Notifications.CHANNEL_REST_DONE)
                .setContentTitle("Rest's up")
                .setContentText("Time for your next set.")
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_HIGH),
        )
    }
}
