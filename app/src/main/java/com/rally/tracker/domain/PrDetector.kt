package com.rally.tracker.domain

import com.rally.tracker.data.db.SetLogEntity

/**
 * A set is a personal record if its weight beats the previous best for the exercise, or matches
 * the best weight with more reps. Sets are judged in order, so a later set in the same workout
 * must also beat earlier ones. With no history there is nothing to beat, so nothing is a PR.
 */
object PrDetector {
    private const val EPSILON = 1e-6

    /** Returns one flag per entry in [newSets] (weight in lb, reps). */
    fun detect(priorSets: List<SetLogEntity>, newSets: List<Pair<Double?, Int?>>): List<Boolean> {
        val history = priorSets.filter { it.weightLb != null && (it.reps ?: 0) > 0 }
        if (history.isEmpty()) return newSets.map { false }

        var bestWeight = history.maxOf { it.weightLb!! }
        var repsAtBest = history.filter { it.weightLb!! >= bestWeight - EPSILON }.maxOf { it.reps!! }

        return newSets.map { (weight, reps) ->
            if (weight == null || reps == null || reps <= 0) return@map false
            when {
                weight > bestWeight + EPSILON -> {
                    bestWeight = weight
                    repsAtBest = reps
                    true
                }
                weight >= bestWeight - EPSILON && reps > repsAtBest -> {
                    repsAtBest = reps
                    true
                }
                else -> false
            }
        }
    }
}
