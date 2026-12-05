package com.rally.tracker.ui.history

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.rally.tracker.data.db.DatedEntry
import com.rally.tracker.data.db.EntryStatus
import com.rally.tracker.data.db.ExerciseEntity
import com.rally.tracker.data.db.SessionEntity
import com.rally.tracker.data.db.WorkoutDayEntity
import com.rally.tracker.data.prefs.SettingsRepository
import com.rally.tracker.data.repo.PlanRepository
import com.rally.tracker.data.repo.WorkoutRepository
import com.rally.tracker.domain.WeightUnit
import com.rally.tracker.ui.common.UndoManager
import com.rally.tracker.ui.navigation.DayDetailRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class DayEntryUi(
    val entry: DatedEntry,
    val exercise: ExerciseEntity?,
) {
    val name: String get() = exercise?.name ?: "Deleted exercise"
    val skipped: Boolean get() = entry.entry.status == EntryStatus.SKIPPED
}

data class DayDetailState(
    val loading: Boolean = true,
    val day: WorkoutDayEntity? = null,
    val session: SessionEntity? = null,
    val entries: List<DayEntryUi> = emptyList(),
    val unit: WeightUnit = WeightUnit.LB,
) {
    val date: LocalDate? get() = day?.date?.let(LocalDate::parse)
    val volumeLb: Double
        get() = entries.filter { !it.skipped }.sumOf { e -> e.entry.sets.sumOf { (it.weightLb ?: 0.0) * (it.reps ?: 0) } }
}

@HiltViewModel
class DayDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    plan: PlanRepository,
    private val workouts: WorkoutRepository,
    settings: SettingsRepository,
    private val undo: UndoManager,
) : ViewModel() {
    private val dayId = savedStateHandle.toRoute<DayDetailRoute>().dayId

    val state: StateFlow<DayDetailState> = combine(
        workouts.day(dayId),
        workouts.entriesForDay(dayId),
        plan.allExercises,
        plan.sessions,
        settings.settings,
    ) { day, entries, exercises, sessions, appSettings ->
        val byId = exercises.associateBy { it.id }
        DayDetailState(
            loading = false,
            day = day,
            session = sessions.firstOrNull { it.id == day?.sessionId },
            entries = entries.map { DayEntryUi(it, byId[it.entry.exerciseId]) },
            unit = appSettings.unit,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DayDetailState())

    fun deleteEntry(item: DayEntryUi) {
        viewModelScope.launch {
            workouts.deleteEntry(item.entry.entry.id)?.let { undo.offer("${item.name} deleted", it) }
        }
    }

    fun deleteDay(onDeleted: () -> Unit) {
        val s = state.value
        viewModelScope.launch {
            workouts.deleteDay(dayId, s.entries.map { it.entry })?.let { undo.offer("Workout deleted", it) }
            onDeleted()
        }
    }
}
