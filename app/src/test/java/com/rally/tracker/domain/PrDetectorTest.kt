package com.rally.tracker.domain

import com.rally.tracker.data.db.SetLogEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class PrDetectorTest {
    private fun prior(w: Double, r: Int) = SetLogEntity(w.toString() + r, "e", 1, w, r, null, null, false)

    @Test fun `heavier weight is a PR`() {
        val flags = PrDetector.detect(listOf(prior(100.0, 10), prior(90.0, 12)), listOf(102.5 to 8))
        assertEquals(listOf(true), flags)
    }

    @Test fun `same best weight with more reps is a PR`() {
        val flags = PrDetector.detect(listOf(prior(100.0, 8)), listOf(100.0 to 9, 100.0 to 8))
        assertEquals(listOf(true, false), flags)
    }

    @Test fun `lighter weight with more reps is not a PR`() {
        val flags = PrDetector.detect(listOf(prior(100.0, 8)), listOf(90.0 to 15))
        assertEquals(listOf(false), flags)
    }

    @Test fun `later sets must beat earlier sets in the same workout`() {
        val flags = PrDetector.detect(listOf(prior(95.0, 10)), listOf(80.0 to 10, 100.0 to 10, 100.0 to 10, 105.0 to 6))
        assertEquals(listOf(false, true, false, true), flags)
    }

    @Test fun `no history means no PR`() {
        assertEquals(listOf(false, false), PrDetector.detect(emptyList(), listOf(100.0 to 10, 120.0 to 5)))
    }

    @Test fun `sets without weight or reps are ignored`() {
        val flags = PrDetector.detect(listOf(prior(50.0, 10)), listOf(null to 10, 60.0 to 0, 60.0 to null))
        assertEquals(listOf(false, false, false), flags)
    }
}
