package com.rally.tracker.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsBike
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rally.tracker.data.db.EntryStatus
import com.rally.tracker.data.db.ExerciseEntity
import com.rally.tracker.data.db.ExerciseType
import com.rally.tracker.data.db.SessionEntity
import com.rally.tracker.domain.SuggestionReason
import com.rally.tracker.location.PlaceDetector
import com.rally.tracker.ui.common.longDateFormat
import com.rally.tracker.ui.components.AccentPill
import com.rally.tracker.ui.components.ConfirmDialog
import com.rally.tracker.ui.components.PrimaryButton
import com.rally.tracker.ui.components.Dot
import com.rally.tracker.ui.components.ExercisePickerSheet
import com.rally.tracker.ui.components.FitText
import com.rally.tracker.ui.components.LargeTitleScaffold
import com.rally.tracker.ui.components.Pill
import com.rally.tracker.ui.components.ProfileAvatar
import com.rally.tracker.ui.components.ProgressRing
import com.rally.tracker.ui.components.RallyCard
import com.rally.tracker.ui.habits.TodayHabitsCard
import com.rally.tracker.ui.components.WarningTint
import com.rally.tracker.ui.components.tick
import com.rally.tracker.ui.exercise.ExerciseCatalog
import com.rally.tracker.ui.exercise.ExerciseThumbnail
import com.rally.tracker.ui.exercise.muscleSummary
import com.rally.tracker.ui.log.LogSheet
import com.rally.tracker.ui.log.LogSheetArgs
import com.rally.tracker.ui.log.LogSheetResult
import com.rally.tracker.ui.theme.Accent
import com.rally.tracker.ui.theme.LocalReduceMotion
import com.rally.tracker.ui.theme.RallyColors
import com.rally.tracker.ui.theme.RallyShapes
import com.rally.tracker.ui.theme.RallyType
import com.rally.tracker.ui.theme.Spacing

@Composable
fun TodayScreen(
    onOpenSettings: () -> Unit,
    onLogged: (LogSheetResult) -> Unit,
    pendingExerciseId: String?,
    onPendingConsumed: () -> Unit,
    onOpenHabits: () -> Unit = {},
    onOpenHabitCalendar: () -> Unit = {},
    viewModel: TodayViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val exercises by viewModel.allExercises.collectAsStateWithLifecycle()
    var sheetArgs by remember { mutableStateOf<LogSheetArgs?>(null) }
    var nonce by rememberSaveable { mutableIntStateOf(0) }
    var pickerOpen by rememberSaveable { mutableStateOf(false) }

    fun openLog(exerciseId: String) {
        nonce++
        sheetArgs = LogSheetArgs(exerciseId, state.date, state.session?.id, nonce)
    }

    // Where the phone is: "At the gym" on screen, and a place label on today's workout when tagging is on.
    val context = LocalContext.current
    val gym by viewModel.gym.collectAsStateWithLifecycle()
    val tagging by viewModel.locationTagging.collectAsStateWithLifecycle()
    var place by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    LaunchedEffect(state.date, gym, tagging) {
        if ((gym != null || tagging) && PlaceDetector.hasPermission(context)) {
            place = PlaceDetector.label(context, gym)
            place?.let { (label, _) -> if (tagging) viewModel.setPlace(label) }
        } else {
            place = null
        }
    }

    // Deep link from the widget: open the Log sheet for that exercise.
    LaunchedEffect(pendingExerciseId, state.loading) {
        if (pendingExerciseId != null && !state.loading) {
            openLog(pendingExerciseId)
            onPendingConsumed()
        }
    }

    LargeTitleScaffold(
        title = "Today",
        actions = { ProfileAvatar(state.profile?.photoUrl, state.profile?.displayName, onClick = onOpenSettings) },
    ) { padding ->
        TodayContent(
            state = state,
            contentPadding = padding,
            onOpenExercise = { openLog(it.id) },
            onAddExercise = { pickerOpen = true },
            onSwitchSession = viewModel::switchSession,
            onRestDay = viewModel::switchToRestDay,
            onFinishWorkout = viewModel::finishWorkout,
            onDismissWarmup = viewModel::dismissWarmup,
            onTogglePhysio = viewModel::togglePhysio,
            place = place,
            habits = { modifier -> TodayHabitsCard(onManage = onOpenHabits, modifier = modifier, onOpenCalendar = onOpenHabitCalendar) },
        )
    }

    sheetArgs?.let { args ->
        LogSheet(
            args = args,
            accent = state.accent,
            onDismiss = { sheetArgs = null },
            onFinished = { result ->
                sheetArgs = null
                onLogged(result)
            },
            onSwap = { alt -> openLog(alt.id) },
        )
    }

    if (pickerOpen) {
        ExercisePickerSheet(
            title = "Add exercise",
            exercises = exercises,
            excludeIds = state.exercises.map { it.exercise.id }.toSet(),
            onPick = {
                pickerOpen = false
                openLog(it.id)
            },
            onPickLibrary = { item ->
                pickerOpen = false
                viewModel.saveLibraryExercise(item) { openLog(it.id) }
            },
            onDismiss = { pickerOpen = false },
        )
    }
}

