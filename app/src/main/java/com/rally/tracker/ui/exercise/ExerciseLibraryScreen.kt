package com.rally.tracker.ui.exercise

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.rally.tracker.data.db.ExerciseEntity
import com.rally.tracker.data.db.SessionEntity
import com.rally.tracker.data.library.ExerciseLibrary
import com.rally.tracker.data.library.LibraryExercise
import com.rally.tracker.data.repo.PlanRepository
import com.rally.tracker.domain.Muscle
import com.rally.tracker.domain.targetLabel
import com.rally.tracker.ui.components.EmptyState
import com.rally.tracker.ui.components.GroupRow
import com.rally.tracker.ui.components.LargeTitleScaffold
import com.rally.tracker.ui.components.Pill
import com.rally.tracker.ui.components.RallyCard
import com.rally.tracker.ui.components.RowDivider
import com.rally.tracker.ui.components.Segmented
import com.rally.tracker.ui.components.WarningTint
import com.rally.tracker.ui.components.rememberFullSheetState
import com.rally.tracker.ui.theme.Accent
import com.rally.tracker.ui.theme.RallyColors
import com.rally.tracker.ui.theme.RallyShapes
import com.rally.tracker.ui.theme.RallyType
import com.rally.tracker.ui.theme.Spacing
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ExerciseLibraryViewModel @Inject constructor(private val plan: PlanRepository) : ViewModel() {
    val exercises: StateFlow<List<ExerciseEntity>> =
        plan.activeExercises.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val sessions: StateFlow<List<SessionEntity>> =
        plan.sessions.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** exerciseId → ids of the sessions it is in. */
    val membership: StateFlow<Map<String, Set<String>>> =
        plan.sessionMembership.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** The whole bundled database (read from assets on first use). */
    val database: List<LibraryExercise> get() = ExerciseLibrary.all

    fun addToSession(sessionId: String, exerciseId: String) = viewModelScope.launch { plan.addToSession(sessionId, exerciseId) }

    fun removeFromSession(sessionId: String, exerciseId: String) = viewModelScope.launch { plan.removeFromSession(sessionId, exerciseId) }

    fun addLibraryToSession(sessionId: String, item: LibraryExercise) =
        viewModelScope.launch { plan.addLibraryExerciseToSession(sessionId, item) }

    fun saveToMyExercises(item: LibraryExercise) = viewModelScope.launch { plan.ensureLibraryExercise(item) }
}

/** Body areas used to group and filter, each with its own accent. */
enum class BodyArea(val label: String, val accent: Accent, val muscles: Set<Muscle>) {
    Chest("Chest", Accent.Coral, setOf(Muscle.CHEST)),
    Back("Back", Accent.Sky, setOf(Muscle.LATS, Muscle.MIDDLE_BACK, Muscle.LOWER_BACK, Muscle.TRAPS)),
    Shoulders("Shoulders", Accent.Grape, setOf(Muscle.SHOULDERS)),
    Arms("Arms", Accent.Sunshine, setOf(Muscle.BICEPS, Muscle.TRICEPS, Muscle.FOREARMS)),
    Core("Core", Accent.Mint, setOf(Muscle.ABS)),
    Legs("Legs and hips", Accent.Mint, setOf(Muscle.QUADS, Muscle.HAMSTRINGS, Muscle.GLUTES, Muscle.ADDUCTORS, Muscle.ABDUCTORS, Muscle.CALVES)),
    ;

    companion object {
        fun of(visual: ExerciseVisual?): BodyArea? = of(visual?.primary)
        fun of(primary: List<Muscle>?): BodyArea? = primary?.firstOrNull()?.let { m -> entries.first { m in it.muscles } }
    }
}

