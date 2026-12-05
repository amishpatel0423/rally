package com.rally.tracker.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rally.tracker.data.DateProvider
import com.rally.tracker.data.db.DatedEntry
import com.rally.tracker.data.db.EntryStatus
import com.rally.tracker.data.db.ExerciseEntity
import com.rally.tracker.data.db.REST_DAY_SESSION_ID
import com.rally.tracker.data.library.LibraryExercise
import com.rally.tracker.data.db.SessionEntity
import com.rally.tracker.data.prefs.DevicePrefs
import com.rally.tracker.data.prefs.SettingsRepository
import com.rally.tracker.data.prefs.UserProfile
import com.rally.tracker.data.repo.MetricsRepository
import com.rally.tracker.data.repo.PlanRepository
import com.rally.tracker.data.repo.WorkoutRepository
import com.rally.tracker.data.seed.PhysioItem
import com.rally.tracker.data.seed.SeedPlan
import com.rally.tracker.domain.NextExercisePredictor
import com.rally.tracker.notifications.RestTimerController
import com.rally.tracker.domain.NextPrediction
import com.rally.tracker.domain.Progression
import com.rally.tracker.domain.ScheduleResolver
import com.rally.tracker.domain.Suggestion
import com.rally.tracker.domain.SuggestionReason
import com.rally.tracker.domain.WeightUnit
import com.rally.tracker.domain.summarizeSets
import com.rally.tracker.domain.summarizeTargets
import com.rally.tracker.domain.targetLabel
import com.rally.tracker.ui.theme.Accent
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject

data class ExerciseCardState(
    val exercise: ExerciseEntity,
    val targetLabel: String,
    val lastTime: String?,
    val lastPain: Boolean,
    val suggestion: String?,
    val suggestionReason: SuggestionReason?,
    val todayStatus: EntryStatus?,
    val todaySummary: String?,
    val todayPain: Boolean,
    val todayHasPr: Boolean,
    val todaySetCount: Int,
    /** Logged today but not part of the session plan (a swap or extra). */
    val isExtra: Boolean,
) {
    val isHandled: Boolean get() = todayStatus != null
}

data class PhysioRow(val item: PhysioItem, val done: Boolean)

data class TodayUiState(
    val loading: Boolean = true,
    val date: LocalDate = LocalDate.now(),
    val profile: UserProfile? = null,
    val session: SessionEntity? = null,
    val sessions: List<SessionEntity> = emptyList(),
    val isScheduledSession: Boolean = true,
    val exercises: List<ExerciseCardState> = emptyList(),
    val showWarmup: Boolean = false,
    val physio: List<PhysioRow> = emptyList(),
    val unit: WeightUnit = WeightUnit.LB,
    val nextTraining: String? = null,
    /** Predicted next exercise in today's session. */
    val upNext: NextPrediction? = null,
) {
    val accent: Accent get() = Accent.fromToken(session?.colorToken)
    val plannedCount: Int get() = exercises.count { !it.isExtra }
    val handledCount: Int get() = exercises.count { !it.isExtra && it.isHandled }
    val isRestDay: Boolean get() = session == null
    val doneCount: Int get() = exercises.count { it.todayStatus == EntryStatus.DONE }
    val setCount: Int get() = exercises.sumOf { it.todaySetCount }
    val prCount: Int get() = exercises.count { it.todayHasPr }
    /** Planned exercises not yet logged or skipped. */
    val remainingCount: Int get() = plannedCount - handledCount
    val isFinished: Boolean get() = session != null && doneCount > 0 && remainingCount == 0

    val greeting: String
        get() {
            val name = profile?.firstName?.takeIf { it.isNotBlank() }
            val what = session?.let { "it's ${it.name} day" } ?: "it's a rest day"
            return if (name != null) "Hi $name, $what" else what.replaceFirstChar { it.uppercase() }
        }
}

