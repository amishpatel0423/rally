package com.rally.tracker.ui.habits

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AlarmOn
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rally.tracker.data.db.HabitReminderMode
import com.rally.tracker.data.repo.HabitRepository
import com.rally.tracker.domain.daysSummary
import com.rally.tracker.domain.reminderSummary
import com.rally.tracker.notifications.HabitReminderScheduler
import com.rally.tracker.notifications.Notifications
import com.rally.tracker.ui.components.GroupRow
import com.rally.tracker.ui.components.IconBadge
import com.rally.tracker.ui.components.LargeTitleScaffold
import com.rally.tracker.ui.components.LinkButton
import com.rally.tracker.ui.components.PrimaryButton
import com.rally.tracker.ui.components.ProgressRing
import com.rally.tracker.ui.components.RallyCard
import com.rally.tracker.ui.components.SectionHeader
import com.rally.tracker.ui.components.confirm
import com.rally.tracker.ui.components.tick
import com.rally.tracker.ui.theme.Accent
import com.rally.tracker.ui.theme.RallyColors
import com.rally.tracker.ui.theme.RallyType
import com.rally.tracker.ui.theme.Spacing

/** The Habits screen: every habit with today's progress, its streak and reminders, plus ideas to add. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HabitsScreen(
    onBack: () -> Unit,
    onOpenHabit: (String) -> Unit,
    onNewHabit: (templateIndex: Int) -> Unit,
    onOpenCalendar: () -> Unit = {},
    viewModel: HabitsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    val anyReminders = state.rows.any { it.habit.reminderMode != HabitReminderMode.NONE }

    LargeTitleScaffold(title = "Habits", onBack = onBack) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, top = padding.calculateTopPadding(), bottom = Spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(Spacing.cardGap),
        ) {
            if (anyReminders) item { ReminderAccessCard() }
            if (state.rows.isNotEmpty()) {
                item(key = "calendar") {
                    RallyCard(contentPadding = PaddingValues(0.dp), onClick = onOpenCalendar, onClickLabel = "Open habit calendar") {
                        GroupRow(
                            title = "Calendar",
                            subtitle = "See your month, streaks and days you missed",
                            leading = { IconBadge(Icons.Rounded.CalendarMonth, Accent.Mint) },
                        ) { Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = RallyColors.TextSecondary) }
                    }
                }
            }
            if (!state.loading && state.rows.isEmpty()) {
                item {
                    RallyCard {
                        Text("Build a good habit", style = RallyType.Title)
                        Text(
                            "Meditate, read, drink water… Pick one below or make your own, choose the days, " +
                                "and Rally will remind you at the times you set.",
                            style = RallyType.Body.copy(color = RallyColors.TextSecondaryAccessible),
                        )
                    }
                }
            }
            items(state.rows, key = { it.habit.id }) { row ->
                HabitRowCard(
                    row = row,
                    onOpen = { onOpenHabit(row.habit.id) },
                    onTap = { haptics.feedbackFor(row); viewModel.tap(row) },
                    onUndo = { viewModel.undoOne(row) },
                    showSchedule = true,
                )
            }
            item {
                PrimaryButton("New habit", onClick = { onNewHabit(-1) }, icon = Icons.Rounded.Add)
            }
            val names = state.rows.map { it.habit.name.trim().lowercase() }.toSet()
            val ideas = HabitRepository.templates.withIndex().filter { it.value.name.lowercase() !in names }
            if (ideas.isNotEmpty()) {
                item { SectionHeader("Ideas", Modifier.padding(start = 0.dp)) }
                item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                        ideas.forEach { (i, t) ->
                            Row(
                                Modifier
                                    .clip(CircleShape)
                                    .background(RallyColors.Surface)
                                    .clickable(role = Role.Button, onClickLabel = "Add ${t.name}") { onNewHabit(i) }
                                    .heightIn(min = 48.dp)
                                    .padding(horizontal = Spacing.l),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                            ) {
                                Text(t.emoji, fontSize = 18.sp)
                                Text(t.name, style = RallyType.Headline)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Habits due today, on the Today screen. With no habits yet it invites the user to add one.
 */
@Composable
fun TodayHabitsCard(
    onManage: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenCalendar: (() -> Unit)? = null,
    viewModel: HabitsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    if (state.loading) return
    val today = state.today
    RallyCard(modifier = modifier, contentPadding = PaddingValues(vertical = Spacing.s)) {
        Row(
            Modifier.padding(start = Spacing.l, end = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            Text("Habits", style = RallyType.Headline, modifier = Modifier.weight(1f))
            if (today.isNotEmpty()) Text("${today.count { it.done }}/${today.size}", style = RallyType.Caption)
            if (state.rows.isNotEmpty() && onOpenCalendar != null) {
                IconButton(onClick = onOpenCalendar) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = "Habit calendar", tint = RallyColors.SkyInk)
                }
            }
            LinkButton(if (state.rows.isEmpty()) "Add" else "Manage", onManage)
        }
        when {
            state.rows.isEmpty() -> Text(
                "Meditate, read, drink water… build a daily habit with reminders at the times you choose.",
                style = RallyType.Caption,
                modifier = Modifier.padding(start = Spacing.l, end = Spacing.l, bottom = Spacing.s),
            )
            today.isEmpty() -> Text(
                "Nothing due today.",
                style = RallyType.Caption,
                modifier = Modifier.padding(start = Spacing.l, end = Spacing.l, bottom = Spacing.s),
            )
            else -> today.forEach { row ->
                HabitLine(row, onTap = { haptics.feedbackFor(row); viewModel.tap(row) }, onUndo = { viewModel.undoOne(row) })
            }
        }
    }
}

