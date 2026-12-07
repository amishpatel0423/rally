package com.rally.tracker.ui.log

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rally.tracker.data.db.EntryStatus
import com.rally.tracker.data.db.ExerciseEntity
import com.rally.tracker.data.db.ExerciseType
import com.rally.tracker.data.prefs.DraftSet
import com.rally.tracker.data.prefs.LogDraft
import com.rally.tracker.data.prefs.LogDraftStore
import com.rally.tracker.data.prefs.SettingsRepository
import com.rally.tracker.data.repo.PlanRepository
import com.rally.tracker.data.repo.SaveResult
import com.rally.tracker.data.repo.SetInput
import com.rally.tracker.data.repo.WorkoutRepository
import com.rally.tracker.domain.Progression
import com.rally.tracker.domain.SetTarget
import com.rally.tracker.domain.Suggestion
import com.rally.tracker.domain.SuggestionReason
import com.rally.tracker.domain.Units
import com.rally.tracker.domain.WeightUnit
import com.rally.tracker.domain.formatNumber
import com.rally.tracker.domain.summarizeSets
import com.rally.tracker.domain.summarizeTargets
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

data class LogSheetArgs(val exerciseId: String, val date: LocalDate, val sessionId: String?, val nonce: Int) {
    val key: String get() = "log-$exerciseId-$date-$nonce"
}

data class SetRow(
    val weight: String = "",
    val reps: String = "",
    /** Seconds for TIMED, minutes for CARDIO. */
    val duration: String = "",
    val done: Boolean = false,
    /** True once the user typed in this row's weight directly (stops Set 1 copying into it). */
    val weightTouched: Boolean = false,
)

data class LogSheetState(
    val loading: Boolean = true,
    val exercise: ExerciseEntity? = null,
    val unit: WeightUnit = WeightUnit.LB,
    val rows: List<SetRow> = emptyList(),
    val note: String = "",
    val pain: Boolean = false,
    val lastTime: String? = null,
    val lastPain: Boolean = false,
    val suggestion: Suggestion? = null,
    val suggestionText: String? = null,
    val editingExisting: Boolean = false,
    val wasSkipped: Boolean = false,
    val error: String? = null,
    val saving: Boolean = false,
    /** The rows came back from an unsaved draft rather than the saved entry or the plan. */
    val restoredDraft: Boolean = false,
) {
    fun toDraft() = LogDraft(
        sets = rows.map { DraftSet(it.weight, it.reps, it.duration, it.done, it.weightTouched) },
        note = note,
        pain = pain,
    )

    val type: ExerciseType get() = exercise?.type ?: ExerciseType.WEIGHT
    val showWeight: Boolean get() = type == ExerciseType.WEIGHT
    val canApplySuggestion: Boolean
        get() = suggestion != null && suggestion.reason != SuggestionReason.FIRST_TIME
}

sealed interface LogSheetResult {
    data class Saved(val result: SaveResult, val exerciseName: String) : LogSheetResult
    data object Skipped : LogSheetResult
}

