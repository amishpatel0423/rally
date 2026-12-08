package com.rally.tracker.ui.navigation

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.rally.tracker.MainViewModel
import com.rally.tracker.notifications.Notifications
import com.rally.tracker.ui.components.FitText
import com.rally.tracker.ui.components.PrCelebration
import com.rally.tracker.ui.components.PrCelebrationOverlay
import com.rally.tracker.ui.components.RestTimerPill
import com.rally.tracker.ui.coach.CoachScreen
import com.rally.tracker.ui.exercise.ExerciseLibraryScreen
import com.rally.tracker.ui.history.DayDetailScreen
import com.rally.tracker.ui.history.HistoryScreen
import com.rally.tracker.ui.log.LogSheetResult
import com.rally.tracker.ui.plan.PlanScreen
import com.rally.tracker.ui.plan.ScheduleScreen
import com.rally.tracker.ui.plan.PhysioEditorScreen
import com.rally.tracker.ui.habits.HabitsScreen
import com.rally.tracker.ui.habits.HabitCalendarScreen
import com.rally.tracker.ui.habits.HabitEditorScreen
import com.rally.tracker.ui.plan.SessionEditorScreen
import com.rally.tracker.ui.progress.ProgressScreen
import com.rally.tracker.ui.settings.DriveRestoreOffer
import com.rally.tracker.ui.settings.SettingsScreen
import com.rally.tracker.ui.showcase.ThemeShowcaseScreen
import com.rally.tracker.ui.theme.RallyColors
import com.rally.tracker.ui.theme.RallyShapes
import com.rally.tracker.ui.theme.RallyType
import com.rally.tracker.ui.today.TodayScreen
import com.rally.tracker.ui.welcome.WelcomeScreen
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val UNDO_WINDOW_MS = 5_000L

