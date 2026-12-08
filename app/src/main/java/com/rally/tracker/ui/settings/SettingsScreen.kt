package com.rally.tracker.ui.settings

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Scale
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rally.tracker.BuildConfig
import com.rally.tracker.data.prefs.ThemeMode
import com.rally.tracker.domain.WeightUnit
import com.rally.tracker.ui.components.ConfirmDialog
import com.rally.tracker.ui.components.GroupRow
import com.rally.tracker.ui.components.IconBadge
import com.rally.tracker.ui.components.LargeTitleScaffold
import com.rally.tracker.ui.components.ProfileAvatar
import com.rally.tracker.ui.components.RallyCard
import com.rally.tracker.ui.components.RallySwitch
import com.rally.tracker.ui.components.RowDivider
import com.rally.tracker.ui.components.SectionHeader
import com.rally.tracker.ui.components.Segmented
import com.rally.tracker.ui.navigation.rememberNotificationPermissionRequest
import com.rally.tracker.ui.theme.Accent
import com.rally.tracker.ui.theme.RallyColors
import com.rally.tracker.ui.theme.RallyType
import com.rally.tracker.ui.theme.Spacing
import com.rally.tracker.ui.welcome.GoogleSignInButton
import com.rally.tracker.ui.welcome.SignInViewModel
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val restOptions = listOf(60, 90, 120)

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenDesignSystem: () -> Unit,
    onOpenCoach: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
    signInViewModel: SignInViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val signIn by signInViewModel.state.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    var confirmSignOut by rememberSaveable { mutableStateOf(false) }
    var editingTime by rememberSaveable { mutableStateOf(false) }
    var editingAge by rememberSaveable { mutableStateOf(false) }
    var editingBpReminders by rememberSaveable { mutableStateOf(false) }
    val settings = state.settings
    val snackbarHostState = remember { SnackbarHostState() }
    val requestNotifications = rememberNotificationPermissionRequest()

    LargeTitleScaffold(title = "Settings", onBack = onBack, snackbarHostState = snackbarHostState) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, top = padding.calculateTopPadding(), bottom = Spacing.xxl),
        ) {
            // Profile
            item {
                val profile = state.profile
                RallyCard {
                    if (profile != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ProfileAvatar(profile.photoUrl, profile.displayName, onClick = {}, size = 56.dp)
                            Spacer(Modifier.size(Spacing.m))
                            Column(Modifier.weight(1f)) {
                                Text(profile.displayName, style = RallyType.Title)
                                Text(profile.email, style = RallyType.Caption)
                            }
                        }
                    } else {
                        Text("Not signed in", style = RallyType.Title)
                        Text("Sign in to show your name and photo, and to tag backups with your account.", style = RallyType.Caption)
                        Spacer(Modifier.size(Spacing.m))
                        signIn.error?.let {
                            Text(it, style = RallyType.Caption.copy(color = RallyColors.WarningInk), modifier = Modifier.padding(bottom = Spacing.s))
                        }
                        GoogleSignInButton(busy = signIn.busy, onClick = { activity?.let(signInViewModel::signIn) })
                    }
                }
            }
            if (state.profile != null) {
                item {
                    Spacer(Modifier.size(Spacing.cardGap))
                    RallyCard(contentPadding = PaddingValues(0.dp)) {
                        GroupRow(
                            title = "Sign out",
                            subtitle = "Your workouts stay on this phone",
                            titleColor = RallyColors.CoralInk,
                            leading = { IconBadge(Icons.AutoMirrored.Rounded.Logout, Accent.Coral) },
                            onClick = { confirmSignOut = true },
                        )
                    }
                }
            }

            // Theme
            item { SectionHeader("Appearance") }
            item {
                RallyCard(contentPadding = PaddingValues(0.dp)) {
                    GroupRow(
                        title = "Theme",
                        subtitle = if (settings.themeMode == ThemeMode.SYSTEM) "Matches your phone's dark mode setting" else null,
                        leading = { IconBadge(Icons.Rounded.DarkMode, Accent.Grape) },
                    )
                    Row(Modifier.fillMaxWidth().padding(start = 64.dp, end = Spacing.l, bottom = Spacing.m)) {
                        Segmented(
                            options = ThemeMode.entries,
                            selected = settings.themeMode,
                            label = { it.label },
                            onSelect = viewModel::setThemeMode,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            item { SectionHeader("Health") }
            item {
                val age = settings.age(viewModel.today())
                RallyCard(contentPadding = PaddingValues(0.dp)) {
                    GroupRow(
                        title = "Age",
                        subtitle = "Used to show which blood pressure ranges apply to you",
                        leading = { IconBadge(Icons.Rounded.Cake, Accent.Coral) },
                        onClick = { editingAge = true },
                    ) {
                        Text(age?.let { "$it" } ?: "Add", style = RallyType.Headline.copy(color = RallyColors.SkyInk))
                    }
                    RowDivider(startIndent = 64.dp)
                    GroupRow(
                        title = "Blood pressure reminders",
                        subtitle = com.rally.tracker.domain.BpReminders.summary(settings.bpReminder),
                        leading = { IconBadge(Icons.Rounded.MonitorHeart, Accent.Coral) },
                        onClick = { editingBpReminders = true },
                    ) {
                        RallySwitch(settings.bpReminder.enabled)
                    }
                }
            }

            // Units and timer
            item { SectionHeader("Workout") }
            item {
                RallyCard(contentPadding = PaddingValues(0.dp)) {
                    GroupRow(title = "Units", leading = { IconBadge(Icons.Rounded.Scale, Accent.Sky) }) {
                        Segmented(
                            options = WeightUnit.entries,
                            selected = settings.unit,
                            label = { it.label },
                            onSelect = viewModel::setUnit,
                        )
                    }
                    RowDivider(startIndent = 64.dp)
                    GroupRow(
                        title = "Rest timer",
                        subtitle = "Starts after you save an exercise",
                        leading = { IconBadge(Icons.Rounded.Timer, Accent.Mint) },
                        onClick = { viewModel.setRestTimerEnabled(!settings.restTimerEnabled) },
                    ) {
                        RallySwitch(settings.restTimerEnabled)
                    }
                    if (settings.restTimerEnabled) {
                        Row(Modifier.fillMaxWidth().padding(start = 64.dp, end = Spacing.l, bottom = Spacing.m)) {
                            Segmented(
                                options = restOptions,
                                selected = settings.restSeconds,
                                label = { "$it sec" },
                                onSelect = viewModel::setRestSeconds,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }

            // Reminders
            item { SectionHeader("Reminders") }
            item {
                RallyCard(contentPadding = PaddingValues(0.dp)) {
                    GroupRow(
                        title = "Workout reminder",
                        subtitle = "On scheduled days",
                        leading = { IconBadge(Icons.Rounded.Alarm, Accent.Sunshine) },
                        onClick = {
                            val enable = !settings.reminderEnabled
                            viewModel.setReminder(enable, settings.reminderHour, settings.reminderMinute)
                            if (enable) requestNotifications()
                        },
                    ) {
                        RallySwitch(settings.reminderEnabled)
                    }
                    if (settings.reminderEnabled) {
                        RowDivider(startIndent = 64.dp)
                        GroupRow(
                            title = "Time",
                            modifier = Modifier.padding(start = 48.dp),
                            onClick = { editingTime = true },
                        ) {
                            Text(
                                LocalTime.of(settings.reminderHour, settings.reminderMinute)
                                    .format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)),
                                style = RallyType.Body.copy(color = RallyColors.SkyInk, fontWeight = FontWeight.SemiBold),
                            )
                        }
                    }
                }
            }

            item { ConnectionsSection(snackbarHostState, onOpenCoach) }

            item { DriveBackupSection(snackbarHostState) }

            item { BackupSection(snackbarHostState) }

            // About
            item { SectionHeader("About") }
            item {
                RallyCard(contentPadding = PaddingValues(0.dp)) {
                    GroupRow(
                        title = "Rally",
                        subtitle = "Version ${BuildConfig.VERSION_NAME} · Your data stays on this phone unless you share it",
                        leading = { IconBadge(Icons.Rounded.Info, Accent.Grape) },
                    )
                    RowDivider(startIndent = 64.dp)
                    GroupRow(
                        title = "Design system",
                        leading = { IconBadge(Icons.Rounded.Palette, Accent.Coral) },
                        onClick = onOpenDesignSystem,
                    )
                }
            }
        }
    }

    if (confirmSignOut) {
        ConfirmDialog(
            title = "Sign out?",
            message = "Your name and photo are removed from Rally. All of your workouts stay on this phone.",
            confirmLabel = "Sign out",
            onConfirm = {
                confirmSignOut = false
                activity?.let(viewModel::signOut)
            },
            onDismiss = { confirmSignOut = false },
        )
    }

    if (editingTime) {
        ReminderTimeDialog(
            hour = settings.reminderHour,
            minute = settings.reminderMinute,
            onConfirm = { h, m ->
                editingTime = false
                viewModel.setReminder(true, h, m)
            },
            onDismiss = { editingTime = false },
        )
    }

    if (editingBpReminders) {
        com.rally.tracker.ui.health.BpReminderDialog(
            current = settings.bpReminder,
            onSave = {
                editingBpReminders = false
                viewModel.setBpReminder(it)
            },
            onDismiss = { editingBpReminders = false },
            requestNotifications = requestNotifications,
        )
    }
    if (editingAge) {
        com.rally.tracker.ui.health.AgeDialog(
            current = settings.age(viewModel.today()),
            onSave = { age ->
                editingAge = false
                viewModel.setAge(age)
            },
            onDismiss = { editingAge = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderTimeDialog(hour: Int, minute: Int, onConfirm: (Int, Int) -> Unit, onDismiss: () -> Unit) {
    val timeState = rememberTimePickerState(initialHour = hour, initialMinute = minute)
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RallyColors.Surface,
        title = { Text("Reminder time", style = RallyType.Title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                TimeInput(state = timeState)
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = { onConfirm(timeState.hour, timeState.minute) }) {
                Text("Save", style = RallyType.Headline.copy(color = RallyColors.SkyInk))
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                Text("Cancel", style = RallyType.Headline.copy(color = RallyColors.SkyInk))
            }
        },
    )
}
