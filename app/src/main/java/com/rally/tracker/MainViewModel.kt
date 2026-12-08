package com.rally.tracker

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rally.tracker.data.prefs.SettingsRepository
import com.rally.tracker.data.prefs.UserProfile
import com.rally.tracker.notifications.RestTimerController
import com.rally.tracker.notifications.RestTimerState
import com.rally.tracker.ui.common.UndoEvent
import com.rally.tracker.ui.common.UndoManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val undoManager: UndoManager,
    private val restTimer: RestTimerController,
) : ViewModel() {
    /** Null while loading; then whether the welcome screen has been completed. */
    val welcomeDone: StateFlow<Boolean?> = settings.welcomeDone
        .map<Boolean, Boolean?> { it }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val themeMode: StateFlow<com.rally.tracker.data.prefs.ThemeMode?> = settings.settings
        .map<com.rally.tracker.data.prefs.AppSettings, com.rally.tracker.data.prefs.ThemeMode?> { it.themeMode }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val profile: StateFlow<UserProfile?> = settings.profile.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val undoEvents: SharedFlow<UndoEvent> = undoManager.events

    val restTimerState: StateFlow<RestTimerState?> = restTimer.state

    private val _pendingExerciseId = MutableStateFlow<String?>(null)

    /** Exercise to open in the Log sheet, from a widget tap. */
    val pendingExerciseId: StateFlow<String?> = _pendingExerciseId.asStateFlow()

    private val _pendingBpEntry = MutableStateFlow(false)

    /** True when a blood pressure reminder was tapped: open the reading form. */
    val pendingBpEntry: StateFlow<Boolean> = _pendingBpEntry.asStateFlow()

    fun handleIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == DEEP_LINK_SCHEME && data.host == "log") {
            _pendingExerciseId.value = data.lastPathSegment
        }
        if (data.scheme == DEEP_LINK_SCHEME && data.host == "bp") _pendingBpEntry.value = true
    }

    fun consumePendingExercise() {
        _pendingExerciseId.value = null
    }

    fun consumePendingBpEntry() {
        _pendingBpEntry.value = false
    }

    fun undo(event: UndoEvent) = undoManager.undo(event)

    /** Starts the rest timer after a save if the user has it switched on, then calls [onStarted]. */
    fun onExerciseSaved(onStarted: () -> Unit) {
        viewModelScope.launch {
            val appSettings = settings.currentSettings()
            if (appSettings.restTimerEnabled) {
                restTimer.start(appSettings.restSeconds)
                onStarted()
            }
        }
    }

    fun addRestTime() = restTimer.addTime(15)

    fun stopRestTimer() = restTimer.stop()

    companion object {
        const val DEEP_LINK_SCHEME = "rally"
    }
}
