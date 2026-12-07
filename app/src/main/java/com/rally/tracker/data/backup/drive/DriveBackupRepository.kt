package com.rally.tracker.data.backup.drive

import android.app.PendingIntent
import android.content.Context
import androidx.core.content.edit
import com.rally.tracker.data.DateProvider
import com.rally.tracker.data.backup.BackupCodec
import com.rally.tracker.data.backup.BackupFile
import com.rally.tracker.data.backup.BackupFormatException
import com.rally.tracker.data.backup.BackupPreview
import com.rally.tracker.data.backup.BackupRepository
import com.rally.tracker.data.backup.ImportResult
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

data class DriveBackupStatus(
    val enabled: Boolean = false,
    val lastBackupAt: Long? = null,
    /** Why the last automatic backup didn't happen, if it failed. */
    val error: String? = null,
)

sealed interface DriveResult {
    data object Done : DriveResult
    data class NeedsConsent(val intent: PendingIntent) : DriveResult
    data class Failed(val message: String, val retryable: Boolean) : DriveResult
}

sealed interface DriveLookup {
    data class Found(val file: BackupFile, val preview: BackupPreview) : DriveLookup
    data object None : DriveLookup
    data class NeedsConsent(val intent: PendingIntent) : DriveLookup
    data class Failed(val message: String) : DriveLookup
}

/**
 * Keeps a copy of everything in the user's Google Drive, in the hidden app folder only Rally can see.
 * The phone stays the main copy, so Rally works offline; Drive is what a new phone restores from.
 * The on/off switch and last backup time stay on this phone (SharedPreferences aren't in Android backups),
 * so a new phone always asks before it uploads over an existing Drive backup.
 */
@Singleton
class DriveBackupRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val backups: BackupRepository,
    private val api: DriveApi,
    private val authorizer: DriveAuthorizer,
    private val dates: DateProvider,
) {
    private val prefs = context.getSharedPreferences("rally_drive", Context.MODE_PRIVATE)
    private val mutex = Mutex()

    private val _status = MutableStateFlow(readStatus())
    val status: StateFlow<DriveBackupStatus> = _status.asStateFlow()

    fun setEnabled(enabled: Boolean) {
        prefs.edit {
            putBoolean(KEY_ENABLED, enabled)
            remove(KEY_ERROR)
        }
        _status.value = readStatus()
    }

    /** Whether the new-phone "restore from Drive?" offer was already shown. */
    fun restoreOffered(): Boolean = prefs.getBoolean(KEY_OFFERED, false)

    fun markRestoreOffered() = prefs.edit { putBoolean(KEY_OFFERED, true) }

    /** Uploads this phone's data, replacing the Drive copy. [token] skips asking Google for one. */
    suspend fun backUp(token: String? = null): DriveResult = mutex.withLock {
        val result = withDrive(token) { t ->
            val content = BackupCodec.encode(backups.buildBackup())
            val existing = api.find(t, FILE_NAME)
            api.upload(t, FILE_NAME, existing?.id, content)
        }
        when (result) {
            is Outcome.Ok -> {
                prefs.edit {
                    putLong(KEY_LAST, dates.nowMillis())
                    remove(KEY_ERROR)
                }
                _status.value = readStatus()
                DriveResult.Done
            }
            is Outcome.Consent -> {
                recordError("Tap to let Rally use Google Drive again.")
                DriveResult.NeedsConsent(result.intent)
            }
            is Outcome.Error -> {
                if (!result.retryable) recordError(result.message)
                DriveResult.Failed(result.message, result.retryable)
            }
        }
    }

    /** Looks for a backup in Drive. */
    suspend fun find(token: String? = null): DriveLookup {
        val result = withDrive(token) { t ->
            val file = api.find(t, FILE_NAME) ?: return@withDrive null
            BackupCodec.decode(api.download(t, file.id))
        }
        return when (result) {
            is Outcome.Ok -> result.value?.let { DriveLookup.Found(it, backups.preview(it)) } ?: DriveLookup.None
            is Outcome.Consent -> DriveLookup.NeedsConsent(result.intent)
            is Outcome.Error -> DriveLookup.Failed(result.message)
        }
    }

    suspend fun restore(file: BackupFile, replace: Boolean): ImportResult =
        if (replace) backups.replace(file) else backups.merge(file)

    private sealed interface Outcome<out T> {
        data class Ok<T>(val value: T) : Outcome<T>
        data class Consent(val intent: PendingIntent) : Outcome<Nothing>
        data class Error(val message: String, val retryable: Boolean) : Outcome<Nothing>
    }

    /** Runs [block] with a Drive token, asking Google again once if the token was rejected. */
    private suspend fun <T> withDrive(token: String?, block: suspend (String) -> T): Outcome<T> {
        var current = token
        repeat(2) { attempt ->
            val t = current ?: when (val access = authorizer.authorize()) {
                is DriveAccess.Granted -> access.token
                is DriveAccess.NeedsConsent -> return Outcome.Consent(access.intent)
                is DriveAccess.Failed -> return Outcome.Error(access.message, retryable = true)
            }
            try {
                return Outcome.Ok(block(t))
            } catch (_: DriveUnauthorizedException) {
                authorizer.invalidate(t)
                current = null
                if (attempt == 1) return Outcome.Error("Google Drive turned down Rally's access.", retryable = false)
            } catch (e: BackupFormatException) {
                return Outcome.Error(e.message ?: "The Drive backup couldn't be read.", retryable = false)
            } catch (_: IOException) {
                return Outcome.Error("Couldn't reach Google Drive. Check your connection.", retryable = true)
            }
        }
        return Outcome.Error("Couldn't reach Google Drive.", retryable = true)
    }

    private fun recordError(message: String) {
        prefs.edit { putString(KEY_ERROR, message) }
        _status.value = readStatus()
    }

    private fun readStatus() = DriveBackupStatus(
        enabled = prefs.getBoolean(KEY_ENABLED, false),
        lastBackupAt = prefs.getLong(KEY_LAST, 0L).takeIf { it > 0 },
        error = prefs.getString(KEY_ERROR, null),
    )

    private companion object {
        const val FILE_NAME = "rally-backup.json"
        const val KEY_ENABLED = "enabled"
        const val KEY_LAST = "last_backup_at"
        const val KEY_ERROR = "last_error"
        const val KEY_OFFERED = "restore_offered"
    }
}
