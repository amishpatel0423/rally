package com.rally.tracker.domain

import com.rally.tracker.data.db.BloodPressureEntity
import com.rally.tracker.data.prefs.BpReminderSettings
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/** One systolic/diastolic reading in mmHg, with optional pulse in bpm. */
data class BpReading(val systolic: Int, val diastolic: Int, val pulse: Int? = null)

/**
 * Blood pressure categories from the AHA/ACC adult guideline. The same thresholds apply to every
 * adult regardless of age, and to teens 13 and over (AAP 2017).
 */
enum class BpCategory(val label: String, val range: String, val advice: String) {
    LOW("Low", "Under 90/60", "Usually fine if you feel well. Mention it to a doctor if you get dizzy or faint."),
    NORMAL("Normal", "Under 120 and under 80", "Healthy. Keep it up."),
    ELEVATED("Elevated", "120–129 and under 80", "A little above ideal. Exercise, less salt and good sleep help."),
    STAGE_1("High, stage 1", "130–139 or 80–89", "Worth talking to a doctor, especially if it stays here."),
    STAGE_2("High, stage 2", "140+ or 90+", "See a doctor about this soon."),
    SEVERE("Very high", "Over 180 or over 120", "Rest 5 minutes and measure again. If it's still this high, or you have chest pain, shortness of breath, weakness or vision changes, get medical help now."),
}

/** How [BpCategory] applies at the user's age, plus anything age-specific to know. */
data class BpGuidance(
    /** False under 13, where healthy ranges depend on height and sex percentiles. */
    val categoriesApply: Boolean,
    val note: String?,
)

object BloodPressure {
    fun readings(check: BloodPressureEntity): List<BpReading> = listOfNotNull(
        BpReading(check.sys1, check.dia1, check.pulse1),
        pair(check.sys2, check.dia2, check.pulse2),
        pair(check.sys3, check.dia3, check.pulse3),
    )

    private fun pair(sys: Int?, dia: Int?, pulse: Int?) =
        if (sys != null && dia != null) BpReading(sys, dia, pulse) else null

    /** The average of the readings, which is what's tracked. Pulse is averaged over readings that have one. */
    fun average(readings: List<BpReading>): BpReading {
        require(readings.isNotEmpty())
        val pulses = readings.mapNotNull { it.pulse }
        return BpReading(
            readings.map { it.systolic }.average().roundToInt(),
            readings.map { it.diastolic }.average().roundToInt(),
            if (pulses.isEmpty()) null else pulses.average().roundToInt(),
        )
    }

    fun average(check: BloodPressureEntity): BpReading = average(readings(check))

    /** The higher of the two numbers decides the category. */
    fun categorize(reading: BpReading): BpCategory {
        val (s, d) = reading
        return when {
            s > 180 || d > 120 -> BpCategory.SEVERE
            s >= 140 || d >= 90 -> BpCategory.STAGE_2
            s >= 130 || d >= 80 -> BpCategory.STAGE_1
            s >= 120 -> BpCategory.ELEVATED
            s < 90 || d < 60 -> BpCategory.LOW
            else -> BpCategory.NORMAL
        }
    }

    fun guidance(age: Int?): BpGuidance = when {
        age == null -> BpGuidance(true, "Add your age to see which ranges apply to you.")
        age < 13 -> BpGuidance(
            false,
            "For children under 13, a healthy range depends on height and sex, so doctors use percentile charts. Ask a pediatrician what's normal.",
        )
        age < 18 -> BpGuidance(true, "From 13, teens use the same ranges as adults.")
        age < 65 -> BpGuidance(true, "These ranges are the same for every adult. Under 120/80 is the goal.")
        else -> BpGuidance(
            true,
            "These ranges are the same at any adult age. For most people 65 and over, doctors aim to keep it under 130/80. Stand up slowly if low readings make you dizzy.",
        )
    }

    /** Sanity limits for entry, so a typo like 1200 is caught. */
    val systolicRange = 60..260
    val diastolicRange = 30..160
    val pulseRange = 30..220

    fun isValid(reading: BpReading): Boolean =
        reading.systolic in systolicRange && reading.diastolic in diastolicRange &&
            reading.diastolic < reading.systolic && (reading.pulse == null || reading.pulse in pulseRange)
}

/** When blood pressure reminders fire, from [com.rally.tracker.data.prefs.BpReminderSettings]. */
object BpReminders {
    /** Skip a reminder when a check was logged this recently, so it doesn't nag right after a reading. */
    const val RECENT_CHECK_MINUTES = 120L

    fun timesOn(r: BpReminderSettings, date: LocalDate): List<LocalTime> =
        if (!r.enabled || r.days and dayBit(date.dayOfWeek) == 0) emptyList()
        else r.times.mapNotNull(::parseTime).distinct().sorted()

    /** The first reminder strictly after [after], looking up to 8 days ahead. */
    fun next(r: BpReminderSettings, after: LocalDateTime): LocalDateTime? {
        for (offset in 0..8L) {
            val date = after.toLocalDate().plusDays(offset)
            timesOn(r, date).map { date.atTime(it) }.firstOrNull { it.isAfter(after) }?.let { return it }
        }
        return null
    }

    /** Whether a reminder falls in the window (from, to]. */
    fun dueBetween(r: BpReminderSettings, from: LocalDateTime, to: LocalDateTime): Boolean {
        if (!to.isAfter(from)) return false
        return generateSequence(from.toLocalDate()) { it.plusDays(1) }.takeWhile { !it.isAfter(to.toLocalDate()) }
            .any { d -> timesOn(r, d).any { t -> val at = d.atTime(t); at.isAfter(from) && !at.isAfter(to) } }
    }

    /** E.g. "8:00 AM and 8:00 PM · Every day". */
    fun summary(r: BpReminderSettings, locale: Locale = Locale.getDefault()): String {
        if (!r.enabled) return "Off"
        val fmt = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
        val times = r.times.mapNotNull(::parseTime).map { it.format(fmt) }
        val timeText = when (times.size) {
            0 -> "No times"
            1 -> times[0]
            else -> times.dropLast(1).joinToString(", ") + " and " + times.last()
        }
        val days = r.days and BpReminderSettings.EVERY_DAY
        val dayText = when (days) {
            BpReminderSettings.EVERY_DAY -> "Every day"
            0b0011111 -> "Weekdays"
            0b1100000 -> "Weekends"
            0 -> "No days"
            else -> DayOfWeek.entries.filter { days and dayBit(it) != 0 }
                .joinToString(", ") { it.getDisplayName(TextStyle.SHORT, locale) }
        }
        return "$timeText · $dayText"
    }
}
