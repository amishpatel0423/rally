package com.rally.tracker.ui.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rally.tracker.data.DateProvider
import com.rally.tracker.data.backup.BackupCodec
import com.rally.tracker.data.backup.BackupFile
import com.rally.tracker.data.backup.BackupFormatException
import com.rally.tracker.data.backup.BackupPreview
import com.rally.tracker.data.backup.BackupRepository
import com.rally.tracker.data.backup.CsvImporter
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject

data class PendingImport(val file: BackupFile, val preview: BackupPreview)

data class BackupUiState(
    val busy: Boolean = false,
    val pending: PendingImport? = null,
    val message: String? = null,
)

/** Backup export/import through the Storage Access Framework (no storage permissions needed). */
@HiltViewModel
class BackupViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val backups: BackupRepository,
    private val dates: DateProvider,
) : ViewModel() {
    private val _state = MutableStateFlow(BackupUiState())
    val state: StateFlow<BackupUiState> = _state.asStateFlow()

    val backupFileName: String get() = "rally-backup-${dates.today()}.json"
    val csvFileName: String get() = "rally-sets-${dates.today()}.csv"

    fun exportJson(uri: Uri) = write(uri, "Backup saved") { BackupCodec.encode(backups.buildBackup()) }

    fun exportCsv(uri: Uri) = write(uri, "CSV exported") { backups.exportCsv() }

    fun readForImport(uri: Uri) {
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
                } ?: throw IOException("empty")
                val file = BackupCodec.decode(text)
                _state.update { BackupUiState(pending = PendingImport(file, backups.preview(file))) }
            } catch (e: BackupFormatException) {
                _state.update { BackupUiState(message = e.message) }
            } catch (_: IOException) {
                _state.update { BackupUiState(message = "Couldn't read that file.") }
            } catch (_: SecurityException) {
                _state.update { BackupUiState(message = "Rally wasn't allowed to open that file.") }
            }
        }
    }

    fun confirmImport(replace: Boolean) {
        val pending = _state.value.pending ?: return
        _state.update { BackupUiState(busy = true) }
        viewModelScope.launch {
            val message = if (replace) {
                backups.replace(pending.file)
                "Backup restored: ${pending.preview.entryCount} entries"
            } else {
                val result = backups.merge(pending.file)
                "Merged ${result.entriesAdded} new entries" + if (result.entriesSkipped > 0) " (${result.entriesSkipped} already here)" else ""
            }
            _state.update { BackupUiState(message = message) }
        }
    }

    /** Imports history from a Rally, Strong or Hevy CSV export (adds only what's missing). */
    fun importCsv(uri: Uri) {
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            val message = try {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
                } ?: throw IOException("empty")
                val (parsed, result) = backups.importCsv(text)
                buildString {
                    append("Imported ${result.entriesAdded} exercises from ${parsed.format}")
                    if (result.entriesSkipped > 0) append(" · ${result.entriesSkipped} already here")
                    if (parsed.skippedRows > 0) append(" · ${parsed.skippedRows} rows skipped")
                }
            } catch (e: CsvImporter.UnsupportedCsv) {
                "Couldn't import: ${e.message}"
            } catch (_: IOException) {
                "Couldn't read that file."
            } catch (_: SecurityException) {
                "Rally wasn't allowed to open that file."
            }
            _state.update { BackupUiState(message = message) }
        }
    }

    fun cancelImport() = _state.update { it.copy(pending = null) }

    fun messageShown() = _state.update { it.copy(message = null) }

    private fun write(uri: Uri, successMessage: String, content: suspend () -> String) {
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            val message = try {
                val text = content()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.encodeToByteArray()) }
                        ?: throw IOException("no stream")
                }
                successMessage
            } catch (_: IOException) {
                "Couldn't save the file. Try another location."
            } catch (_: SecurityException) {
                "Rally wasn't allowed to write there."
            }
            _state.update { BackupUiState(message = message) }
        }
    }
}
