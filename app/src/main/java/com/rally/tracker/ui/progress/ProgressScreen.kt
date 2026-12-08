package com.rally.tracker.ui.progress

import com.rally.tracker.ui.components.GroupRow
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.rally.tracker.ui.health.AddBloodPressureDialog
import com.rally.tracker.ui.health.BloodPressureViewModel
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rally.tracker.data.db.ExerciseType
import com.rally.tracker.domain.WeightUnit
import com.rally.tracker.domain.estimatedOneRepMax
import com.rally.tracker.domain.formatNumber
import com.rally.tracker.domain.formatWeight
import com.rally.tracker.ui.common.shortDateFormat
import com.rally.tracker.ui.components.EmptyState
import com.rally.tracker.ui.exercise.ExerciseThumbnail
import com.rally.tracker.ui.components.ExercisePickerSheet
import com.rally.tracker.ui.components.IconBadge
import com.rally.tracker.ui.components.LargeTitleScaffold
import com.rally.tracker.ui.components.LinkButton
import com.rally.tracker.ui.components.ProfileAvatar
import com.rally.tracker.ui.components.RallyCard
import com.rally.tracker.ui.components.RowDivider
import com.rally.tracker.ui.components.SectionHeader
import com.rally.tracker.ui.components.TrendChart
import com.rally.tracker.ui.theme.Accent
import com.rally.tracker.ui.theme.RallyColors
import com.rally.tracker.ui.theme.RallyShapes
import com.rally.tracker.ui.theme.RallyType
import com.rally.tracker.ui.theme.Spacing
import java.time.LocalDate

@Composable
fun ProgressScreen(
    onOpenSettings: () -> Unit,
    profilePhoto: String?,
    profileName: String?,
    onOpenCoach: () -> Unit = {},
    openBpEntry: Boolean = false,
    onBpEntryOpened: () -> Unit = {},
    viewModel: ProgressViewModel = hiltViewModel(),
    bpViewModel: BloodPressureViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val bpState by bpViewModel.state.collectAsStateWithLifecycle()
    // Opened from a blood pressure reminder. Hosted here, not in the card, so it shows even when the card is scrolled off.
    var bpEntry by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(openBpEntry) {
        if (openBpEntry) {
            bpEntry = true
            onBpEntryOpened()
        }
    }
    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    var addingMetric by rememberSaveable { mutableStateOf(false) }

    LargeTitleScaffold(
        title = "Progress",
        actions = { ProfileAvatar(profilePhoto, profileName, onClick = onOpenSettings) },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, top = padding.calculateTopPadding(), bottom = Spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(Spacing.cardGap),
        ) {
            item(key = "weekly") { WeeklyCard(state) }
            item(key = "coach") {
                RallyCard(contentPadding = PaddingValues(0.dp), onClick = onOpenCoach, onClickLabel = "Ask Claude") {
                    GroupRow(
                        title = "Ask Claude about my progress",
                        subtitle = "Get a review of your last 8 weeks and what to change",
                        leading = { IconBadge(Icons.Rounded.AutoAwesome, Accent.Grape) },
                    )
                }
            }
            item(key = "exercise-header") { SectionHeader("Exercise", Modifier.padding(start = 0.dp)) }
            item(key = "picker") {
                ExercisePill(
                    exerciseId = state.selected?.exercise?.id,
                    name = state.selected?.exercise?.name ?: "Choose an exercise",
                    onClick = { pickerOpen = true },
                )
            }
            val selected = state.selected
            if (!state.loading && selected == null) {
                item(key = "empty") { EmptyState("No workouts yet", "Your first one is waiting. Log a set and your charts appear here.") }
            }
            if (selected != null) {
                val type = selected.exercise.type
                val (primaryTitle, primaryUnit) = when (type) {
                    ExerciseType.WEIGHT -> "Top set" to state.unit.label
                    ExerciseType.BODYWEIGHT -> "Best set" to "reps"
                    ExerciseType.TIMED -> "Longest hold" to "sec"
                    ExerciseType.CARDIO -> "Duration" to "min"
                }
                item(key = "primary") { ChartCard(primaryTitle, primaryUnit, selected.primary, Accent.Sky) }
                if (type == ExerciseType.WEIGHT) {
                    item(key = "e1rm") { ChartCard("Estimated 1RM", state.unit.label, selected.oneRepMax, Accent.Grape, caption = "Epley: weight × (1 + reps ÷ 30)") }
                    item(key = "prs") { PrCard(selected, state.unit) }
                }
            }

            item(key = "body-header") { SectionHeader("Body", Modifier.padding(start = 0.dp)) }
            item(key = "body") {
                BodyCard(state, onAdd = { addingMetric = true }, onDelete = viewModel::deleteBodyMetric)
            }
            item(key = "bp") { com.rally.tracker.ui.health.BloodPressureCard() }
        }
    }

    if (pickerOpen) {
        ExercisePickerSheet(
            title = "Choose exercise",
            exercises = state.exercises,
            onPick = {
                pickerOpen = false
                viewModel.select(it.id)
            },
            onDismiss = { pickerOpen = false },
        )
    }
    if (addingMetric) {
        AddBodyMetricDialog(
            unit = state.unit,
            onSave = { weight, waist ->
                addingMetric = false
                viewModel.addBodyMetric(weight, waist)
            },
            onDismiss = { addingMetric = false },
        )
    }
    if (bpEntry) {
        AddBloodPressureDialog(
            showCategory = bpState.guidance.categoriesApply,
            onSave = { readings, note ->
                bpEntry = false
                bpViewModel.add(readings, note)
            },
            onDismiss = { bpEntry = false },
        )
    }
}