@Composable
fun TodayContent(
    state: TodayUiState,
    contentPadding: PaddingValues,
    onOpenExercise: (ExerciseEntity) -> Unit,
    onAddExercise: () -> Unit,
    onSwitchSession: (String?) -> Unit,
    onDismissWarmup: () -> Unit,
    onTogglePhysio: (String, Boolean) -> Unit,
    /** Place label and whether it is the saved gym. */
    place: Pair<String, Boolean>? = null,
    onRestDay: () -> Unit = {},
    onFinishWorkout: () -> Unit = {},
    /** The habits card, if shown. */
    habits: (@Composable (Modifier) -> Unit)? = null,
) {
    var confirmFinish by rememberSaveable { mutableStateOf(false) }
    val reduceMotion = LocalReduceMotion.current
    val itemModifier: LazyItemScope.() -> Modifier = { if (reduceMotion) Modifier else Modifier.animateItem() }
    LazyColumn(
        contentPadding = PaddingValues(
            start = Spacing.screen,
            end = Spacing.screen,
            top = contentPadding.calculateTopPadding(),
            bottom = contentPadding.calculateBottomPadding() + Spacing.xxl,
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.cardGap),
    ) {
        item(key = "greeting") {
            Column(Modifier.padding(start = Spacing.xs, bottom = Spacing.xs)) {
                Text(state.greeting, style = RallyType.Headline)
                Text(state.date.format(longDateFormat), style = RallyType.Caption)
                place?.let { (label, atGym) ->
                    Spacer(Modifier.size(6.dp))
                    if (atGym) {
                        AccentPill("At the gym", Accent.Mint, icon = Icons.Rounded.LocationOn)
                    } else {
                        Pill(label, icon = Icons.Rounded.LocationOn)
                    }
                }
            }
        }
        if (state.loading) return@LazyColumn

        item(key = "music") {
            MusicCard(state.accent, Modifier.then(itemModifier()))
        }

        val session = state.session
        if (session == null) {
            item(key = "rest") {
                RestDayCard(state.nextTraining, state.sessions, !state.isScheduledSession, onSwitchSession, Modifier.then(itemModifier()))
            }
        } else {
            if (state.showWarmup) {
                item(key = "warmup") {
                    WarmupCard(session.warmup, onDismissWarmup, Modifier.then(itemModifier()))
                }
            }
            item(key = "session") {
                SessionCard(state, onSwitchSession, onRestDay, Modifier.then(itemModifier()))
            }
            val upNext = state.upNext?.let { p -> state.exercises.firstOrNull { it.exercise.id == p.exerciseId }?.let { p to it } }
            if (upNext != null) {
                item(key = "upnext") {
                    UpNextCard(upNext.second, upNext.first.reason, state.accent, onClick = { onOpenExercise(upNext.second.exercise) }, modifier = Modifier.then(itemModifier()))
                }
            }

            if (state.exercises.isEmpty()) {
                item(key = "empty") {
                    RallyCard {
                        Text("No exercises in this session yet", style = RallyType.Headline)
                        Text("Add one below, or edit the session in the Plan tab.", style = RallyType.Caption)
                    }
                }
            }
        }
        items(state.exercises, key = { "ex-" + it.exercise.id }) { card ->
            ExerciseCard(card, state.accent, onClick = { onOpenExercise(card.exercise) }, modifier = Modifier.then(itemModifier()))
        }
        if (state.isFinished) {
            item(key = "finished") {
                WorkoutCompleteCard(state, Modifier.then(itemModifier()))
            }
        } else if (state.session != null && state.doneCount > 0) {
            item(key = "finish") {
                PrimaryButton(
                    "Finish workout",
                    onClick = { if (state.remainingCount > 0) confirmFinish = true else onFinishWorkout() },
                    accent = state.accent,
                    icon = Icons.Rounded.Flag,
                    modifier = Modifier.then(itemModifier()),
                )
            }
        }
        item(key = "add") {
            AddExerciseRow(onAddExercise, Modifier.then(itemModifier()))
        }
        if (state.physio.isNotEmpty()) {
            item(key = "physio") {
                PhysioCard(state.physio, onTogglePhysio, Modifier.then(itemModifier()))
            }
        }
        if (habits != null) {
            item(key = "habits") { habits(Modifier.then(itemModifier())) }
        }
    }

    if (confirmFinish) {
        val left = state.remainingCount
        ConfirmDialog(
            title = "Finish workout?",
            message = "You logged ${state.doneCount} of ${state.plannedCount} exercises. " +
                "The other $left will be marked as skipped. You can still log them later today.",
            confirmLabel = "Finish",
            destructive = false,
            onConfirm = {
                confirmFinish = false
                onFinishWorkout()
            },
            onDismiss = { confirmFinish = false },
        )
    }
}

