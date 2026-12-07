package com.rally.tracker.domain

import com.rally.tracker.data.db.HabitEntity
import com.rally.tracker.data.db.HabitReminderMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class HabitScheduleTest {
    private fun habit(
        id: String = "h",
        days: Int = ALL_DAYS,
        target: Int = 1,
        mode: HabitReminderMode = HabitReminderMode.TIMES,
        times: List<String> = listOf("07:30"),
        interval: Int = 120,
        start: String = "09:00",
        end: String = "21:00",
    ) = HabitEntity(id, "Read", "📚", "sky", days, target, mode, times, interval, start, end, 0, false, 0)

    // 2026-12-07 is a Monday.
    private val monday = LocalDate.of(2026, 12, 7)

    @Test fun `set times are sorted and deduplicated`() {
        val h = habit(times = listOf("21:00", "07:30", "21:00", "bad"))
        assertEquals(listOf(LocalTime.of(7, 30), LocalTime.of(21, 0)), h.reminderTimesOn(monday))
    }

    @Test fun `interval reminders fill the window inclusive`() {
        val h = habit(mode = HabitReminderMode.INTERVAL, interval = 180, start = "09:00", end = "21:00")
        assertEquals(listOf(9, 12, 15, 18, 21).map { LocalTime.of(it, 0) }, h.reminderTimesOn(monday))
    }

    @Test fun `interval that would wrap past midnight stops`() {
        val h = habit(mode = HabitReminderMode.INTERVAL, interval = 120, start = "20:00", end = "23:59")
        assertEquals(listOf(LocalTime.of(20, 0), LocalTime.of(22, 0)), h.reminderTimesOn(monday))
    }

    @Test fun `no reminders on days the habit is off or when reminders are off`() {
        val weekdaysOnly = habit(days = (0..4).sumOf { 1 shl it })
        assertTrue(weekdaysOnly.reminderTimesOn(monday.plusDays(5)).isEmpty()) // Saturday
        assertTrue(habit(mode = HabitReminderMode.NONE).reminderTimesOn(monday).isEmpty())
    }

    @Test fun `next reminder is later today, else the next due day`() {
        val h = habit(times = listOf("07:30", "21:00"))
        assertEquals(monday.atTime(21, 0), nextReminder(listOf(h), monday.atTime(8, 0)))
        assertEquals(monday.plusDays(1).atTime(7, 30), nextReminder(listOf(h), monday.atTime(21, 0)))

        val sundaysOnly = habit(days = dayBit(DayOfWeek.SUNDAY))
        assertEquals(monday.plusDays(6).atTime(7, 30), nextReminder(listOf(sundaysOnly), monday.atTime(8, 0)))
        assertNull(nextReminder(listOf(habit(mode = HabitReminderMode.NONE)), monday.atTime(8, 0)))
    }

    @Test fun `due reminders cover the half-open window and cross midnight`() {
        val a = habit(id = "a", times = listOf("07:30"))
        val b = habit(id = "b", times = listOf("23:50"))
        assertEquals(listOf("a"), remindersDue(listOf(a, b), monday.atTime(7, 0), monday.atTime(7, 30)).map { it.id })
        assertTrue(remindersDue(listOf(a, b), monday.atTime(7, 30), monday.atTime(8, 0)).isEmpty())
        val overnight = remindersDue(listOf(a, b), LocalDateTime.of(monday, LocalTime.of(23, 0)), monday.plusDays(1).atTime(8, 0))
        assertEquals(setOf("a", "b"), overnight.map { it.id }.toSet())
    }

    @Test fun `streak skips off days and an unfinished today`() {
        val weekdays = habit(days = (0..4).sumOf { 1 shl it })
        val friday = monday.plusDays(4)
        val nextMonday = monday.plusDays(7)
        val counts = mapOf(monday.plusDays(3) to 1, friday to 1)
        // Thursday and Friday done, weekend off, Monday not done yet.
        assertEquals(2, streak(weekdays, counts, nextMonday))
        assertEquals(3, streak(weekdays, counts + (nextMonday to 1), nextMonday))
        // A missed Tuesday breaks it.
        assertEquals(0, streak(weekdays, counts, nextMonday.plusDays(1)))
    }

    @Test fun `streak needs the daily target`() {
        val water = habit(target = 8)
        val counts = mapOf(monday to 8, monday.plusDays(1) to 5)
        assertEquals(0, streak(water, counts, monday.plusDays(2)))
        assertEquals(1, streak(water, counts, monday.plusDays(1)))
    }

    @Test fun `summaries read naturally`() {
        assertEquals("Every day", daysSummary(ALL_DAYS))
        assertEquals("Weekdays", daysSummary((0..4).sumOf { 1 shl it }))
        assertEquals("Every 2 hours", intervalLabel(120))
        assertEquals("Every hour", intervalLabel(60))
        assertEquals("Every 30 min", intervalLabel(30))
    }

    @Test fun `best streak finds the longest run and skips days off`() {
        val weekdays = habit(days = 0b0011111)
        // Mon 23 Nov – Fri 27 Nov done (5), Mon 30 Nov missed, Tue 1 – Thu 3 Dec done (3).
        val done = (23..27).map { LocalDate.of(2026, 11, it) } + (1..3).map { LocalDate.of(2026, 12, it) }
        val counts = done.associateWith { 1 }
        assertEquals(5, bestStreak(weekdays, counts, monday))
        assertEquals(0, bestStreak(weekdays, emptyMap(), monday))
        // The weekend between two done weeks doesn't break it.
        val twoWeeks = ((23..27).map { LocalDate.of(2026, 11, it) } + (30..30).map { LocalDate.of(2026, 11, it) }).associateWith { 1 }
        assertEquals(6, bestStreak(weekdays, twoWeeks, monday))
    }

    @Test fun `day status for the calendar`() {
        val water = habit(target = 8)
        val created = LocalDate.of(2026, 12, 1)
        assertEquals(HabitDayStatus.DONE, habitDayStatus(water, 8, monday.minusDays(1), monday, created))
        assertEquals(HabitDayStatus.PARTIAL, habitDayStatus(water, 3, monday.minusDays(1), monday, created))
        assertEquals(HabitDayStatus.MISSED, habitDayStatus(water, 0, monday.minusDays(1), monday, created))
        assertEquals(HabitDayStatus.PENDING, habitDayStatus(water, 0, monday, monday, created))
        assertEquals(HabitDayStatus.NOT_DUE, habitDayStatus(water, 0, LocalDate.of(2026, 11, 20), monday, created))
        val weekdays = habit(days = 0b0011111)
        assertEquals(HabitDayStatus.NOT_DUE, habitDayStatus(weekdays, 0, LocalDate.of(2026, 12, 6), monday, created))
    }
}