private enum class LibraryTab(val label: String) { Mine("My exercises"), All("All exercises") }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ExerciseLibraryScreen(onBack: () -> Unit, viewModel: ExerciseLibraryViewModel = hiltViewModel()) {
    val exercises by viewModel.exercises.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val membership by viewModel.membership.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(LibraryTab.Mine) }
    var query by rememberSaveable { mutableStateOf("") }
    var area by rememberSaveable { mutableStateOf<BodyArea?>(null) }
    var selectedMine by remember { mutableStateOf<ExerciseEntity?>(null) }
    var selectedDb by remember { mutableStateOf<LibraryExercise?>(null) }

    val myGroups = remember(exercises, query, area) {
        exercises
            .filter { e ->
                val visual = ExerciseCatalog.forId(e.id)
                val q = query.trim()
                (q.isEmpty() || e.name.contains(q, true) || visual?.let { v -> (v.primary + v.secondary).any { it.label.contains(q, true) } } == true) &&
                    (area == null || BodyArea.of(visual) == area)
            }
            .groupBy { BodyArea.of(ExerciseCatalog.forId(it.id)) }
            .toList()
            .sortedBy { (a, _) -> a?.ordinal ?: Int.MAX_VALUE }
    }
    val database = viewModel.database
    val dbResults = remember(database, query, area) {
        ExerciseLibrary.search(query, database).filter { area == null || BodyArea.of(it.primary) == area }
    }

    LargeTitleScaffold(title = "Exercise library", onBack = onBack) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, top = padding.calculateTopPadding(), bottom = Spacing.xxl),
        ) {
            item(key = "tabs") {
                Segmented(
                    options = LibraryTab.entries,
                    selected = tab,
                    label = { if (it == LibraryTab.All) "All exercises · ${database.size}" else "My exercises · ${exercises.size}" },
                    onSelect = { tab = it },
                    modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.s),
                )
            }
            item(key = "search") {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.s),
                    placeholder = {
                        Text(
                            if (tab == LibraryTab.All) "Search name, muscle or equipment" else "Search by name or muscle",
                            style = RallyType.Body.copy(color = RallyColors.TextSecondaryAccessible),
                        )
                    },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = RallyColors.TextSecondary) },
                    singleLine = true,
                    textStyle = RallyType.Body,
                    shape = RallyShapes.Button,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedBorderColor = RallyColors.Surface,
                        focusedBorderColor = RallyColors.Sky,
                        unfocusedContainerColor = RallyColors.Surface,
                        focusedContainerColor = RallyColors.Surface,
                    ),
                )
            }
            item(key = "areas") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s), modifier = Modifier.padding(bottom = Spacing.s)) {
                    item { FilterPill("All", area == null, Accent.Sky) { area = null } }
                    items(BodyArea.entries) { a -> FilterPill(a.label, area == a, a.accent) { area = if (area == a) null else a } }
                }
            }

            if (tab == LibraryTab.Mine) {
                if (myGroups.isEmpty()) {
                    item { EmptyState("No matches", "Try another name or muscle, or look in All exercises.") }
                }
                myGroups.forEach { (group, list) ->
                    stickyHeader(key = "h-${group?.name ?: "other"}") { StickyTitle("${group?.label ?: "Your exercises"} · ${list.size}") }
                    item(key = "g-${group?.name ?: "other"}") {
                        RallyCard(contentPadding = PaddingValues(vertical = Spacing.xs)) {
                            list.forEachIndexed { i, exercise ->
                                if (i > 0) RowDivider(startIndent = 76.dp)
                                GroupRow(
                                    title = exercise.name,
                                    subtitle = listOfNotNull(
                                        ExerciseCatalog.forId(exercise.id)?.muscleSummary() ?: exercise.targetLabel(),
                                        sessionNames(membership[exercise.id], sessions),
                                    ).joinToString(" · "),
                                    leading = { ExerciseThumbnail(exercise.id, group?.accent ?: Accent.Sky, size = 48.dp) },
                                    onClick = { selectedMine = exercise },
                                )
                            }
                        }
                    }
                }
            } else {
                item(key = "count") {
                    Text(
                        "${dbResults.size} exercises · photos need an internet connection",
                        style = RallyType.Caption,
                        modifier = Modifier.padding(start = Spacing.xs, top = Spacing.s, bottom = Spacing.s),
                    )
                }
                if (dbResults.isEmpty()) {
                    item { EmptyState("No matches", "Try “dumbbell chest” or “hamstrings”.") }
                }
                items(dbResults, key = { "db-" + it.id }) { item ->
                    val inPlan = membership[item.exerciseId].orEmpty()
                    val accent = BodyArea.of(item.primary)?.accent ?: Accent.Sky
                    Column(Modifier.fillMaxWidth().background(RallyColors.Surface)) {
                        GroupRow(
                            title = item.name,
                            subtitle = listOfNotNull(
                                item.toVisual().muscleSummary(),
                                item.equipmentLabel,
                                sessionNames(inPlan, sessions),
                            ).joinToString(" · "),
                            leading = { ExerciseThumbnail(item.exerciseId, accent, size = 48.dp) },
                            onClick = { selectedDb = item },
                            trailing = {
                                if (inPlan.isNotEmpty()) Icon(Icons.Rounded.CheckCircle, contentDescription = "In your plan", tint = RallyColors.Success)
                            },
                        )
                        RowDivider(startIndent = 76.dp)
                    }
                }
            }
        }
    }

    selectedMine?.let { exercise ->
        ExerciseDetailSheet(
            exercise = exercise,
            accent = BodyArea.of(ExerciseCatalog.forId(exercise.id))?.accent ?: Accent.Sky,
            onDismiss = { selectedMine = null },
            sessions = sessions,
            inSessions = membership[exercise.id].orEmpty(),
            onToggleSession = { sessionId, add ->
                if (add) viewModel.addToSession(sessionId, exercise.id) else viewModel.removeFromSession(sessionId, exercise.id)
            },
        )
    }
    selectedDb?.let { item ->
        LibraryDetailSheet(
            item = item,
            sessions = sessions,
            inSessions = membership[item.exerciseId].orEmpty(),
            onToggleSession = { sessionId, add ->
                if (add) viewModel.addLibraryToSession(sessionId, item) else viewModel.removeFromSession(sessionId, item.exerciseId)
            },
            onSave = { viewModel.saveToMyExercises(item) },
            saved = exercises.any { it.id == item.exerciseId },
            onDismiss = { selectedDb = null },
        )
    }
}

