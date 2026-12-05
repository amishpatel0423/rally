package com.rally.tracker.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.rally.tracker.ui.theme.RallyColors
import com.rally.tracker.ui.theme.RallyType

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = true,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RallyColors.Surface,
        title = { Text(title, style = RallyType.Title) },
        text = { Text(message, style = RallyType.Body) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmLabel, style = RallyType.Headline.copy(color = if (destructive) RallyColors.CoralInk else RallyColors.SkyInk))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", style = RallyType.Headline.copy(color = RallyColors.SkyInk)) }
        },
    )
}