@Composable
private fun WeeklyCard(state: ProgressUiState) {
    val week = state.weekly
    RallyCard {
        Text("This week", style = RallyType.Headline)
        Spacer(Modifier.size(Spacing.m))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            StatTile("Sessions", "${week.sessions}/${week.plannedSessions}", Accent.Coral, Modifier.weight(1f))
            StatTile("Sets", "${week.totalSets}", Accent.Sky, Modifier.weight(1f))
            StatTile("Streak", "${week.streakWeeks} wk", Accent.Mint, Modifier.weight(1f))
        }
        Spacer(Modifier.size(Spacing.s))
        Text("Streak counts weeks in a row with at least one workout.", style = RallyType.Caption)
    }
}

@Composable
private fun StatTile(label: String, value: String, accent: Accent, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RallyShapes.Button)
            .background(accent.tint)
            .padding(Spacing.m)
            .semantics(mergeDescendants = true) {},
    ) {
        Text(value, style = RallyType.Title.copy(color = accent.ink, fontSize = 24.sp))
        Text(label, style = RallyType.Caption.copy(color = RallyColors.TextPrimary))
    }
}

@Composable
private fun ExercisePill(exerciseId: String?, name: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RallyShapes.Card)
            .background(RallyColors.Surface)
            .clickable(role = Role.Button, onClickLabel = "Choose exercise", onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = Spacing.l),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        if (exerciseId != null) ExerciseThumbnail(exerciseId, Accent.Sky, size = 40.dp) else IconBadge(Icons.Rounded.FitnessCenter, Accent.Sky)
        Text(name, style = RallyType.Headline, modifier = Modifier.weight(1f))
        Icon(Icons.Rounded.ExpandMore, contentDescription = null, tint = RallyColors.SkyInk)
    }
}

@Composable
private fun ChartCard(title: String, unitLabel: String, points: List<com.rally.tracker.domain.ChartPoint>, accent: Accent, caption: String? = null) {
    RallyCard {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(title, style = RallyType.Headline)
                caption?.let { Text(it, style = RallyType.Caption) }
            }
            points.lastOrNull()?.let { latest ->
                Text("${formatNumber(latest.value)} $unitLabel", style = RallyType.Title.copy(color = accent.ink))
            }
        }
        Spacer(Modifier.size(Spacing.m))
        TrendChart(points, accent.color, unitLabel)
    }
}

