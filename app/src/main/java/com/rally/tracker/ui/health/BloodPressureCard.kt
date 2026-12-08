package com.rally.tracker.ui.health

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Notifications
import com.rally.tracker.domain.BpReminders
import com.rally.tracker.ui.navigation.rememberNotificationPermissionRequest
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rally.tracker.domain.BloodPressure
import com.rally.tracker.domain.BpCategory
import com.rally.tracker.domain.BpReading
import com.rally.tracker.ui.common.shortDateFormat
import com.rally.tracker.ui.components.ConfirmDialog
import com.rally.tracker.ui.components.LinkButton
import com.rally.tracker.ui.components.Pill
import com.rally.tracker.ui.components.RallyCard
import com.rally.tracker.ui.components.RowDivider
import com.rally.tracker.ui.components.TrendChart
import com.rally.tracker.ui.theme.RallyColors
import com.rally.tracker.ui.theme.RallyShapes
import com.rally.tracker.ui.theme.RallyType
import com.rally.tracker.ui.theme.Spacing
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Colour for a category, from calm to alarming. */
val BpCategory.color: Color
    @Composable get() = when (this) {
        BpCategory.LOW -> RallyColors.SkyInk
        BpCategory.NORMAL -> RallyColors.MintInk
        BpCategory.ELEVATED -> RallyColors.SunshineInk
        BpCategory.STAGE_1 -> RallyColors.WarningInk
        BpCategory.STAGE_2, BpCategory.SEVERE -> RallyColors.CoralInk
    }

@Composable
fun BpCategoryPill(category: BpCategory, modifier: Modifier = Modifier) =
    Pill(category.label, modifier, background = category.color.copy(alpha = 0.15f), contentColor = category.color)

private val timeFormat = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)