private data class DayContext(
    val date: LocalDate,
    val session: SessionEntity?,
    val sessions: List<SessionEntity>,
    val isScheduled: Boolean,
    val nextTraining: String?,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TodayViewModel @Inject constructor(
    private val plan: PlanRepository,
    private val workouts: WorkoutRepository,
    private val metrics: MetricsRepository,
    private val settings: SettingsRepository,
    private val restTimer: RestTimerController,
    devicePrefs: DevicePrefs,
    dates: DateProvider,
) : ViewModel() {
    val gym = devicePrefs.gym
    val locationTagging = devicePrefs.locationTagging

    fun setPlace(label: String) {
        viewModelScope.launch { workouts.setPlace(state.value.date, label) }
    }


    private val dayContext: Flow<DayContext> = dates.todayFlow().flatMapLatest { date ->
        combine(workouts.dayByDate(date), plan.schedule, plan.sessions) { day, schedule, sessions ->
            val scheduledId = schedule?.let { ScheduleResolver.sessionIdFor(date, it) }
            // A day row with a session means the user trained (or switched to) that session, or chose a rest day.
            val effectiveId = when (day?.sessionId) {
                REST_DAY_SESSION_ID -> null
                null -> scheduledId
                else -> day.sessionId
            }
            val next = if (effectiveId == null && schedule != null) {
                ScheduleResolver.nextTrainingDay(date, schedule)?.let { (nextDate, id) ->
                    val name = sessions.firstOrNull { it.id == id }?.name ?: return@let null
                    "Next up: $name on ${nextDate.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())}"
                }
            } else {
                null
            }
            DayContext(date, sessions.firstOrNull { it.id == effectiveId }, sessions, effectiveId == scheduledId, next)
        }
    }

    val state: StateFlow<TodayUiState> = dayContext.flatMapLatest { ctx ->
        val planned: Flow<List<ExerciseEntity>> = ctx.session?.let { plan.sessionExercises(it.id) } ?: flowOf(emptyList())
        val core = combine(
            planned,
            workouts.entriesForDate(ctx.date),
            plan.allExercises,
            settings.settings,
        ) { plannedList, todayEntries, allExercises, appSettings ->
            val byId = allExercises.associateBy { it.id }
            val plannedIds = plannedList.map { it.id }.toSet()
            val extras = todayEntries.mapNotNull { e -> byId[e.entry.exerciseId]?.takeIf { it.id !in plannedIds } }
            Triple(plannedList.map { it to false } + extras.distinctBy { it.id }.map { it to true }, todayEntries, appSettings.unit)
        }
        core.flatMapLatest { (list, todayEntries, unit) ->
            val ids = list.map { it.first.id }
            combine(
                workouts.lastDoneBefore(ids, ctx.date),
                metrics.physio(ctx.date),
                settings.dismissedWarmup,
                settings.profile,
                ctx.session?.let { workouts.sessionLogOrder(it.id, ctx.date) } ?: flowOf(emptyList()),
            ) { lastMap, physio, dismissed, profile, history ->
                val todayByExercise = todayEntries.associateBy { it.entry.exerciseId }
                val upNext = NextExercisePredictor.predict(
                    planOrder = list.filter { !it.second }.map { it.first.id },
                    doneToday = todayEntries.sortedBy { it.entry.createdAt }.map { it.entry.exerciseId },
                    history = history,
                )
                TodayUiState(
                    loading = false,
                    date = ctx.date,
                    profile = profile,
                    session = ctx.session,
                    sessions = ctx.sessions,
                    isScheduledSession = ctx.isScheduled,
                    exercises = list.map { (exercise, isExtra) ->
                        cardState(exercise, isExtra, lastMap[exercise.id], todayByExercise[exercise.id], unit)
                    },
                    showWarmup = ctx.session != null && dismissed != warmupKey(ctx.date, ctx.session.id),
                    physio = SeedPlan.physioItems.map { PhysioRow(it, physio[it.key] == true) },
                    unit = unit,
                    nextTraining = ctx.nextTraining,
                    upNext = upNext,
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayUiState())

    /** Exercises offered by "+ Add exercise". */
    val allExercises: StateFlow<List<ExerciseEntity>> =
        plan.activeExercises.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Adds a database exercise to My exercises (if new), then hands it back, e.g. to open the Log sheet. */
    fun saveLibraryExercise(item: LibraryExercise, then: (ExerciseEntity) -> Unit) {
        viewModelScope.launch { then(plan.ensureLibraryExercise(item)) }
    }

    /** Turns today into a rest day, even if the schedule has a session. */
    fun switchToRestDay() = switchSession(REST_DAY_SESSION_ID)

    fun switchSession(sessionId: String?) {
        viewModelScope.launch { workouts.setSessionForDate(state.value.date, sessionId) }
    }

    /** Ends today's workout: every planned exercise not logged yet is marked skipped. */
    fun finishWorkout() {
        val s = state.value
        val session = s.session ?: return
        val remaining = s.exercises.filter { !it.isExtra && !it.isHandled }
        restTimer.stop()
        viewModelScope.launch {
            remaining.forEach { workouts.skip(s.date, it.exercise.id, session.id) }
        }
    }

    fun dismissWarmup() {
        val s = state.value
        val session = s.session ?: return
        viewModelScope.launch { settings.dismissWarmup(warmupKey(s.date, session.id)) }
    }

    fun togglePhysio(key: String, done: Boolean) {
        viewModelScope.launch { metrics.setPhysio(state.value.date, key, done) }
    }

    private fun warmupKey(date: LocalDate, sessionId: String) = "$date|$sessionId"

    companion object {
        fun cardState(
            exercise: ExerciseEntity,
            isExtra: Boolean,
            last: DatedEntry?,
            today: DatedEntry?,
            unit: WeightUnit,
        ): ExerciseCardState {
            val suggestion: Suggestion? = last?.let { Progression.suggest(exercise, it.sets, it.entry.painFlag) }
            return ExerciseCardState(
                exercise = exercise,
                targetLabel = exercise.targetLabel(),
                lastTime = last?.sets?.takeIf { it.isNotEmpty() }?.let { summarizeSets(exercise.type, it, unit) },
                lastPain = last?.entry?.painFlag == true,
                suggestion = suggestion?.let { summarizeTargets(exercise.type, it.sets, unit) },
                suggestionReason = suggestion?.reason,
                todayStatus = today?.entry?.status,
                todaySummary = today?.sets?.takeIf { it.isNotEmpty() }?.let { summarizeSets(exercise.type, it, unit) },
                todayPain = today?.entry?.painFlag == true,
                todayHasPr = today?.sets?.any { it.isPr } == true,
                todaySetCount = today?.takeIf { it.entry.status == EntryStatus.DONE }?.sets?.size ?: 0,
                isExtra = isExtra,
            )
        }
    }
}
