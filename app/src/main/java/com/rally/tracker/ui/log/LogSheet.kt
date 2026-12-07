package com.rally.tracker.ui.log

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rally.tracker.data.db.ExerciseEntity
import com.rally.tracker.data.db.ExerciseType
import com.rally.tracker.ui.components.LinkButton
import com.rally.tracker.ui.components.PrimaryButton
import com.rally.tracker.ui.components.WarningTint
import com.rally.tracker.ui.components.confirm
import com.rally.tracker.ui.components.rememberFullSheetState
import com.rally.tracker.ui.components.tick
import com.rally.tracker.ui.exercise.ExerciseCatalog
import com.rally.tracker.ui.exercise.ExerciseThumbnail
import com.rally.tracker.ui.exercise.ExerciseVisual
import com.rally.tracker.ui.exercise.ExerciseVisualPanel
import com.rally.tracker.ui.exercise.muscleSummary
import com.rally.tracker.ui.theme.Accent
import com.rally.tracker.ui.theme.LocalReduceMotion
import com.rally.tracker.ui.theme.RallyColors
import com.rally.tracker.ui.theme.RallyShapes
import com.rally.tracker.ui.theme.RallyType
import com.rally.tracker.ui.theme.Spacing
import kotlinx.coroutines.launch

/**
 * The modal Log sheet. [onFinished] is called after a save or skip, once the sheet has closed.
 * [onSwap] swaps the sheet to an alternative exercise.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogSheet(
    args: LogSheetArgs,
    accent: Accent,
    onDismiss: () -> Unit,
    onFinished: (LogSheetResult) -> Unit,
    onSwap: (ExerciseEntity) -> Unit,
) {
    val viewModel = hiltViewModel<LogSheetViewModel, LogSheetViewModel.Factory>(key = args.key) { it.create(args) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val swaps by viewModel.swaps.collectAsStateWithLifecycle()
    val sheetState = rememberFullSheetState()
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    fun closeThen(result: LogSheetResult) {
        scope.launch { sheetState.hide() }.invokeOnCompletion { onFinished(result) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RallyShapes.Sheet,
        containerColor = RallyColors.Surface,
    ) {
        if (state.loading) {
            Box(Modifier.fillMaxWidth().height(240.dp))
            return@ModalBottomSheet
        }
        LogSheetContent(
            state = state,
            swaps = swaps,
            accent = accent,
            onWeightChange = viewModel::onWeightChange,
            onStepWeight = { i, d -> haptics.tick(); viewModel.stepWeight(i, d) },
            onRepsChange = viewModel::onRepsChange,
            onStepReps = { i, d -> haptics.tick(); viewModel.stepReps(i, d) },
            onDurationChange = viewModel::onDurationChange,
            onStepDuration = { i, d -> haptics.tick(); viewModel.stepDuration(i, d) },
            onToggleDone = { i -> haptics.tick(); viewModel.toggleDone(i) },
            onAddSet = viewModel::addSet,
            onRemoveSet = viewModel::removeSet,
            onNoteChange = viewModel::onNoteChange,
            onPainChange = viewModel::onPainChange,
            onApplySuggestion = { haptics.tick(); viewModel.applySuggestion() },
            onSave = {
                viewModel.save { result ->
                    haptics.confirm()
                    closeThen(result)
                }
            },
            onSkip = { viewModel.skip { closeThen(it) } },
            onSwap = { alt -> scope.launch { sheetState.hide() }.invokeOnCompletion { onSwap(alt) } },
        )
    }
}

@Composable
fun LogSheetContent(
    state: LogSheetState,
    swaps: List<ExerciseEntity>,
    accent: Accent,
    onWeightChange: (Int, String) -> Unit,
    onStepWeight: (Int, Int) -> Unit,
    onRepsChange: (Int, String) -> Unit,
    onStepReps: (Int, Int) -> Unit,
    onDurationChange: (Int, String) -> Unit,
    onStepDuration: (Int, Int) -> Unit,
    onToggleDone: (Int) -> Unit,
    onAddSet: () -> Unit,
    onRemoveSet: (Int) -> Unit,
    onNoteChange: (String) -> Unit,
    onPainChange: (Boolean) -> Unit,
    onApplySuggestion: () -> Unit,
    onSave: () -> Unit,
    onSkip: () -> Unit,
    onSwap: (ExerciseEntity) -> Unit,
) {
    val exercise = state.exercise ?: return
    val reduceMotion = LocalReduceMotion.current
    // Scrolling content with the Save button pinned underneath, so saving is always one tap away.
    Column(Modifier.fillMaxWidth().imePadding().navigationBarsPadding()) {
        Column(
            Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.screen)
                .padding(bottom = Spacing.m)
                .animateContentSize(if (reduceMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow)),
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            // Header, with Skip where iOS puts a secondary nav action
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text(exercise.name, style = RallyType.Title)
                    exercise.formTip?.let { Text(it, style = RallyType.Caption) }
                }
                LinkButton("Skip", onClick = onSkip, color = RallyColors.TextSecondaryAccessible)
            }
            ExerciseCatalog.forId(exercise.id)?.let { visual ->
                VisualStrip(exercise.id, exercise.name, visual, accent, startExpanded = state.lastTime == null)
            }
            exercise.safetyNote?.let { SafetyRow(it) }
            if (state.lastPain) SafetyRow("Last time was flagged painful. Keep the same weight or go lighter.")

            // Last time and suggestion
            if (state.lastTime != null) {
                Column(
                    Modifier.fillMaxWidth().clip(RallyShapes.Button).background(accent.tint).padding(Spacing.m),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text("Last time  ${state.lastTime}", style = RallyType.Caption.copy(color = RallyColors.TextPrimary))
                    state.suggestionText?.let {
                        Text("Suggested  $it", style = RallyType.Headline.copy(color = accent.ink))
                    }
                    state.suggestion?.message?.let { Text(it, style = RallyType.Caption.copy(color = RallyColors.TextPrimary)) }
                    if (state.canApplySuggestion) {
                        LinkButton("Use suggested", onClick = onApplySuggestion, color = accent.ink, inline = true)
                    }
                }
            }

            if (state.restoredDraft) {
                Text("Picked up where you left off. Tap Save to log these sets.", style = RallyType.Caption)
            }

            // Set rows
            state.rows.forEachIndexed { index, row ->
                SetRowView(
                    index = index,
                    row = row,
                    type = state.type,
                    unitLabel = state.unit.label,
                    accent = accent,
                    canRemove = state.rows.size > 1 && index == state.rows.lastIndex,
                    onWeightChange = { onWeightChange(index, it) },
                    onStepWeight = { onStepWeight(index, it) },
                    onRepsChange = { onRepsChange(index, it) },
                    onStepReps = { onStepReps(index, it) },
                    onDurationChange = { onDurationChange(index, it) },
                    onStepDuration = { onStepDuration(index, it) },
                    onToggleDone = { onToggleDone(index) },
                    onRemove = { onRemoveSet(index) },
                )
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RallyShapes.Button)
                    .clickable(role = Role.Button, onClick = onAddSet)
                    .padding(horizontal = Spacing.s),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, tint = RallyColors.SkyInk)
                Text("Add set", style = RallyType.Headline.copy(color = RallyColors.SkyInk))
            }

            // Note and pain flag
            OutlinedTextField(
                value = state.note,
                onValueChange = onNoteChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Note (for example, back felt tight)", style = RallyType.Body.copy(color = RallyColors.TextSecondaryAccessible)) },
                textStyle = RallyType.Body,
                shape = RallyShapes.Button,
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedBorderColor = RallyColors.Divider,
                    focusedBorderColor = accent.color,
                    unfocusedContainerColor = RallyColors.Background,
                    focusedContainerColor = RallyColors.Surface,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RallyShapes.Button)
                    .background(if (state.pain) WarningTint else RallyColors.Background)
                    .clickable(role = Role.Switch) { onPainChange(!state.pain) }
                    .heightIn(min = 56.dp)
                    .padding(horizontal = Spacing.m),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = RallyColors.WarningInk)
                Spacer(Modifier.size(Spacing.s))
                Column(Modifier.weight(1f)) {
                    Text("This hurt", style = RallyType.Body)
                    Text("Flags this exercise for next time", style = RallyType.Caption)
                }
                Switch(
                    checked = state.pain,
                    onCheckedChange = null,
                    colors = SwitchDefaults.colors(checkedTrackColor = RallyColors.Warning, checkedThumbColor = Color.White),
                )
            }

            // Swap suggestions
            if (swaps.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    Text("Can't do this? Try:", style = RallyType.Caption)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                        swaps.forEach { alt ->
                            Row(
                                Modifier
                                    .clip(RallyShapes.Pill)
                                    .background(RallyColors.Background)
                                    .clickable(role = Role.Button, onClickLabel = "Log ${alt.name} instead") { onSwap(alt) }
                                    .heightIn(min = 48.dp)
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Rounded.SwapHoriz, contentDescription = null, tint = RallyColors.SkyInk, modifier = Modifier.size(18.dp))
                                Text(alt.name, style = RallyType.Caption.copy(color = RallyColors.TextPrimary, fontWeight = FontWeight.Medium))
                            }
                        }
                    }
                }
            }

        }

        // Pinned footer
        HorizontalDivider(thickness = 0.5.dp, color = RallyColors.Divider)
        Column(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.screen, vertical = Spacing.m),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            state.error?.let { Text(it, style = RallyType.Caption.copy(color = RallyColors.CoralInk)) }
            PrimaryButton(
                text = if (state.editingExisting && !state.wasSkipped) "Save changes" else "Save",
                onClick = onSave,
                accent = accent,
                enabled = !state.saving,
            )
        }
    }
}

@Composable
private fun SafetyRow(text: String) {
    Row(
        Modifier.fillMaxWidth().clip(RallyShapes.Button).background(WarningTint).padding(Spacing.m),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.WarningAmber, contentDescription = "Safety note", tint = RallyColors.WarningInk, modifier = Modifier.size(20.dp))
        Text(text, style = RallyType.Caption.copy(color = RallyColors.TextPrimary))
    }
}

@Composable
private fun SetRowView(
    index: Int,
    row: SetRow,
    type: ExerciseType,
    unitLabel: String,
    accent: Accent,
    canRemove: Boolean,
    onWeightChange: (String) -> Unit,
    onStepWeight: (Int) -> Unit,
    onRepsChange: (String) -> Unit,
    onStepReps: (Int) -> Unit,
    onDurationChange: (String) -> Unit,
    onStepDuration: (Int) -> Unit,
    onToggleDone: () -> Unit,
    onRemove: () -> Unit,
) {
    val setLabel = "Set ${index + 1}"
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RallyShapes.Card)
            .border(0.5.dp, RallyColors.Divider, RallyShapes.Card)
            .padding(start = Spacing.m, end = Spacing.m, bottom = Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(setLabel, style = RallyType.Headline, modifier = Modifier.weight(1f))
            if (canRemove) {
                IconButton(onClick = onRemove) {
                    Icon(Icons.Rounded.Close, contentDescription = "Remove $setLabel", tint = RallyColors.TextSecondary)
                }
            }
            DoneCircle(done = row.done, accent = accent, label = setLabel, onClick = onToggleDone)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            if (type == ExerciseType.WEIGHT) {
                StepperField(
                    label = "Weight ($unitLabel)",
                    value = row.weight,
                    onValueChange = onWeightChange,
                    onStep = onStepWeight,
                    keyboardType = KeyboardType.Decimal,
                    a11yName = "$setLabel weight",
                    modifier = Modifier.weight(1f),
                )
            }
            when (type) {
                ExerciseType.WEIGHT, ExerciseType.BODYWEIGHT -> StepperField(
                    label = "Reps",
                    value = row.reps,
                    onValueChange = onRepsChange,
                    onStep = onStepReps,
                    keyboardType = KeyboardType.Number,
                    a11yName = "$setLabel reps",
                    modifier = Modifier.weight(1f),
                )
                ExerciseType.TIMED -> StepperField(
                    label = "Seconds",
                    value = row.duration,
                    onValueChange = onDurationChange,
                    onStep = onStepDuration,
                    keyboardType = KeyboardType.Number,
                    a11yName = "$setLabel seconds",
                    modifier = Modifier.weight(1f),
                )
                ExerciseType.CARDIO -> StepperField(
                    label = "Minutes",
                    value = row.duration,
                    onValueChange = onDurationChange,
                    onStep = onStepDuration,
                    keyboardType = KeyboardType.Decimal,
                    a11yName = "$setLabel minutes",
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun DoneCircle(done: Boolean, accent: Accent, label: String, onClick: () -> Unit) {
    val reduceMotion = LocalReduceMotion.current
    val fill by animateColorAsState(
        if (done) accent.color else Color.Transparent,
        animationSpec = if (reduceMotion) snap() else spring(stiffness = Spring.StiffnessMedium),
        label = "done",
    )
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Checkbox, onClick = onClick)
            .semantics {
                contentDescription = "$label done"
                stateDescription = if (done) "Done" else "Not done"
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(fill)
                .border(2.dp, if (done) accent.color else RallyColors.Divider, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (done) Icon(Icons.Rounded.Check, contentDescription = null, tint = accent.onColor, modifier = Modifier.size(18.dp))
        }
    }
}

/** A number field with − and + buttons either side, in a soft grey capsule. */
@Composable
fun StepperField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    onStep: (Int) -> Unit,
    keyboardType: KeyboardType,
    a11yName: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(label, style = RallyType.Caption)
        Row(
            Modifier.fillMaxWidth().clip(RallyShapes.Button).background(RallyColors.Background),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { onStep(-1) }) {
                Icon(Icons.Rounded.Remove, contentDescription = "Decrease $a11yName", tint = RallyColors.TextPrimary)
            }
            val fieldState = rememberTextFieldState(value)
            val latestValue by rememberUpdatedState(value)
            val latestOnChange by rememberUpdatedState(onValueChange)
            // Keep the field in sync with the view model (steppers, Set 1 copy, sanitising)...
            LaunchedEffect(value) {
                if (fieldState.text.toString() != value) fieldState.setTextAndPlaceCursorAtEnd(value)
            }
            // ...and report typing back to it.
            LaunchedEffect(fieldState) {
                snapshotFlow { fieldState.text.toString() }.collect { if (it != latestValue) latestOnChange(it) }
            }
            BasicTextField(
                state = fieldState,
                lineLimits = TextFieldLineLimits.SingleLine,
                textStyle = RallyType.Headline.copy(textAlign = TextAlign.Center, color = RallyColors.TextPrimary),
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Next),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .padding(vertical = 12.dp)
                    .semantics { contentDescription = a11yName },
                decorator = { inner ->
                    Box(contentAlignment = Alignment.Center) {
                        if (fieldState.text.isEmpty()) Text("–", style = RallyType.Headline.copy(color = RallyColors.TextSecondary))
                        inner()
                    }
                },
            )
            IconButton(onClick = { onStep(1) }) {
                Icon(Icons.Rounded.Add, contentDescription = "Increase $a11yName", tint = RallyColors.TextPrimary)
            }
        }
    }
}

/** Thumbnail and muscles; tap to see the full photo and body map. */
@Composable
private fun VisualStrip(exerciseId: String, name: String, visual: ExerciseVisual, accent: Accent, startExpanded: Boolean) {
    var expanded by rememberSaveable(exerciseId) { mutableStateOf(startExpanded) }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RallyShapes.Card)
            .background(RallyColors.Background)
            .clickable(role = Role.Button, onClickLabel = if (expanded) "Hide demonstration" else "Show demonstration") { expanded = !expanded }
            .padding(Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            if (!expanded) ExerciseThumbnail(exerciseId, accent, size = 44.dp)
            Column(Modifier.weight(1f)) {
                Text(if (expanded) "How it looks" else "Works", style = RallyType.Caption)
                Text(visual.muscleSummary(), style = RallyType.Body.copy(fontWeight = FontWeight.Medium))
            }
            Icon(
                if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = RallyColors.TextSecondary,
            )
        }
        if (expanded) ExerciseVisualPanel(name, visual, accent)
    }
}