@Composable
fun RallyRoot(mainViewModel: MainViewModel) {
    val welcomeDone by mainViewModel.welcomeDone.collectAsStateWithLifecycle()
    val pendingExerciseId by mainViewModel.pendingExerciseId.collectAsStateWithLifecycle()
    val pendingBpEntry by mainViewModel.pendingBpEntry.collectAsStateWithLifecycle()
    val profile by mainViewModel.profile.collectAsStateWithLifecycle()
    val restTimer by mainViewModel.restTimerState.collectAsStateWithLifecycle()
    when (welcomeDone) {
        null -> {
            Box(Modifier.fillMaxSize())
            return
        }
        false -> {
            WelcomeScreen()
            return
        }
        true -> Unit
    }
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val backStack by navController.currentBackStackEntryAsState()
    val destination = backStack?.destination
    val showTabs = Tab.entries.any { tab -> destination?.hierarchy?.any { it.hasRoute(tab.route::class) } == true }

    // "Deleted · Undo" snackbar, shown for 5 seconds.
    LaunchedEffect(Unit) {
        mainViewModel.undoEvents.collect { event ->
            launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                val result = withTimeoutOrNull(UNDO_WINDOW_MS) {
                    snackbarHostState.showSnackbar(event.message, actionLabel = "Undo", duration = SnackbarDuration.Indefinite)
                }
                if (result == null) snackbarHostState.currentSnackbarData?.dismiss()
                if (result == SnackbarResult.ActionPerformed) mainViewModel.undo(event)
            }
        }
    }

    fun showMessage(message: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Short)
        }
    }

    val openSettings = { navController.navigate(SettingsRoute) }
    val requestNotifications = rememberNotificationPermissionRequest()
    var celebration by remember { mutableStateOf<PrCelebration?>(null) }

    val onLogged: (LogSheetResult) -> Unit = { result ->
        when (result) {
            is LogSheetResult.Skipped -> showMessage("Marked as skipped for today")
            is LogSheetResult.Saved -> {
                if (result.result.isPr) celebration = PrCelebration(result.exerciseName)
                mainViewModel.onExerciseSaved(onStarted = requestNotifications)
            }
        }
    }

    DriveRestoreOffer(snackbarHostState)

    // A tapped blood pressure reminder opens Progress, where the card opens the reading form.
    val context = LocalContext.current
    LaunchedEffect(pendingBpEntry) {
        if (pendingBpEntry) {
            // "Log reading" is an action button, which doesn't clear the notification by itself.
            Notifications.cancel(context, Notifications.ID_BP_REMINDER)
            navController.navigate(ProgressRoute) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    Scaffold(
        containerColor = RallyColors.Background,
        contentWindowInsets = WindowInsets(0),
        snackbarHost = {
            SnackbarHost(snackbarHostState) { data ->
                Snackbar(
                    data,
                    shape = RallyShapes.Button,
                    containerColor = if (RallyColors.palette.isDark) RallyColors.SurfaceHigh else RallyColors.TextPrimary,
                    contentColor = if (RallyColors.palette.isDark) RallyColors.TextPrimary else RallyColors.Surface,
                    actionColor = Color(0xFF7DBBFF),
                )
            }
        },
        bottomBar = {
            if (showTabs) {
                RallyTabBar(navController, isSelected = { tab -> destination?.hierarchy?.any { it.hasRoute(tab.route::class) } == true })
            }
        },
    ) { inner ->
        NavHost(
            navController = navController,
            startDestination = TodayRoute,
            modifier = Modifier.padding(inner).consumeWindowInsets(inner),
        ) {
            composable<TodayRoute> {
                TodayScreen(
                    onOpenSettings = openSettings,
                    onLogged = onLogged,
                    pendingExerciseId = pendingExerciseId,
                    onPendingConsumed = mainViewModel::consumePendingExercise,
                    onOpenHabits = { navController.navigate(HabitsRoute) },
                    onOpenHabitCalendar = { navController.navigate(HabitCalendarRoute) },
                )
            }
            composable<HistoryRoute> {
                HistoryScreen(
                    onOpenDay = { navController.navigate(DayDetailRoute(it)) },
                    onOpenSettings = openSettings,
                    profilePhoto = profile?.photoUrl,
                    profileName = profile?.displayName,
                )
            }
            composable<DayDetailRoute> { DayDetailScreen(onBack = { navController.popBackStack() }, onLogged = onLogged) }
            composable<ProgressRoute> {
                ProgressScreen(
                    onOpenSettings = openSettings,
                    onOpenCoach = { navController.navigate(CoachRoute) },
                    profilePhoto = profile?.photoUrl,
                    profileName = profile?.displayName,
                    openBpEntry = pendingBpEntry,
                    onBpEntryOpened = mainViewModel::consumePendingBpEntry,
                )
            }
            composable<PlanRoute> {
                PlanScreen(
                    onOpenSession = { navController.navigate(SessionEditorRoute(it)) },
                    onOpenSchedule = { navController.navigate(ScheduleRoute) },
                    onOpenLibrary = { navController.navigate(ExerciseLibraryRoute) },
                    onOpenPhysio = { navController.navigate(PhysioEditorRoute) },
                    onOpenHabits = { navController.navigate(HabitsRoute) },
                    onOpenSettings = openSettings,
                    profilePhoto = profile?.photoUrl,
                    profileName = profile?.displayName,
                )
            }
            composable<SessionEditorRoute> { SessionEditorScreen(onBack = { navController.popBackStack() }) }
            composable<ScheduleRoute> { ScheduleScreen(onBack = { navController.popBackStack() }) }
            composable<ExerciseLibraryRoute> { ExerciseLibraryScreen(onBack = { navController.popBackStack() }) }
            composable<PhysioEditorRoute> { PhysioEditorScreen(onBack = { navController.popBackStack() }) }
            composable<HabitsRoute> {
                HabitsScreen(
                    onBack = { navController.popBackStack() },
                    onOpenHabit = { navController.navigate(HabitEditorRoute(habitId = it)) },
                    onNewHabit = { navController.navigate(HabitEditorRoute(template = it)) },
                    onOpenCalendar = { navController.navigate(HabitCalendarRoute) },
                )
            }
            composable<HabitCalendarRoute> { HabitCalendarScreen(onBack = { navController.popBackStack() }) }
            composable<HabitEditorRoute> { HabitEditorScreen(onBack = { navController.popBackStack() }) }
            composable<SettingsRoute> {
                SettingsScreen(
                    onBack = { navController.popBackStack() },
                    onOpenDesignSystem = { navController.navigate(ShowcaseRoute) },
                    onOpenCoach = { navController.navigate(CoachRoute) },
                )
            }
            composable<CoachRoute> {
                CoachScreen(onBack = { navController.popBackStack() }, onOpenSettings = openSettings)
            }
            composable<ShowcaseRoute> { ThemeShowcaseScreen(onBack = { navController.popBackStack() }) }
        }
        RestTimerPill(
            timer = restTimer,
            onAddTime = mainViewModel::addRestTime,
            onStop = mainViewModel::stopRestTimer,
            modifier = Modifier.fillMaxSize().padding(inner).wrapContentSize(Alignment.BottomCenter),
        )
        PrCelebrationOverlay(celebration, onDone = { celebration = null })
    }
}

@Composable
private fun RallyTabBar(navController: NavHostController, isSelected: (Tab) -> Boolean) {
    Box {
        NavigationBar(containerColor = RallyColors.Surface, tonalElevation = 0.dp) {
            Tab.entries.forEach { tab ->
                NavigationBarItem(
                    selected = isSelected(tab),
                    onClick = {
                        navController.navigate(tab.route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    icon = { Icon(tab.icon, contentDescription = null) },
                    label = { FitText(tab.label, style = RallyType.Caption.copy(color = LocalContentColor.current)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = RallyColors.SkyInk,
                        selectedTextColor = RallyColors.SkyInk,
                        unselectedIconColor = RallyColors.TextSecondaryAccessible,
                        unselectedTextColor = RallyColors.TextSecondaryAccessible,
                        indicatorColor = RallyColors.Sky.copy(alpha = 0.12f),
                    ),
                )
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = RallyColors.Divider)
    }
}

/**
 * Returns a callback that asks for the notification permission (Android 13+) the first time it's
 * needed in this session, so rest-timer and reminder notifications can be shown.
 */
@Composable
fun rememberNotificationPermissionRequest(): () -> Unit {
    val context = LocalContext.current
    var asked by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    return remember(launcher) {
        {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !asked && !Notifications.canPost(context)) {
                asked = true
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
