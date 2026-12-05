package com.rally.tracker.ui.plan

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.RemoveCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rally.tracker.data.db.ExerciseEntity
import com.rally.tracker.data.db.ExerciseType
import com.rally.tracker.domain.formatNumber
import com.rally.tracker.domain.targetLabel
import com.rally.tracker.ui.components.ExercisePickerSheet
import com.rally.tracker.ui.components.GroupRow
import com.rally.tracker.ui.components.LargeTitleScaffold
import com.rally.tracker.ui.components.RallyCard
import com.rally.tracker.ui.components.RallySwitch
import com.rally.tracker.ui.components.SectionHeader
import com.rally.tracker.ui.components.Segmented
import com.rally.tracker.ui.components.label
import com.rally.tracker.ui.components.tick
import com.rally.tracker.ui.exercise.ExerciseThumbnail
import com.rally.tracker.ui.log.StepperField
import com.rally.tracker.ui.theme.Accent
import com.rally.tracker.ui.theme.RallyColors
import com.rally.tracker.ui.theme.RallyShapes
import com.rally.tracker.ui.theme.RallyType
import com.rally.tracker.ui.theme.Spacing
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
fun SessionEditorScreen(onBack: () -> Unit, viewModel: SessionEditorViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val session = state.session
    val accent = Accent.fromToken(session?.colorToken)
    val haptics = LocalHapticFeedback.current
    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    var editingDetails by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<ExerciseEntity?>(null) }

    // Local copy so drags feel instant; saved when the drag ends.
    var items by remember(state.exercises) { mutableStateOf(state.exercises) }
    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val fromIndex = items.indexOfFirst { it.id == from.key }
        val toIndex = items.indexOfFirst { it.id == to.key }
        if (fromIndex >= 0 && toIndex >= 0) {
            items = items.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
            haptics.tick()
        }
    }

    fun move(index: Int, delta: Int) {
        val target = index + delta
        if (target !in items.indices) return
        items = items.toMutableList().apply { add(target, removeAt(index)) }
        viewModel.reorder(items.map { it.id })
    }

    LargeTitleScaffold(title = session?.name ?: "", onBack = onBack) { padding ->
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, top = padding.calculateTopPadding(), bottom = Spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            item(key = "details") {
                RallyCard(color = accent.tint, onClick = { editingDetails = true }, onClickLabel = "Edit name and warm-up") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Warm-up", style = RallyType.Caption.copy(color = RallyColors.TextPrimary))
                            Text(session?.warmup.orEmpty(), style = RallyType.Body)
                        }
                        Icon(Icons.Rounded.Edit, contentDescription = null, tint = accent.ink)
                    }
                }
            }
            item(key = "header") { SectionHeader("Exercises · drag to reorder", Modifier.padding(start = 0.dp)) }
            items(items, key = { it.id }) { exercise ->
                ReorderableItem(reorderState, key = exercise.id) { isDragging ->
                    val index = items.indexOf(exercise)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .then(if (isDragging) Modifier.shadow(8.dp, RallyShapes.Card) else Modifier)
                            .clip(RallyShapes.Card)
                            .background(RallyColors.Surface)
                            .clickable(role = Role.Button, onClickLabel = "Edit targets") { editing = exercise }
                            .semantics {
                                customActions = listOf(
                                    CustomAccessibilityAction("Move up") { move(index, -1); true },
                                    CustomAccessibilityAction("Move down") { move(index, 1); true },
                                )
                            }
                            .heightIn(min = 64.dp)
                            .padding(start = Spacing.xs, end = Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = {},
                            modifier = Modifier.draggableHandle(
                                onDragStarted = { haptics.tick() },
                                onDragStopped = { viewModel.reorder(items.map { it.id }) },
                            ),
                        ) {
                            Icon(Icons.Rounded.DragHandle, contentDescription = "Reorder ${exercise.name}", tint = RallyColors.TextSecondary)
                        }
                        ExerciseThumbnail(exercise.id, accent, size = 44.dp)
                        Spacer(Modifier.size(Spacing.m))
                        Column(Modifier.weight(1f).padding(vertical = Spacing.s)) {
                            Text(exercise.name, style = RallyType.Headline)
                            Text(exercise.targetLabel() + " · " + exercise.type.label, style = RallyType.Caption)
                        }
                        IconButton(onClick = { viewModel.remove(exercise.id) }) {
                            Icon(Icons.Rounded.RemoveCircle, contentDescription = "Remove ${exercise.name}", tint = RallyColors.CoralInk)
                        }
                    }
                }
            }
            item(key = "add") {
                RallyCard(onClick = { pickerOpen = true }, onClickLabel = "Add exercise", modifier = Modifier.padding(top = Spacing.xs)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = RallyColors.SkyInk)
                        Text("Add exercise", style = RallyType.Headline.copy(color = RallyColors.SkyInk))
                    }
                }
            }
        }
    }

    if (pickerOpen) {
        ExercisePickerSheet(
            title = "Add to ${session?.name.orEmpty()}",
            exercises = state.allExercises,
            excludeIds = items.map { it.id }.toSet(),
            onPick = {
                pickerOpen = false
                viewModel.add(it.id)
            },
            onCreate = { name, type ->
                pickerOpen = false
                viewModel.create(name, type)
            },
            onPickLibrary = {
                pickerOpen = false
                viewModel.addFromLibrary(it)
            },
            onDismiss = { pickerOpen = false },
        )
    }
    editing?.let { exercise ->
        ExerciseTargetDialog(
            exercise = exercise,
            onSave = {
                editing = null
                viewModel.updateExercise(it)
            },
            onDismiss = { editing = null },
        )
    }
    if (editingDetails && session != null) {
        SessionDetailsDialog(
            name = session.name,
            warmup = session.warmup,
            onSave = { name, warmup ->
                editingDetails = false
                viewModel.updateSession(name, warmup)
            },
            onDismiss = { editingDetails = false },
        )
    }
}

