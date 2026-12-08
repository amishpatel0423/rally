package com.rally.tracker.ui.health

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.rally.tracker.data.prefs.BpReminderSettings
import com.rally.tracker.domain.dayBit
import com.rally.tracker.domain.displayTime
import com.rally.tracker.domain.formatTime
import com.rally.tracker.domain.parseTime
import com.rally.tracker.domain.shortDayName
import com.rally.tracker.notifications.HabitReminderScheduler
import com.rally.tracker.notifications.Notifications
import com.rally.tracker.ui.components.GroupRow
import com.rally.tracker.ui.components.LinkButton
import com.rally.tracker.ui.components.RallySwitch
import com.rally.tracker.ui.components.RowDivider
import com.rally.tracker.ui.theme.RallyColors
import com.rally.tracker.ui.theme.RallyType
import com.rally.tracker.ui.theme.Spacing
import java.time.DayOfWeek
import java.time.LocalTime

private const val WEEKDAYS = 0b0011111

/**
 * Edits blood pressure reminders: on or off, up to four times a day, and which days.
 * [onSave] gets the new settings; [requestNotifications] asks for notification access when turning them on.
 */
@Composable
fun BpReminderDialog(
    current: BpReminderSettings,
    onSave: (BpReminderSettings) -> Unit,
    onDismiss: () -> Unit,
    requestNotifications: () -> Unit = {},
) {
    val context = LocalContext.current
    // Opening this means setting reminders up; the switch turns them off.
    var enabled by rememberSaveable { mutableStateOf(true) }
    var times by rememberSaveable { mutableStateOf(current.times) }
    var days by rememberSaveable { mutableStateOf(current.days) }
    // Index of the time being edited, or -1 for a new one; null when no time dialog is open.
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }
    // Re-checked on resume, for when the user comes back from the system settings.
    var canPost by remember { mutableStateOf(Notifications.canPost(context)) }
    var exact by remember { mutableStateOf(HabitReminderScheduler.canExact(context)) }
    LifecycleResumeEffect(Unit) {
        canPost = Notifications.canPost(context)
        exact = HabitReminderScheduler.canExact(context)
        onPauseOrDispose {}
    }
    val canSave = !enabled || (times.isNotEmpty() && days and BpReminderSettings.EVERY_DAY != 0)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RallyColors.Surface,
        title = { Text("Blood pressure reminders", style = RallyType.Title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                Text(
                    "Checking at the same times each day, usually morning and evening, gives the most useful picture.",
                    style = RallyType.Caption,
                )
                GroupRow(title = "Remind me", onClick = { enabled = !enabled }) { RallySwitch(enabled) }
                if (enabled) {
                    Column {
                        times.forEachIndexed { i, t ->
                            if (i > 0) RowDivider()
                            GroupRow(
                                title = displayTime(t),
                                subtitle = "Tap to change",
                                onClick = { editing = i },
                            ) {
                                if (times.size > 1) {
                                    IconButton(onClick = { times = times.filterIndexed { j, _ -> j != i } }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Remove ${displayTime(t)}", tint = RallyColors.TextSecondary)
                                    }
                                }
                            }
                        }
                        if (times.size < BpReminderSettings.MAX_TIMES) {
                            RowDivider()
                            GroupRow(
                                title = "Add another time",
                                titleColor = RallyColors.SkyInk,
                                leading = { Icon(Icons.Rounded.Add, contentDescription = null, tint = RallyColors.SkyInk) },
                                onClick = { editing = -1 },
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        DayOfWeek.entries.forEach { day ->
                            val on = days and dayBit(day) != 0
                            Box(
                                Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (on) RallyColors.Sky else RallyColors.Background)
                                    .clickable(role = Role.Checkbox) { days = days xor dayBit(day) }
                                    .semantics {
                                        selected = on
                                        contentDescription = day.name.lowercase().replaceFirstChar { it.uppercase() }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    shortDayName(day).take(1),
                                    style = RallyType.Headline.copy(color = if (on) RallyColors.Surface else RallyColors.TextPrimary),
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                        LinkButton("Every day", { days = BpReminderSettings.EVERY_DAY }, inline = true)
                        LinkButton("Weekdays", { days = WEEKDAYS }, inline = true)
                    }
                    if (days and BpReminderSettings.EVERY_DAY == 0) {
                        Text("Pick at least one day.", style = RallyType.Caption.copy(color = RallyColors.WarningInk))
                    }
                    Text("Skipped if you've logged a reading in the last 2 hours.", style = RallyType.Caption)
                    when {
                        !canPost -> Text(
                            "Notifications are off for Rally. You'll be asked to allow them when you save.",
                            style = RallyType.Caption.copy(color = RallyColors.WarningInk),
                        )
                        !exact -> LinkButton(
                            "Allow on-time reminders",
                            onClick = { HabitReminderScheduler.requestExact(context) },
                            inline = true,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = {
                    onSave(BpReminderSettings(enabled, times.distinct().sorted(), days))
                    if (enabled) requestNotifications()
                },
            ) {
                Text("Save", style = RallyType.Headline.copy(color = if (canSave) RallyColors.SkyInk else RallyColors.TextSecondary))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", style = RallyType.Headline.copy(color = RallyColors.SkyInk)) }
        },
    )

    editing?.let { index ->
        val initial = times.getOrNull(index)?.let(::parseTime)
            ?: times.lastOrNull()?.let(::parseTime)?.plusHours(4)
            ?: LocalTime.of(8, 0)
        TimeDialog(
            title = if (index >= 0) "Reminder time" else "Add a time",
            initial = initial,
            onConfirm = { time ->
                val value = formatTime(time)
                times = (if (index >= 0) times.toMutableList().also { it[index] = value } else times + value).distinct().sorted()
                editing = null
            },
            onDismiss = { editing = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(title: String, initial: LocalTime, onConfirm: (LocalTime) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RallyColors.Surface,
        title = { Text(title, style = RallyType.Title) },
        text = { Column { TimeInput(state = state) } },
        confirmButton = {
            TextButton(onClick = { onConfirm(LocalTime.of(state.hour, state.minute)) }) {
                Text("Done", style = RallyType.Headline.copy(color = RallyColors.SkyInk))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", style = RallyType.Headline.copy(color = RallyColors.SkyInk)) }
        },
    )
}
