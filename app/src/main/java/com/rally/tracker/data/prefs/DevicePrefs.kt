package com.rally.tracker.data.prefs

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class GymLocation(val latitude: Double, val longitude: Double, val label: String)

/**
 * Settings that stay on this phone: the Claude API key and the saved gym spot.
 * Stored in SharedPreferences, which the backup rules leave out, so neither goes to Google backups.
 */
@Singleton
class DevicePrefs @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("rally_device", Context.MODE_PRIVATE)

    private val _apiKey = MutableStateFlow(prefs.getString(KEY_API, null)?.takeIf { it.isNotBlank() })
    val claudeApiKey: StateFlow<String?> = _apiKey.asStateFlow()

    fun setClaudeApiKey(key: String?) {
        val clean = key?.trim()?.takeIf { it.isNotEmpty() }
        prefs.edit { if (clean == null) remove(KEY_API) else putString(KEY_API, clean) }
        _apiKey.value = clean
    }

    private val _gym = MutableStateFlow(readGym())
    val gym: StateFlow<GymLocation?> = _gym.asStateFlow()

    private val _locationTagging = MutableStateFlow(prefs.getBoolean(KEY_TAGGING, false))
    /** Whether workouts get a place label ("Gym" or the town) when the first exercise is logged. */
    val locationTagging: StateFlow<Boolean> = _locationTagging.asStateFlow()

    fun setLocationTagging(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_TAGGING, enabled) }
        _locationTagging.value = enabled
    }

    fun setGym(gym: GymLocation?) {
        prefs.edit {
            if (gym == null) {
                remove(KEY_LAT); remove(KEY_LON); remove(KEY_GYM_LABEL)
            } else {
                putString(KEY_LAT, gym.latitude.toString())
                putString(KEY_LON, gym.longitude.toString())
                putString(KEY_GYM_LABEL, gym.label)
            }
        }
        _gym.value = gym
    }

    private fun readGym(): GymLocation? {
        val lat = prefs.getString(KEY_LAT, null)?.toDoubleOrNull() ?: return null
        val lon = prefs.getString(KEY_LON, null)?.toDoubleOrNull() ?: return null
        return GymLocation(lat, lon, prefs.getString(KEY_GYM_LABEL, null) ?: "Gym")
    }

    private companion object {
        const val KEY_API = "claude_api_key"
        const val KEY_LAT = "gym_lat"
        const val KEY_LON = "gym_lon"
        const val KEY_GYM_LABEL = "gym_label"
        const val KEY_TAGGING = "location_tagging"
    }
}