private fun HapticFeedback.feedbackFor(row: HabitRow) {
    if (!row.done && row.count + 1 >= row.target) confirm() else tick()
}

@Composable
private fun HabitRowCard(row: HabitRow, onOpen: () -> Unit, onTap: () -> Unit, onUndo: () -> Unit, showSchedule: Boolean) {
    val accent = Accent.fromToken(row.habit.colorToken)
    RallyCard(onClick = onOpen, onClickLabel = "Edit ${row.habit.name}", contentPadding = PaddingValues(start = Spacing.l, top = Spacing.m, bottom = Spacing.m, end = Spacing.s)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            EmojiBadge(row.habit.emoji, accent)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(row.habit.name, style = RallyType.Headline, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (showSchedule) {
                    Text("${daysSummary(row.habit.days)} · ${reminderSummary(row.habit)}", style = RallyType.Caption, maxLines = 2)
                }
                StreakText(row)
            }
            if (row.dueToday) {
                if (row.target > 1 && row.count > 0) {
                    IconButton(onClick = onUndo) { Icon(Icons.Rounded.Remove, contentDescription = "Undo one", tint = RallyColors.TextSecondary) }
                }
                HabitCheck(row, accent, onTap)
            } else {
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = RallyColors.TextSecondary)
            }
        }
    }
}

@Composable
private fun HabitLine(row: HabitRow, onTap: () -> Unit, onUndo: () -> Unit) {
    val accent = Accent.fromToken(row.habit.colorToken)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(start = Spacing.l, end = Spacing.s, top = Spacing.xs, bottom = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        EmojiBadge(row.habit.emoji, accent, size = 36.dp)
        Column(Modifier.weight(1f)) {
            Text(row.habit.name, style = RallyType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            StreakText(row)
        }
        if (row.target > 1 && row.count > 0) {
            IconButton(onClick = onUndo) { Icon(Icons.Rounded.Remove, contentDescription = "Undo one ${row.habit.name}", tint = RallyColors.TextSecondary) }
        }
        HabitCheck(row, accent, onTap)
    }
}

@Composable
private fun StreakText(row: HabitRow) {
    val parts = buildList {
        if (row.target > 1) add("${row.count} of ${row.target} today")
        if (row.streak > 0) add("🔥 ${row.streak}-day streak")
    }
    if (parts.isNotEmpty()) Text(parts.joinToString(" · "), style = RallyType.Caption)
}

@Composable
internal fun EmojiBadge(emoji: String, accent: Accent, size: Dp = 44.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(accent.tint), contentAlignment = Alignment.Center) {
        Text(emoji, fontSize = (size.value * 0.5f).sp)
    }
}

/** Tick for once-a-day habits; a filling ring with a + for habits done several times a day. */
@Composable
private fun HabitCheck(row: HabitRow, accent: Accent, onTap: () -> Unit) {
    val label = when {
        row.target == 1 -> if (row.done) "Mark ${row.habit.name} not done" else "Mark ${row.habit.name} done"
        row.done -> "${row.habit.name} done for today"
        else -> "Add one ${row.habit.name}"
    }
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = if (row.target == 1) Role.Checkbox else Role.Button, onClickLabel = label, onClick = onTap)
            .semantics { stateDescription = if (row.done) "Done" else "${row.count} of ${row.target}" },
        contentAlignment = Alignment.Center,
    ) {
        when {
            row.done -> Box(Modifier.size(32.dp).clip(CircleShape).background(accent.color), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = accent.onColor, modifier = Modifier.size(20.dp))
            }
            row.target > 1 -> ProgressRing(progress = row.count / row.target.toFloat(), color = accent.color, size = 32.dp, strokeWidth = 3.dp) {
                Icon(Icons.Rounded.Add, contentDescription = null, tint = accent.ink, modifier = Modifier.size(18.dp))
            }
            else -> Box(Modifier.size(32.dp).border(2.dp, RallyColors.Divider, CircleShape))
        }
    }
}

/** Shown when reminders can't be delivered (notifications off) or may come late (no exact alarms). */
@Composable
private fun ReminderAccessCard() {
    val context = LocalContext.current
    var canPost by remember { mutableStateOf(Notifications.canPost(context)) }
    var exact by remember { mutableStateOf(HabitReminderScheduler.canExact(context)) }
    LifecycleResumeEffect(Unit) {
        canPost = Notifications.canPost(context)
        exact = HabitReminderScheduler.canExact(context)
        onPauseOrDispose {}
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        canPost = granted
        if (!granted) {
            // Asked before and refused: the app's notification settings are the only way back.
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }
    when {
        !canPost -> RallyCard(color = Accent.Coral.tint, contentPadding = PaddingValues(0.dp)) {
            GroupRow(
                title = "Notifications are off",
                subtitle = "Turn them on so your habit reminders can reach you.",
                leading = { Icon(Icons.Rounded.NotificationsOff, contentDescription = null, tint = Accent.Coral.ink) },
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                },
            ) { Text("Turn on", style = RallyType.Headline.copy(color = Accent.Coral.ink, fontWeight = FontWeight.SemiBold)) }
        }
        !exact -> RallyCard(color = Accent.Sky.tint, contentPadding = PaddingValues(0.dp)) {
            GroupRow(
                title = "Remind me on time",
                subtitle = "Without this, Android may deliver reminders a few minutes late.",
                leading = { Icon(Icons.Rounded.AlarmOn, contentDescription = null, tint = RallyColors.SkyInk) },
                onClick = { HabitReminderScheduler.requestExact(context) },
            ) { Text("Allow", style = RallyType.Headline.copy(color = RallyColors.SkyInk, fontWeight = FontWeight.SemiBold)) }
        }
    }
}
