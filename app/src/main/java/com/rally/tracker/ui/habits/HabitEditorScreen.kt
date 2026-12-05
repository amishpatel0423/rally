package com.rally.tracker.ui.habits

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rally.tracker.data.db.HabitEntity
import com.rally.tracker.data.db.HabitReminderMode
import com.rally.tracker.domain.ALL_DAYS
import com.rally.tracker.domain.dayBit
import com.rally.tracker.domain.displayTime
import com.rally.tracker.domain.formatTime
import com.rally.tracker.domain.intervalLabel
import com.rally.tracker.domain.parseTime
import com.rally.tracker.domain.reminderSummary
import com.rally.tracker.domain.shortDayName
import com.rally.tracker.ui.components.ConfirmDialog
import com.rally.tracker.ui.components.GroupRow
import com.rally.tracker.ui.components.LargeTitleScaffold
import com.rally.tracker.ui.components.LinkButton
import com.rally.tracker.ui.components.RallyCard
import com.rally.tracker.ui.components.RowDivider
import com.rally.tracker.ui.components.SectionHeader
import com.rally.tracker.ui.components.Segmented
import com.rally.tracker.ui.theme.Accent
import com.rally.tracker.ui.theme.RallyColors
import com.rally.tracker.ui.theme.RallyShapes
import com.rally.tracker.ui.theme.RallyType
import com.rally.tracker.ui.theme.Spacing
import java.time.DayOfWeek
import java.time.LocalTime

private val emojiChoices = listOf(
    "🧘", "📚", "💧", "🚶", "📝", "🤸", "😴", "🥗", "🙏", "🎸", "💊", "🌞", "🧠", "🦷", "🏃", "✨",
)

/** Reminder spacing choices for "Repeat", in minutes. */
private val intervalChoices = listOf(30, 60, 90, 120, 180, 240, 360)

private const val MAX_TIMES = 8

