package com.rally.tracker.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class UnitsTest {
    @Test fun `lb and kg convert both ways`() {
        assertEquals(45.4, Units.round1(Units.lbToKg(100.0)), 1e-9)
        assertEquals(220.5, Units.round1(Units.kgToLb(100.0)), 1e-9)
        assertEquals(60.0, Units.lbToKg(Units.kgToLb(60.0)), 1e-9)
    }

    @Test fun `display conversion respects the unit`() {
        assertEquals(100.0, Units.toDisplay(100.0, WeightUnit.LB), 0.0)
        assertEquals(20.0, Units.round1(Units.toDisplay(Units.fromDisplay(20.0, WeightUnit.KG), WeightUnit.KG)), 1e-9)
    }

    @Test fun `numbers format without trailing zeros`() {
        assertEquals("80", formatNumber(80.0))
        assertEquals("82.5", formatNumber(82.5))
        assertEquals("45.4", formatWeight(100.0, WeightUnit.KG))
    }

    @Test fun `epley estimate`() {
        assertEquals(133.33, estimatedOneRepMax(100.0, 10), 0.01)
        assertEquals(100.0, estimatedOneRepMax(100.0, 0), 0.0)
    }
}