private fun sessionNames(ids: Set<String>?, sessions: List<SessionEntity>): String? =
    ids?.takeIf { it.isNotEmpty() }?.let { set -> "In " + sessions.filter { it.id in set }.joinToString { it.name } }

@Composable
private fun StickyTitle(text: String) {
    Text(
        text,
        style = RallyType.Headline,
        modifier = Modifier
            .fillMaxWidth()
            .background(RallyColors.Background)
            .padding(start = Spacing.xs, top = Spacing.l, bottom = Spacing.s)
            .semantics { heading() },
    )
}

@Composable
private fun FilterPill(text: String, selected: Boolean, accent: Accent, onClick: () -> Unit) {
    Pill(
        text,
        modifier = Modifier.clickable(role = Role.Tab, onClick = onClick).padding(vertical = 6.dp),
        background = if (selected) accent.color else RallyColors.Surface,
        contentColor = if (selected) accent.onColor else RallyColors.TextPrimary,
    )
}

/** One toggle row per session: tap to add to or remove from that session. */
@Composable
private fun SessionToggles(sessions: List<SessionEntity>, inSessions: Set<String>, onToggle: (String, Boolean) -> Unit) {
    Text("Add to a session", style = RallyType.Headline, modifier = Modifier.semantics { heading() })
    RallyCard(contentPadding = PaddingValues(vertical = Spacing.xs), color = RallyColors.Background) {
        sessions.forEachIndexed { i, session ->
            if (i > 0) RowDivider()
            val added = session.id in inSessions
            val accent = Accent.fromToken(session.colorToken)
            GroupRow(
                title = session.name,
                subtitle = if (added) "In this session · tap to remove" else "Tap to add at the end",
                onClick = { onToggle(session.id, !added) },
                trailing = {
                    Icon(
                        if (added) Icons.Rounded.CheckCircle else Icons.Rounded.Add,
                        contentDescription = if (added) "Remove from ${session.name}" else "Add to ${session.name}",
                        tint = if (added) accent.ink else RallyColors.SkyInk,
                    )
                },
            )
        }
    }
}

