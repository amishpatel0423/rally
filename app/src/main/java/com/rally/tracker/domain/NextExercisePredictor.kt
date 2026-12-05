package com.rally.tracker.domain

/** One exercise logged in a past workout, with when it was first saved. */
data class PastLog(val dayKey: String, val exerciseId: String, val createdAt: Long)

data class NextPrediction(
    val exerciseId: String,
    /** "Next in your plan" or "You usually do this next". */
    val reason: String,
)

/**
 * Guesses which exercise comes next today.
 *
 * Each remaining exercise gets an expected position: its average relative position in the order
 * the user actually logged this session before (recent workouts count more), blended with its
 * position in the plan. With no history it is simply the plan order. Once anything is logged
 * today, exercises the user habitually does right after the last one get a boost.
 */
object NextExercisePredictor {
    private const val MAX_DAYS = 8

    fun predict(
        planOrder: List<String>,
        doneToday: List<String>,
        history: List<PastLog>,
    ): NextPrediction? {
        val remaining = planOrder.filter { it !in doneToday }
        if (remaining.isEmpty()) return null

        val days = history
            .groupBy { it.dayKey }
            .toList()
            .sortedByDescending { (day, _) -> day }
            .take(MAX_DAYS)
            .map { (_, logs) -> logs.sortedBy { it.createdAt }.map { it.exerciseId }.distinct() }
            .filter { it.size >= 2 }

        if (days.isEmpty()) return NextPrediction(remaining.first(), "Next in your plan")

        val planPos = planOrder.withIndex().associate { (i, id) -> id to i.toDouble() / (planOrder.size - 1).coerceAtLeast(1) }
        val weightedPos = mutableMapOf<String, Pair<Double, Double>>() // id -> (sum of weight × pos, sum of weight)
        val follows = mutableMapOf<String, Double>() // id that followed the last done one -> weight
        val last = doneToday.lastOrNull()
        days.forEachIndexed { age, order ->
            val weight = 1.0 / (1 + age) // most recent workout counts most
            order.forEachIndexed { i, id ->
                val pos = i.toDouble() / (order.size - 1)
                val (s, w) = weightedPos[id] ?: (0.0 to 0.0)
                weightedPos[id] = (s + weight * pos) to (w + weight)
            }
            if (last != null) {
                val idx = order.indexOf(last)
                // The first not-yet-done exercise after the last one, in that past workout.
                order.drop(idx + 1).firstOrNull { it in remaining }?.takeIf { idx >= 0 }?.let {
                    follows[it] = (follows[it] ?: 0.0) + weight
                }
            }
        }

        fun score(id: String): Double {
            val plan = planPos[id] ?: 1.0
            val habit = weightedPos[id]?.let { (s, w) -> s / w } ?: plan
            val historyWeight = weightedPos[id]?.second?.coerceAtMost(1.5)?.div(1.5) ?: 0.0
            val base = historyWeight * habit + (1 - historyWeight) * plan
            return base - (follows[id] ?: 0.0) * 0.5
        }

        val best = remaining.minBy(::score)
        val usual = best != remaining.first() || follows.containsKey(best)
        return NextPrediction(best, if (usual) "You usually do this next" else "Next in your plan")
    }
}
