package com.rally.tracker.domain

import com.rally.tracker.data.db.HabitEntity
import com.rally.tracker.data.db.HabitReminderMode
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Every day of the week, as a [HabitEntity.days] bitmask. */
const val ALL_DAYS = 0b1111111

fun dayBit(day: DayOfWeek): Int = 1 shl (day.value - 1)

fun HabitEntity.isDueOn(date: LocalDate): Boolean = days and dayBit(date.dayOfWeek) != 0

fun parseTime(value: String): LocalTime? = runCatching { LocalTime.parse(value) }.getOrNull()

fun formatTime(time: LocalTime): String = "%02d:%02d".format(Locale.ROOT, time.hour, time.minute)

/** The times on [date] when this habit should send a reminder, in order. */
fun HabitEntity.reminderTimesOn(date: LocalDate): List<LocalTime> {
    if (!isDueOn(date)) return emptyList()
    return when (reminderMode) {
        HabitReminderMode.NONE -> emptyList()
        HabitReminderMode.TIMES -> reminderTimes.mapNotNull(::parseTime).distinct().sorted()
        HabitReminderMode.INTERVAL -> {
            val start = parseTime(windowStart) ?: return emptyList()
            val end = parseTime(windowEnd) ?: return emptyList()
            val step = intervalMinutes.coerceAtLeast(15).toLong()
            buildList {
                var t = start
                // Stop when the clock would wrap past midnight.
                while (!t.isAfter(end)) {
                    add(t)
                    val next = t.plusMinutes(step)
                    if (next <= t) break
                    t = next
                }
            }
        }
    }
}

/** The earliest reminder strictly after [after] across all [habits], looking up to 8 days ahead. */
fun nextReminder(habits: List<HabitEntity>, after: LocalDateTime): LocalDateTime? {
    for (offset in 0..8L) {
        val date = after.toLocalDate().plusDays(offset)
        val next = habits.flatMap { h -> h.reminderTimesOn(date) }
            .map { date.atTime(it) }
            .filter { it.isAfter(after) }
            .minOrNull()
        if (next != null) return next
    }
    return null
}

/** Habits with a reminder in the window (from, to]. */
fun remindersDue(habits: List<HabitEntity>, from: LocalDateTime, to: LocalDateTime): List<HabitEntity> {
    if (!to.isAfter(from)) return emptyList()
    val dates = generateSequence(from.toLocalDate()) { it.plusDays(1) }.takeWhile { !it.isAfter(to.toLocalDate()) }.toList()
    return habits.filter { h ->
        dates.any { d -> h.reminderTimesOn(d).any { t -> val at = d.atTime(t); at.isAfter(from) && !at.isAfter(to) } }
    }
}

/**
 * Days in a row the habit was completed, counting back from [today]. Days it isn't due are skipped,
 * and an unfinished [today] doesn't break the streak (there's still time).
 */
fun streak(habit: HabitEntity, counts: Map<LocalDate, Int>, today: LocalDate, maxDays: Int = 366): Int {
    if (habit.days and ALL_DAYS == 0) return 0
    val target = habit.targetPerDay.coerceAtLeast(1)
    var n = 0
    var date = today
    repeat(maxDays) {
        if (habit.isDueOn(date)) {
            val done = (counts[date] ?: 0) >= target
            if (done) n++ else if (date != today) return n
        }
        date = date.minusDays(1)
    }
    return n
}

/** "Every day", "Weekdays", "Weekends" or "Mon, Wed, Fri". */
fun daysSummary(days: Int): String {
    val weekdays = (0..4).sumOf { 1 shl it }
    val weekends = (1 shl 5) or (1 shl 6)
    return when (days and ALL_DAYS) {
        ALL_DAYS -> "Every day"
        weekdays -> "Weekdays"
        weekends -> "Weekends"
        0 -> "No days"
        else -> DayOfWeek.entries.filter { days and dayBit(it) != 0 }.joinToString(", ") { shortDayName(it) }
    }
}

private val clockFormat = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)

fun displayTime(value: String): String = parseTime(value)?.format(clockFormat) ?: value

/** "Reminder at 7:00 AM", "Reminders at 8:00 AM and 9:00 PM", "Every 2 hours, 9:00 AM–9:00 PM" or "No reminder". */
fun reminderSummary(habit: HabitEntity): String = when (habit.reminderMode) {
    HabitReminderMode.NONE -> "No reminder"
    HabitReminderMode.TIMES -> {
        val times = habit.reminderTimes.mapNotNull(::parseTime).distinct().sorted().map { it.format(clockFormat) }
        when (times.size) {
            0 -> "No reminder"
            1 -> "Reminder at ${times[0]}"
            else -> "Reminders at " + times.dropLast(1).joinToString(", ") + " and " + times.last()
        }
    }
    HabitReminderMode.INTERVAL ->
        "${intervalLabel(habit.intervalMinutes)}, ${displayTime(habit.windowStart)}–${displayTime(habit.windowEnd)}"
}

fun intervalLabel(minutes: Int): String = when {
    minutes % 60 == 0 && minutes == 60 -> "Every hour"
    minutes % 60 == 0 -> "Every ${minutes / 60} hours"
    minutes < 60 -> "Every $minutes min"
    else -> "Every ${minutes / 60} h ${minutes % 60} min"
}

/** Longest run of completed due days, up to [today]. Not-due days don't break a run. */
fun bestStreak(habit: HabitEntity, counts: Map<LocalDate, Int>, today: LocalDate): Int {
    if (habit.days and ALL_DAYS == 0) return 0
    val target = habit.targetPerDay.coerceAtLeast(1)
    val start = counts.keys.filter { (counts[it] ?: 0) >= target }.minOrNull() ?: return 0
    var best = 0
    var run = 0
    var date = start
    while (!date.isAfter(today)) {
        if (habit.isDueOn(date)) {
            if ((counts[date] ?: 0) >= target) {
                run++
                best = maxOf(best, run)
            } else if (date != today) {
                run = 0
            }
        }
        date = date.plusDays(1)
    }
    return best
}

/** How one day went for one habit, for the calendar. */
enum class HabitDayStatus { NOT_DUE, DONE, PARTIAL, MISSED, PENDING }

/**
 * [DONE] hit the target, [PARTIAL] some but not all, [MISSED] a past due day with nothing,
 * [PENDING] today or later with nothing yet. Days before the habit was created count as not due.
 */
fun habitDayStatus(habit: HabitEntity, count: Int, date: LocalDate, today: LocalDate, createdOn: LocalDate): HabitDayStatus {
    val target = habit.targetPerDay.coerceAtLeast(1)
    return when {
        count >= target -> HabitDayStatus.DONE
        !habit.isDueOn(date) || date.isBefore(createdOn) -> HabitDayStatus.NOT_DUE
        count > 0 -> HabitDayStatus.PARTIAL
        date.isBefore(today) -> HabitDayStatus.MISSED
        else -> HabitDayStatus.PENDING
    }
}
