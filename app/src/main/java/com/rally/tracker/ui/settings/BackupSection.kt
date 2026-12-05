package com.rally.tracker.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Upload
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rally.tracker.ui.common.shortDateFormat
import com.rally.tracker.ui.components.ConfirmDialog
import com.rally.tracker.ui.components.GroupRow
import com.rally.tracker.ui.components.IconBadge
import com.rally.tracker.ui.components.RallyCard
import com.rally.tracker.ui.components.RowDivider
import com.rally.tracker.ui.components.SectionHeader
import com.rally.tracker.ui.theme.Accent
import com.rally.tracker.ui.theme.RallyColors
import com.rally.tracker.ui.theme.RallyType
import com.rally.tracker.ui.theme.Spacing

/** Settings › Backup: export JSON, import JSON (merge or replace), export CSV. */
@Composable
fun BackupSection(snackbarHostState: SnackbarHostState, viewModel: BackupViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var confirmReplace by rememberSaveable { mutableStateOf(false) }

    val exportJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(viewModel::exportJson)
    }
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let(viewModel::exportCsv)
    }
    val importJson = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::readForImport)
    }
    val importCsv = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::importCsv)
    }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.messageShown()
        }
    }

    Column {
        SectionHeader("Backup")
        RallyCard(contentPadding = PaddingValues(0.dp)) {
            GroupRow(
                title = "Export backup",
                subtitle = "Save everything as one JSON file (Downloads, Drive…)",
                leading = { IconBadge(Icons.Rounded.Download, Accent.Sky) },
                onClick = { exportJson.launch(viewModel.backupFileName) },
            ) {
                if (state.busy) CircularProgressIndicator(strokeWidth = 2.dp, color = RallyColors.Sky, modifier = Modifier)
            }
            RowDivider(startIndent = 64.dp)
            GroupRow(
                title = "Import backup",
                subtitle = "Merge with or replace what's on this phone",
                leading = { IconBadge(Icons.Rounded.Upload, Accent.Grape) },
                onClick = { importJson.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
            )
            RowDivider(startIndent = 64.dp)
            GroupRow(
                title = "Export CSV",
                subtitle = "One row per set, for spreadsheets",
                leading = { IconBadge(Icons.Rounded.TableChart, Accent.Mint) },
                onClick = { exportCsv.launch(viewModel.csvFileName) },
            )
            RowDivider(startIndent = 64.dp)
            GroupRow(
                title = "Import past workouts (CSV)",
                subtitle = "From Strong, Hevy or a Rally CSV. Adds only what's missing.",
                leading = { IconBadge(Icons.Rounded.History, Accent.Sunshine) },
                onClick = { importCsv.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "application/octet-stream")) },
            )
        }
        Text(
            "Android also backs Rally up to your Google account automatically, so a new phone restores it.",
            style = RallyType.Caption,
            modifier = Modifier.padding(horizontal = Spacing.l, vertical = Spacing.s),
        )
    }

    state.pending?.let { pending ->
        val preview = pending.preview
        AlertDialog(
            onDismissRequest = viewModel::cancelImport,
            containerColor = RallyColors.Surface,
            title = { Text("Import backup?", style = RallyType.Title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    val last = preview.lastWorkout?.let { ", last workout ${it.format(shortDateFormat)}" }.orEmpty()
                    Text("${preview.entryCount} entries$last.", style = RallyType.Body)
                    preview.account?.let { Text("From $it", style = RallyType.Caption) }
                    Text("Merge adds anything missing and skips duplicates. Replace wipes this phone's data first.", style = RallyType.Caption)
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.confirmImport(replace = false) }) {
                    Text("Merge", style = RallyType.Headline.copy(color = RallyColors.SkyInk))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmReplace = true }) {
                    Text("Replace", style = RallyType.Headline.copy(color = RallyColors.CoralInk))
                }
            },
        )
    }
    if (confirmReplace) {
        ConfirmDialog(
            title = "Replace all data?",
            message = "Everything currently on this phone (workouts, plan, body log) is deleted and replaced by the backup. This can't be undone.",
            confirmLabel = "Replace",
            onConfirm = {
                confirmReplace = false
                viewModel.confirmImport(replace = true)
            },
            onDismiss = { confirmReplace = false },
        )
    }
}
