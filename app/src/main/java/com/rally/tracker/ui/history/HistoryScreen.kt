package com.rally.tracker.ui.history

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rally.tracker.data.db.DaySummary
import com.rally.tracker.domain.WeightUnit
import com.rally.tracker.ui.common.formatVolume
import com.rally.tracker.ui.common.friendlyDate
import com.rally.tracker.ui.common.monthYearFormat
import com.rally.tracker.ui.components.Dot
import com.rally.tracker.ui.components.EmptyState
import com.rally.tracker.ui.components.LargeTitleScaffold
import com.rally.tracker.ui.components.ProfileAvatar
import com.rally.tracker.ui.components.RallyCard
import com.rally.tracker.ui.components.Segmented
import com.rally.tracker.ui.theme.Accent
import com.rally.tracker.ui.theme.RallyColors
import com.rally.tracker.ui.theme.RallyShapes
import com.rally.tracker.ui.theme.RallyType
import com.rally.tracker.ui.theme.Spacing
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle

@Composable
fun HistoryScreen(
    onOpenDay: (String) -> Unit,
    onOpenSettings: () -> Unit,
    profilePhoto: String?,
    profileName: String?,
    viewModel: HistoryViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LargeTitleScaffold(
        title = "History",
        actions = { ProfileAvatar(profilePhoto, profileName, onClick = onOpenSettings) },
    ) { padding ->
        HistoryContent(state, padding, onOpenDay, viewModel::setMode, viewModel::shiftMonth)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HistoryContent(
    state: HistoryUiState,
    contentPadding: PaddingValues,
    onOpenDay: (String) -> Unit,
    onModeChange: (HistoryMode) -> Unit,
    onShiftMonth: (Long) -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding(),
            bottom = contentPadding.calculateBottomPadding() + Spacing.xxl,
        ),
    ) {
        item(key = "mode") {
            ModeToggle(state.mode, onModeChange, Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.s))
        }
        if (state.loading) return@LazyColumn
        if (state.days.isEmpty() && state.mode == HistoryMode.LIST) {
            item(key = "empty") { EmptyState("No workouts yet", "Your first one is waiting.") }
            return@LazyColumn
        }
        when (state.mode) {
            HistoryMode.LIST -> state.days.forEach { day ->
                val date = LocalDate.parse(day.date)
                stickyHeader(key = "h-${day.id}") {
                    Text(
                        friendlyDate(date, state.today),
                        style = RallyType.Headline,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(RallyColors.Background)
                            .padding(horizontal = Spacing.screen + Spacing.xs, vertical = Spacing.s)
                            .semantics { heading() },
                    )
                }
                item(key = day.id) {
                    DaySummaryCard(day, state.unit, onClick = { onOpenDay(day.id) }, Modifier.padding(horizontal = Spacing.screen))
                }
            }
            HistoryMode.CALENDAR -> {
                item(key = "calendar") {
                    MonthCalendar(state, onOpenDay, onShiftMonth, Modifier.padding(horizontal = Spacing.screen))
                }
                if (state.upNext.isNotEmpty()) {
                    item(key = "up-next") {
                        UpNextCard(state.upNext, state.today, Modifier.padding(horizontal = Spacing.screen).padding(top = Spacing.cardGap))
                    }
                }
                val monthDays = state.days.filter { java.time.YearMonth.from(LocalDate.parse(it.date)) == state.month }
                items(monthDays, key = { "m-" + it.id }) { day ->
                    Column(Modifier.padding(horizontal = Spacing.screen).padding(top = Spacing.cardGap)) {
                        Text(friendlyDate(LocalDate.parse(day.date), state.today), style = RallyType.Caption, modifier = Modifier.padding(start = Spacing.xs, bottom = Spacing.xs))
                        DaySummaryCard(day, state.unit, onClick = { onOpenDay(day.id) })
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeToggle(mode: HistoryMode, onModeChange: (HistoryMode) -> Unit, modifier: Modifier = Modifier) {
    Segmented(
        options = HistoryMode.entries,
        selected = mode,
        label = { if (it == HistoryMode.LIST) "List" else "Calendar" },
        onSelect = onModeChange,
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
fun DaySummaryCard(day: DaySummary, unit: WeightUnit, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val accent = Accent.fromToken(day.colorToken)
    RallyCard(modifier = modifier, onClick = onClick, onClickLabel = "Open day") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Dot(if (day.colorToken != null) accent.color else RallyColors.TextSecondary, size = 12.dp)
            Spacer(Modifier.size(Spacing.m))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(day.sessionName ?: "Workout", style = RallyType.Headline)
                val parts = buildList {
                    add("${day.doneCount} exercise${if (day.doneCount == 1) "" else "s"}")
                    if (day.volumeLb > 0) add(formatVolume(day.volumeLb, unit) + " volume")
                    if (day.skippedCount > 0) add("${day.skippedCount} skipped")
                }
                Text(parts.joinToString(" · "), style = RallyType.Caption)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = RallyColors.TextSecondary)
        }
    }
}

@Composable
private fun MonthCalendar(
    state: HistoryUiState,
    onOpenDay: (String) -> Unit,
    onShiftMonth: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val month = state.month
    RallyCard(modifier = modifier.padding(top = Spacing.s), contentPadding = PaddingValues(Spacing.m)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onShiftMonth(-1) }) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous month", tint = RallyColors.SkyInk)
            }
            Text(month.format(monthYearFormat), style = RallyType.Headline, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            IconButton(onClick = { onShiftMonth(1) }) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next month", tint = RallyColors.SkyInk)
            }
        }
        // Weekday header, Monday first.
        val locale = LocalLocale.current.platformLocale
        Row(Modifier.fillMaxWidth().padding(vertical = Spacing.xs)) {
            DayOfWeek.entries.forEach { dow ->
                Text(
                    dow.getDisplayName(TextStyle.NARROW, locale),
                    style = RallyType.Caption,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        val first = month.atDay(1)
        val leading = first.dayOfWeek.value - 1
        val cells = leading + month.lengthOfMonth()
        val rows = (cells + 6) / 7
        for (r in 0 until rows) {
            Row(Modifier.fillMaxWidth()) {
                for (c in 0 until 7) {
                    val dayNumber = r * 7 + c - leading + 1
                    Box(Modifier.weight(1f).heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                        if (dayNumber in 1..month.lengthOfMonth()) {
                            val date = month.atDay(dayNumber)
                            CalendarDay(date, state.byDate[date], state.projectedByDate[date], date == state.today, onOpenDay)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDay(
    date: LocalDate,
    summary: DaySummary?,
    projected: ProjectedWorkout?,
    isToday: Boolean,
    onOpenDay: (String) -> Unit,
) {
    val accent = summary?.colorToken?.let { Accent.fromToken(it) }
    val label = buildString {
        append(date.dayOfMonth)
        if (summary != null) append(", ${summary.sessionName ?: "workout"} logged")
        else if (projected != null) append(", ${projected.sessionName} planned")
        if (isToday) append(", today")
    }
    val projectedColor = projected?.let { Accent.fromToken(it.colorToken).color }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RallyShapes.Button)
            .then(if (summary != null) Modifier.clickable(role = Role.Button) { onOpenDay(summary.id) } else Modifier)
            .semantics(mergeDescendants = true) { contentDescription = label }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .sizeIn(minWidth = 32.dp, minHeight = 32.dp)
                .clip(CircleShape)
                .background(if (isToday) RallyColors.SkyInk else androidx.compose.ui.graphics.Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "${date.dayOfMonth}",
                style = RallyType.Body.copy(
                    color = if (isToday) RallyColors.Surface else RallyColors.TextPrimary,
                    fontWeight = if (summary != null || isToday) FontWeight.SemiBold else FontWeight.Normal,
                ),
            )
        }
        Spacer(Modifier.size(2.dp))
        when {
            summary != null -> Dot(accent?.color ?: RallyColors.TextSecondary, size = 6.dp)
            // Planned but not done yet: a hollow ring in the session's colour.
            projectedColor != null -> Box(Modifier.size(6.dp).border(1.5.dp, projectedColor, CircleShape))
            else -> Spacer(Modifier.size(6.dp))
        }
    }
}

@Composable
private fun UpNextCard(upNext: List<ProjectedWorkout>, today: LocalDate, modifier: Modifier = Modifier) {
    RallyCard(modifier = modifier) {
        Text("Up next", style = RallyType.Headline, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.size(Spacing.s))
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            upNext.forEach { workout ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics(mergeDescendants = true) {}) {
                    Box(Modifier.size(12.dp).border(2.dp, Accent.fromToken(workout.colorToken).color, CircleShape))
                    Spacer(Modifier.size(Spacing.m))
                    Text(workout.sessionName, style = RallyType.Body, modifier = Modifier.weight(1f))
                    Text(upcomingDateLabel(workout.date, today), style = RallyType.Caption)
                }
            }
        }
    }
}

private fun upcomingDateLabel(date: LocalDate, today: LocalDate): String = when (date) {
    today -> "Today"
    today.plusDays(1) -> "Tomorrow"
    else -> friendlyDate(date, today)
}
