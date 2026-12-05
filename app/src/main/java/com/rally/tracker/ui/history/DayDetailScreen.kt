package com.rally.tracker.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rally.tracker.data.db.ExerciseType
import com.rally.tracker.domain.formatNumber
import com.rally.tracker.domain.formatWeight
import com.rally.tracker.ui.common.formatVolume
import com.rally.tracker.ui.common.friendlyDate
import com.rally.tracker.ui.components.AccentPill
import com.rally.tracker.ui.components.ConfirmDialog
import com.rally.tracker.ui.components.Dot
import com.rally.tracker.ui.components.EmptyState
import com.rally.tracker.ui.components.LargeTitleScaffold
import com.rally.tracker.ui.components.Pill
import com.rally.tracker.ui.components.RallyCard
import com.rally.tracker.ui.components.RowDivider
import com.rally.tracker.ui.components.WarningTint
import com.rally.tracker.ui.log.LogSheet
import com.rally.tracker.ui.log.LogSheetArgs
import com.rally.tracker.ui.log.LogSheetResult
import com.rally.tracker.ui.theme.Accent
import com.rally.tracker.ui.theme.RallyColors
import com.rally.tracker.ui.theme.RallyType
import com.rally.tracker.ui.theme.Spacing

@Composable
fun DayDetailScreen(
    onBack: () -> Unit,
    onLogged: (LogSheetResult) -> Unit,
    viewModel: DayDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var confirmDeleteEntry by remember { mutableStateOf<DayEntryUi?>(null) }
    var confirmDeleteDay by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var editArgs by remember { mutableStateOf<LogSheetArgs?>(null) }
    var nonce by rememberSaveable { mutableIntStateOf(0) }
    val accent = Accent.fromToken(state.session?.colorToken)

    // The day disappears when its last entry is deleted; leave the screen.
    LaunchedEffect(state.loading, state.day) {
        if (!state.loading && state.day == null) onBack()
    }

    val date = state.date
    LargeTitleScaffold(
        title = date?.let { friendlyDate(it) } ?: "",
        onBack = onBack,
        actions = {
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "More options", tint = RallyColors.TextPrimary)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, containerColor = RallyColors.Surface) {
                    DropdownMenuItem(
                        text = { Text("Delete workout", style = RallyType.Body.copy(color = RallyColors.CoralInk)) },
                        leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = RallyColors.CoralInk) },
                        onClick = {
                            menuOpen = false
                            confirmDeleteDay = true
                        },
                    )
                }
            }
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = Spacing.screen,
                end = Spacing.screen,
                top = padding.calculateTopPadding(),
                bottom = Spacing.xxl,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.cardGap),
        ) {
            item(key = "summary") {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = Spacing.xs)) {
                    Dot(if (state.session != null) accent.color else RallyColors.TextSecondary, size = 10.dp)
                    Spacer(Modifier.size(Spacing.s))
                    val doneCount = state.entries.count { !it.skipped }
                    Text(
                        listOfNotNull(
                            state.session?.name ?: "Workout",
                            "$doneCount done",
                            formatVolume(state.volumeLb, state.unit).takeIf { state.volumeLb > 0 },
                            state.day?.place,
                        ).joinToString(" · "),
                        style = RallyType.Headline,
                    )
                }
            }
            if (!state.loading && state.entries.isEmpty()) {
                item { EmptyState("Nothing logged", "This day has no entries.") }
            }
            items(state.entries, key = { it.entry.entry.id }) { item ->
                EntryCard(
                    item = item,
                    state = state,
                    accent = accent,
                    onEdit = {
                        val d = date ?: return@EntryCard
                        nonce++
                        editArgs = LogSheetArgs(item.entry.entry.exerciseId, d, state.day?.sessionId, nonce)
                    },
                    onDelete = { confirmDeleteEntry = item },
                )
            }
        }
    }

    editArgs?.let { args ->
        LogSheet(
            args = args,
            accent = accent,
            onDismiss = { editArgs = null },
            onFinished = { result ->
                editArgs = null
                onLogged(result)
            },
            onSwap = { alt -> nonce++; editArgs = args.copy(exerciseId = alt.id, nonce = nonce) },
        )
    }

    confirmDeleteEntry?.let { item ->
        ConfirmDialog(
            title = "Delete ${item.name}?",
            message = "This removes the entry and its sets. You can undo for a few seconds.",
            confirmLabel = "Delete",
            onConfirm = {
                confirmDeleteEntry = null
                viewModel.deleteEntry(item)
            },
            onDismiss = { confirmDeleteEntry = null },
        )
    }
    if (confirmDeleteDay) {
        ConfirmDialog(
            title = "Delete this workout?",
            message = "Every exercise logged on this day will be removed. You can undo for a few seconds.",
            confirmLabel = "Delete",
            onConfirm = {
                confirmDeleteDay = false
                viewModel.deleteDay(onDeleted = onBack)
            },
            onDismiss = { confirmDeleteDay = false },
        )
    }
}

@Composable
private fun EntryCard(
    item: DayEntryUi,
    state: DayDetailState,
    accent: Accent,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val entry = item.entry.entry
    val type = item.exercise?.type ?: ExerciseType.WEIGHT
    RallyCard(contentPadding = PaddingValues(start = Spacing.l, top = Spacing.s, bottom = Spacing.l, end = Spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(item.name, style = RallyType.Headline, modifier = Modifier.weight(1f))
            IconButton(onClick = onEdit) { Icon(Icons.Rounded.Edit, contentDescription = "Edit ${item.name}", tint = RallyColors.SkyInk) }
            IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, contentDescription = "Delete ${item.name}", tint = RallyColors.CoralInk) }
        }
        Column(Modifier.padding(end = Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (item.skipped) Pill("Skipped")
                if (entry.painFlag) Pill("Hurt", background = WarningTint, contentColor = RallyColors.WarningInk)
                if (item.entry.sets.any { it.isPr }) AccentPill("PR", Accent.Grape, icon = Icons.Rounded.EmojiEvents)
            }
            item.entry.sets.forEachIndexed { index, set ->
                if (index > 0) RowDivider(startIndent = 0.dp)
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Set ${set.setNumber}", style = RallyType.Caption, modifier = Modifier.weight(0.3f))
                    val value = when (type) {
                        ExerciseType.WEIGHT -> (set.weightLb?.let { "${formatWeight(it, state.unit)} ${state.unit.label} × " } ?: "") + "${set.reps ?: 0}"
                        ExerciseType.BODYWEIGHT -> "${set.reps ?: 0} reps"
                        ExerciseType.TIMED -> "${set.seconds ?: 0} sec"
                        ExerciseType.CARDIO -> "${formatNumber((set.seconds ?: 0) / 60.0)} min"
                    }
                    Text(value, style = RallyType.Body.copy(fontWeight = FontWeight.Medium), modifier = Modifier.weight(0.7f))
                    if (set.isPr) AccentPill("PR", accent = Accent.Grape)
                }
            }
            if (entry.note.isNotBlank()) {
                Text("“${entry.note}”", style = RallyType.Body.copy(color = RallyColors.TextSecondaryAccessible))
            }
        }
    }
}