@Composable
private fun Instructions(steps: List<String>) {
    if (steps.isEmpty()) return
    Text("How to do it", style = RallyType.Headline, modifier = Modifier.semantics { heading() })
    steps.forEachIndexed { i, step ->
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Text("${i + 1}.", style = RallyType.Body.copy(fontWeight = FontWeight.SemiBold, color = RallyColors.TextSecondaryAccessible))
            Text(step, style = RallyType.Body)
        }
    }
}

/** A database exercise: photos, muscles, equipment, steps, and session toggles. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryDetailSheet(
    item: LibraryExercise,
    sessions: List<SessionEntity>,
    inSessions: Set<String>,
    onToggleSession: (String, Boolean) -> Unit,
    onSave: () -> Unit,
    saved: Boolean,
    onDismiss: () -> Unit,
) {
    val accent = BodyArea.of(item.primary)?.accent ?: Accent.Sky
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberFullSheetState(),
        shape = RallyShapes.Sheet,
        containerColor = RallyColors.Surface,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = Spacing.screen)
                .padding(bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            Text(item.name, style = RallyType.Title)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill(item.equipmentLabel)
                Pill(item.level.replaceFirstChar { it.uppercase() })
                Pill(item.category.replaceFirstChar { it.uppercase() })
                Pill(item.toEntity().targetLabel(), background = accent.tint, contentColor = accent.ink)
            }
            ExerciseVisualPanel(item.name, item.toVisual(), accent)
            SessionToggles(sessions, inSessions, onToggleSession)
            if (!saved) {
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onSave).padding(vertical = Spacing.s),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = RallyColors.SkyInk)
                    Text("Save to My exercises without adding to a session", style = RallyType.Body.copy(color = RallyColors.SkyInk))
                }
            }
            Instructions(item.instructions)
        }
    }
}

/** Full demonstration for one exercise: photos, body map, muscles, target, form tip and safety note. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseDetailSheet(
    exercise: ExerciseEntity,
    accent: Accent,
    onDismiss: () -> Unit,
    sessions: List<SessionEntity> = emptyList(),
    inSessions: Set<String> = emptySet(),
    onToggleSession: ((String, Boolean) -> Unit)? = null,
) {
    val visual = ExerciseCatalog.forId(exercise.id)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberFullSheetState(),
        shape = RallyShapes.Sheet,
        containerColor = RallyColors.Surface,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = Spacing.screen)
                .padding(bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            Text(exercise.name, style = RallyType.Title)
            Text("Plan target ${exercise.targetLabel()}", style = RallyType.Caption)
            if (visual != null) {
                ExerciseVisualPanel(exercise.name, visual, accent)
            } else {
                Text("No picture for this one yet.", style = RallyType.Caption)
            }
            exercise.formTip?.takeIf { visual?.instructions.isNullOrEmpty() }?.let {
                Column(Modifier.fillMaxWidth().background(accent.tint, RallyShapes.Button).padding(Spacing.m)) {
                    Text("Form tip", style = RallyType.Caption.copy(color = RallyColors.TextPrimary))
                    Text(it, style = RallyType.Body)
                }
            }
            exercise.safetyNote?.let {
                Column(Modifier.fillMaxWidth().background(WarningTint, RallyShapes.Button).padding(Spacing.m)) {
                    Text("Safety", style = RallyType.Caption.copy(color = RallyColors.WarningInk))
                    Text(it, style = RallyType.Body)
                }
            }
            if (onToggleSession != null && sessions.isNotEmpty()) SessionToggles(sessions, inSessions, onToggleSession)
            Instructions(visual?.instructions.orEmpty())
        }
    }
}
