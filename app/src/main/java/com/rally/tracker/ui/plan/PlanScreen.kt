package com.rally.tracker.ui.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rally.tracker.data.db.ScheduleEntity
import com.rally.tracker.data.db.ScheduleMode
import com.rally.tracker.data.db.SessionEntity
import com.rally.tracker.domain.sessionFor
import com.rally.tracker.domain.shortDayName
import com.rally.tracker.ui.components.ConfirmDialog
import com.rally.tracker.ui.components.GroupRow
import com.rally.tracker.ui.components.IconBadge
import com.rally.tracker.ui.components.LargeTitleScaffold
import com.rally.tracker.ui.components.ProfileAvatar
import com.rally.tracker.ui.components.RallyCard
import com.rally.tracker.ui.components.RowDivider
import com.rally.tracker.ui.components.SectionHeader
import com.rally.tracker.ui.theme.Accent
import com.rally.tracker.ui.theme.RallyColors
import com.rally.tracker.ui.theme.RallyType
import com.rally.tracker.ui.theme.Spacing
import java.time.DayOfWeek

@Composable
fun PlanScreen(
    onOpenSession: (String) -> Unit,
    onOpenSchedule: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPhysio: () -> Unit = {},
    onOpenHabits: () -> Unit = {},
    profilePhoto: String?,
    profileName: String?,
    viewModel: PlanViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val physioCount by viewModel.physioCount.collectAsStateWithLifecycle()
    val habitCount by viewModel.habitCount.collectAsStateWithLifecycle()
    var confirmReset by rememberSaveable { mutableStateOf(false) }

    LargeTitleScaffold(
        title = "Plan",
        actions = { ProfileAvatar(profilePhoto, profileName, onClick = onOpenSettings) },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, top = padding.calculateTopPadding(), bottom = Spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(Spacing.cardGap),
        ) {
            items(state.sessions, key = { it.id }) { session ->
                SessionCard(session, state.counts[session.id] ?: 0, onClick = { onOpenSession(session.id) })
            }
            item { SectionHeader("Exercises", Modifier.padding(start = 0.dp)) }
            item {
                RallyCard(contentPadding = PaddingValues(0.dp)) {
                    GroupRow(
                        title = "Exercise library",
                        subtitle = "Photos and the muscles each exercise works",
                        leading = { IconBadge(Icons.Rounded.AccessibilityNew, Accent.Grape) },
                        onClick = onOpenLibrary,
                    ) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = RallyColors.TextSecondary)
                    }
                }
            }
            item { SectionHeader("Recovery and habits", Modifier.padding(start = 0.dp)) }
            item {
                RallyCard(contentPadding = PaddingValues(0.dp)) {
                    GroupRow(
                        title = "Physio exercises",
                        subtitle = when (physioCount) {
                            0 -> "Add the exercises from your physio"
                            1 -> "1 exercise on your daily checklist"
                            else -> "$physioCount exercises on your daily checklist"
                        },
                        leading = { IconBadge(Icons.Rounded.Spa, Accent.Mint) },
                        onClick = onOpenPhysio,
                    ) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = RallyColors.TextSecondary)
                    }
                    RowDivider(startIndent = 60.dp)
                    GroupRow(
                        title = "Habits",
                        subtitle = when (habitCount) {
                            0 -> "Meditate, read, drink water… with reminders"
                            1 -> "1 habit"
                            else -> "$habitCount habits"
                        },
                        leading = { IconBadge(Icons.Rounded.SelfImprovement, Accent.Grape) },
                        onClick = onOpenHabits,
                    ) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = RallyColors.TextSecondary)
                    }
                }
            }
            item { SectionHeader("Schedule", Modifier.padding(start = 0.dp)) }
            item {
                RallyCard(contentPadding = PaddingValues(0.dp)) {
                    GroupRow(
                        title = if (state.schedule?.mode == ScheduleMode.ROTATING) "Rotating, every other day" else "Fixed weekdays",
                        subtitle = state.schedule?.let { scheduleSummary(it, state.sessions) },
                        leading = { IconBadge(Icons.Rounded.CalendarMonth, Accent.Sky) },
                        onClick = onOpenSchedule,
                    ) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = RallyColors.TextSecondary)
                    }
                }
            }
            item { Spacer(Modifier.size(Spacing.s)) }
            item {
                RallyCard(contentPadding = PaddingValues(0.dp)) {
                    GroupRow(
                        title = "Reset to default plan",
                        subtitle = "Restores sessions, exercises and schedule. Your logged workouts are kept.",
                        titleColor = RallyColors.CoralInk,
                        leading = { IconBadge(Icons.Rounded.RestartAlt, Accent.Coral) },
                        onClick = { confirmReset = true },
                    )
                }
            }
        }
    }

    if (confirmReset) {
        ConfirmDialog(
            title = "Reset your plan?",
            message = "Your sessions, exercise targets and schedule go back to the defaults. Logged workouts and custom exercises are kept.",
            confirmLabel = "Reset",
            onConfirm = {
                confirmReset = false
                viewModel.resetToDefault()
            },
            onDismiss = { confirmReset = false },
        )
    }
}

@Composable
private fun SessionCard(session: SessionEntity, count: Int, onClick: () -> Unit) {
    val accent = Accent.fromToken(session.colorToken)
    RallyCard(color = accent.tint, onClick = onClick, onClickLabel = "Edit ${session.name}") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(session.name, style = RallyType.Title.copy(color = accent.ink))
                Text("$count exercises · Warm-up: ${session.warmup}", style = RallyType.Caption.copy(color = RallyColors.TextPrimary))
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = accent.ink)
        }
    }
}

fun scheduleSummary(schedule: ScheduleEntity, sessions: List<SessionEntity>): String {
    val names = sessions.associate { it.id to it.name }
    return when (schedule.mode) {
        ScheduleMode.FIXED -> DayOfWeek.entries.mapNotNull { day ->
            schedule.sessionFor(day)?.let { id -> "${shortDayName(day)} ${names[id] ?: "?"}" }
        }.joinToString(" · ").ifEmpty { "No training days set" }
        ScheduleMode.ROTATING -> schedule.rotationOrder.mapNotNull { names[it] }.joinToString(" → ")
    }
}