@Composable
private fun SessionDetailsDialog(name: String, warmup: String, onSave: (String, String) -> Unit, onDismiss: () -> Unit) {
    var newName by rememberSaveable { mutableStateOf(name) }
    var newWarmup by rememberSaveable { mutableStateOf(warmup) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RallyColors.Surface,
        title = { Text("Session details", style = RallyType.Title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                OutlinedTextField(newName, { newName = it.take(40) }, label = { Text("Name") }, singleLine = true, shape = RallyShapes.Button)
                OutlinedTextField(newWarmup, { newWarmup = it.take(120) }, label = { Text("Warm-up") }, shape = RallyShapes.Button)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(newName, newWarmup) }) { Text("Save", style = RallyType.Headline.copy(color = RallyColors.SkyInk)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", style = RallyType.Headline.copy(color = RallyColors.SkyInk)) } },
    )
}

/** Edit an exercise's target sets, reps or time, tracking type, and per-side setting. */
@Composable
private fun ExerciseTargetDialog(exercise: ExerciseEntity, onSave: (ExerciseEntity) -> Unit, onDismiss: () -> Unit) {
    var sets by rememberSaveable { mutableIntStateOf(exercise.defaultSets) }
    var type by rememberSaveable { mutableStateOf(exercise.type) }
    var reps by rememberSaveable { mutableStateOf(exercise.targetReps?.toString() ?: "10") }
    var seconds by rememberSaveable {
        mutableStateOf(
            when (exercise.type) {
                ExerciseType.CARDIO -> formatNumber((exercise.targetSeconds ?: 600) / 60.0)
                else -> exercise.targetSeconds?.toString() ?: "30"
            },
        )
    }
    var perSide by rememberSaveable { mutableStateOf(exercise.perSide) }
    var sideLabel by rememberSaveable { mutableStateOf(exercise.sideLabel ?: "side") }
    var step by rememberSaveable { mutableDoubleStateOf(exercise.progressionStepLb) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RallyColors.Surface,
        title = { Text(exercise.name, style = RallyType.Title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                Text("Tracked as", style = RallyType.Caption)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    ExerciseType.entries.forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = {
                                // The time field holds minutes for cardio and seconds for timed holds.
                                if (t == ExerciseType.CARDIO && type != ExerciseType.CARDIO) seconds = "10"
                                if (t == ExerciseType.TIMED && type == ExerciseType.CARDIO) seconds = "30"
                                type = t
                            },
                            label = { Text(t.label, style = RallyType.Caption.copy(color = RallyColors.TextPrimary)) },
                            shape = RallyShapes.Pill,
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Accent.Sky.tint),
                        )
                    }
                }
                StepperField(
                    label = "Sets",
                    value = sets.toString(),
                    onValueChange = { v -> v.toIntOrNull()?.let { sets = it.coerceIn(1, 10) } },
                    onStep = { d -> sets = (sets + d).coerceIn(1, 10) },
                    keyboardType = KeyboardType.Number,
                    a11yName = "Target sets",
                )
                when (type) {
                    ExerciseType.WEIGHT, ExerciseType.BODYWEIGHT -> StepperField(
                        label = "Reps",
                        value = reps,
                        onValueChange = { reps = it.filter(Char::isDigit).take(3) },
                        onStep = { d -> reps = ((reps.toIntOrNull() ?: 0) + d).coerceIn(1, 999).toString() },
                        keyboardType = KeyboardType.Number,
                        a11yName = "Target reps",
                    )
                    ExerciseType.TIMED -> StepperField(
                        label = "Seconds",
                        value = seconds,
                        onValueChange = { seconds = it.filter(Char::isDigit).take(4) },
                        onStep = { d -> seconds = ((seconds.toIntOrNull() ?: 0) + d * 5).coerceIn(5, 3600).toString() },
                        keyboardType = KeyboardType.Number,
                        a11yName = "Target seconds",
                    )
                    ExerciseType.CARDIO -> StepperField(
                        label = "Minutes",
                        value = seconds,
                        onValueChange = { seconds = it.filter { c -> c.isDigit() || c == '.' }.take(4) },
                        onStep = { d -> seconds = formatNumber(((seconds.toDoubleOrNull() ?: 0.0) + d).coerceIn(1.0, 240.0)) },
                        keyboardType = KeyboardType.Decimal,
                        a11yName = "Target minutes",
                    )
                }
                GroupRow(title = "Per side", subtitle = "Shows “/ $sideLabel” on the target", onClick = { perSide = !perSide }, modifier = Modifier.padding(horizontal = 0.dp)) {
                    RallySwitch(perSide)
                }
                if (perSide) {
                    Segmented(listOf("arm", "leg", "side"), sideLabel, { it }, { sideLabel = it }, Modifier.fillMaxWidth())
                }
                if (type == ExerciseType.WEIGHT) {
                    Text("Weight jump when every rep is hit", style = RallyType.Caption)
                    Segmented(listOf(2.5, 5.0), step, { "+${formatNumber(it)} lb" }, { step = it }, Modifier.fillMaxWidth())
                }
                Spacer(Modifier.size(Spacing.xs))
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    exercise.copy(
                        type = type,
                        defaultSets = sets,
                        targetReps = if (type == ExerciseType.WEIGHT || type == ExerciseType.BODYWEIGHT) reps.toIntOrNull() ?: 10 else null,
                        targetSeconds = when (type) {
                            ExerciseType.TIMED -> seconds.toIntOrNull() ?: 30
                            ExerciseType.CARDIO -> ((seconds.toDoubleOrNull() ?: 10.0) * 60).toInt()
                            else -> null
                        },
                        perSide = perSide,
                        sideLabel = if (perSide) sideLabel else null,
                        progressionStepLb = step,
                    ),
                )
            }) { Text("Save", style = RallyType.Headline.copy(color = RallyColors.SkyInk)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", style = RallyType.Headline.copy(color = RallyColors.SkyInk)) } },
    )
}
