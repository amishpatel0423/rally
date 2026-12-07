package com.rally.tracker.ui.settings

import android.app.PendingIntent
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.rally.tracker.data.DateProvider
import com.rally.tracker.data.backup.BackupFile
import com.rally.tracker.data.backup.BackupPreview
import com.rally.tracker.data.backup.drive.DriveAuthorizer
import com.rally.tracker.data.backup.drive.DriveBackupRepository
import com.rally.tracker.data.backup.drive.DriveBackupScheduler
import com.rally.tracker.data.backup.drive.DriveBackupStatus
import com.rally.tracker.data.backup.drive.DriveLookup
import com.rally.tracker.data.backup.drive.DriveResult
import com.rally.tracker.data.prefs.SettingsRepository
import com.rally.tracker.data.repo.WorkoutRepository
import com.rally.tracker.ui.common.shortDateFormat
import com.rally.tracker.ui.components.ConfirmDialog
import com.rally.tracker.ui.components.GroupRow
import com.rally.tracker.ui.components.IconBadge
import com.rally.tracker.ui.components.RallyCard
import com.rally.tracker.ui.components.RallySwitch
import com.rally.tracker.ui.components.RowDivider
import com.rally.tracker.ui.components.SectionHeader
import com.rally.tracker.ui.theme.Accent
import com.rally.tracker.ui.theme.RallyColors
import com.rally.tracker.ui.theme.RallyType
import com.rally.tracker.ui.theme.Spacing
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

/** A backup found in Drive, waiting for the user to choose what to do with it. */
data class DriveFound(
    val file: BackupFile,
    val preview: BackupPreview,
    /** Found while switching Drive backup on (offers "Keep this phone's" instead of Cancel). */
    val whileEnabling: Boolean,
)

data class DriveUiState(
    val status: DriveBackupStatus = DriveBackupStatus(),
    val busy: Boolean = false,
    val found: DriveFound? = null,
    val message: String? = null,
)