/** Blood pressure on the Progress tab: latest check, what it means, trend and recent checks. */
@Composable
fun BloodPressureCard(viewModel: BloodPressureViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var adding by rememberSaveable { mutableStateOf(false) }
    var editingAge by rememberSaveable { mutableStateOf(false) }
    var showRanges by rememberSaveable { mutableStateOf(false) }
    var editingReminders by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }

    RallyCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Blood pressure", style = RallyType.Headline)
                Text("Average of up to 3 readings taken together", style = RallyType.Caption)
            }
            Icon(Icons.Rounded.MonitorHeart, contentDescription = null, tint = RallyColors.CoralInk)
        }

        val latest = state.checks.lastOrNull()
        if (latest != null) {
            Spacer(Modifier.size(Spacing.m))
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                Text("${latest.average.systolic}/${latest.average.diastolic}", style = RallyType.Title.copy(color = RallyColors.TextPrimary))
                Text("mmHg", style = RallyType.Caption, modifier = Modifier.padding(bottom = 3.dp))
                latest.average.pulse?.let { Text("· $it bpm", style = RallyType.Caption, modifier = Modifier.padding(bottom = 3.dp)) }
            }
            if (state.guidance.categoriesApply) {
                Spacer(Modifier.size(Spacing.xs))
                BpCategoryPill(latest.category)
                Spacer(Modifier.size(Spacing.xs))
                Text(latest.category.advice, style = RallyType.Body)
            }
        }

        state.guidance.note?.let { note ->
            Spacer(Modifier.size(Spacing.s))
            Text(note, style = RallyType.Caption)
        }
        Row {
            if (state.age == null) LinkButton("Add your age", onClick = { editingAge = true }, inline = true)
            if (state.age == null) Spacer(Modifier.width(Spacing.l))
            LinkButton(if (showRanges) "Hide ranges" else "What's healthy?", onClick = { showRanges = !showRanges }, inline = true)
        }
        if (showRanges) RangesTable(highlight = latest?.category.takeIf { state.guidance.categoriesApply })

        if (state.checks.isNotEmpty()) {
            Spacer(Modifier.size(Spacing.m))
            if (state.checks.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                Text("● Systolic", style = RallyType.Caption.copy(color = RallyColors.CoralInk))
                Text("● Diastolic", style = RallyType.Caption.copy(color = RallyColors.SkyInk))
            }
            TrendChart(
                points = state.systolic,
                color = RallyColors.Coral,
                unitLabel = "mmHg",
                secondary = state.diastolic,
                secondaryColor = RallyColors.Sky,
            )
        }

        Spacer(Modifier.size(Spacing.s))
        Row(verticalAlignment = Alignment.CenterVertically) {
            LinkButton("Take a reading", onClick = { adding = true }, inline = true)
            Spacer(Modifier.weight(1f))
            LinkButton(
                if (state.reminder.enabled) "Reminders" else "Set reminders",
                onClick = { editingReminders = true },
                inline = true,
            )
        }
        if (state.reminder.enabled) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Icon(Icons.Rounded.Notifications, contentDescription = null, tint = RallyColors.TextSecondary, modifier = Modifier.size(14.dp))
                Text(BpReminders.summary(state.reminder), style = RallyType.Caption)
            }
            Spacer(Modifier.size(Spacing.s))
        }

        state.checks.takeLast(5).reversed().forEach { check ->
            RowDivider(startIndent = 0.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                        Text(
                            "${check.average.systolic}/${check.average.diastolic}" + (check.average.pulse?.let { " · $it bpm" } ?: ""),
                            style = RallyType.Body.copy(fontWeight = FontWeight.SemiBold),
                        )
                        if (state.guidance.categoriesApply) BpCategoryPill(check.category)
                    }
                    val taken = Instant.ofEpochMilli(check.takenAt).atZone(ZoneId.systemDefault())
                    val detail = buildList {
                        add("${taken.format(shortDateFormat)}, ${taken.format(timeFormat)}")
                        if (check.readings.size > 1) add(check.readings.joinToString("  ") { "${it.systolic}/${it.diastolic}" })
                        if (check.note.isNotBlank()) add(check.note)
                    }
                    Text(detail.joinToString(" · "), style = RallyType.Caption)
                }
                IconButton(onClick = { deleting = check.id }) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Delete reading from ${check.date}", tint = RallyColors.TextSecondary)
                }
            }
        }

        Spacer(Modifier.size(Spacing.s))
        Text("A guide, not medical advice. Talk to a doctor about your readings.", style = RallyType.Caption)
    }

    if (adding) {
        AddBloodPressureDialog(
            showCategory = state.guidance.categoriesApply,
            onSave = { readings, note ->
                adding = false
                viewModel.add(readings, note)
            },
            onDismiss = { adding = false },
        )
    }
    val requestNotifications = rememberNotificationPermissionRequest()
    if (editingReminders) {
        BpReminderDialog(
            current = state.reminder,
            onSave = {
                editingReminders = false
                viewModel.setReminder(it)
            },
            onDismiss = { editingReminders = false },
            requestNotifications = requestNotifications,
        )
    }
    if (editingAge) {
        AgeDialog(
            current = state.age,
            onSave = { age ->
                editingAge = false
                viewModel.setAge(age)
            },
            onDismiss = { editingAge = false },
        )
    }
    deleting?.let { id ->
        ConfirmDialog(
            title = "Delete this reading?",
            message = "All the readings in this check are removed.",
            confirmLabel = "Delete",
            onConfirm = {
                deleting = null
                viewModel.delete(id)
            },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun RangesTable(highlight: BpCategory?) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = Spacing.s),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        BpCategory.entries.forEach { category ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                BpCategoryPill(category, Modifier.width(112.dp))
                Spacer(Modifier.width(Spacing.s))
                Text(
                    category.range,
                    style = RallyType.Body.copy(fontWeight = if (category == highlight) FontWeight.Bold else FontWeight.Normal),
                    modifier = Modifier.weight(1f),
                )
                if (category == highlight) Text("You", style = RallyType.Caption.copy(color = category.color, fontWeight = FontWeight.SemiBold))
            }
        }
        Text("Top number is systolic, bottom is diastolic, in mmHg. The higher category of the two counts.", style = RallyType.Caption)
    }
}

private fun String.toIntField(): Int? = trim().toIntOrNull()

