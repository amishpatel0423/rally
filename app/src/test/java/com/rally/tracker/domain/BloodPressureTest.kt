package com.rally.tracker.domain

import com.rally.tracker.data.db.BloodPressureEntity
import com.rally.tracker.data.prefs.BpReminderSettings
import java.time.LocalDate
import java.util.Locale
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

    private val twiceDaily = BpReminderSettings(enabled = true, times = listOf("08:00", "20:00"))

    @Test fun `next reminder is the next time on a chosen day`() {
        // 2026-12-07 is a Monday.
        val mon = LocalDate.of(2026, 12, 7)
        assertEquals(mon.atTime(8, 0), BpReminders.next(twiceDaily, mon.atTime(6, 0)))
        assertEquals(mon.atTime(20, 0), BpReminders.next(twiceDaily, mon.atTime(8, 0)))
        assertEquals(mon.plusDays(1).atTime(8, 0), BpReminders.next(twiceDaily, mon.atTime(21, 0)))
        // Weekdays only: Friday evening jumps to Monday morning.
        val weekdays = twiceDaily.copy(days = 0b0011111)
        assertEquals(mon.plusDays(7).atTime(8, 0), BpReminders.next(weekdays, mon.plusDays(4).atTime(21, 0)))
        assertNull(BpReminders.next(twiceDaily.copy(enabled = false), mon.atTime(6, 0)))
        assertNull(BpReminders.next(twiceDaily.copy(days = 0), mon.atTime(6, 0)))
    }

    @Test fun `due only when a reminder time falls in the window`() {
        val mon = LocalDate.of(2026, 12, 7)
        assertTrue(BpReminders.dueBetween(twiceDaily, mon.atTime(7, 59), mon.atTime(8, 0)))
        assertFalse(BpReminders.dueBetween(twiceDaily, mon.atTime(8, 0), mon.atTime(8, 30)))
        assertTrue(BpReminders.dueBetween(twiceDaily, mon.atTime(23, 0), mon.plusDays(1).atTime(8, 1)))
    }

    @Test fun `summary names the times and days`() {
        assertEquals("Off", BpReminders.summary(twiceDaily.copy(enabled = false), Locale.US))
        assertEquals("8:00 AM and 8:00 PM · Every day".replace(' ', ' '), BpReminders.summary(twiceDaily, Locale.US).replace(' ', ' '))
        assertEquals("Weekdays", BpReminders.summary(twiceDaily.copy(days = 0b0011111), Locale.US).substringAfter(" · "))
    }

    @Test fun `reminder times parse leniently`() {
        assertEquals(listOf("07:30", "21:00"), BpReminderSettings.parseTimes("21:00, 07:30,junk,21:00"))
        assertEquals(BpReminderSettings.DEFAULT_TIMES, BpReminderSettings.parseTimes(""))
    }
}
