package com.rally.tracker.domain

import com.rally.tracker.data.db.DatedEntry
import com.rally.tracker.data.db.DaySummary
import com.rally.tracker.data.db.SetLogEntity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

data class ChartPoint(val date: LocalDate, val value: Double)

/** A record and the day it was set. Weight is in lb. */
data class SetRecord(val date: LocalDate, val weightLb: Double, val reps: Int)

data class RepsAtWeight(val weightLb: Double, val reps: Int, val date: LocalDate)

data class WeeklySummary(val sessions: Int, val plannedSessions: Int, val totalSets: Int, val streakWeeks: Int)

object ProgressStats {
    private fun List<DatedEntry>.weightedSets(): List<Pair<LocalDate, SetLogEntity>> = flatMap { entry ->
        val date = LocalDate.parse(entry.date)
        entry.sets.filter { it.weightLb != null && (it.reps ?: 0) > 0 }.map { date to it }
    }

    /** Heaviest weight lifted on each day, oldest first. */
    fun topSetSeries(entries: List<DatedEntry>): List<ChartPoint> =
        perDay(entries) { sets -> sets.mapNotNull { it.weightLb }.maxOrNull() }

    /** Best Epley estimated 1RM on each day, oldest first. */
    fun oneRepMaxSeries(entries: List<DatedEntry>): List<ChartPoint> =
        perDay(entries) { sets ->
            sets.filter { it.weightLb != null && (it.reps ?: 0) > 0 }
                .maxOfOrNull { estimatedOneRepMax(it.weightLb!!, it.reps!!) }
        }

    /** Most reps in a set on each day (bodyweight exercises). */
    fun repsSeries(entries: List<DatedEntry>): List<ChartPoint> =
        perDay(entries) { sets -> sets.mapNotNull { it.reps }.maxOrNull()?.toDouble() }

    /** Longest set on each day, in seconds (timed and cardio exercises). */
    fun secondsSeries(entries: List<DatedEntry>): List<ChartPoint> =
        perDay(entries) { sets -> sets.mapNotNull { it.seconds }.maxOrNull()?.toDouble() }

    fun heaviest(entries: List<DatedEntry>): SetRecord? =
        entries.weightedSets()
            .maxWithOrNull(compareBy<Pair<LocalDate, SetLogEntity>> { it.second.weightLb!! }.thenBy { it.second.reps!! })
            ?.let { (date, set) -> SetRecord(date, set.weightLb!!, set.reps!!) }

    fun bestOneRepMax(entries: List<DatedEntry>): SetRecord? =
        entries.weightedSets()
            .maxByOrNull { (_, set) -> estimatedOneRepMax(set.weightLb!!, set.reps!!) }
            ?.let { (date, set) -> SetRecord(date, set.weightLb!!, set.reps!!) }

    /** Most reps achieved at each weight, heaviest weight first. */
    fun mostRepsAtEachWeight(entries: List<DatedEntry>): List<RepsAtWeight> =
        entries.weightedSets()
            .groupBy { (_, set) -> Units.round1(set.weightLb!!) }
            .map { (weight, sets) ->
                val (date, best) = sets.maxWith(compareBy<Pair<LocalDate, SetLogEntity>> { it.second.reps!! }.thenBy { it.first })
                RepsAtWeight(weight, best.reps!!, date)
            }
            .sortedByDescending { it.weightLb }

    /**
     * Sessions and sets in the week containing [today] (weeks start on Monday), plus the number of
     * consecutive weeks with at least one workout. The streak counts this week only once it has one.
     */
    fun weeklySummary(days: List<DaySummary>, today: LocalDate, plannedSessions: Int): WeeklySummary {
        val trainingDays = days.filter { it.doneCount > 0 }
        val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val thisWeek = trainingDays.filter { LocalDate.parse(it.date) in weekStart..today }
        val trainedWeeks = trainingDays.map { LocalDate.parse(it.date).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }.toSet()

        var cursor = if (weekStart in trainedWeeks) weekStart else weekStart.minusWeeks(1)
        var streak = 0
        while (cursor in trainedWeeks) {
            streak++
            cursor = cursor.minusWeeks(1)
        }
        return WeeklySummary(
            sessions = thisWeek.size,
            plannedSessions = plannedSessions,
            totalSets = thisWeek.sumOf { it.setCount },
            streakWeeks = streak,
        )
    }

    private fun perDay(entries: List<DatedEntry>, value: (List<SetLogEntity>) -> Double?): List<ChartPoint> =
        entries.groupBy { it.date }
            .mapNotNull { (date, dayEntries) -> value(dayEntries.flatMap { it.sets })?.let { ChartPoint(LocalDate.parse(date), it) } }
            .sortedBy { it.date }
}
