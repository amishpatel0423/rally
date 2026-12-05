package com.rally.tracker.domain

import com.rally.tracker.data.db.DatedEntry
import com.rally.tracker.data.db.DaySummary
import com.rally.tracker.data.db.EntryEntity
import com.rally.tracker.data.db.EntryStatus
import com.rally.tracker.data.db.SetLogEntity
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ProgressStatsTest {
    private fun entry(date: String, vararg sets: Pair<Double, Int>) = DatedEntry(
        entry = EntryEntity(date, "d$date", "x", EntryStatus.DONE, "", false, 0, 0),
        date = date,
        rawSets = sets.mapIndexed { i, (w, r) -> SetLogEntity("$date-$i", date, i + 1, w, r, null, null, false) },
    )

    private val entries = listOf(
        entry("2026-11-02", 80.0 to 10, 90.0 to 10, 100.0 to 8),
        entry("2026-11-09", 85.0 to 10, 95.0 to 10, 100.0 to 10),
        entry("2026-11-16", 105.0 to 5),
    )

    @Test fun `top set and 1RM series take the best set per day`() {
        assertEquals(listOf(100.0, 100.0, 105.0), ProgressStats.topSetSeries(entries).map { it.value })
        // 100×10 = 133.3 beats 105×5 = 122.5
        assertEquals(133.33, ProgressStats.oneRepMaxSeries(entries)[1].value, 0.01)
        assertEquals(122.5, ProgressStats.oneRepMaxSeries(entries)[2].value, 0.01)
    }

    @Test fun `records`() {
        val heaviest = ProgressStats.heaviest(entries)!!
        assertEquals(105.0, heaviest.weightLb, 0.0)
        assertEquals(LocalDate.of(2026, 11, 16), heaviest.date)
        val best = ProgressStats.bestOneRepMax(entries)!!
        assertEquals(100.0 to 10, best.weightLb to best.reps)
        val reps = ProgressStats.mostRepsAtEachWeight(entries)
        assertEquals(listOf(105.0, 100.0, 95.0, 90.0, 85.0, 80.0), reps.map { it.weightLb })
        assertEquals(10, reps.first { it.weightLb == 100.0 }.reps)
    }

    private fun day(date: String, done: Int = 1, sets: Int = 3) = DaySummary(date, date, null, null, null, done, 0, sets, 0.0)

    @Test fun `weekly summary counts this week and the streak`() {
        val today = LocalDate.of(2026, 12, 9) // Wednesday
        val days = listOf(
            day("2026-12-07", sets = 20), day("2026-12-08", sets = 18), // this week
            day("2026-12-01"), // last week
            day("2026-11-24"), // two weeks ago
            day("2026-11-10"), // gap before this one
        )
        val summary = ProgressStats.weeklySummary(days, today, plannedSessions = 4)
        assertEquals(2, summary.sessions)
        assertEquals(38, summary.totalSets)
        assertEquals(3, summary.streakWeeks)
    }

    @Test fun `streak still counts last week before training this week`() {
        val summary = ProgressStats.weeklySummary(listOf(day("2026-12-03")), LocalDate.of(2026, 12, 7), 4)
        assertEquals(0, summary.sessions)
        assertEquals(1, summary.streakWeeks)
    }
}