@Composable
private fun PrCard(progress: ExerciseProgress, unit: WeightUnit) {
    RallyCard(contentPadding = PaddingValues(vertical = Spacing.s)) {
        Row(Modifier.padding(horizontal = Spacing.l, vertical = Spacing.s), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = RallyColors.GrapeInk)
            Spacer(Modifier.size(Spacing.s))
            Text("Personal records", style = RallyType.Headline)
        }
        val heaviest = progress.heaviest
        val best = progress.bestOneRepMax
        if (heaviest == null || best == null) {
            Text("No records yet.", style = RallyType.Caption, modifier = Modifier.padding(horizontal = Spacing.l, vertical = Spacing.s))
            return@RallyCard
        }
        RecordRow("Heaviest", "${formatWeight(heaviest.weightLb, unit)} ${unit.label} × ${heaviest.reps}", heaviest.date)
        RowDivider()
        RecordRow(
            "Best estimated 1RM",
            "${formatWeight(estimatedOneRepMax(best.weightLb, best.reps), unit)} ${unit.label}",
            best.date,
            detail = "${formatWeight(best.weightLb, unit)} × ${best.reps}",
        )
        RowDivider()
        Text(
            "Most reps at each weight",
            style = RallyType.Caption.copy(fontWeight = FontWeight.SemiBold),
            modifier = Modifier.padding(start = Spacing.l, end = Spacing.l, top = Spacing.m, bottom = Spacing.xs),
        )
        progress.repsAtWeight.take(8).forEach { r ->
            Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.l, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${formatWeight(r.weightLb, unit)} ${unit.label}", style = RallyType.Body, modifier = Modifier.weight(1f))
                Text("${r.reps} reps", style = RallyType.Body.copy(fontWeight = FontWeight.SemiBold))
                Spacer(Modifier.size(Spacing.m))
                Text(r.date.format(shortDateFormat), style = RallyType.Caption)
            }
        }
    }
}

@Composable
private fun RecordRow(label: String, value: String, date: LocalDate, detail: String? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.l, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = RallyType.Body)
            Text(listOfNotNull(detail, date.format(shortDateFormat)).joinToString(" · "), style = RallyType.Caption)
        }
        Text(value, style = RallyType.Headline.copy(color = RallyColors.GrapeInk))
    }
}

@Composable
private fun BodyCard(state: ProgressUiState, onAdd: () -> Unit, onDelete: (String) -> Unit) {
    RallyCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Body weight", style = RallyType.Headline)
                Text("Optional. Add an entry whenever you weigh in.", style = RallyType.Caption)
            }
            state.bodyWeight.lastOrNull()?.let {
                Text("${formatNumber(it.value)} ${state.unit.label}", style = RallyType.Title.copy(color = Accent.Mint.ink))
            }
        }
        Spacer(Modifier.size(Spacing.m))
        TrendChart(state.bodyWeight, Accent.Mint.color, state.unit.label)
        if (state.waist.isNotEmpty()) {
            Spacer(Modifier.size(Spacing.l))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Waist", style = RallyType.Headline, modifier = Modifier.weight(1f))
                Text("${formatNumber(state.waist.last().value)} in", style = RallyType.Title.copy(color = Accent.Sunshine.ink))
            }
            Spacer(Modifier.size(Spacing.m))
            TrendChart(state.waist, Accent.Sunshine.color, "in")
        }
        Spacer(Modifier.size(Spacing.s))
        LinkButton("Add entry", onClick = onAdd, inline = true)
        state.bodyMetrics.takeLast(5).reversed().forEach { m ->
            RowDivider(startIndent = 0.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                val parts = listOfNotNull(
                    m.weightLb?.let { "${formatWeight(it, state.unit)} ${state.unit.label}" },
                    m.waistIn?.let { "waist ${formatNumber(it)} in" },
                )
                Column(Modifier.weight(1f)) {
                    Text(parts.joinToString(" · "), style = RallyType.Body)
                    Text(LocalDate.parse(m.date).format(shortDateFormat), style = RallyType.Caption)
                }
                IconButton(onClick = { onDelete(m.id) }) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Delete entry from ${m.date}", tint = RallyColors.TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun AddBodyMetricDialog(unit: WeightUnit, onSave: (Double?, Double?) -> Unit, onDismiss: () -> Unit) {
    var weight by rememberSaveable { mutableStateOf("") }
    var waist by rememberSaveable { mutableStateOf("") }
    val weightValue = weight.replace(',', '.').toDoubleOrNull()
    val waistValue = waist.replace(',', '.').toDoubleOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RallyColors.Surface,
        icon = { Icon(Icons.Rounded.Add, contentDescription = null, tint = Accent.Mint.ink) },
        title = { Text("Add body entry", style = RallyType.Title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                OutlinedTextField(
                    value = weight,
                    onValueChange = { weight = it.take(6) },
                    label = { Text("Weight (${unit.label})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RallyShapes.Button,
                )
                OutlinedTextField(
                    value = waist,
                    onValueChange = { waist = it.take(5) },
                    label = { Text("Waist (in), optional") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RallyShapes.Button,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(weightValue, waistValue) }, enabled = weightValue != null || waistValue != null) {
                Text("Save", style = RallyType.Headline.copy(color = RallyColors.SkyInk))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", style = RallyType.Headline.copy(color = RallyColors.SkyInk)) }
        },
    )
}
