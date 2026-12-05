package com.rally.tracker.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rally.tracker.data.DateProvider
import com.rally.tracker.data.db.DaySummary
import com.rally.tracker.data.db.REST_DAY_SESSION_ID
import com.rally.tracker.data.db.ScheduleEntity
import com.rally.tracker.data.db.SessionEntity
import com.rally.tracker.data.prefs.SettingsRepository
import com.rally.tracker.data.repo.PlanRepository
import com.rally.tracker.data.repo.WorkoutRepository
import com.rally.tracker.domain.ScheduleResolver
import com.rally.tracker.domain.WeightUnit
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

enum class HistoryMode { LIST, CALENDAR }

/** A workout the schedule plans for a day that hasn't been logged yet. */
data class ProjectedWorkout(
    val date: LocalDate,
    val sessionId: String,
    val sessionName: String,
    val colorToken: String,
)

data class HistoryUiState(
    val loading: Boolean = true,
    val days: List<DaySummary> = emptyList(),
    val unit: WeightUnit = WeightUnit.LB,
    val mode: HistoryMode = HistoryMode.LIST,
    val month: YearMonth = YearMonth.now(),
    val today: LocalDate = LocalDate.now(),
    /** Planned workouts from today onward, soonest first, covering at least the shown month. */
    val projected: List<ProjectedWorkout> = emptyList(),
) {
    val byDate: Map<LocalDate, DaySummary> by lazy { days.associateBy { LocalDate.parse(it.date) } }
    val projectedByDate: Map<LocalDate, ProjectedWorkout> by lazy { projected.associateBy { it.date } }

    /** The next few workouts to do, whatever month is shown. */
    val upNext: List<ProjectedWorkout> get() = projected.take(UP_NEXT_COUNT)

    companion object {
        const val UP_NEXT_COUNT = 5
    }
}

/** How far ahead "Up next" looks, so it still fills in when the shown month is ending. */
private const val LOOKAHEAD_DAYS = 30L

/**
 * Planned workouts from [today] through [through]. Days already logged are left out, and today
 * follows the user's manual switch (another session, or a rest day) when there is one.
 */
internal fun projectWorkouts(
    today: LocalDate,
    through: LocalDate,
    schedule: ScheduleEntity?,
    sessions: List<SessionEntity>,
    loggedDates: Set<LocalDate>,
    todaySwitch: String?,
): List<ProjectedWorkout> {
    if (schedule == null) return emptyList()
    val byId = sessions.associateBy { it.id }
    return ScheduleResolver.upcoming(today, through, schedule).mapNotNull { (date, scheduledId) ->
        if (date in loggedDates) return@mapNotNull null
        val id = if (date == today && todaySwitch != null) todaySwitch else scheduledId
        val session = byId[id] ?: return@mapNotNull null
        ProjectedWorkout(date, session.id, session.name, session.colorToken)
    }.let { list ->
        // A switch can turn a rest day into a training day; upcoming() only returns scheduled days.
        val switched = todaySwitch?.takeIf { it != REST_DAY_SESSION_ID && today !in loggedDates }?.let { byId[it] }
        if (switched != null && list.none { it.date == today }) {
            listOf(ProjectedWorkout(today, switched.id, switched.name, switched.colorToken)) + list
        } else {
            list
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HistoryViewModel @Inject constructor(
    workouts: WorkoutRepository,
    plan: PlanRepository,
    settings: SettingsRepository,
    private val dates: DateProvider,
) : ViewModel() {
    private val mode = MutableStateFlow(HistoryMode.LIST)
    private val month = MutableStateFlow(YearMonth.from(dates.today()))

    /** Today's date and the session id the user switched today to, if any. */
    private val todayContext = dates.todayFlow().flatMapLatest { today ->
        workouts.dayByDate(today).map { day -> today to day?.sessionId }
    }

    private val planContext = combine(plan.schedule, plan.sessions, todayContext) { schedule, sessions, todayCtx ->
        Triple(schedule, sessions, todayCtx)
    }

    val state: StateFlow<HistoryUiState> = combine(
        workouts.daySummaries,
        settings.settings,
        mode,
        month,
        planContext,
    ) { days, appSettings, m, ym, (schedule, sessions, todayCtx) ->
        val (today, todaySwitch) = todayCtx
        val through = maxOf(ym.atEndOfMonth(), today.plusDays(LOOKAHEAD_DAYS))
        val logged = days.mapTo(HashSet()) { LocalDate.parse(it.date) }
        val projected = projectWorkouts(today, through, schedule, sessions, logged, todaySwitch)
        HistoryUiState(false, days, appSettings.unit, m, ym, today, projected)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState())

    fun setMode(newMode: HistoryMode) = mode.update { newMode }

    fun shiftMonth(delta: Long) = month.update { it.plusMonths(delta) }
}
