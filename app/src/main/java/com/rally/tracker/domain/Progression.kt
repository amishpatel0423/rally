package com.rally.tracker.domain

import com.rally.tracker.data.db.ExerciseEntity
import com.rally.tracker.data.db.ExerciseType
import com.rally.tracker.data.db.SetLogEntity

/** A target for one set. Weight is in lb. */
data class SetTarget(val weightLb: Double? = null, val reps: Int? = null, val seconds: Int? = null)

enum class SuggestionReason { FIRST_TIME, PROGRESS, REPEAT, PAIN }

data class Suggestion(
    val sets: List<SetTarget>,
    val reason: SuggestionReason,
    val message: String?,
)

/** Progressive overload rules from the spec (Section 8). */
object Progression {
    const val PAIN_MESSAGE = "Last time was flagged painful. Keep the same weight or go lighter."
    private const val CARDIO_STEP_SECONDS = 60
    private const val TIMED_STEP_SECONDS = 5

    fun suggest(exercise: ExerciseEntity, lastSets: List<SetLogEntity>?, lastPainFlag: Boolean): Suggestion {
        val last = lastSets.orEmpty().sortedBy { it.setNumber }
        if (last.isEmpty()) return firstTime(exercise)

        return when (exercise.type) {
            ExerciseType.WEIGHT -> suggestWeighted(exercise, last, lastPainFlag)
            ExerciseType.BODYWEIGHT -> bumpEach(last, lastPainFlag, SuggestionReason.PROGRESS, "+1 rep per set") { set ->
                set.copy(reps = (set.reps ?: exercise.targetReps ?: 0) + 1)
            }
            ExerciseType.TIMED -> bumpEach(last, lastPainFlag, SuggestionReason.PROGRESS, "+$TIMED_STEP_SECONDS sec per set") { set ->
                set.copy(seconds = (set.seconds ?: exercise.targetSeconds ?: 0) + TIMED_STEP_SECONDS)
            }
            ExerciseType.CARDIO -> bumpEach(last, lastPainFlag, SuggestionReason.PROGRESS, "+1 min") { set ->
                set.copy(seconds = (set.seconds ?: exercise.targetSeconds ?: 0) + CARDIO_STEP_SECONDS)
            }
        }
    }

    private fun firstTime(exercise: ExerciseEntity): Suggestion {
        val target = SetTarget(reps = exercise.targetReps, seconds = exercise.targetSeconds)
        return Suggestion(List(exercise.defaultSets.coerceAtLeast(1)) { target }, SuggestionReason.FIRST_TIME, null)
    }

    private fun suggestWeighted(exercise: ExerciseEntity, last: List<SetLogEntity>, pain: Boolean): Suggestion {
        val targetReps = exercise.targetReps
        val sameAsLast = last.map { SetTarget(weightLb = it.weightLb, reps = targetReps ?: it.reps) }
        if (pain) return Suggestion(sameAsLast, SuggestionReason.PAIN, PAIN_MESSAGE)

        val hitAll = last.all { set -> (set.reps ?: 0) >= (targetReps ?: set.reps ?: 0) && (set.reps ?: 0) > 0 }
        return if (hitAll) {
            Suggestion(
                last.map { SetTarget(weightLb = it.weightLb?.plus(exercise.progressionStepLb), reps = targetReps ?: it.reps) },
                SuggestionReason.PROGRESS,
                "All reps hit last time: +${formatNumber(exercise.progressionStepLb)} lb",
            )
        } else {
            Suggestion(sameAsLast, SuggestionReason.REPEAT, "Same weight: aim for every rep this time")
        }
    }

    private fun bumpEach(
        last: List<SetLogEntity>,
        pain: Boolean,
        reason: SuggestionReason,
        message: String,
        bump: (SetTarget) -> SetTarget,
    ): Suggestion {
        val same = last.map { SetTarget(weightLb = it.weightLb, reps = it.reps, seconds = it.seconds) }
        if (pain) return Suggestion(same, SuggestionReason.PAIN, PAIN_MESSAGE)
        return Suggestion(same.map(bump), reason, message)
    }
}
