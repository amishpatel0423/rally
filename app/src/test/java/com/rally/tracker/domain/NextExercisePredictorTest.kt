package com.rally.tracker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NextExercisePredictorTest {
    private val plan = listOf("a", "b", "c", "d")

    private fun day(key: String, vararg ids: String) = ids.mapIndexed { i, id -> PastLog(key, id, i * 1000L) }

    @Test
    fun noHistory_followsPlanOrder() {
        assertEquals("a", NextExercisePredictor.predict(plan, emptyList(), emptyList())?.exerciseId)
        assertEquals("c", NextExercisePredictor.predict(plan, listOf("a", "b"), emptyList())?.exerciseId)
    }

    @Test
    fun allDone_returnsNull() {
        assertNull(NextExercisePredictor.predict(plan, plan, emptyList()))
    }

    @Test
    fun habitualOrder_beatsPlanOrder() {
        // The user always starts with c, then a.
        val history = day("2026-11-01", "c", "a", "b", "d") + day("2026-11-08", "c", "a", "d", "b")
        val first = NextExercisePredictor.predict(plan, emptyList(), history)
        assertEquals("c", first?.exerciseId)
        assertEquals("You usually do this next", first?.reason)
        assertEquals("a", NextExercisePredictor.predict(plan, listOf("c"), history)?.exerciseId)
    }

    @Test
    fun followsWhatUsuallyComesAfterTheLastExercise() {
        // After b the user goes to d, even though c comes next in the plan.
        val history = day("2026-11-01", "a", "b", "d", "c") + day("2026-11-08", "a", "b", "d", "c")
        assertEquals("d", NextExercisePredictor.predict(plan, listOf("a", "b"), history)?.exerciseId)
    }
}
