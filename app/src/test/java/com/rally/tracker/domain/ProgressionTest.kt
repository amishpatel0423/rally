package com.rally.tracker.domain

import com.rally.tracker.data.db.ExerciseEntity
import com.rally.tracker.data.db.ExerciseType
import com.rally.tracker.data.db.SetLogEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProgressionTest {
    private fun exercise(type: ExerciseType = ExerciseType.WEIGHT, reps: Int? = 10, seconds: Int? = null, step: Double = 2.5) =
        ExerciseEntity("x", "Test", type, false, null, 3, reps, seconds, null, null, step, false)

    private fun set(n: Int, w: Double?, r: Int?, s: Int? = null) = SetLogEntity("s$n", "e", n, w, r, s, null, false)

    @Test fun `all reps hit on upper body adds 2_5 lb`() {
        val last = listOf(set(1, 80.0, 10), set(2, 90.0, 10), set(3, 100.0, 10))
        val s = Progression.suggest(exercise(), last, lastPainFlag = false)
        assertEquals(SuggestionReason.PROGRESS, s.reason)
        assertEquals(listOf(82.5, 92.5, 102.5), s.sets.map { it.weightLb })
        assertEquals(listOf(10, 10, 10), s.sets.map { it.reps })
    }

    @Test fun `all reps hit on lower body compound adds 5 lb`() {
        val last = listOf(set(1, 50.0, 10), set(2, 50.0, 12), set(3, 50.0, 10))
        val s = Progression.suggest(exercise(step = 5.0), last, lastPainFlag = false)
        assertEquals(listOf(55.0, 55.0, 55.0), s.sets.map { it.weightLb })
    }

    @Test fun `missing reps keeps the same weight`() {
        val last = listOf(set(1, 80.0, 10), set(2, 90.0, 9), set(3, 100.0, 7))
        val s = Progression.suggest(exercise(), last, lastPainFlag = false)
        assertEquals(SuggestionReason.REPEAT, s.reason)
        assertEquals(listOf(80.0, 90.0, 100.0), s.sets.map { it.weightLb })
    }

    @Test fun `pain flag keeps the same weight and explains why`() {
        val last = listOf(set(1, 80.0, 10), set(2, 80.0, 10), set(3, 80.0, 10))
        val s = Progression.suggest(exercise(), last, lastPainFlag = true)
        assertEquals(SuggestionReason.PAIN, s.reason)
        assertEquals(listOf(80.0, 80.0, 80.0), s.sets.map { it.weightLb })
        assertEquals(Progression.PAIN_MESSAGE, s.message)
    }

    @Test fun `bodyweight adds one rep`() {
        val last = listOf(set(1, null, 10), set(2, null, 9))
        val s = Progression.suggest(exercise(ExerciseType.BODYWEIGHT), last, lastPainFlag = false)
        assertEquals(listOf(11, 10), s.sets.map { it.reps })
    }

    @Test fun `timed adds five seconds`() {
        val last = listOf(set(1, null, null, 25), set(2, null, null, 30))
        val s = Progression.suggest(exercise(ExerciseType.TIMED, reps = null, seconds = 25), last, lastPainFlag = false)
        assertEquals(listOf(30, 35), s.sets.map { it.seconds })
    }

    @Test fun `first time uses plan targets with no weight`() {
        val s = Progression.suggest(exercise(), null, lastPainFlag = false)
        assertEquals(SuggestionReason.FIRST_TIME, s.reason)
        assertEquals(3, s.sets.size)
        assertNull(s.sets.first().weightLb)
        assertEquals(10, s.sets.first().reps)
    }
}
