package com.rally.tracker.domain

import com.rally.tracker.data.db.ScheduleEntity
import com.rally.tracker.data.db.ScheduleMode
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

object ScheduleResolver {
    /** The session planned for [date], or null for a rest day. */
    fun sessionIdFor(date: LocalDate, schedule: ScheduleEntity): String? = when (schedule.mode) {
        ScheduleMode.FIXED -> schedule.sessionFor(date.dayOfWeek)
        ScheduleMode.ROTATING -> rotating(date, schedule)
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

    /** Rotation: train every other day, cycling through [ScheduleEntity.rotationOrder]. */
    private fun rotating(date: LocalDate, schedule: ScheduleEntity): String? {
        val order = schedule.rotationOrder
        if (order.isEmpty()) return null
        val start = runCatching { LocalDate.parse(schedule.rotationStartDate) }.getOrElse { return null }
        val days = ChronoUnit.DAYS.between(start, date)
        if (Math.floorMod(days, 2L) != 0L) return null
        val index = Math.floorMod(days / 2, order.size.toLong()).toInt()
        return order[index]
    }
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
