package com.rally.tracker.ui.plan

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rally.tracker.data.db.ScheduleMode
import com.rally.tracker.data.db.SessionEntity
import com.rally.tracker.domain.sessionFor
import com.rally.tracker.ui.common.dayHeaderWithYearFormat
import com.rally.tracker.ui.components.Dot
import com.rally.tracker.ui.components.GroupRow
import com.rally.tracker.ui.components.LargeTitleScaffold
import com.rally.tracker.ui.components.RallyCard
import com.rally.tracker.ui.components.RowDivider
import com.rally.tracker.ui.components.SectionHeader
import com.rally.tracker.ui.components.Segmented
import com.rally.tracker.ui.theme.Accent
import com.rally.tracker.ui.theme.RallyColors
import com.rally.tracker.ui.theme.RallyType
import com.rally.tracker.ui.theme.Spacing
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.TextStyle

@Composable
fun ScheduleScreen(onBack: () -> Unit, viewModel: ScheduleViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val schedule = state.schedule
    var pickingDate by rememberSaveable { mutableStateOf(false) }

    LargeTitleScaffold(title = "Schedule", onBack = onBack) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, top = padding.calculateTopPadding(), bottom = Spacing.xxl),
        ) {
            if (schedule == null) return@LazyColumn
            item {
                Segmented(
                    options = ScheduleMode.entries,
                    selected = schedule.mode,
                    label = { if (it == ScheduleMode.FIXED) "Fixed weekdays" else "Every other day" },
                    onSelect = viewModel::setMode,
                    modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.s),
                )
            }
            when (schedule.mode) {
                ScheduleMode.FIXED -> {
                    item { SectionHeader("Each weekday", Modifier.padding(start = 0.dp)) }
                    item {
                        RallyCard(contentPadding = PaddingValues(vertical = Spacing.xs)) {
                            DayOfWeek.entries.forEachIndexed { i, day ->
                                if (i > 0) RowDivider()
                                DayRow(
                                    day = day,
                                    sessionId = schedule.sessionFor(day),
                                    sessions = state.sessions,
                                    onChange = { viewModel.setDay(day, it) },
                                )
                            }
                        }
                    }
                }
                ScheduleMode.ROTATING -> {
                    item { SectionHeader("Rotation", Modifier.padding(start = 0.dp)) }
                    item {
                        RallyCard(contentPadding = PaddingValues(0.dp)) {
                            GroupRow(
                                title = "Starts on",
                                subtitle = "Train on this day, rest the next, and repeat",
                                onClick = { pickingDate = true },
                            ) {
                                Text(
                                    LocalDate.parse(schedule.rotationStartDate).format(dayHeaderWithYearFormat),
                                    style = RallyType.Caption.copy(color = RallyColors.SkyInk, fontWeight = FontWeight.SemiBold),
                                )
                            }
                        }
                    }
                    item { SectionHeader("Order", Modifier.padding(start = 0.dp)) }
                    item {
                        val names = state.sessions.associateBy { it.id }
                        RallyCard(contentPadding = PaddingValues(vertical = Spacing.xs)) {
                            schedule.rotationOrder.forEachIndexed { index, id ->
                                if (index > 0) RowDivider()
                                val session = names[id]
                                Row(Modifier.fillMaxWidth().padding(start = Spacing.l, end = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                                    Dot(Accent.fromToken(session?.colorToken).color, size = 10.dp)
                                    Text("${index + 1}. ${session?.name ?: "Unknown"}", style = RallyType.Body, modifier = Modifier.weight(1f).padding(start = Spacing.m))
                                    IconButton(onClick = { viewModel.moveInRotation(index, -1) }, enabled = index > 0) {
                                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move ${session?.name} earlier", tint = if (index > 0) RallyColors.SkyInk else RallyColors.Divider)
                                    }
                                    IconButton(onClick = { viewModel.moveInRotation(index, 1) }, enabled = index < schedule.rotationOrder.lastIndex) {
                                        Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move ${session?.name} later", tint = if (index < schedule.rotationOrder.lastIndex) RallyColors.SkyInk else RallyColors.Divider)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (pickingDate && schedule != null) {
        StartDateDialog(
            initial = LocalDate.parse(schedule.rotationStartDate),
            onPick = {
                pickingDate = false
                viewModel.setRotationStart(it)
            },
            onDismiss = { pickingDate = false },
        )
    }
}

@Composable
private fun DayRow(day: DayOfWeek, sessionId: String?, sessions: List<SessionEntity>, onChange: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val session = sessions.firstOrNull { it.id == sessionId }
    val locale = LocalLocale.current.platformLocale
    Box {
        GroupRow(
            title = day.getDisplayName(TextStyle.FULL, locale),
            onClick = { open = true },
        ) {
            if (session != null) Dot(Accent.fromToken(session.colorToken).color, size = 10.dp)
            Text(
                session?.name ?: "Rest",
                style = RallyType.Body.copy(color = if (session != null) RallyColors.TextPrimary else RallyColors.TextSecondaryAccessible),
            )
            Icon(Icons.Rounded.ExpandMore, contentDescription = null, tint = RallyColors.TextSecondary)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = RallyColors.Surface, modifier = Modifier.padding(0.dp)) {
            DropdownMenuItem(
                text = { Text("Rest", style = RallyType.Body) },
                trailingIcon = if (sessionId == null) { { Icon(Icons.Rounded.Check, null, tint = RallyColors.SkyInk) } } else null,
                onClick = { open = false; onChange(null) },
            )
            sessions.forEach { s ->
                DropdownMenuItem(
                    leadingIcon = { Dot(Accent.fromToken(s.colorToken).color, size = 10.dp) },
                    text = { Text(s.name, style = RallyType.Body) },
                    trailingIcon = if (s.id == sessionId) { { Icon(Icons.Rounded.Check, null, tint = RallyColors.SkyInk) } } else null,
                    onClick = { open = false; onChange(s.id) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StartDateDialog(initial: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initial.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) } ?: onDismiss()
            }) { Text("Save", style = RallyType.Headline.copy(color = RallyColors.SkyInk)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", style = RallyType.Headline.copy(color = RallyColors.SkyInk)) } },
    ) {
        Column { DatePicker(state = state) }
    }
}
