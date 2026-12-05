package com.rally.tracker.ui.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rally.tracker.data.seed.PhysioItem
import com.rally.tracker.ui.components.ConfirmDialog
import com.rally.tracker.ui.components.GroupRow
import com.rally.tracker.ui.components.LargeTitleScaffold
import com.rally.tracker.ui.components.PrimaryButton
import com.rally.tracker.ui.components.RallyCard
import com.rally.tracker.ui.components.RowDivider
import com.rally.tracker.ui.habits.PhysioEditorViewModel
import com.rally.tracker.ui.theme.Accent
import com.rally.tracker.ui.theme.RallyColors
import com.rally.tracker.ui.theme.RallyShapes
import com.rally.tracker.ui.theme.RallyType
import com.rally.tracker.ui.theme.Spacing

/** Plan → Physio exercises: add, edit, reorder and remove the daily physio checklist. */
@Composable
fun PhysioEditorScreen(onBack: () -> Unit, viewModel: PhysioEditorViewModel = hiltViewModel()) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    // Key of the item being edited; "" for a new one.
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    val list = items.orEmpty()

    LargeTitleScaffold(title = "Physio exercises", onBack = onBack) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, top = padding.calculateTopPadding(), bottom = Spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(Spacing.cardGap),
        ) {
            item {
                Text(
                    "Your daily checklist on Today and the widget. Ticks reset every morning.",
                    style = RallyType.Caption,
                    modifier = Modifier.padding(horizontal = Spacing.xs),
                )
            }
            if (items != null && list.isEmpty()) {
                item {
                    RallyCard {
                        Text("No physio exercises", style = RallyType.Headline)
                        Text("Add the exercises your physio gave you to tick them off each day.", style = RallyType.Caption)
                    }
                }
            }
            if (list.isNotEmpty()) {
                item {
                    RallyCard(contentPadding = PaddingValues(0.dp)) {
                        list.forEachIndexed { i, item ->
                            if (i > 0) RowDivider()
                            GroupRow(
                                title = item.title,
                                subtitle = item.detail.ifBlank { null },
                                onClick = { editing = item.key },
                            ) {
                                IconButton(onClick = { viewModel.move(item.key, -1) }, enabled = i > 0) {
                                    Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Move ${item.title} up", tint = if (i > 0) RallyColors.SkyInk else RallyColors.Divider)
                                }
                                IconButton(onClick = { viewModel.move(item.key, 1) }, enabled = i < list.lastIndex) {
                                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Move ${item.title} down", tint = if (i < list.lastIndex) RallyColors.SkyInk else RallyColors.Divider)
                                }
                            }
                        }
                    }
                }
            }
            item {
                PrimaryButton("Add physio exercise", onClick = { editing = "" }, accent = Accent.Mint, icon = Icons.Rounded.Add)
            }
        }
    }

    editing?.let { key ->
        val item = list.firstOrNull { it.key == key }
        PhysioItemDialog(
            item = item,
            onSave = { title, detail ->
                viewModel.save(item?.key, title, detail)
                editing = null
            },
            onDelete = item?.let { { editing = null; deleting = it.key } },
            onDismiss = { editing = null },
        )
    }
    deleting?.let { key ->
        val item = list.firstOrNull { it.key == key }
        ConfirmDialog(
            title = "Remove ${item?.title ?: "exercise"}?",
            message = "It comes off your daily physio checklist.",
            confirmLabel = "Remove",
            onConfirm = {
                viewModel.delete(key)
                deleting = null
            },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun PhysioItemDialog(item: PhysioItem?, onSave: (String, String) -> Unit, onDelete: (() -> Unit)?, onDismiss: () -> Unit) {
    var title by rememberSaveable { mutableStateOf(item?.title.orEmpty()) }
    var detail by rememberSaveable { mutableStateOf(item?.detail.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RallyColors.Surface,
        title = { Text(if (item == null) "New physio exercise" else "Edit exercise", style = RallyType.Title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                OutlinedTextField(title, { title = it.take(60) }, label = { Text("Exercise") }, placeholder = { Text("e.g. Heel raises") }, singleLine = true, shape = RallyShapes.Button)
                OutlinedTextField(detail, { detail = it.take(120) }, label = { Text("How much") }, placeholder = { Text("e.g. 2 × 15, slowly") }, shape = RallyShapes.Button)
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text("Remove exercise", style = RallyType.Headline.copy(color = RallyColors.CoralInk)) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(title, detail) }, enabled = title.isNotBlank()) {
                Text("Save", style = RallyType.Headline.copy(color = if (title.isNotBlank()) RallyColors.SkyInk else RallyColors.TextSecondaryAccessible))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", style = RallyType.Headline.copy(color = RallyColors.SkyInk)) }
        },
    )
}