/** Which time a dialog is editing: an index into the reminder times, or the repeat window's ends. */
private sealed interface TimeTarget {
    data class At(val index: Int) : TimeTarget
    data object NewTime : TimeTarget
    data object WindowStart : TimeTarget
    data object WindowEnd : TimeTarget
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HabitEditorScreen(onBack: () -> Unit, viewModel: HabitEditorViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val habit = state.habit
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var editingTime by rememberSaveable { mutableStateOf<String?>(null) }
    val canSave = habit != null && habit.name.isNotBlank() && habit.days and ALL_DAYS != 0

    LargeTitleScaffold(
        title = if (state.isNew) "New habit" else "Edit habit",
        onBack = onBack,
        actions = {
            TextButton(onClick = { viewModel.save(onBack) }, enabled = canSave) {
                Text("Save", style = RallyType.Headline.copy(color = if (canSave) RallyColors.SkyInk else RallyColors.TextSecondaryAccessible))
            }
        },
    ) { padding ->
        if (habit == null) return@LargeTitleScaffold
        val accent = Accent.fromToken(habit.colorToken)
        LazyColumn(
            contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, top = padding.calculateTopPadding(), bottom = Spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(Spacing.cardGap),
        ) {
            // Name and icon.
            item {
                RallyCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                        Box(Modifier.size(56.dp).clip(CircleShape).background(accent.tint), contentAlignment = Alignment.Center) {
                            Text(habit.emoji, fontSize = 28.sp)
                        }
                        OutlinedTextField(
                            value = habit.name,
                            onValueChange = { v -> viewModel.update { it.copy(name = v.take(40)) } },
                            label = { Text("Habit") },
                            placeholder = { Text("e.g. Meditate") },
                            singleLine = true,
                            shape = RallyShapes.Button,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Spacing.m)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        emojiChoices.forEach { e ->
                            val selected = e == habit.emoji
                            Box(
                                Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) accent.tint else RallyColors.Background)
                                    .clickable(role = Role.RadioButton) { viewModel.update { it.copy(emoji = e) } }
                                    .semantics { this.selected = selected },
                                contentAlignment = Alignment.Center,
                            ) { Text(e, fontSize = 22.sp) }
                        }
                    }
                    Spacer(Spacing.m)
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                        Accent.entries.forEach { a ->
                            val selected = a.token == habit.colorToken
                            Box(
                                Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(a.color)
                                    .then(if (selected) Modifier.border(3.dp, RallyColors.TextPrimary, CircleShape) else Modifier)
                                    .clickable(role = Role.RadioButton) { viewModel.update { it.copy(colorToken = a.token) } }
                                    .semantics {
                                        this.selected = selected
                                        contentDescription = "${a.token} colour"
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = a.onColor, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // Days and daily goal.
            item { SectionHeader("Which days", Modifier.padding(start = 0.dp)) }
            item {
                RallyCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        DayOfWeek.entries.forEach { day ->
                            val on = habit.days and dayBit(day) != 0
                            Box(
                                Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(if (on) accent.color else RallyColors.Background)
                                    .clickable(role = Role.Checkbox) { viewModel.update { it.copy(days = it.days xor dayBit(day)) } }
                                    .semantics {
                                        selected = on
                                        contentDescription = day.name.lowercase().replaceFirstChar { it.uppercase() }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    shortDayName(day).take(1),
                                    style = RallyType.Headline.copy(color = if (on) accent.onColor else RallyColors.TextPrimary),
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                        LinkButton("Every day", { viewModel.update { it.copy(days = ALL_DAYS) } }, inline = true)
                        LinkButton("Weekdays", { viewModel.update { it.copy(days = (0..4).sumOf { b -> 1 shl b }) } }, inline = true)
                    }
                    if (habit.days and ALL_DAYS == 0) Text("Pick at least one day.", style = RallyType.Caption.copy(color = RallyColors.WarningInk))
                }
            }
            item {
                RallyCard(contentPadding = PaddingValues(0.dp)) {
                    GroupRow(
                        title = "Times a day",
                        subtitle = if (habit.targetPerDay == 1) "Done once and it's ticked off" else "Tick it off ${habit.targetPerDay} times, like glasses of water",
                    ) {
                        Stepper(
                            value = habit.targetPerDay.toString(),
                            label = "times a day",
                            onMinus = { viewModel.update { it.copy(targetPerDay = (it.targetPerDay - 1).coerceAtLeast(1)) } },
                            onPlus = { viewModel.update { it.copy(targetPerDay = (it.targetPerDay + 1).coerceAtMost(20)) } },
                        )
                    }
                }
            }

            // Reminders.
            item { SectionHeader("Reminders", Modifier.padding(start = 0.dp)) }
            item {
                RallyCard {
                    Segmented(
                        options = HabitReminderMode.entries,
                        selected = habit.reminderMode,
                        label = {
                            when (it) {
                                HabitReminderMode.NONE -> "Off"
                                HabitReminderMode.TIMES -> "At set times"
                                HabitReminderMode.INTERVAL -> "Repeat"
                            }
                        },
                        onSelect = { mode ->
                            viewModel.update { h ->
                                h.copy(reminderMode = mode, reminderTimes = h.reminderTimes.ifEmpty { listOf("08:00") })
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Spacing.s)
                    Text(reminderSummary(habit), style = RallyType.Caption)
                }
            }
            when (habit.reminderMode) {
                HabitReminderMode.NONE -> {}
                HabitReminderMode.TIMES -> item {
                    RallyCard(contentPadding = PaddingValues(0.dp)) {
                        habit.reminderTimes.forEachIndexed { i, t ->
                            if (i > 0) RowDivider()
                            GroupRow(
                                title = displayTime(t),
                                subtitle = if (habit.reminderTimes.size > 1) "Reminder ${i + 1}" else "Every ${if (habit.days == ALL_DAYS) "day" else "chosen day"}",
                                onClick = { editingTime = key(TimeTarget.At(i)) },
                            ) {
                                if (habit.reminderTimes.size > 1) {
                                    IconButton(onClick = { viewModel.update { h -> h.copy(reminderTimes = h.reminderTimes.filterIndexed { j, _ -> j != i }) } }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Remove ${displayTime(t)}", tint = RallyColors.TextSecondary)
                                    }
                                }
                            }
                        }
                        if (habit.reminderTimes.size < MAX_TIMES) {
                            RowDivider()
                            GroupRow(
                                title = "Add another time",
                                titleColor = RallyColors.SkyInk,
                                leading = { Icon(Icons.Rounded.Add, contentDescription = null, tint = RallyColors.SkyInk) },
                                onClick = { editingTime = key(TimeTarget.NewTime) },
                            )
                        }
                    }
                }
                HabitReminderMode.INTERVAL -> item {
                    RallyCard(contentPadding = PaddingValues(0.dp)) {
                        GroupRow(title = "How often") {
                            val i = intervalChoices.indexOf(habit.intervalMinutes).takeIf { it >= 0 } ?: intervalChoices.indexOf(120)
                            Stepper(
                                value = intervalLabel(intervalChoices[i]).removePrefix("Every ").replaceFirstChar { it.uppercase() },
                                label = "between reminders",
                                onMinus = { viewModel.update { it.copy(intervalMinutes = intervalChoices[(i - 1).coerceAtLeast(0)]) } },
                                onPlus = { viewModel.update { it.copy(intervalMinutes = intervalChoices[(i + 1).coerceAtMost(intervalChoices.lastIndex)]) } },
                            )
                        }
                        RowDivider()
                        GroupRow(title = "From", onClick = { editingTime = key(TimeTarget.WindowStart) }) {
                            Text(displayTime(habit.windowStart), style = RallyType.Headline.copy(color = RallyColors.SkyInk))
                        }
                        RowDivider()
                        GroupRow(title = "Until", onClick = { editingTime = key(TimeTarget.WindowEnd) }) {
                            Text(displayTime(habit.windowEnd), style = RallyType.Headline.copy(color = RallyColors.SkyInk))
                        }
                    }
                }
            }
            if (habit.reminderMode != HabitReminderMode.NONE && habit.targetPerDay >= 1) {
                item {
                    Text(
                        "Reminders stop for the day once the habit is done.",
                        style = RallyType.Caption,
                        modifier = Modifier.padding(horizontal = Spacing.l),
                    )
                }
            }

            if (!state.isNew) {
                item { Spacer(Spacing.s) }
                item {
                    RallyCard(contentPadding = PaddingValues(0.dp)) {
                        GroupRow(
                            title = "Delete habit",
                            titleColor = RallyColors.CoralInk,
                            leading = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = RallyColors.CoralInk) },
                            onClick = { confirmDelete = true },
                        )
                    }
                }
            }
        }

        editingTime?.let { k ->
            val target = target(k)
            val initial = when (target) {
                is TimeTarget.At -> habit.reminderTimes.getOrNull(target.index)
                TimeTarget.NewTime -> habit.reminderTimes.lastOrNull()?.let { parseTime(it)?.plusHours(4)?.let(::formatTime) } ?: "12:00"
                TimeTarget.WindowStart -> habit.windowStart
                TimeTarget.WindowEnd -> habit.windowEnd
            }?.let(::parseTime) ?: LocalTime.of(8, 0)
            TimeDialog(
                title = when (target) {
                    TimeTarget.WindowStart -> "Start reminding at"
                    TimeTarget.WindowEnd -> "Stop reminding at"
                    else -> "Reminder time"
                },
                initial = initial,
                onConfirm = { time ->
                    editingTime = null
                    val v = formatTime(time)
                    viewModel.update { h ->
                        when (target) {
                            is TimeTarget.At -> h.copy(reminderTimes = h.reminderTimes.toMutableList().also { it[target.index] = v }.distinct().sorted())
                            TimeTarget.NewTime -> h.copy(reminderTimes = (h.reminderTimes + v).distinct().sorted())
                            TimeTarget.WindowStart -> h.copy(windowStart = v)
                            TimeTarget.WindowEnd -> h.copy(windowEnd = v)
                        }
                    }
                },
                onDismiss = { editingTime = null },
            )
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "Delete ${habit?.name?.ifBlank { null } ?: "this habit"}?",
            message = "Its reminders stop and its history and streak are removed.",
            confirmLabel = "Delete",
            onConfirm = {
                confirmDelete = false
                viewModel.delete(onBack)
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

// TimeTarget as a saveable string.
private fun key(t: TimeTarget): String = when (t) {
    is TimeTarget.At -> "at:${t.index}"
    TimeTarget.NewTime -> "new"
    TimeTarget.WindowStart -> "start"
    TimeTarget.WindowEnd -> "end"
}

private fun target(k: String): TimeTarget = when {
    k.startsWith("at:") -> TimeTarget.At(k.removePrefix("at:").toInt())
    k == "start" -> TimeTarget.WindowStart
    k == "end" -> TimeTarget.WindowEnd
    else -> TimeTarget.NewTime
}

@Composable
private fun Spacer(size: androidx.compose.ui.unit.Dp) = androidx.compose.foundation.layout.Spacer(Modifier.size(size))

@Composable
private fun Stepper(value: String, label: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onMinus) { Icon(Icons.Rounded.Remove, contentDescription = "Fewer $label", tint = RallyColors.SkyInk) }
        Text(
            value,
            style = RallyType.Headline.copy(fontWeight = FontWeight.SemiBold),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
        IconButton(onClick = onPlus) { Icon(Icons.Rounded.Add, contentDescription = "More $label", tint = RallyColors.SkyInk) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(title: String, initial: LocalTime, onConfirm: (LocalTime) -> Unit, onDismiss: () -> Unit) {
    val timeState = rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RallyColors.Surface,
        title = { Text(title, style = RallyType.Title) },
        text = { Column { TimeInput(state = timeState) } },
        confirmButton = {
            TextButton(onClick = { onConfirm(LocalTime.of(timeState.hour, timeState.minute)) }) {
                Text("Save", style = RallyType.Headline.copy(color = RallyColors.SkyInk))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", style = RallyType.Headline.copy(color = RallyColors.SkyInk)) }
        },
    )
}
