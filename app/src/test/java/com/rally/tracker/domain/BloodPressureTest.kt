package com.rally.tracker.domain

import com.rally.tracker.data.db.BloodPressureEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BloodPressureTest {
    private fun cat(s: Int, d: Int) = BloodPressure.categorize(BpReading(s, d))

    @Test fun `categories follow the AHA thresholds`() {
        assertEquals(BpCategory.NORMAL, cat(118, 76))
        assertEquals(BpCategory.ELEVATED, cat(124, 78))
        assertEquals(BpCategory.STAGE_1, cat(132, 78))
        assertEquals(BpCategory.STAGE_1, cat(118, 84))
        assertEquals(BpCategory.STAGE_2, cat(141, 70))
        assertEquals(BpCategory.STAGE_2, cat(125, 92))
        assertEquals(BpCategory.SEVERE, cat(185, 100))
        assertEquals(BpCategory.SEVERE, cat(160, 121))
        assertEquals(BpCategory.LOW, cat(88, 58))
    }

    @Test fun `the higher of the two numbers wins`() {
        // Elevated systolic with stage 1 diastolic is stage 1.
        assertEquals(BpCategory.STAGE_1, cat(125, 82))
    }

    @Test fun `average of three readings with pulse`() {
        val check = BloodPressureEntity("x", "2026-12-07", 0L, 130, 85, 70, 124, 80, null, 121, 79, 66)
        val avg = BloodPressure.average(check)
        assertEquals(125, avg.systolic)
        assertEquals(81, avg.diastolic)
        assertEquals(68, avg.pulse)
        assertEquals(3, BloodPressure.readings(check).size)
    }

    @Test fun `a single reading still works`() {
        val check = BloodPressureEntity("x", "2026-12-07", 0L, 117, 75)
        assertEquals(BpReading(117, 75, null), BloodPressure.average(check))
    }

    @Test fun `guidance depends on age`() {
        assertFalse(BloodPressure.guidance(10).categoriesApply)
        assertTrue(BloodPressure.guidance(15).categoriesApply)
        assertTrue(BloodPressure.guidance(40).categoriesApply)
        assertTrue(BloodPressure.guidance(70).note!!.contains("130/80"))
        assertTrue(BloodPressure.guidance(null).note!!.contains("age"))
    }

    @Test fun `typos are rejected`() {
        assertFalse(BloodPressure.isValid(BpReading(1200, 80)))
        assertFalse(BloodPressure.isValid(BpReading(80, 120)))
        assertFalse(BloodPressure.isValid(BpReading(120, 80, 5)))
        assertTrue(BloodPressure.isValid(BpReading(120, 80, 64)))
        assertNull(BpReading(120, 80).pulse)
    }
}