@HiltViewModel(assistedFactory = LogSheetViewModel.Factory::class)
class LogSheetViewModel @AssistedInject constructor(
    @Assisted private val args: LogSheetArgs,
    private val plan: PlanRepository,
    private val workouts: WorkoutRepository,
    private val settings: SettingsRepository,
    private val drafts: LogDraftStore,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(args: LogSheetArgs): LogSheetViewModel
    }

    private val _state = MutableStateFlow(LogSheetState())
    val state: StateFlow<LogSheetState> = _state.asStateFlow()

    val swaps: StateFlow<List<ExerciseEntity>> =
        plan.swaps(args.exerciseId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            load()
            autosaveDraft()
        }
    }

    /** Keeps what the user types in a draft, so closing the sheet before Save doesn't lose it. */
    private suspend fun autosaveDraft() {
        if (_state.value.exercise == null) return
        _state
            .map { s -> s.takeUnless { it.saving }?.toDraft() }
            .filterNotNull()
            .distinctUntilChanged()
            .drop(1) // what was just loaded
            .collect { if (!finished) drafts.put(args.date, args.exerciseId, it) }
    }

    /** Set once the exercise is saved or skipped, so the draft isn't written back afterwards. */
    @Volatile private var finished = false

    private fun finish() {
        finished = true
        drafts.clear(args.date, args.exerciseId)
    }

    private suspend fun load() {
        val exercise = plan.getExercise(args.exerciseId) ?: return
        val unit = settings.settings.first().unit
        val last = workouts.getLastDoneBefore(args.exerciseId, args.date)
        val existing = workouts.getEntryFor(args.date, args.exerciseId)
        val suggestion = Progression.suggest(exercise, last?.sets, last?.entry?.painFlag == true)
        val draft = drafts.get(args.date, args.exerciseId)?.takeIf { it.sets.isNotEmpty() }

        val rows: List<SetRow> = if (draft != null) {
            draft.sets.map { SetRow(it.weight, it.reps, it.duration, it.done, it.weightTouched) }
        } else if (existing != null && existing.entry.status == EntryStatus.DONE && existing.sets.isNotEmpty()) {
            existing.sets.map { s ->
                rowFrom(SetTarget(s.weightLb, s.reps, s.seconds), exercise.type, unit).copy(done = true, weightTouched = true)
            }
        } else {
            val count = maxOf(exercise.defaultSets, 1)
            val lastSets = last?.sets.orEmpty()
            List(count) { i ->
                // Weight from last time's same set; reps/time from the plan target.
                val lastSet = lastSets.getOrNull(i) ?: lastSets.lastOrNull()
                rowFrom(
                    SetTarget(weightLb = lastSet?.weightLb, reps = exercise.targetReps, seconds = exercise.targetSeconds),
                    exercise.type,
                    unit,
                )
            }
        }

        _state.value = LogSheetState(
            loading = false,
            exercise = exercise,
            unit = unit,
            rows = rows,
            note = draft?.note ?: existing?.entry?.note.orEmpty(),
            pain = draft?.pain ?: (existing?.entry?.painFlag == true),
            restoredDraft = draft != null,
            lastTime = last?.sets?.takeIf { it.isNotEmpty() }?.let { summarizeSets(exercise.type, it, unit) },
            lastPain = last?.entry?.painFlag == true,
            suggestion = suggestion,
            suggestionText = if (suggestion.reason == SuggestionReason.FIRST_TIME) null else summarizeTargets(exercise.type, suggestion.sets, unit),
            editingExisting = existing != null,
            wasSkipped = existing?.entry?.status == EntryStatus.SKIPPED,
        )
    }

    private fun rowFrom(target: SetTarget, type: ExerciseType, unit: WeightUnit) = SetRow(
        weight = target.weightLb?.let { formatNumber(Units.toDisplay(it, unit)) }.orEmpty(),
        reps = target.reps?.toString().orEmpty(),
        duration = when (type) {
            ExerciseType.TIMED -> target.seconds?.toString().orEmpty()
            ExerciseType.CARDIO -> target.seconds?.let { formatNumber(it / 60.0) }.orEmpty()
            else -> ""
        },
    )

    // ---- Editing ----

    fun onWeightChange(index: Int, text: String) {
        val clean = sanitizeDecimal(text)
        _state.update { s ->
            val rows = s.rows.mapIndexed { i, row ->
                when {
                    i == index -> row.copy(weight = clean, weightTouched = true)
                    // Typing in Set 1 copies to the other sets until they're edited directly.
                    index == 0 && !row.weightTouched -> row.copy(weight = clean)
                    else -> row
                }
            }
            s.copy(rows = rows, error = null)
        }
    }

    fun stepWeight(index: Int, direction: Int) {
        val s = _state.value
        val current = s.rows.getOrNull(index)?.weight?.toDoubleOrNull() ?: 0.0
        val next = (current + direction * Units.step(s.unit)).coerceAtLeast(0.0)
        onWeightChange(index, formatNumber(next))
    }

    fun onRepsChange(index: Int, text: String) = updateRow(index) { it.copy(reps = text.filter(Char::isDigit).take(3)) }

    fun stepReps(index: Int, direction: Int) = updateRow(index) { row ->
        row.copy(reps = ((row.reps.toIntOrNull() ?: 0) + direction).coerceIn(0, 999).toString())
    }

    fun onDurationChange(index: Int, text: String) = updateRow(index) {
        it.copy(duration = if (_state.value.type == ExerciseType.CARDIO) sanitizeDecimal(text) else text.filter(Char::isDigit).take(4))
    }

    fun stepDuration(index: Int, direction: Int) = updateRow(index) { row ->
        val step = if (_state.value.type == ExerciseType.CARDIO) 1.0 else 5.0
        row.copy(duration = formatNumber(((row.duration.toDoubleOrNull() ?: 0.0) + direction * step).coerceAtLeast(0.0)))
    }

    fun toggleDone(index: Int) = updateRow(index) { it.copy(done = !it.done) }

    fun addSet() = _state.update { s ->
        val last = s.rows.lastOrNull() ?: SetRow()
        s.copy(rows = s.rows + last.copy(done = false, weightTouched = true))
    }

    fun removeSet(index: Int) = _state.update { s ->
        if (s.rows.size <= 1) s else s.copy(rows = s.rows.filterIndexed { i, _ -> i != index })
    }

    fun onNoteChange(text: String) = _state.update { it.copy(note = text.take(500)) }

    fun onPainChange(pain: Boolean) = _state.update { it.copy(pain = pain) }

    /** Fills every row with today's suggested numbers. */
    fun applySuggestion() {
        val s = _state.value
        val suggestion = s.suggestion ?: return
        val exercise = s.exercise ?: return
        _state.update {
            it.copy(
                rows = suggestion.sets.map { target -> rowFrom(target, exercise.type, s.unit).copy(weightTouched = true) },
                error = null,
            )
        }
    }

    private fun updateRow(index: Int, transform: (SetRow) -> SetRow) = _state.update { s ->
        s.copy(rows = s.rows.mapIndexed { i, row -> if (i == index) transform(row) else row }, error = null)
    }

    // ---- Save / skip ----

    fun save(onDone: (LogSheetResult) -> Unit) {
        val s = _state.value
        val exercise = s.exercise ?: return
        if (s.saving) return
        val inputs = s.rows.mapNotNull { row -> toInput(row, exercise.type, s.unit) }
        if (inputs.isEmpty()) {
            _state.update { it.copy(error = "Add at least one set with ${if (exercise.type.usesDuration) "a time" else "reps"}.") }
            return
        }
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            val result = workouts.saveEntry(args.date, exercise.id, args.sessionId, inputs, s.note, s.pain)
            finish()
            _state.update { it.copy(saving = false) }
            onDone(LogSheetResult.Saved(result, exercise.name))
        }
    }

    fun skip(onDone: (LogSheetResult) -> Unit) {
        val exercise = _state.value.exercise ?: return
        viewModelScope.launch {
            workouts.skip(args.date, exercise.id, args.sessionId, _state.value.note)
            finish()
            onDone(LogSheetResult.Skipped)
        }
    }

    companion object {
        private val ExerciseType.usesDuration get() = this == ExerciseType.TIMED || this == ExerciseType.CARDIO

        fun toInput(row: SetRow, type: ExerciseType, unit: WeightUnit): SetInput? = when (type) {
            ExerciseType.WEIGHT -> {
                val reps = row.reps.toIntOrNull()?.takeIf { it > 0 }
                reps?.let { SetInput(row.weight.toDoubleOrNull()?.let { w -> Units.fromDisplay(w, unit) }, it, null) }
            }
            ExerciseType.BODYWEIGHT -> row.reps.toIntOrNull()?.takeIf { it > 0 }?.let { SetInput(null, it, null) }
            ExerciseType.TIMED -> row.duration.toIntOrNull()?.takeIf { it > 0 }?.let { SetInput(null, null, it) }
            ExerciseType.CARDIO -> row.duration.toDoubleOrNull()?.takeIf { it > 0 }?.let {
                SetInput(null, null, (it * 60).toInt())
            }
        }

        fun sanitizeDecimal(text: String): String {
            val normalized = text.replace(',', '.')
            val builder = StringBuilder()
            var seenDot = false
            for (c in normalized) {
                if (c.isDigit()) builder.append(c)
                else if (c == '.' && !seenDot) {
                    seenDot = true
                    builder.append(c)
                }
            }
            return builder.toString().take(6)
        }
    }
}