/** Shown once every planned exercise is logged or skipped. */
@Composable
private fun WorkoutCompleteCard(state: TodayUiState, modifier: Modifier = Modifier) {
    val accent = state.accent
    RallyCard(modifier = modifier, color = accent.tint) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(accent.color), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Flag, contentDescription = null, tint = accent.onColor)
            }
            Column(Modifier.weight(1f)) {
                Text("Workout complete", style = RallyType.Title.copy(color = accent.ink))
                val parts = listOfNotNull(
                    "${state.doneCount} ${if (state.doneCount == 1) "exercise" else "exercises"}",
                    state.setCount.takeIf { it > 0 }?.let { "$it ${if (it == 1) "set" else "sets"}" },
                    state.prCount.takeIf { it > 0 }?.let { "$it ${if (it == 1) "PR" else "PRs"}" },
                )
                Text(parts.joinToString(" · "), style = RallyType.Caption.copy(color = RallyColors.TextPrimary))
            }
        }
    }
}

/** The predicted next exercise, with what to lift, one tap from the Log sheet. */
@Composable
private fun UpNextCard(card: ExerciseCardState, reason: String, accent: Accent, onClick: () -> Unit, modifier: Modifier = Modifier) {
    RallyCard(modifier = modifier, onClick = onClick, onClickLabel = "Log ${card.exercise.name}") {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            ExerciseThumbnail(card.exercise.id, accent, size = 56.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("UP NEXT", style = RallyType.Caption.copy(color = accent.ink, fontWeight = FontWeight.SemiBold))
                Text(card.exercise.name, style = RallyType.Headline)
                Text(listOfNotNull(card.suggestion ?: card.targetLabel, reason).joinToString(" · "), style = RallyType.Caption)
            }
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = accent.ink)
        }
    }
}

@Composable
private fun SessionCard(state: TodayUiState, onSwitchSession: (String?) -> Unit, onRestDay: () -> Unit, modifier: Modifier = Modifier) {
    val session = state.session ?: return
    val accent = state.accent
    RallyCard(modifier = modifier, color = accent.tint) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(session.name, style = RallyType.Title.copy(color = accent.ink))
                Text(
                    "About 60 min · ${state.plannedCount} exercises" + if (!state.isScheduledSession) " · switched" else "",
                    style = RallyType.Caption.copy(color = RallyColors.TextPrimary),
                )
            }
            val total = state.plannedCount.coerceAtLeast(1)
            ProgressRing(
                progress = state.handledCount / total.toFloat(),
                color = accent.color,
                modifier = Modifier.semantics {
                    contentDescription = "${state.handledCount} of ${state.plannedCount} exercises done"
                },
            ) {
                FitText(
                    "${state.handledCount}/${state.plannedCount}",
                    style = RallyType.Caption.copy(color = RallyColors.TextPrimary, fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.padding(horizontal = 9.dp),
                )
            }
        }
        Spacer(Modifier.size(Spacing.s))
        SessionSwitcher("Switch session", state.sessions, session.id, accent, onSwitchSession, onRestDay = onRestDay)
    }
}

