package com.rally.tracker.data.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.rally.tracker.domain.WeightUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Google profile, kept only for the greeting, avatar and tagging backups. */
data class UserProfile(
    val googleId: String,
    val displayName: String,
    val givenName: String?,
    val email: String,
    val photoUrl: String?,
) {
    val firstName: String get() = givenName?.takeIf { it.isNotBlank() } ?: displayName.substringBefore(' ')
}

/** App colour scheme: follow the phone, or always light or dark. */
enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

data class AppSettings(
    val unit: WeightUnit = WeightUnit.LB,
    val restSeconds: Int = 90,
    val restTimerEnabled: Boolean = true,
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = 16,
    val reminderMinute: Int = 0,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** Year of birth, for age-specific health guidance. Null until the user adds their age. */
    val birthYear: Int? = null,
    val bpReminder: BpReminderSettings = BpReminderSettings(),
) {
    fun age(today: java.time.LocalDate): Int? = birthYear?.let { today.year - it }
}

/** Reminders to check blood pressure: at [times] ("HH:mm", sorted) on [days] (a Monday-first bitmask). */
data class BpReminderSettings(
    val enabled: Boolean = false,
    val times: List<String> = DEFAULT_TIMES,
    val days: Int = EVERY_DAY,
) {
    companion object {
        const val EVERY_DAY = 0b1111111
        const val MAX_TIMES = 4

        /** Morning and evening, the usual home-monitoring routine. */
        val DEFAULT_TIMES = listOf("08:00", "20:00")

        private val TIME = Regex("""\d{2}:\d{2}""")

        fun parseTimes(value: String?): List<String> =
            value?.split(',')?.map { it.trim() }?.filter { TIME.matches(it) }?.distinct()?.sorted()
                ?.takeIf { it.isNotEmpty() } ?: DEFAULT_TIMES
    }
}

