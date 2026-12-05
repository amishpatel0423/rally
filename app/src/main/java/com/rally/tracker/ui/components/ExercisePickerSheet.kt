package com.rally.tracker.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.rally.tracker.data.db.ExerciseEntity
import com.rally.tracker.data.db.ExerciseType
import com.rally.tracker.data.library.ExerciseLibrary
import com.rally.tracker.data.library.LibraryExercise
import com.rally.tracker.ui.exercise.toVisual
import com.rally.tracker.domain.targetLabel
import com.rally.tracker.ui.exercise.ExerciseCatalog
import com.rally.tracker.ui.exercise.ExerciseThumbnail
import com.rally.tracker.ui.exercise.muscleSummary
import com.rally.tracker.ui.theme.Accent
import com.rally.tracker.ui.theme.RallyColors
import com.rally.tracker.ui.theme.RallyShapes
import com.rally.tracker.ui.theme.RallyType
import com.rally.tracker.ui.theme.Spacing

/**
 * Searchable list of exercises. When [onCreate] is provided and the search text doesn't match an
 * existing exercise, a "Create" row is offered with a type choice. When [onPickLibrary] is provided,
 * matching exercises from the bundled database are listed under the user's own.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExercisePickerSheet(
    title: String,
    exercises: List<ExerciseEntity>,
    onPick: (ExerciseEntity) -> Unit,
    onDismiss: () -> Unit,
    excludeIds: Set<String> = emptySet(),
    onCreate: ((String, ExerciseType) -> Unit)? = null,
    onPickLibrary: ((LibraryExercise) -> Unit)? = null,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(query, exercises, excludeIds) {
        exercises.filter { it.id !in excludeIds && it.name.contains(query.trim(), ignoreCase = true) }
    }
    val exactMatch = exercises.any { it.name.equals(query.trim(), ignoreCase = true) }
    val ownIds = remember(exercises) { exercises.map { it.id }.toSet() }
    val libraryMatches = remember(query, ownIds, onPickLibrary != null) {
        if (onPickLibrary == null || query.isBlank()) {
            emptyList()
        } else {
            ExerciseLibrary.search(query).filter { it.exerciseId !in ownIds && it.exerciseId !in excludeIds }.take(60)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberFullSheetState(),
        shape = RallyShapes.Sheet,
        containerColor = RallyColors.Surface,
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.9f).imePadding()) {
            Text(title, style = RallyType.Title, modifier = Modifier.padding(horizontal = Spacing.screen))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(Spacing.screen),
                placeholder = { Text("Search exercises", style = RallyType.Body.copy(color = RallyColors.TextSecondaryAccessible)) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = RallyColors.TextSecondary) },
                singleLine = true,
                textStyle = RallyType.Body,
                shape = RallyShapes.Button,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedBorderColor = RallyColors.Background,
                    focusedBorderColor = RallyColors.Sky,
                    unfocusedContainerColor = RallyColors.Background,
                    focusedContainerColor = RallyColors.Surface,
                ),
            )
            LazyColumn(Modifier.fillMaxWidth()) {
                if (onCreate != null && query.isNotBlank() && !exactMatch) {
                    item(key = "create") {
                        var menuOpen by remember { mutableStateOf(false) }
                        GroupRow(
                            title = "Create “${query.trim()}”",
                            subtitle = "Choose how it's tracked",
                            titleColor = RallyColors.SkyInk,
                            leading = { IconBadge(Icons.Rounded.Add, Accent.Sky) },
                            onClick = { menuOpen = true },
                        )
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            ExerciseType.entries.forEach { type ->
                                DropdownMenuItem(
                                    text = { Text(type.label, style = RallyType.Body) },
                                    onClick = {
                                        menuOpen = false
                                        onCreate(query.trim(), type)
                                    },
                                )
                            }
                        }
                        RowDivider(startIndent = 64.dp)
                    }
                }
                items(filtered, key = { it.id }) { exercise ->
                    GroupRow(
                        title = exercise.name,
                        subtitle = listOfNotNull(exercise.targetLabel(), ExerciseCatalog.forId(exercise.id)?.muscleSummary()).joinToString(" · "),
                        leading = { ExerciseThumbnail(exercise.id, Accent.Sky, size = 44.dp) },
                        onClick = { onPick(exercise) },
                    )
                    RowDivider(startIndent = 72.dp)
                }
                if (onPickLibrary != null) {
                    item(key = "db-header") {
                        Text(
                            if (query.isBlank()) {
                                "Type to search ${ExerciseLibrary.all.size} more exercises in the database"
                            } else {
                                "From the exercise database · ${libraryMatches.size}${if (libraryMatches.size == 60) "+" else ""}"
                            },
                            style = RallyType.Caption,
                            modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.m),
                        )
                    }
                    items(libraryMatches, key = { "db-" + it.id }) { item ->
                        GroupRow(
                            title = item.name,
                            subtitle = listOf(item.toVisual().muscleSummary(), item.equipmentLabel).joinToString(" · "),
                            leading = { ExerciseThumbnail(item.exerciseId, Accent.Sky, size = 44.dp) },
                            onClick = { onPickLibrary(item) },
                        )
                        RowDivider(startIndent = 72.dp)
                    }
                }
                if (filtered.isEmpty() && libraryMatches.isEmpty() && onCreate == null) {
                    item { EmptyState("No matches", "Try a different search.") }
                }
            }
        }
    }
}

val ExerciseType.label: String
    get() = when (this) {
        ExerciseType.WEIGHT -> "Weight × reps"
        ExerciseType.BODYWEIGHT -> "Bodyweight reps"
        ExerciseType.TIMED -> "Timed (seconds)"
        ExerciseType.CARDIO -> "Cardio (minutes)"
    }