@Composable
private fun SessionSwitcher(
    label: String,
    sessions: List<SessionEntity>,
    currentId: String?,
    accent: Accent,
    onSwitch: (String?) -> Unit,
    /** Adds a "Rest day" choice when set. */
    onRestDay: (() -> Unit)? = null,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier
                .clip(RallyShapes.Pill)
                .background(RallyColors.Surface)
                .clickable(role = Role.Button) { open = true }
                .heightIn(min = 48.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Rounded.SwapHoriz, contentDescription = null, tint = accent.ink, modifier = Modifier.size(18.dp))
            Text(label, style = RallyType.Caption.copy(color = accent.ink, fontWeight = FontWeight.SemiBold))
            Icon(Icons.Rounded.ExpandMore, contentDescription = null, tint = accent.ink, modifier = Modifier.size(18.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = RallyColors.Surface) {
            sessions.forEach { s ->
                DropdownMenuItem(
                    leadingIcon = { Dot(Accent.fromToken(s.colorToken).color, size = 10.dp) },
                    text = { Text(s.name, style = RallyType.Body) },
                    trailingIcon = if (s.id == currentId) {
                        { Icon(Icons.Rounded.Check, contentDescription = "Current", tint = RallyColors.SkyInk) }
                    } else {
                        null
                    },
                    onClick = {
                        open = false
                        onSwitch(s.id)
                    },
                )
            }
            if (onRestDay != null) {
                HorizontalDivider(color = RallyColors.Divider)
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Rounded.SelfImprovement, contentDescription = null, tint = Accent.Mint.ink, modifier = Modifier.size(18.dp)) },
                    text = { Text("Rest day", style = RallyType.Body) },
                    onClick = {
                        open = false
                        onRestDay()
                    },
                )
            }
        }
    }
}

@Composable
private fun RestDayCard(
    nextTraining: String?,
    sessions: List<SessionEntity>,
    /** The user turned a scheduled training day into a rest day. */
    switchedToRest: Boolean,
    onSwitchSession: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    RallyCard(modifier = modifier, color = Accent.Mint.tint) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            Icon(Icons.Rounded.SelfImprovement, contentDescription = null, tint = Accent.Mint.ink, modifier = Modifier.size(32.dp))
            Column(Modifier.weight(1f)) {
                Text("Rest day · Physio", style = RallyType.Title.copy(color = Accent.Mint.ink))
                Text(
                    listOfNotNull(if (switchedToRest) "Switched to a rest day" else null, nextTraining ?: "Recovery is part of the plan.").joinToString(" · "),
                    style = RallyType.Caption.copy(color = RallyColors.TextPrimary),
                )
            }
        }
        Spacer(Modifier.size(Spacing.s))
        SessionSwitcher("Train anyway", sessions, null, Accent.Mint, onSwitchSession)
    }
}

@Composable
private fun WarmupCard(warmup: String, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    RallyCard(modifier = modifier, contentPadding = PaddingValues(start = Spacing.l, top = Spacing.xs, bottom = Spacing.xs, end = Spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Rounded.DirectionsBike, contentDescription = null, tint = RallyColors.SunshineInk)
            Spacer(Modifier.size(Spacing.m))
            Text(
                buildWarmupText(warmup),
                style = RallyType.Body,
                modifier = Modifier.weight(1f).padding(vertical = Spacing.s),
            )
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, contentDescription = "Dismiss warm-up reminder", tint = RallyColors.TextSecondary)
            }
        }
    }
}

private fun buildWarmupText(warmup: String) = "Warm-up: $warmup"

