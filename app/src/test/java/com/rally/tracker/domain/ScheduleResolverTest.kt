package com.rally.tracker.domain

import com.rally.tracker.data.db.REST_DAY_SESSION_ID
import com.rally.tracker.data.db.ScheduleEntity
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

    // Week of 2026-12-07: Mon Upper A, Tue Lower, Wed Upper B, Fri Full Body.
    private val mon = LocalDate.of(2026, 12, 7)

    private fun ScheduleEntity.week(from: LocalDate) =
        ScheduleResolver.upcoming(from, from.plusDays(7), this).map { it.second }

    @Test fun `switching a session carries the sequence on from it`() {
        val shifted = ScheduleResolver.withSwitch(mon, SeedPlan.LOWER, fixed)!!
        assertEquals(SeedPlan.LOWER, ScheduleResolver.sessionIdFor(mon, shifted))
        // Tue, Wed, Fri, then next Monday.
        assertEquals(listOf(SeedPlan.LOWER, SeedPlan.UPPER_B, SeedPlan.FULL_BODY, SeedPlan.UPPER_A, SeedPlan.LOWER), shifted.week(mon))
        // Days before the switch are untouched.
        assertEquals(SeedPlan.FULL_BODY, ScheduleResolver.sessionIdFor(LocalDate.of(2026, 12, 4), shifted))
    }

    @Test fun `a rest day pushes the skipped session to the next training day`() {
        val shifted = ScheduleResolver.withSwitch(mon, REST_DAY_SESSION_ID, fixed)!!
        assertEquals(
            listOf(SeedPlan.UPPER_A, SeedPlan.LOWER, SeedPlan.UPPER_B, SeedPlan.FULL_BODY),
            shifted.week(mon.plusDays(1)).take(4),
        )
    }

    @Test fun `switching back restores the plan`() {
        val there = ScheduleResolver.withSwitch(mon, SeedPlan.UPPER_B, fixed)!!
        val back = ScheduleResolver.withSwitch(mon, SeedPlan.UPPER_A, there)!!
        assertEquals(fixed.week(mon), back.week(mon))
    }

    @Test fun `training on a rest day carries the sequence on`() {
        val thursday = LocalDate.of(2026, 12, 10)
        val shifted = ScheduleResolver.withSwitch(thursday, SeedPlan.UPPER_A, fixed)!!
        assertEquals(SeedPlan.LOWER, ScheduleResolver.sessionIdFor(LocalDate.of(2026, 12, 11), shifted))
        assertEquals(SeedPlan.UPPER_B, ScheduleResolver.sessionIdFor(LocalDate.of(2026, 12, 14), shifted))
    }

    @Test fun `rotation switch carries the sequence on`() {
        val rotating = fixed.copy(mode = ScheduleMode.ROTATING, rotationStartDate = "2026-12-01")
        // 2026-12-07 is day 6: Full Body.
        val shifted = ScheduleResolver.withSwitch(mon, SeedPlan.LOWER, rotating)!!
        assertEquals(SeedPlan.LOWER, ScheduleResolver.sessionIdFor(mon, shifted))
        assertNull(ScheduleResolver.sessionIdFor(mon.plusDays(1), shifted))
        assertEquals(SeedPlan.UPPER_B, ScheduleResolver.sessionIdFor(mon.plusDays(2), shifted))
        assertEquals(SeedPlan.FULL_BODY, ScheduleResolver.sessionIdFor(mon.plusDays(4), shifted))
    }

    @Test fun `a session outside the cycle leaves the plan alone`() {
        assertNull(ScheduleResolver.withSwitch(mon, "custom", fixed))
    }

    @Test fun `next training day skips rest days`() {
        val (date, id) = ScheduleResolver.nextTrainingDay(LocalDate.of(2026, 12, 2), fixed)!!
        assertEquals(LocalDate.of(2026, 12, 4), date)
        assertEquals(SeedPlan.FULL_BODY, id)
    }
}
