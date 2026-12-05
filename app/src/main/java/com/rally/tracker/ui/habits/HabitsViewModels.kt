package com.rally.tracker.ui.habits

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.rally.tracker.data.DateProvider
import com.rally.tracker.data.db.HabitEntity
import com.rally.tracker.data.repo.HabitRepository
import com.rally.tracker.data.repo.MetricsRepository
import com.rally.tracker.data.seed.PhysioItem
import com.rally.tracker.domain.isDueOn
import com.rally.tracker.domain.streak
import com.rally.tracker.ui.navigation.HabitEditorRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class HabitRow(val habit: HabitEntity, val count: Int, val streak: Int, val dueToday: Boolean) {
    val target: Int get() = habit.targetPerDay.coerceAtLeast(1)
    val done: Boolean get() = count >= target
}

data class HabitsUiState(
    val loading: Boolean = true,
    val date: LocalDate = LocalDate.MIN,
    val rows: List<HabitRow> = emptyList(),
) {
    val today: List<HabitRow> get() = rows.filter { it.dueToday }
}

/** Habits with today's progress and streaks, for the Habits screen and the card on Today. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HabitsViewModel @Inject constructor(
    private val habits: HabitRepository,
    dates: DateProvider,
) : ViewModel() {
    val state: StateFlow<HabitsUiState> = dates.todayFlow().flatMapLatest { date ->
        combine(habits.habits, habits.countsSince(date.minusDays(400))) { list, counts ->
            HabitsUiState(
                loading = false,
                date = date,
                rows = list.map { h ->
                    val mine = counts[h.id].orEmpty()
                    HabitRow(h, mine[date] ?: 0, streak(h, mine, date), h.isDueOn(date))
                },
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HabitsUiState())

    /** One tap: ticks a once-a-day habit on or off; adds one to a habit done several times a day. */
    fun tap(row: HabitRow) {
        viewModelScope.launch {
            when {
                row.target == 1 -> habits.addToCount(row.habit.id, if (row.done) -1 else 1, state.value.date)
                !row.done -> habits.addToCount(row.habit.id, 1, state.value.date)
            }
        }
    }

    fun undoOne(row: HabitRow) {
        viewModelScope.launch { habits.addToCount(row.habit.id, -1, state.value.date) }
    }
}

data class HabitEditorState(val habit: HabitEntity? = null, val isNew: Boolean = true)

@HiltViewModel
class HabitEditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val habits: HabitRepository,
) : ViewModel() {
    private val route = savedStateHandle.toRoute<HabitEditorRoute>()
    private val _state = MutableStateFlow(HabitEditorState())
    val state: StateFlow<HabitEditorState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val existing = route.habitId?.let { habits.habit(it) }
            _state.value = if (existing != null) {
                HabitEditorState(existing, isNew = false)
            } else {
                HabitEditorState(habits.blank(HabitRepository.templates.getOrNull(route.template)), isNew = true)
            }
        }
    }

    /** Edits the draft; nothing is stored until [save]. */
    fun update(transform: (HabitEntity) -> HabitEntity) {
        _state.value.habit?.let { _state.value = _state.value.copy(habit = transform(it)) }
    }

    fun save(then: () -> Unit) {
        val habit = _state.value.habit ?: return
        if (habit.name.isBlank() || habit.days == 0) return
        viewModelScope.launch {
            habits.save(habit)
            then()
        }
    }

    fun delete(then: () -> Unit) {
        val id = _state.value.habit?.id ?: return then()
        viewModelScope.launch {
            habits.delete(id)
            then()
        }
    }
}

/** The physio exercises list in Plan. */
@HiltViewModel
class PhysioEditorViewModel @Inject constructor(private val metrics: MetricsRepository) : ViewModel() {
    val items: StateFlow<List<PhysioItem>?> =
        metrics.physioItems.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun save(key: String?, title: String, detail: String) {
        if (title.isBlank()) return
        viewModelScope.launch { metrics.savePhysioItem(key, title, detail) }
    }

    fun delete(key: String) {
        viewModelScope.launch { metrics.deletePhysioItem(key) }
    }

    fun move(key: String, by: Int) {
        viewModelScope.launch { metrics.movePhysioItem(key, by) }
    }
}