@Composable
fun ExerciseCard(card: ExerciseCardState, accent: Accent, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val exercise = card.exercise
    val done = card.todayStatus == EntryStatus.DONE
    val skipped = card.todayStatus == EntryStatus.SKIPPED
    RallyCard(
        modifier = modifier.semantics(mergeDescendants = false) {
            stateDescription = when {
                done -> "Logged"
                skipped -> "Skipped"
                else -> "Not logged"
            }
        },
        onClick = onClick,
        onClickLabel = "Log ${exercise.name}",
    ) {
        Row(verticalAlignment = Alignment.Top) {
            StatusCircle(done = done, skipped = skipped)
            Spacer(Modifier.size(Spacing.m))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(exercise.name, style = RallyType.Headline)
                ExerciseCatalog.forId(exercise.id)?.let { Text(it.muscleSummary(), style = RallyType.Caption) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    when {
                        done && card.todaySummary != null -> Pill(card.todaySummary, background = RallyColors.Success.copy(alpha = 0.14f), contentColor = RallyColors.SuccessInk)
                        skipped -> Pill("Skipped")
                        else -> Pill(card.targetLabel)
                    }
                    if (card.todayHasPr) AccentPill("PR", Accent.Grape, icon = Icons.Rounded.EmojiEvents)
                    if (card.isExtra) Pill("Extra")
                    if (card.todayPain) Pill("Hurt", background = WarningTint, contentColor = RallyColors.WarningInk)
                }
                if (!done && !skipped) {
                    if (card.lastTime != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (card.lastPain) {
                                Dot(RallyColors.Warning, Modifier.semantics { contentDescription = "Flagged painful last time" })
                                Spacer(Modifier.size(6.dp))
                            }
                            Text("Last time  ${card.lastTime}", style = RallyType.Caption)
                        }
                    }
                    if (card.suggestion != null) {
                        val label = if (card.suggestionReason == SuggestionReason.PAIN) "Go easy" else "Suggested today"
                        Text("$label  ${card.suggestion}", style = RallyType.Caption.copy(color = accent.ink, fontWeight = FontWeight.SemiBold))
                    }
                    if (card.lastTime == null) {
                        val hint = if (exercise.type == ExerciseType.WEIGHT) "pick a comfortable weight" else "start with the plan target"
                        Text("First time: $hint", style = RallyType.Caption)
                    }
                }
                exercise.safetyNote?.let { note ->
                    if (!done && !skipped) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = RallyColors.WarningInk, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.size(4.dp))
                            Text(note, style = RallyType.Caption.copy(color = RallyColors.WarningInk))
                        }
                    }
                }
            }
            Spacer(Modifier.size(Spacing.s))
            ExerciseThumbnail(exercise.id, accent, size = 56.dp)
        }
    }
}

@Composable
private fun StatusCircle(done: Boolean, skipped: Boolean) {
    val modifier = Modifier.size(28.dp).clip(CircleShape)
    when {
        done -> Box(modifier.background(RallyColors.Success), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Check, contentDescription = "Done", tint = RallyColors.OnBright, modifier = Modifier.size(18.dp))
        }
        skipped -> Box(modifier.background(RallyColors.Divider), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Close, contentDescription = "Skipped", tint = RallyColors.TextSecondaryAccessible, modifier = Modifier.size(16.dp))
        }
        else -> Box(modifier.border(2.dp, RallyColors.Divider, CircleShape))
    }
}

@Composable
private fun AddExerciseRow(onClick: () -> Unit, modifier: Modifier = Modifier) {
    RallyCard(modifier = modifier, onClick = onClick, onClickLabel = "Add exercise") {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            Icon(Icons.Rounded.Add, contentDescription = null, tint = RallyColors.SkyInk)
            Text("Add exercise", style = RallyType.Headline.copy(color = RallyColors.SkyInk))
        }
    }
}

@Composable
private fun PhysioCard(rows: List<PhysioRow>, onToggle: (String, Boolean) -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    RallyCard(modifier = modifier, contentPadding = PaddingValues(vertical = Spacing.s)) {
        Row(
            Modifier.padding(horizontal = Spacing.l, vertical = Spacing.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            Icon(Icons.Rounded.Spa, contentDescription = null, tint = Accent.Mint.ink)
            Text("Daily physio", style = RallyType.Headline, modifier = Modifier.weight(1f))
            Text("${rows.count { it.done }}/${rows.size}", style = RallyType.Caption)
        }
        rows.forEach { row ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Checkbox) {
                        haptics.tick()
                        onToggle(row.item.key, !row.done)
                    }
                    .semantics { stateDescription = if (row.done) "Done" else "Not done" }
                    .heightIn(min = 56.dp)
                    .padding(horizontal = Spacing.l, vertical = Spacing.s),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            ) {
                StatusCircle(done = row.done, skipped = false)
                Column(Modifier.weight(1f)) {
                    Text(row.item.title, style = RallyType.Body)
                    Text(row.item.detail, style = RallyType.Caption)
                }
            }
        }
    }
}