@HiltViewModel
class DriveBackupViewModel @Inject constructor(
    private val drive: DriveBackupRepository,
    private val authorizer: DriveAuthorizer,
    private val scheduler: DriveBackupScheduler,
    private val workouts: WorkoutRepository,
    private val settings: SettingsRepository,
    private val dates: DateProvider,
) : ViewModel() {
    private enum class Action { ENABLE, BACK_UP, RESTORE }

    private val local = MutableStateFlow(DriveUiState())
    val state: StateFlow<DriveUiState> = combine(local, drive.status) { s, status -> s.copy(status = status) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DriveUiState(status = drive.status.value))

    private val consent = Channel<PendingIntent>(Channel.BUFFERED)
    /** Google's Drive permission screen, to launch from the Activity. */
    val consentRequests: Flow<PendingIntent> = consent.receiveAsFlow()
    private var waiting: Action? = null

    /** For a new phone: offer to restore once the user signed in with Google, while Drive backup is off and there are no workouts yet. */
    suspend fun shouldOfferRestore(): Boolean =
        settings.currentProfile() != null && !drive.status.value.enabled && !drive.restoreOffered() &&
            workouts.daySummaries.first().isEmpty()

    fun restoreOfferDismissed() = drive.markRestoreOffered()

    fun toggle() {
        if (drive.status.value.enabled) {
            drive.setEnabled(false)
            scheduler.cancel()
            local.update { it.copy(message = "Drive backup is off. Your last backup stays in Drive.") }
        } else {
            run(Action.ENABLE)
        }
    }

    fun backUpNow() = run(Action.BACK_UP)

    fun restore() = run(Action.RESTORE)

    /** Called with the result of Google's permission screen. */
    fun onConsentResult(data: Intent?) {
        val action = waiting ?: return
        waiting = null
        val token = authorizer.tokenFromConsent(data)
        if (token == null) {
            local.update { it.copy(busy = false, message = "Rally needs Drive access to back up there.") }
        } else {
            run(action, token)
        }
    }

    private fun run(action: Action, token: String? = null) {
        drive.markRestoreOffered()
        local.update { it.copy(busy = true) }
        viewModelScope.launch {
            when (action) {
                Action.ENABLE, Action.RESTORE -> when (val lookup = drive.find(token)) {
                    is DriveLookup.Found -> local.update {
                        it.copy(busy = false, found = DriveFound(lookup.file, lookup.preview, whileEnabling = action == Action.ENABLE))
                    }
                    DriveLookup.None ->
                        if (action == Action.ENABLE) enableAndBackUp(token) else finish("There's no Rally backup in your Drive yet.")
                    is DriveLookup.NeedsConsent -> askConsent(action, lookup.intent)
                    is DriveLookup.Failed -> finish(lookup.message)
                }
                Action.BACK_UP -> when (val result = drive.backUp(token)) {
                    DriveResult.Done -> finish("Backed up to Google Drive")
                    is DriveResult.NeedsConsent -> askConsent(action, result.intent)
                    is DriveResult.Failed -> finish(result.message)
                }
            }
        }
    }

    /** What to do with a backup found in Drive: merge it, replace this phone's data with it, or (null) neither. */
    fun resolveFound(replace: Boolean?) {
        val found = local.value.found ?: return
        local.update { it.copy(found = null, busy = true) }
        viewModelScope.launch {
            if (found.whileEnabling) drive.setEnabled(true)
            when {
                replace != null -> {
                    drive.restore(found.file, replace)
                    // Store the combined data right away; restoring also counts as a change.
                    drive.backUp()
                    finish("Restored ${found.preview.workoutCount} workouts from Google Drive")
                }
                found.whileEnabling -> enableAndBackUp(null)
                else -> finish(null)
            }
        }
    }

    private suspend fun enableAndBackUp(token: String?) {
        drive.setEnabled(true)
        when (val result = drive.backUp(token)) {
            DriveResult.Done -> finish("Drive backup is on")
            is DriveResult.NeedsConsent -> askConsent(Action.BACK_UP, result.intent)
            is DriveResult.Failed -> finish("Drive backup is on. ${result.message}")
        }
    }

    private suspend fun askConsent(action: Action, intent: PendingIntent) {
        waiting = action
        consent.send(intent)
    }

    private fun finish(message: String?) = local.update { it.copy(busy = false, message = message) }

    fun messageShown() = local.update { it.copy(message = null) }

    fun statusText(status: DriveBackupStatus): String = when {
        status.error != null && status.enabled -> status.error
        !status.enabled -> "Keeps a copy in your Google Drive, so a new phone can restore it"
        status.lastBackupAt == null -> "On. Waiting for the first backup."
        else -> "Last backed up ${ago(status.lastBackupAt)}"
    }

    private fun ago(millis: Long): String {
        val minutes = (dates.nowMillis() - millis) / 60_000
        return when {
            minutes < 1 -> "just now"
            minutes < 60 -> "$minutes min ago"
            minutes < 24 * 60 -> "${minutes / 60} h ago"
            else -> Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate().format(shortDateFormat)
        }
    }
}

/** Launches Google's permission screen when the view model asks, and shows the "found a backup" dialog and messages. */
@Composable
fun DriveBackupEffects(viewModel: DriveBackupViewModel, snackbarHostState: SnackbarHostState) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        viewModel.onConsentResult(result.data)
    }
    LaunchedEffect(viewModel) {
        viewModel.consentRequests.collect { intent ->
            launcher.launch(IntentSenderRequest.Builder(intent.intentSender).build())
        }
    }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.messageShown()
        }
    }
    state.found?.let { FoundBackupDialog(it, viewModel) }
}