@Singleton
class SettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    private object Keys {
        val googleId = stringPreferencesKey("profile_google_id")
        val name = stringPreferencesKey("profile_name")
        val givenName = stringPreferencesKey("profile_given_name")
        val email = stringPreferencesKey("profile_email")
        val photo = stringPreferencesKey("profile_photo")
        val welcomeDone = booleanPreferencesKey("welcome_done")
        val unit = stringPreferencesKey("unit")
        val restSeconds = intPreferencesKey("rest_seconds")
        val restEnabled = booleanPreferencesKey("rest_enabled")
        val reminderEnabled = booleanPreferencesKey("reminder_enabled")
        val reminderHour = intPreferencesKey("reminder_hour")
        val reminderMinute = intPreferencesKey("reminder_minute")
        val dismissedWarmup = stringPreferencesKey("dismissed_warmup")
        val themeMode = stringPreferencesKey("theme_mode")
        val birthYear = intPreferencesKey("birth_year")
        val bpReminderEnabled = booleanPreferencesKey("bp_reminder_enabled")
        val bpReminderTimes = stringPreferencesKey("bp_reminder_times")
        val bpReminderDays = intPreferencesKey("bp_reminder_days")
    }

    val profile: Flow<UserProfile?> = dataStore.data.map { p ->
        val id = p[Keys.googleId] ?: return@map null
        UserProfile(
            googleId = id,
            displayName = p[Keys.name].orEmpty(),
            givenName = p[Keys.givenName],
            email = p[Keys.email].orEmpty(),
            photoUrl = p[Keys.photo],
        )
    }.distinctUntilChanged()

    /** True once the user has signed in or chosen "Continue without signing in". */
    val welcomeDone: Flow<Boolean> = dataStore.data.map { it[Keys.welcomeDone] ?: false }.distinctUntilChanged()

    val settings: Flow<AppSettings> = dataStore.data.map { p ->
        AppSettings(
            unit = p[Keys.unit]?.let { runCatching { WeightUnit.valueOf(it) }.getOrNull() } ?: WeightUnit.LB,
            restSeconds = p[Keys.restSeconds] ?: 90,
            restTimerEnabled = p[Keys.restEnabled] ?: true,
            reminderEnabled = p[Keys.reminderEnabled] ?: false,
            reminderHour = p[Keys.reminderHour] ?: 16,
            reminderMinute = p[Keys.reminderMinute] ?: 0,
            themeMode = p[Keys.themeMode]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
            birthYear = p[Keys.birthYear],
            bpReminder = BpReminderSettings(
                enabled = p[Keys.bpReminderEnabled] ?: false,
                times = BpReminderSettings.parseTimes(p[Keys.bpReminderTimes]),
                days = p[Keys.bpReminderDays] ?: BpReminderSettings.EVERY_DAY,
            ),
        )
    }.distinctUntilChanged()

    /** "yyyy-MM-dd|sessionId" of the warm-up card the user dismissed. */
    val dismissedWarmup: Flow<String?> = dataStore.data.map { it[Keys.dismissedWarmup] }.distinctUntilChanged()

    suspend fun saveProfile(profile: UserProfile) {
        dataStore.edit { p ->
            p[Keys.googleId] = profile.googleId
            p[Keys.name] = profile.displayName
            profile.givenName?.let { p[Keys.givenName] = it } ?: p.remove(Keys.givenName)
            p[Keys.email] = profile.email
            profile.photoUrl?.let { p[Keys.photo] = it } ?: p.remove(Keys.photo)
            p[Keys.welcomeDone] = true
        }
    }

    /** Signs out: clears the profile only. Workout data is untouched. */
    suspend fun clearProfile() {
        dataStore.edit { p ->
            p.remove(Keys.googleId)
            p.remove(Keys.name)
            p.remove(Keys.givenName)
            p.remove(Keys.email)
            p.remove(Keys.photo)
            p[Keys.welcomeDone] = false
        }
    }

    suspend fun setWelcomeDone() = dataStore.edit { it[Keys.welcomeDone] = true }

    suspend fun setUnit(unit: WeightUnit) = dataStore.edit { it[Keys.unit] = unit.name }

    suspend fun setRestSeconds(seconds: Int) = dataStore.edit { it[Keys.restSeconds] = seconds }

    suspend fun setRestTimerEnabled(enabled: Boolean) = dataStore.edit { it[Keys.restEnabled] = enabled }

    suspend fun setReminder(enabled: Boolean, hour: Int, minute: Int) = dataStore.edit {
        it[Keys.reminderEnabled] = enabled
        it[Keys.reminderHour] = hour
        it[Keys.reminderMinute] = minute
    }

    suspend fun setThemeMode(mode: ThemeMode) = dataStore.edit { it[Keys.themeMode] = mode.name }

    suspend fun setBirthYear(year: Int?) = dataStore.edit { p -> year?.let { p[Keys.birthYear] = it } ?: p.remove(Keys.birthYear) }

    suspend fun setBpReminder(value: BpReminderSettings) = dataStore.edit { p ->
        p[Keys.bpReminderEnabled] = value.enabled
        p[Keys.bpReminderTimes] = value.times.joinToString(",")
        p[Keys.bpReminderDays] = value.days and BpReminderSettings.EVERY_DAY
    }

    suspend fun dismissWarmup(key: String) = dataStore.edit { it[Keys.dismissedWarmup] = key }

    suspend fun currentSettings(): AppSettings = settings.first()

    suspend fun currentProfile(): UserProfile? = profile.first()

    /** Settings included in a backup file (profile is not restored from backups). */
    suspend fun exportSettings(): Map<String, String> {
        val s = currentSettings()
        return mapOf(
            "unit" to s.unit.name,
            "restSeconds" to s.restSeconds.toString(),
            "restTimerEnabled" to s.restTimerEnabled.toString(),
            "reminderEnabled" to s.reminderEnabled.toString(),
            "reminderHour" to s.reminderHour.toString(),
            "reminderMinute" to s.reminderMinute.toString(),
            "themeMode" to s.themeMode.name,
            "bpReminderEnabled" to s.bpReminder.enabled.toString(),
            "bpReminderTimes" to s.bpReminder.times.joinToString(","),
            "bpReminderDays" to s.bpReminder.days.toString(),
        ) + listOfNotNull(s.birthYear?.let { "birthYear" to it.toString() })
    }

    suspend fun importSettings(values: Map<String, String>) {
        dataStore.edit { p ->
            values["unit"]?.let { v -> runCatching { WeightUnit.valueOf(v) }.getOrNull()?.let { p[Keys.unit] = it.name } }
            values["restSeconds"]?.toIntOrNull()?.let { p[Keys.restSeconds] = it }
            values["restTimerEnabled"]?.toBooleanStrictOrNull()?.let { p[Keys.restEnabled] = it }
            values["reminderEnabled"]?.toBooleanStrictOrNull()?.let { p[Keys.reminderEnabled] = it }
            values["reminderHour"]?.toIntOrNull()?.let { p[Keys.reminderHour] = it }
            values["reminderMinute"]?.toIntOrNull()?.let { p[Keys.reminderMinute] = it }
            values["themeMode"]?.let { v -> runCatching { ThemeMode.valueOf(v) }.getOrNull()?.let { p[Keys.themeMode] = it.name } }
            values["birthYear"]?.toIntOrNull()?.let { p[Keys.birthYear] = it }
            values["bpReminderEnabled"]?.toBooleanStrictOrNull()?.let { p[Keys.bpReminderEnabled] = it }
            values["bpReminderTimes"]?.let { p[Keys.bpReminderTimes] = BpReminderSettings.parseTimes(it).joinToString(",") }
            values["bpReminderDays"]?.toIntOrNull()?.let { p[Keys.bpReminderDays] = it and BpReminderSettings.EVERY_DAY }
        }
    }
}
