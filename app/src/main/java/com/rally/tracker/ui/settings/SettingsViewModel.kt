package com.rally.tracker.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rally.tracker.auth.GoogleAuthClient
import com.rally.tracker.data.DateProvider
import com.rally.tracker.data.prefs.AppSettings
import com.rally.tracker.data.prefs.SettingsRepository
import com.rally.tracker.data.prefs.UserProfile
import com.rally.tracker.domain.WeightUnit
import com.rally.tracker.notifications.ReminderScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val profile: UserProfile? = null,
    val settings: AppSettings = AppSettings(),
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val auth: GoogleAuthClient,
    private val reminders: ReminderScheduler,
    private val dates: DateProvider,
) : ViewModel() {
    val state: StateFlow<SettingsUiState> = combine(settings.profile, settings.settings, ::SettingsUiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    /** Clears the Google profile only. Workout data stays on the phone. */
    fun signOut(context: Context) {
        viewModelScope.launch {
            auth.signOut(context)
            settings.clearProfile()
        }
    }

    fun setUnit(unit: WeightUnit) = viewModelScope.launch { settings.setUnit(unit) }

    fun setThemeMode(mode: com.rally.tracker.data.prefs.ThemeMode) = viewModelScope.launch { settings.setThemeMode(mode) }

    /** Age is stored as a birth year so it keeps up by itself. */
    fun today() = dates.today()

    fun setBpReminder(value: com.rally.tracker.data.prefs.BpReminderSettings) = viewModelScope.launch { settings.setBpReminder(value) }

    fun setAge(age: Int?) = viewModelScope.launch { settings.setBirthYear(age?.let { dates.today().year - it }) }

    fun setRestSeconds(seconds: Int) = viewModelScope.launch { settings.setRestSeconds(seconds) }

    fun setRestTimerEnabled(enabled: Boolean) = viewModelScope.launch { settings.setRestTimerEnabled(enabled) }

    fun setReminder(enabled: Boolean, hour: Int, minute: Int) = viewModelScope.launch {
        settings.setReminder(enabled, hour, minute)
        if (enabled) reminders.schedule(hour, minute) else reminders.cancel()
    }
}
