package com.rally.tracker.ui.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rally.tracker.data.DateProvider
import com.rally.tracker.data.db.BodyMetricEntity
import com.rally.tracker.data.db.DatedEntry
import com.rally.tracker.data.db.ExerciseEntity
import com.rally.tracker.data.db.ExerciseType
import com.rally.tracker.data.db.ScheduleMode
import com.rally.tracker.data.prefs.SettingsRepository
import com.rally.tracker.data.repo.MetricsRepository
import com.rally.tracker.data.repo.PlanRepository
import com.rally.tracker.data.repo.WorkoutRepository
import com.rally.tracker.domain.ChartPoint
import com.rally.tracker.domain.ProgressStats
import com.rally.tracker.domain.RepsAtWeight
import com.rally.tracker.domain.SetRecord
import com.rally.tracker.domain.Units
import com.rally.tracker.domain.WeeklySummary
import com.rally.tracker.domain.WeightUnit
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class ExerciseProgress(
    val exercise: ExerciseEntity,
    /** Main chart: top-set weight, or best reps / seconds for non-weighted exercises (display units). */
    val primary: List<ChartPoint>,
    /** Estimated 1RM, weighted exercises only (display units). */
    val oneRepMax: List<ChartPoint>,
    val heaviest: SetRecord?,
    val bestOneRepMax: SetRecord?,
    val repsAtWeight: List<RepsAtWeight>,
)

data class ProgressUiState(
    val loading: Boolean = true,
    val unit: WeightUnit = WeightUnit.LB,
    val exercises: List<ExerciseEntity> = emptyList(),
    val loggedIds: Set<String> = emptySet(),
    val selected: ExerciseProgress? = null,
    val weekly: WeeklySummary = WeeklySummary(0, 4, 0, 0),
    val bodyMetrics: List<BodyMetricEntity> = emptyList(),
) {
    val bodyWeight: List<ChartPoint>
        get() = bodyMetrics.mapNotNull { m -> m.weightLb?.let { ChartPoint(LocalDate.parse(m.date), Units.toDisplay(it, unit)) } }
    val waist: List<ChartPoint>
        get() = bodyMetrics.mapNotNull { m -> m.waistIn?.let { ChartPoint(LocalDate.parse(m.date), it) } }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ProgressViewModel @Inject constructor(
    plan: PlanRepository,
    private val workouts: WorkoutRepository,
    private val metrics: MetricsRepository,
    settings: SettingsRepository,
    private val dates: DateProvider,
) : ViewModel() {
    private val selectedId = MutableStateFlow<String?>(null)

    private val exerciseLists = combine(plan.activeExercises, workouts.loggedExerciseIds) { all, logged ->
        // Logged exercises first (most recent first), then the rest alphabetically.
        val byId = all.associateBy { it.id }
        val loggedList = logged.mapNotNull { byId[it] }
        // Default to the most recently logged weighted exercise, since those have the richest charts.
        val defaultId = (loggedList.firstOrNull { it.type == ExerciseType.WEIGHT } ?: loggedList.firstOrNull())?.id
        Triple(loggedList + all.filter { it.id !in logged }, logged, defaultId)
    }

    private val selectedEntries = combine(selectedId, exerciseLists) { chosen, (_, _, mostRecent) -> chosen ?: mostRecent }
        .flatMapLatest { id ->
            if (id == null) flowOf(null to emptyList()) else workouts.doneEntriesForExercise(id).let { flow ->
                combine(flowOf(id), flow) { a, b -> a to b }
            }
        }

    private val weekly = combine(workouts.daySummaries, plan.schedule) { days, schedule ->
        val planned = when (schedule?.mode) {
            ScheduleMode.FIXED -> listOfNotNull(
                schedule.mondaySessionId, schedule.tuesdaySessionId, schedule.wednesdaySessionId, schedule.thursdaySessionId,
                schedule.fridaySessionId, schedule.saturdaySessionId, schedule.sundaySessionId,
            ).size
            else -> 4
        }
        ProgressStats.weeklySummary(days, dates.today(), planned)
    }

    val state: StateFlow<ProgressUiState> = combine(
        exerciseLists,
        selectedEntries,
        weekly,
        metrics.bodyMetrics,
        settings.settings,
    ) { (exercises, logged, _), (id, entries), week, body, appSettings ->
        val exercise = exercises.firstOrNull { it.id == id }
        ProgressUiState(
            loading = false,
            unit = appSettings.unit,
            exercises = exercises,
            loggedIds = logged.toSet(),
            selected = exercise?.let { progressFor(it, entries, appSettings.unit) },
            weekly = week,
            bodyMetrics = body,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProgressUiState())

    fun select(exerciseId: String) {
        selectedId.value = exerciseId
    }

    fun addBodyMetric(weight: Double?, waistIn: Double?) {
        val unit = state.value.unit
        viewModelScope.launch {
            metrics.addBodyMetric(dates.today(), weight?.let { Units.fromDisplay(it, unit) }, waistIn)
        }
    }

    fun deleteBodyMetric(id: String) {
        viewModelScope.launch { metrics.deleteBodyMetric(id) }
    }

    private fun progressFor(exercise: ExerciseEntity, entries: List<DatedEntry>, unit: WeightUnit): ExerciseProgress {
        fun List<ChartPoint>.inUnit() = map { it.copy(value = Units.toDisplay(it.value, unit)) }
        val primary = when (exercise.type) {
            ExerciseType.WEIGHT -> ProgressStats.topSetSeries(entries).inUnit()
            ExerciseType.BODYWEIGHT -> ProgressStats.repsSeries(entries)
            ExerciseType.TIMED -> ProgressStats.secondsSeries(entries)
            ExerciseType.CARDIO -> ProgressStats.secondsSeries(entries).map { it.copy(value = it.value / 60.0) }
        }
        val weighted = exercise.type == ExerciseType.WEIGHT
        return ExerciseProgress(
            exercise = exercise,
            primary = primary,
            oneRepMax = if (weighted) ProgressStats.oneRepMaxSeries(entries).inUnit() else emptyList(),
            heaviest = if (weighted) ProgressStats.heaviest(entries) else null,
            bestOneRepMax = if (weighted) ProgressStats.bestOneRepMax(entries) else null,
            repsAtWeight = if (weighted) ProgressStats.mostRepsAtEachWeight(entries) else emptyList(),
        )
    }
}
