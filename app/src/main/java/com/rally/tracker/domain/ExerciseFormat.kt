package com.rally.tracker.domain

import com.rally.tracker.data.db.ExerciseEntity
import com.rally.tracker.data.db.ExerciseType
import com.rally.tracker.data.db.SetLogEntity

private const val DOT = " · "

/** "3 × 10", "3 × 12 / arm", "3 × 25 sec / side", "1 × 15 min". */
fun ExerciseEntity.targetLabel(): String {
    val amount = when (type) {
        ExerciseType.WEIGHT, ExerciseType.BODYWEIGHT -> "${targetReps ?: "?"}"
        ExerciseType.TIMED -> "${targetSeconds ?: "?"} sec"
        ExerciseType.CARDIO -> "${(targetSeconds ?: 0) / 60} min"
    }
    val side = if (perSide && sideLabel != null) " / $sideLabel" else ""
    return "$defaultSets × $amount$side"
}

/** Summary of logged sets, e.g. "80 · 90 · 100 lb × 10" or "80×10 · 90×9 lb". */
fun summarizeSets(type: ExerciseType, sets: List<SetLogEntity>, unit: WeightUnit): String =
    summarizeTargets(type, sets.sortedBy { it.setNumber }.map { SetTarget(it.weightLb, it.reps, it.seconds) }, unit)

fun summarizeTargets(type: ExerciseType, sets: List<SetTarget>, unit: WeightUnit): String {
    if (sets.isEmpty()) return ""
    return when (type) {
        ExerciseType.WEIGHT -> {
            if (sets.any { it.weightLb == null }) {
                // Some sets logged without weight: fall back to reps.
                sets.joinToString(DOT) { s -> s.weightLb?.let { "${formatWeight(it, unit)}×${s.reps ?: 0}" } ?: "${s.reps ?: 0}" } +
                    " ${unit.label}"
            } else {
                val reps = sets.map { it.reps }.distinct()
                if (reps.size == 1) {
                    sets.joinToString(DOT) { formatWeight(it.weightLb!!, unit) } + " ${unit.label} × ${reps.single() ?: 0}"
                } else {
                    sets.joinToString(DOT) { "${formatWeight(it.weightLb!!, unit)}×${it.reps ?: 0}" } + " ${unit.label}"
                }
            }
        }
        ExerciseType.BODYWEIGHT -> sets.joinToString(DOT) { "${it.reps ?: 0}" } + " reps"
        ExerciseType.TIMED -> sets.joinToString(DOT) { "${it.seconds ?: 0}" } + " sec"
        ExerciseType.CARDIO -> sets.joinToString(DOT) { formatNumber((it.seconds ?: 0) / 60.0) } + " min"
    }
}

/** Short day label used across screens, e.g. "Mon · Upper A". */
fun shortDayName(dayOfWeek: java.time.DayOfWeek): String =
    dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())
