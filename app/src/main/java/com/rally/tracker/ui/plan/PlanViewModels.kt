package com.rally.tracker.ui.plan

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.rally.tracker.data.repo.HabitRepository
import com.rally.tracker.data.repo.MetricsRepository
import kotlinx.coroutines.flow.map
import com.rally.tracker.data.DateProvider
import com.rally.tracker.data.db.ExerciseEntity
import com.rally.tracker.data.db.ExerciseType
import com.rally.tracker.data.library.LibraryExercise
import com.rally.tracker.data.db.ScheduleEntity
import com.rally.tracker.data.db.ScheduleMode
import com.rally.tracker.data.db.SessionEntity
import com.rally.tracker.data.repo.PlanRepository
import com.rally.tracker.domain.withSession
import com.rally.tracker.ui.navigation.SessionEditorRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import javax.inject.Inject

data class PlanUiState(
    val sessions: List<SessionEntity> = emptyList(),
    val counts: Map<String, Int> = emptyMap(),
    val schedule: ScheduleEntity? = null,
)

@HiltViewModel
class PlanViewModel @Inject constructor(
    private val plan: PlanRepository,
    metrics: MetricsRepository,
    habits: HabitRepository,
) : ViewModel() {
    val state: StateFlow<PlanUiState> = combine(plan.sessions, plan.sessionExerciseCounts, plan.schedule, ::PlanUiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlanUiState())

    val physioCount: StateFlow<Int> = metrics.physioItems.map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val habitCount: StateFlow<Int> = habits.habits.map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    fun resetToDefault() {
        viewModelScope.launch { plan.resetToDefaultPlan() }
    }
}

data class SessionEditorState(
    val session: SessionEntity? = null,
    val exercises: List<ExerciseEntity> = emptyList(),
    val allExercises: List<ExerciseEntity> = emptyList(),
)

@HiltViewModel
class SessionEditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val plan: PlanRepository,
) : ViewModel() {
    private val sessionId = savedStateHandle.toRoute<SessionEditorRoute>().sessionId

    val state: StateFlow<SessionEditorState> = combine(
        plan.sessions.map { list -> list.firstOrNull { it.id == sessionId } },
        plan.sessionExercises(sessionId),
        plan.activeExercises,
        ::SessionEditorState,
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SessionEditorState())

    /** Persists a new order after a drag finishes. */
    fun reorder(orderedIds: List<String>) {
        viewModelScope.launch { plan.reorderSession(sessionId, orderedIds) }
    }

    fun add(exerciseId: String) {
        viewModelScope.launch { plan.addToSession(sessionId, exerciseId) }
    }

    fun create(name: String, type: ExerciseType) {
        viewModelScope.launch {
            val exercise = plan.createExercise(name, type)
            plan.addToSession(sessionId, exercise.id)
        }
    }

    fun addFromLibrary(item: LibraryExercise) {
        viewModelScope.launch { plan.addLibraryExerciseToSession(sessionId, item) }
    }

    fun remove(exerciseId: String) {
        viewModelScope.launch { plan.removeFromSession(sessionId, exerciseId) }
    }

    fun updateExercise(exercise: ExerciseEntity) {
        viewModelScope.launch { plan.updateExercise(exercise) }
    }

    fun updateSession(name: String, warmup: String) {
        val session = state.value.session ?: return
        val cleanName = name.trim().ifEmpty { session.name }
        if (cleanName == session.name && warmup.trim() == session.warmup) return
        viewModelScope.launch { plan.updateSession(session.copy(name = cleanName, warmup = warmup.trim())) }
    }
}

data class ScheduleUiState(
    val schedule: ScheduleEntity? = null,
    val sessions: List<SessionEntity> = emptyList(),
)

@HiltViewModel
class ScheduleViewModel @Inject constructor(
    private val plan: PlanRepository,
    private val dates: DateProvider,
) : ViewModel() {
    private val _pending = MutableStateFlow<ScheduleEntity?>(null)

    val state: StateFlow<ScheduleUiState> = combine(plan.schedule, plan.sessions, _pending.asStateFlow()) { schedule, sessions, pending ->
        ScheduleUiState(pending ?: schedule, sessions)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ScheduleUiState())

    private fun update(transform: (ScheduleEntity) -> ScheduleEntity) {
        val current = state.value.schedule ?: return
        // Editing the schedule starts it afresh: earlier session switches no longer shift it.
        val next = transform(current).copy(shiftFromDate = null, shiftOffset = 0)
        _pending.value = next
        viewModelScope.launch {
            plan.updateSchedule(next)
            _pending.value = null
        }
    }

    fun setMode(mode: ScheduleMode) = update { s ->
        // Starting a rotation today feels most natural when switching modes.
        if (mode == ScheduleMode.ROTATING && s.mode != mode) s.copy(mode = mode, rotationStartDate = dates.today().toString()) else s.copy(mode = mode)
    }

    fun setDay(day: DayOfWeek, sessionId: String?) = update { it.withSession(day, sessionId) }

    fun setRotationStart(date: LocalDate) = update { it.copy(rotationStartDate = date.toString()) }

    fun moveInRotation(index: Int, delta: Int) = update { s ->
        val order = s.rotationOrder.toMutableList()
        val target = index + delta
        if (target !in order.indices) return@update s
        order.add(target, order.removeAt(index))
        s.copy(rotationOrder = order)
    }
}
