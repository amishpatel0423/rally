package com.rally.tracker.data.prefs

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** One set row as typed in the Log sheet, kept exactly as text so it comes back as it was. */
@Serializable
data class DraftSet(
    val weight: String = "",
    val reps: String = "",
    val duration: String = "",
    val done: Boolean = false,
    val weightTouched: Boolean = false,
)

/** What the user has typed for one exercise on one day but not saved yet. */
@Serializable
data class LogDraft(val sets: List<DraftSet>, val note: String = "", val pain: Boolean = false)

/**
 * Unsaved Log sheet input, written as the user types so closing the sheet (or the app) does not lose
 * it. Cleared once the exercise is saved or skipped. Drafts from before yesterday are dropped.
 */
@Singleton
class LogDraftStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("rally_log_drafts", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    fun get(date: LocalDate, exerciseId: String): LogDraft? =
        prefs.getString(key(date, exerciseId), null)?.let { runCatching { json.decodeFromString<LogDraft>(it) }.getOrNull() }

    fun put(date: LocalDate, exerciseId: String, draft: LogDraft) {
        val stale = prefs.all.keys.filter { k -> k.substringBefore('|').let { it < date.minusDays(1).toString() } }
        prefs.edit {
            stale.forEach { remove(it) }
            putString(key(date, exerciseId), json.encodeToString(LogDraft.serializer(), draft))
        }
    }

    fun clear(date: LocalDate, exerciseId: String) = prefs.edit { remove(key(date, exerciseId)) }

    private fun key(date: LocalDate, exerciseId: String) = "$date|$exerciseId"
}
