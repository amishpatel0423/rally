package com.rally.tracker.domain

import com.rally.tracker.data.db.REST_DAY_SESSION_ID
import com.rally.tracker.data.db.ScheduleEntity
import com.rally.tracker.data.db.ScheduleMode
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Works out which session falls on a date.
 *
 * Training days walk through a cycle of sessions: the weekly sessions in Monday-to-Sunday order for a
 * fixed schedule, or the rotation order. Switching a day's session ([withSwitch]) shifts where in that
 * cycle the following training days land, so the plan carries on in sequence from the switch.
 */
object ScheduleResolver {
    /** A Monday far in the past that fixed-schedule positions count from. */
    private val ORIGIN_MONDAY: LocalDate = LocalDate.of(2000, 1, 3)

    /** The session planned for [date], or null for a rest day. */
    fun sessionIdFor(date: LocalDate, schedule: ScheduleEntity): String? {
        val position = position(date, schedule) ?: return null
        val cycle = cycle(schedule)
        return cycle[Math.floorMod(position + shiftAt(date, schedule), cycle.size.toLong()).toInt()]
    }

    /** Next date after [from] (exclusive) that has a session, searching up to two weeks ahead. */
    fun nextTrainingDay(from: LocalDate, schedule: ScheduleEntity): Pair<LocalDate, String>? =
        (1L..14L).asSequence()
            .map { from.plusDays(it) }
            .mapNotNull { date -> sessionIdFor(date, schedule)?.let { date to it } }
            .firstOrNull()

    /** Planned sessions from [from] through [through] (both inclusive), skipping rest days. */
    fun upcoming(from: LocalDate, through: LocalDate, schedule: ScheduleEntity): List<Pair<LocalDate, String>> =
        generateSequence(from) { it.plusDays(1) }
            .takeWhile { !it.isAfter(through) }
            .mapNotNull { date -> sessionIdFor(date, schedule)?.let { date to it } }
            .toList()

    /** The sessions training days go through, in order. */
    fun cycle(schedule: ScheduleEntity): List<String> = when (schedule.mode) {
        ScheduleMode.FIXED -> DayOfWeek.entries.mapNotNull { schedule.sessionFor(it) }
        ScheduleMode.ROTATING -> schedule.rotationOrder
    }

    /**
     * The schedule after the user switches [date] to [sessionId] (or to [REST_DAY_SESSION_ID]), shifted so
     * the training days after [date] carry on in sequence:
     * - another session on a training day: the next training day gets the session after it;
     * - a rest day instead of a session: the next training day gets the session that was skipped;
     * - a session on a rest day: the next training day gets the session after it.
     *
     * Returns null when the plan should stay as it is, e.g. the session is not part of the cycle.
     */
    fun withSwitch(date: LocalDate, sessionId: String, schedule: ScheduleEntity): ScheduleEntity? {
        val cycle = cycle(schedule)
        if (cycle.isEmpty()) return null
        val size = cycle.size
        val current = shiftAt(date, schedule)
        val position = position(date, schedule)
        val offset = when {
            sessionId == REST_DAY_SESSION_ID -> {
                position ?: return null
                // The next training day takes over the session planned today.
                current - 1
            }
            position != null -> {
                val start = Math.floorMod(position + current, size.toLong()).toInt()
                cycle.indexFrom(sessionId, start)?.let { it - position } ?: return null
            }
            else -> {
                val next = (1L..14L).firstNotNullOfOrNull { position(date.plusDays(it), schedule) } ?: return null
                val start = Math.floorMod(next + current - 1, size.toLong()).toInt()
                cycle.indexFrom(sessionId, start)?.let { it + 1 - next } ?: return null
            }
        }
        return schedule.copy(shiftFromDate = date.toString(), shiftOffset = Math.floorMod(offset, size.toLong()).toInt())
    }

    /** How far training days on [date] are shifted along the cycle. */
    private fun shiftAt(date: LocalDate, schedule: ScheduleEntity): Long {
        val from = schedule.shiftFromDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return 0
        return if (date.isBefore(from)) 0 else schedule.shiftOffset.toLong()
    }

    /** How many training days come before [date], counted from a fixed origin; null when [date] is a rest day. */
    private fun position(date: LocalDate, schedule: ScheduleEntity): Long? = when (schedule.mode) {
        ScheduleMode.FIXED -> {
            if (schedule.sessionFor(date.dayOfWeek) == null) {
                null
            } else {
                val perWeek = cycle(schedule).size
                val weeks = Math.floorDiv(ChronoUnit.DAYS.between(ORIGIN_MONDAY, date), 7L)
                val slot = DayOfWeek.entries.take(date.dayOfWeek.ordinal).count { schedule.sessionFor(it) != null }
                weeks * perWeek + slot
            }
        }
        // Rotation: train every other day from the start date.
        ScheduleMode.ROTATING -> {
            val start = runCatching { LocalDate.parse(schedule.rotationStartDate) }.getOrNull()
            val days = start?.let { ChronoUnit.DAYS.between(it, date) }
            if (schedule.rotationOrder.isEmpty() || days == null || Math.floorMod(days, 2L) != 0L) null else Math.floorDiv(days, 2L)
        }
    }

    /** First index of [id] at or after [start], wrapping around. */
    private fun List<String>.indexFrom(id: String, start: Int): Int? =
        indices.map { (start + it) % size }.firstOrNull { this[it] == id }
}

fun ScheduleEntity.sessionFor(day: DayOfWeek): String? = when (day) {
    DayOfWeek.MONDAY -> mondaySessionId
    DayOfWeek.TUESDAY -> tuesdaySessionId
    DayOfWeek.WEDNESDAY -> wednesdaySessionId
    DayOfWeek.THURSDAY -> thursdaySessionId
    DayOfWeek.FRIDAY -> fridaySessionId
    DayOfWeek.SATURDAY -> saturdaySessionId
    DayOfWeek.SUNDAY -> sundaySessionId
}

fun ScheduleEntity.withSession(day: DayOfWeek, sessionId: String?): ScheduleEntity = when (day) {
    DayOfWeek.MONDAY -> copy(mondaySessionId = sessionId)
    DayOfWeek.TUESDAY -> copy(tuesdaySessionId = sessionId)
    DayOfWeek.WEDNESDAY -> copy(wednesdaySessionId = sessionId)
    DayOfWeek.THURSDAY -> copy(thursdaySessionId = sessionId)
    DayOfWeek.FRIDAY -> copy(fridaySessionId = sessionId)
    DayOfWeek.SATURDAY -> copy(saturdaySessionId = sessionId)
    DayOfWeek.SUNDAY -> copy(sundaySessionId = sessionId)
}