/** Three readings, a minute apart. Reading 1 is required; empty rows are left out. */
@Composable
fun AddBloodPressureDialog(showCategory: Boolean, onSave: (List<BpReading>, String) -> Unit, onDismiss: () -> Unit) {
    val sys = List(3) { i -> rememberSaveable(key = "sys$i") { mutableStateOf("") } }
    val dia = List(3) { i -> rememberSaveable(key = "dia$i") { mutableStateOf("") } }
    val pulse = List(3) { i -> rememberSaveable(key = "pulse$i") { mutableStateOf("") } }
    var note by rememberSaveable { mutableStateOf("") }

    // Each row is empty (skipped), complete and valid, or invalid.
    val rows = (0 until 3).map { i ->
        val s = sys[i].value
        val d = dia[i].value
        val p = pulse[i].value
        when {
            s.isBlank() && d.isBlank() && p.isBlank() -> RowState.Empty
            s.isBlank() || d.isBlank() -> RowState.Incomplete
            else -> {
                val reading = s.toIntField()?.let { sv -> d.toIntField()?.let { dv -> BpReading(sv, dv, p.toIntField()) } }
                if (reading != null && (p.isBlank() || reading.pulse != null) && BloodPressure.isValid(reading)) RowState.Valid(reading) else RowState.Invalid
            }
        }
    }
    val readings = rows.filterIsInstance<RowState.Valid>().map { it.reading }
    val canSave = readings.isNotEmpty() && rows.none { it == RowState.Invalid || it == RowState.Incomplete }

    AlertDialog(
        onDismissRequest = onDismiss,
        // Three readings take a few minutes: a stray tap outside shouldn't throw them away.
        properties = DialogProperties(dismissOnClickOutside = false),
        containerColor = RallyColors.Surface,
        icon = { Icon(Icons.Rounded.MonitorHeart, contentDescription = null, tint = RallyColors.CoralInk) },
        title = { Text("Blood pressure", style = RallyType.Title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                Text(
                    "Sit quietly for 5 minutes, arm resting at heart height. Take 3 readings about a minute apart.",
                    style = RallyType.Caption,
                )
                (0 until 3).forEach { i ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        Text("${i + 1}", style = RallyType.Headline, modifier = Modifier.width(16.dp))
                        NumberField(sys[i].value, { sys[i].value = it }, "Sys", Modifier.weight(1f), rows[i] == RowState.Invalid)
                        Text("/", style = RallyType.Headline)
                        NumberField(dia[i].value, { dia[i].value = it }, "Dia", Modifier.weight(1f), rows[i] == RowState.Invalid)
                        NumberField(pulse[i].value, { pulse[i].value = it }, "Pulse", Modifier.weight(1f), rows[i] == RowState.Invalid)
                    }
                }
                val bad = rows.indexOfFirst { it == RowState.Invalid }
                if (bad >= 0) {
                    Text("Reading ${bad + 1} looks off. Sys is the top, bigger number; Dia the bottom one.", style = RallyType.Caption.copy(color = RallyColors.WarningInk))
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(80) },
                    label = { Text("Note, optional") },
                    placeholder = { Text("Left arm, after coffee…") },
                    singleLine = true,
                    shape = RallyShapes.Button,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (canSave) {
                    val avg = BloodPressure.average(readings)
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        Text(
                            "Average ${avg.systolic}/${avg.diastolic}" + (avg.pulse?.let { " · $it bpm" } ?: ""),
                            style = RallyType.Headline,
                        )
                        if (showCategory) BpCategoryPill(BloodPressure.categorize(avg))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(readings, note) }, enabled = canSave) {
                Text("Save", style = RallyType.Headline.copy(color = if (canSave) RallyColors.SkyInk else RallyColors.TextSecondary))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", style = RallyType.Headline.copy(color = RallyColors.SkyInk)) }
        },
    )
}

private sealed interface RowState {
    data object Empty : RowState
    data object Incomplete : RowState
    data object Invalid : RowState
    data class Valid(val reading: BpReading) : RowState
}

@Composable
private fun NumberField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier, isError: Boolean) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(v.filter(Char::isDigit).take(3)) },
        label = { Text(label, maxLines = 1) },
        singleLine = true,
        isError = isError,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
        shape = RallyShapes.Button,
        modifier = modifier,
    )
}

/** Asks for the user's age in years. Clearing the field removes it. */
@Composable
fun AgeDialog(current: Int?, onSave: (Int?) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(current?.toString().orEmpty()) }
    val age = text.toIntOrNull()
    val valid = text.isBlank() || (age != null && age in 2..120)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RallyColors.Surface,
        title = { Text("Your age", style = RallyType.Title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                Text("Used to show which blood pressure ranges apply to you.", style = RallyType.Caption)
                OutlinedTextField(
                    value = text,
                    onValueChange = { v -> text = v.filter(Char::isDigit).take(3) },
                    label = { Text("Age in years") },
                    singleLine = true,
                    isError = !valid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RallyShapes.Button,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(age) }, enabled = valid) {
                Text("Save", style = RallyType.Headline.copy(color = if (valid) RallyColors.SkyInk else RallyColors.TextSecondary))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", style = RallyType.Headline.copy(color = RallyColors.SkyInk)) }
        },
    )
}