@Composable
private fun FoundBackupDialog(found: DriveFound, viewModel: DriveBackupViewModel) {
    var confirmReplace by rememberSaveable { mutableStateOf(false) }
    val preview = found.preview
    AlertDialog(
        onDismissRequest = { viewModel.resolveFound(null) },
        containerColor = RallyColors.Surface,
        title = { Text("Backup found in Drive", style = RallyType.Title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                val last = preview.lastWorkout?.let { ", last on ${it.format(shortDateFormat)}" }.orEmpty()
                Text("${preview.workoutCount} workouts$last.", style = RallyType.Body)
                preview.account?.let { Text("From $it", style = RallyType.Caption) }
                Text(
                    "Merge adds anything missing to this phone. Replace swaps this phone's data for the backup." +
                        if (found.whileEnabling) " Keep this phone's makes this phone's data the new Drive backup." else "",
                    style = RallyType.Caption,
                )
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = { confirmReplace = true }) {
                    Text("Replace", style = RallyType.Headline.copy(color = RallyColors.CoralInk))
                }
                TextButton(onClick = { viewModel.resolveFound(replace = false) }) {
                    Text("Merge", style = RallyType.Headline.copy(color = RallyColors.SkyInk))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { viewModel.resolveFound(null) }) {
                Text(if (found.whileEnabling) "Keep this phone's" else "Cancel", style = RallyType.Headline.copy(color = RallyColors.TextSecondaryAccessible))
            }
        },
    )
    if (confirmReplace) {
        ConfirmDialog(
            title = "Replace this phone's data?",
            message = "Everything on this phone (workouts, plan, habits) is replaced by the Drive backup. This can't be undone.",
            confirmLabel = "Replace",
            onConfirm = {
                confirmReplace = false
                viewModel.resolveFound(replace = true)
            },
            onDismiss = { confirmReplace = false },
        )
    }
}

/** Settings › Google Drive: automatic backup switch, Back up now and Restore. */
@Composable
fun DriveBackupSection(snackbarHostState: SnackbarHostState, viewModel: DriveBackupViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    DriveBackupEffects(viewModel, snackbarHostState)
    Column {
        SectionHeader("Google Drive")
        RallyCard(contentPadding = PaddingValues(0.dp)) {
            GroupRow(
                title = "Back up to Google Drive",
                subtitle = viewModel.statusText(state.status),
                leading = { IconBadge(Icons.Rounded.Cloud, Accent.Sky) },
                onClick = { if (!state.busy) viewModel.toggle() },
            ) {
                if (state.busy) {
                    CircularProgressIndicator(strokeWidth = 2.dp, color = RallyColors.Sky)
                } else {
                    RallySwitch(state.status.enabled)
                }
            }
            if (state.status.enabled) {
                RowDivider(startIndent = 64.dp)
                GroupRow(
                    title = "Back up now",
                    leading = { IconBadge(Icons.Rounded.CloudUpload, Accent.Mint) },
                    onClick = { if (!state.busy) viewModel.backUpNow() },
                )
                RowDivider(startIndent = 64.dp)
                GroupRow(
                    title = "Restore from Drive",
                    subtitle = "Merge with or replace what's on this phone",
                    leading = { IconBadge(Icons.Rounded.CloudDownload, Accent.Grape) },
                    onClick = { if (!state.busy) viewModel.restore() },
                )
            }
        }
        Text(
            "Rally keeps working offline. Changes are backed up a couple of minutes later, once you're online. " +
                "The backup sits in a private app folder in your Drive that only Rally can see.",
            style = RallyType.Caption,
            modifier = Modifier.padding(horizontal = Spacing.l, vertical = Spacing.s),
        )
    }
}

/** On a new phone with no workouts yet, offers once to restore from Google Drive. */
@Composable
fun DriveRestoreOffer(snackbarHostState: SnackbarHostState, viewModel: DriveBackupViewModel = hiltViewModel()) {
    var show by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { show = viewModel.shouldOfferRestore() }
    DriveBackupEffects(viewModel, snackbarHostState)
    if (!show) return
    AlertDialog(
        onDismissRequest = {
            show = false
            viewModel.restoreOfferDismissed()
        },
        containerColor = RallyColors.Surface,
        title = { Text("Coming from another phone?", style = RallyType.Title) },
        text = {
            Text(
                "If you backed Rally up to Google Drive, bring your workouts over now. Rally will keep backing them up from here on.",
                style = RallyType.Body,
            )
        },
        confirmButton = {
            TextButton(onClick = {
                show = false
                viewModel.toggle()
            }) {
                Text("Restore from Drive", style = RallyType.Headline.copy(color = RallyColors.SkyInk))
            }
        },
        dismissButton = {
            TextButton(onClick = {
                show = false
                viewModel.restoreOfferDismissed()
            }) {
                Text("Not now", style = RallyType.Headline.copy(color = RallyColors.TextSecondaryAccessible))
            }
        },
    )
}
