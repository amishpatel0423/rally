package com.rally.tracker.ui.settings

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rally.tracker.data.coach.ClaudeCoach
import com.rally.tracker.data.prefs.DevicePrefs
import com.rally.tracker.data.prefs.GymLocation
import com.rally.tracker.location.PlaceDetector
import com.rally.tracker.ui.coach.shareTrainingSummary
import com.rally.tracker.ui.components.GroupRow
import com.rally.tracker.ui.components.IconBadge
import com.rally.tracker.ui.components.RallyCard
import com.rally.tracker.ui.components.RallySwitch
import com.rally.tracker.ui.components.RowDivider
import com.rally.tracker.ui.components.SectionHeader
import com.rally.tracker.ui.theme.Accent
import com.rally.tracker.ui.theme.RallyColors
import com.rally.tracker.ui.theme.RallyType
import com.rally.tracker.ui.theme.Spacing
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ConnectionsViewModel @Inject constructor(
    private val prefs: DevicePrefs,
    private val coach: ClaudeCoach,
) : ViewModel() {
    val apiKey = prefs.claudeApiKey
    val gym = prefs.gym
    val tagging = prefs.locationTagging

    fun setApiKey(key: String?) = prefs.setClaudeApiKey(key)
    fun setTagging(enabled: Boolean) = prefs.setLocationTagging(enabled)
    fun clearGym() = prefs.setGym(null)

    suspend fun summary(): String = coach.summary()

    /** Saves the current spot as the gym. Returns false when no location is available. */
    suspend fun saveGymHere(context: Context): Boolean {
        val location = PlaceDetector.currentLocation(context) ?: return false
        val name = PlaceDetector.placeName(context, location)
        prefs.setGym(GymLocation(location.latitude, location.longitude, if (name != null) "Gym · $name" else "Gym"))
        return true
    }
}

/** Settings › Claude (coach, API key, share) and Settings › Location (tagging, gym spot). */
@Composable
fun ConnectionsSection(
    snackbarHostState: SnackbarHostState,
    onOpenCoach: () -> Unit,
    viewModel: ConnectionsViewModel = hiltViewModel(),
) {
    val apiKey by viewModel.apiKey.collectAsStateWithLifecycle()
    val gym by viewModel.gym.collectAsStateWithLifecycle()
    val tagging by viewModel.tagging.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var editingKey by rememberSaveable { mutableStateOf(false) }
    var afterPermission by rememberSaveable { mutableStateOf<String?>(null) }

    fun saveGym() = scope.launch {
        val ok = viewModel.saveGymHere(context)
        snackbarHostState.showSnackbar(if (ok) "Gym saved. Workouts here will be labelled Gym." else "Couldn't get your location. Turn on location and try again.")
    }

    val requestLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val granted = result.values.any { it }
        when (afterPermission) {
            "tag" -> viewModel.setTagging(granted)
            "gym" -> if (granted) saveGym()
        }
        afterPermission = null
        if (!granted) scope.launch { snackbarHostState.showSnackbar("Location permission is needed for this") }
    }

    Column {
        SectionHeader("Claude")
        RallyCard(contentPadding = PaddingValues(0.dp)) {
            GroupRow(
                title = "Ask Claude about my training",
                subtitle = "Chat about progress, plateaus and your plan",
                leading = { IconBadge(Icons.Rounded.AutoAwesome, Accent.Grape) },
                onClick = onOpenCoach,
            )
            RowDivider(startIndent = 64.dp)
            GroupRow(
                title = "Send summary to Claude app",
                subtitle = "Share your plan and last 8 weeks; no key needed",
                leading = { IconBadge(Icons.Rounded.Share, Accent.Grape) },
                onClick = { scope.launch { shareTrainingSummary(context, viewModel.summary()) } },
            )
            RowDivider(startIndent = 64.dp)
            GroupRow(
                title = "Claude API key",
                subtitle = apiKey?.let { "Saved on this phone · ends ${it.takeLast(4)}" } ?: "Needed for in-app chat · console.anthropic.com",
                leading = { IconBadge(Icons.Rounded.Key, Accent.Sunshine) },
                onClick = { editingKey = true },
            )
        }

        SectionHeader("Location")
        RallyCard(contentPadding = PaddingValues(0.dp)) {
            GroupRow(
                title = "Tag workouts with location",
                subtitle = "Labels each workout “Gym” or the town. Checked only when Rally is open.",
                leading = { IconBadge(Icons.Rounded.LocationOn, Accent.Mint) },
                onClick = {
                    if (tagging) {
                        viewModel.setTagging(false)
                    } else if (PlaceDetector.hasPermission(context)) {
                        viewModel.setTagging(true)
                    } else {
                        afterPermission = "tag"
                        requestLocation.launch(PlaceDetector.permissions)
                    }
                },
            ) { RallySwitch(tagging) }
            RowDivider(startIndent = 64.dp)
            GroupRow(
                title = if (gym == null) "Set my gym to where I am now" else (gym?.label ?: "Gym"),
                subtitle = if (gym == null) "Today shows “At the gym” when you're here" else "Tap to move it here",
                leading = { IconBadge(Icons.Rounded.FitnessCenter, Accent.Mint) },
                onClick = {
                    if (PlaceDetector.hasPermission(context)) {
                        saveGym()
                    } else {
                        afterPermission = "gym"
                        requestLocation.launch(PlaceDetector.permissions)
                    }
                },
            )
            if (gym != null) {
                RowDivider(startIndent = 64.dp)
                GroupRow(
                    title = "Forget gym location",
                    titleColor = RallyColors.CoralInk,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = viewModel::clearGym,
                )
            }
        }
    }

    if (editingKey) {
        ApiKeyDialog(
            current = apiKey,
            onSave = {
                viewModel.setApiKey(it)
                editingKey = false
            },
            onDismiss = { editingKey = false },
        )
    }
}

@Composable
private fun ApiKeyDialog(current: String?, onSave: (String?) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RallyColors.Surface,
        title = { Text("Claude API key", style = RallyType.Title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                Text(
                    "Create a key at console.anthropic.com › API keys and paste it here. It stays on this phone, " +
                        "is not included in backups, and is used only when you ask Claude a question. Usage is billed to your Anthropic account.",
                    style = RallyType.Caption,
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    placeholder = { Text(if (current != null) "•••• ${current.takeLast(4)}" else "sk-ant-…") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(text.ifBlank { current }) }) { Text("Save", style = RallyType.Headline.copy(color = RallyColors.SkyInk)) }
        },
        dismissButton = {
            if (current != null) {
                TextButton(onClick = { onSave(null) }) { Text("Remove key", style = RallyType.Headline.copy(color = RallyColors.CoralInk)) }
            } else {
                TextButton(onClick = onDismiss) { Text("Cancel", style = RallyType.Headline.copy(color = RallyColors.SkyInk)) }
            }
        },
    )
}
