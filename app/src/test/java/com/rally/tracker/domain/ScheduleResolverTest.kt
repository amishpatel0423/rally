package com.rally.tracker.domain

import com.rally.tracker.data.db.ScheduleMode
import com.rally.tracker.data.seed.SeedPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class ScheduleResolverTest {
    private val fixed = SeedPlan.defaultSchedule("2026-12-01")

    @Test fun `fixed schedule maps weekdays`() {
        // 2026-11-30 is a Monday.
        assertEquals(SeedPlan.UPPER_A, ScheduleResolver.sessionIdFor(LocalDate.of(2026, 11, 30), fixed))
        assertEquals(SeedPlan.LOWER, ScheduleResolver.sessionIdFor(LocalDate.of(2026, 12, 1), fixed))
        assertEquals(SeedPlan.UPPER_B, ScheduleResolver.sessionIdFor(LocalDate.of(2026, 12, 2), fixed))
        assertNull(ScheduleResolver.sessionIdFor(LocalDate.of(2026, 12, 3), fixed))
        assertEquals(SeedPlan.FULL_BODY, ScheduleResolver.sessionIdFor(LocalDate.of(2026, 12, 4), fixed))
        assertNull(ScheduleResolver.sessionIdFor(LocalDate.of(2026, 12, 5), fixed))
        assertNull(ScheduleResolver.sessionIdFor(LocalDate.of(2026, 12, 6), fixed))
    }

    @Test fun `rotating schedule trains every other day and cycles`() {
        val rotating = fixed.copy(mode = ScheduleMode.ROTATING, rotationStartDate = "2026-12-01")
        val start = LocalDate.of(2026, 12, 1)
        val expected = listOf(
            SeedPlan.UPPER_A, null, SeedPlan.LOWER, null, SeedPlan.UPPER_B, null, SeedPlan.FULL_BODY, null,
            SeedPlan.UPPER_A, null,
        )
        expected.forEachIndexed { i, id -> assertEquals("day $i", id, ScheduleResolver.sessionIdFor(start.plusDays(i.toLong()), rotating)) }
    }

    @Test fun `rotating schedule works before the start date`() {
        val rotating = fixed.copy(mode = ScheduleMode.ROTATING, rotationStartDate = "2026-12-01")
        assertNull(ScheduleResolver.sessionIdFor(LocalDate.of(2026, 11, 30), rotating))
        assertEquals(SeedPlan.FULL_BODY, ScheduleResolver.sessionIdFor(LocalDate.of(2026, 11, 29), rotating))
    }

    @Test fun `next training day skips rest days`() {
        val (date, id) = ScheduleResolver.nextTrainingDay(LocalDate.of(2026, 12, 2), fixed)!!
        assertEquals(LocalDate.of(2026, 12, 4), date)
        assertEquals(SeedPlan.FULL_BODY, id)
    }
}
