package com.rally.tracker.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Today
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.serialization.Serializable

@Serializable data object WelcomeRoute
@Serializable data object TodayRoute
@Serializable data object HistoryRoute
@Serializable data object ProgressRoute
@Serializable data object PlanRoute
@Serializable data object SettingsRoute
@Serializable data object ShowcaseRoute
@Serializable data class DayDetailRoute(val dayId: String)
@Serializable data class SessionEditorRoute(val sessionId: String)
@Serializable data object ScheduleRoute
@Serializable data object ExerciseLibraryRoute
@Serializable data object CoachRoute
@Serializable data object HabitsRoute
/** [habitId] null makes a new habit, optionally from [template] (an index into the habit ideas). */
@Serializable data class HabitEditorRoute(val habitId: String? = null, val template: Int = -1)
@Serializable data object PhysioEditorRoute
@Serializable data object HabitCalendarRoute

enum class Tab(val route: Any, val label: String, val icon: ImageVector) {
    Today(TodayRoute, "Today", Icons.Rounded.Today),
    History(HistoryRoute, "History", Icons.Rounded.History),
    Progress(ProgressRoute, "Progress", Icons.Rounded.Insights),
    Plan(PlanRoute, "Plan", Icons.Rounded.CalendarMonth),
}
