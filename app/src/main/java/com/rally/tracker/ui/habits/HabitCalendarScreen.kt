package com.rally.tracker.ui.habits

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rally.tracker.domain.HabitDayStatus
import com.rally.tracker.ui.common.longDateFormat
import com.rally.tracker.ui.common.monthYearFormat
import com.rally.tracker.ui.components.EmptyState
import com.rally.tracker.ui.components.LargeTitleScaffold
import com.rally.tracker.ui.components.ProgressRing
import com.rally.tracker.ui.components.RallyCard
import com.rally.tracker.ui.components.RowDivider
import com.rally.tracker.ui.components.confirm
import com.rally.tracker.ui.components.tick
import com.rally.tracker.ui.theme.Accent
import com.rally.tracker.ui.theme.RallyColors
import com.rally.tracker.ui.theme.RallyShapes
import com.rally.tracker.ui.theme.RallyType
import com.rally.tracker.ui.theme.Spacing
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import kotlin.math.roundToInt

/** Month view of habits: every habit together, or one at a time, with streaks and a day panel for fixing missed ticks. */
@Composable
fun HabitCalendarScreen(onBack: () -> Unit, viewModel: HabitCalendarViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LargeTitleScaffold(title = "Habit calendar", onBack = onBack) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, top = padding.calculateTopPadding(), bottom = Spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(Spacing.cardGap),
        ) {
            if (!state.loading && state.habits.isEmpty()) {
                item { EmptyState("No habits yet", "Add a habit and your days fill in here as you tick them off.") }
                return@LazyColumn
            }
            item(key = "filter") { FilterChips(state, viewModel::setFilter) }
            item(key = "month") { MonthCard(state, onShift = viewModel::shiftMonth, onSelect = viewModel::select) }
            item(key = "stats") { StatsCard(state) }
            state.selected?.let { day ->
                item(key = "day") {
                    DayCard(
                        cell = day,
                        today = state.today,
                        onTap = { viewModel.tap(it, day.date) },
                        onUndo = { viewModel.undoOne(it, day.date) },
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterChips(state: HabitCalendarUiState, onFilter: (String?) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Chip("All habits", null, selected = state.filter == null, accent = Accent.Mint) { onFilter(null) }
        state.habits.forEach { h ->
            Chip(h.name, h.emoji, selected = state.filter?.id == h.id, accent = Accent.fromToken(h.colorToken)) { onFilter(h.id) }
        }
    }
}

@Composable
private fun Chip(label: String, emoji: String?, selected: Boolean, accent: Accent, onClick: () -> Unit) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(if (selected) accent.color else RallyColors.Surface)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { this.selected = selected }
            .heightIn(min = 44.dp)
            .padding(horizontal = Spacing.l),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        emoji?.let { Text(it, fontSize = 16.sp) }
        Text(label, style = RallyType.Headline.copy(color = if (selected) accent.onColor else RallyColors.TextPrimary), maxLines = 1)
    }
}

@Composable
private fun MonthCard(state: HabitCalendarUiState, onShift: (Long) -> Unit, onSelect: (LocalDate) -> Unit) {
    val month = state.month
    val accent = state.filter?.let { Accent.fromToken(it.colorToken) } ?: Accent.Mint
    RallyCard(contentPadding = PaddingValues(Spacing.m)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onShift(-1) }) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous month", tint = RallyColors.SkyInk)
            }
            Text(month.format(monthYearFormat), style = RallyType.Headline, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            IconButton(onClick = { onShift(1) }) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next month", tint = RallyColors.SkyInk)
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = Spacing.xs)) {
            DayOfWeek.entries.forEach { dow ->
                Text(
                    dow.getDisplayName(TextStyle.NARROW, LocalConfiguration.current.locales[0]),
                    style = RallyType.Caption,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        val leading = month.atDay(1).dayOfWeek.value - 1
        val rows = (leading + month.lengthOfMonth() + 6) / 7
        for (r in 0 until rows) {
            Row(Modifier.fillMaxWidth()) {
                for (c in 0 until 7) {
                    val dayNumber = r * 7 + c - leading + 1
                    Box(Modifier.weight(1f).heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                        if (dayNumber in 1..month.lengthOfMonth()) {
                            val date = month.atDay(dayNumber)
                            state.cells[date]?.let { cell ->
                                DayCell(
                                    cell = cell,
                                    single = state.filter != null,
                                    accent = accent,
                                    isToday = date == state.today,
                                    isSelected = state.selected?.date == date,
                                    onClick = { onSelect(date) },
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.size(Spacing.s))
        Legend(accent, single = state.filter != null)
    }
}

@Composable
private fun DayCell(cell: CalendarDayCell, single: Boolean, accent: Accent, isToday: Boolean, isSelected: Boolean, onClick: () -> Unit) {
    val status = cell.habits.singleOrNull()?.status
    val fraction = if (single) {
        cell.habits.singleOrNull()?.let { (it.count.toFloat() / it.target).coerceAtMost(1f) }?.takeIf { status != HabitDayStatus.NOT_DUE || it > 0f }
    } else {
        cell.fraction
    }
    val complete = if (single) status == HabitDayStatus.DONE else cell.due > 0 && cell.done == cell.due
    val missed = if (single) status == HabitDayStatus.MISSED else cell.habits.filter { it.status != HabitDayStatus.NOT_DUE }.let { due -> due.isNotEmpty() && due.all { it.status == HabitDayStatus.MISSED } }
    val notDue = single && status == HabitDayStatus.NOT_DUE
    val label = buildString {
        append(cell.date.dayOfMonth)
        when {
            single -> append(
                when (status) {
                    HabitDayStatus.DONE -> ", done"
                    HabitDayStatus.PARTIAL -> ", ${cell.habits.single().count} of ${cell.habits.single().target}"
                    HabitDayStatus.MISSED -> ", missed"
                    HabitDayStatus.NOT_DUE -> ", not due"
                    else -> ""
                },
            )
            cell.due > 0 -> append(", ${cell.done} of ${cell.due} habits done")
        }
        if (isToday) append(", today")
    }
    Box(
        Modifier
            .size(44.dp)
            .clip(RallyShapes.Button)
            .then(if (isSelected) Modifier.border(2.dp, RallyColors.SkyInk, RallyShapes.Button) else Modifier)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        val textColor = when {
            complete -> accent.onColor
            isToday -> RallyColors.SkyInk
            notDue -> RallyColors.TextSecondary
            else -> RallyColors.TextPrimary
        }
        val number: @Composable () -> Unit = {
            Text(
                "${cell.date.dayOfMonth}",
                style = RallyType.Body.copy(color = textColor, fontWeight = if (isToday || complete) FontWeight.Bold else FontWeight.Normal),
            )
        }
        when {
            complete -> Box(Modifier.size(34.dp).clip(CircleShape).background(accent.color), contentAlignment = Alignment.Center) { number() }
            fraction != null && fraction > 0f -> ProgressRing(progress = fraction, color = accent.color, size = 34.dp, strokeWidth = 3.dp) { number() }
            missed -> Box(Modifier.size(34.dp).border(1.5.dp, RallyColors.Divider, CircleShape), contentAlignment = Alignment.Center) { number() }
            else -> number()
        }
    }
}

@Composable
private fun Legend(accent: Accent, single: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.s),
        horizontalArrangement = Arrangement.spacedBy(Spacing.l),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LegendItem({ Box(Modifier.size(12.dp).clip(CircleShape).background(accent.color)) }, if (single) "Done" else "All done")
        LegendItem({ ProgressRing(progress = 0.5f, color = accent.color, size = 12.dp, strokeWidth = 2.dp) }, if (single) "Part way" else "Some")
        LegendItem({ Box(Modifier.size(12.dp).border(1.5.dp, RallyColors.Divider, CircleShape)) }, "Missed")
    }
}

@Composable
private fun LegendItem(mark: @Composable () -> Unit, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        mark()
        Text(label, style = RallyType.Caption)
    }
}

@Composable
private fun StatsCard(state: HabitCalendarUiState) {
    val s = state.stats
    val accent = state.filter?.let { Accent.fromToken(it.colorToken) } ?: Accent.Mint
    val percent = if (s.monthDue == 0) "–" else "${(s.monthDone * 100f / s.monthDue).roundToInt()}%"
    val thisMonth = state.month == java.time.YearMonth.from(state.today)
    RallyCard {
        Text(state.filter?.let { "${it.emoji} ${it.name}" } ?: "All habits", style = RallyType.Headline)
        Spacer(Modifier.size(Spacing.m))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Stat(percent, if (thisMonth) "This month" else state.month.month.getDisplayName(TextStyle.FULL, LocalConfiguration.current.locales[0]), accent, Modifier.weight(1f))
            if (state.filter != null) {
                Stat("${s.currentStreak}", "Streak", Accent.Coral, Modifier.weight(1f))
                Stat("${s.bestStreak}", "Best streak", Accent.Grape, Modifier.weight(1f))
            } else {
                Stat("${s.perfectDays}", "Perfect days", Accent.Grape, Modifier.weight(1f))
            }
        }
        Spacer(Modifier.size(Spacing.s))
        Text(
            when {
                s.monthDue == 0 -> if (thisMonth) "Nothing was due yet this month." else "Nothing was due this month."
                thisMonth -> "${s.monthDone} of ${s.monthDue} done so far this month. Tap a day to see it or fill in one you forgot."
                else -> "${s.monthDone} of ${s.monthDue} done. Tap a day to see it or fill in one you forgot."
            },
            style = RallyType.Caption,
        )
    }
}

@Composable
private fun Stat(value: String, label: String, accent: Accent, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RallyShapes.Button)
            .background(accent.tint)
            .padding(Spacing.m)
            .semantics(mergeDescendants = true) {},
    ) {
        Text(value, style = RallyType.Title.copy(color = accent.ink, fontSize = 24.sp))
        Text(label, style = RallyType.Caption.copy(color = RallyColors.TextPrimary), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DayCard(cell: CalendarDayCell, today: LocalDate, onTap: (HabitDay) -> Unit, onUndo: (HabitDay) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val future = cell.date.isAfter(today)
    val shown = cell.habits.filter { it.status != HabitDayStatus.NOT_DUE || it.count > 0 }
    RallyCard(contentPadding = PaddingValues(vertical = Spacing.m)) {
        Text(
            if (cell.date == today) "Today" else cell.date.format(longDateFormat),
            style = RallyType.Headline,
            modifier = Modifier.padding(horizontal = Spacing.l),
        )
        if (shown.isEmpty()) {
            Text("Nothing due this day.", style = RallyType.Caption, modifier = Modifier.padding(horizontal = Spacing.l, vertical = Spacing.s))
        }
        shown.forEachIndexed { i, day ->
            if (i > 0) RowDivider(startIndent = 64.dp)
            val accent = Accent.fromToken(day.habit.colorToken)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = Spacing.l, end = Spacing.s),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            ) {
                EmojiBadge(day.habit.emoji, accent, size = 36.dp)
                Column(Modifier.weight(1f)) {
                    Text(day.habit.name, style = RallyType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        when (day.status) {
                            HabitDayStatus.DONE -> if (day.target > 1) "Done · ${day.count} of ${day.target}" else "Done"
                            HabitDayStatus.PARTIAL -> "${day.count} of ${day.target}"
                            HabitDayStatus.MISSED -> "Missed"
                            HabitDayStatus.PENDING -> if (future) "Coming up" else "Not yet"
                            HabitDayStatus.NOT_DUE -> "Not due"
                        },
                        style = RallyType.Caption.copy(color = if (day.status == HabitDayStatus.MISSED) RallyColors.CoralInk else RallyColors.TextSecondaryAccessible),
                    )
                }
                if (!future) {
                    if (day.target > 1 && day.count > 0) {
                        IconButton(onClick = { onUndo(day) }) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Undo one ${day.habit.name}", tint = RallyColors.TextSecondary)
                        }
                    }
                    DayCheck(day, accent) {
                        if (day.count + 1 >= day.target && day.count < day.target) haptics.confirm() else haptics.tick()
                        onTap(day)
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCheck(day: HabitDay, accent: Accent, onTap: () -> Unit) {
    val done = day.count >= day.target
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = if (day.target == 1) Role.Checkbox else Role.Button, onClick = onTap)
            .semantics { stateDescription = if (done) "Done" else "${day.count} of ${day.target}" },
        contentAlignment = Alignment.Center,
    ) {
        when {
            done -> Box(Modifier.size(32.dp).clip(CircleShape).background(accent.color), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Check, contentDescription = "Done", tint = accent.onColor, modifier = Modifier.size(20.dp))
            }
            day.target > 1 -> ProgressRing(progress = day.count / day.target.toFloat(), color = accent.color, size = 32.dp, strokeWidth = 3.dp) {
                Icon(Icons.Rounded.Add, contentDescription = "Add one", tint = accent.ink, modifier = Modifier.size(18.dp))
            }
            else -> Box(Modifier.size(32.dp).border(2.dp, RallyColors.Divider, CircleShape))
        }
    }
}
