package com.rally.tracker.ui.common

import com.rally.tracker.domain.Units
import com.rally.tracker.domain.WeightUnit
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToLong

// Formatters are created on each use so a locale change while the app runs is picked up.

/** "12,400 lb" */
fun formatVolume(volumeLb: Double, unit: WeightUnit): String =
    "${NumberFormat.getIntegerInstance(Locale.getDefault()).format(Units.toDisplay(volumeLb, unit).roundToLong())} ${unit.label}"

val dayHeaderFormat: DateTimeFormatter get() = DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault())
val dayHeaderWithYearFormat: DateTimeFormatter get() = DateTimeFormatter.ofPattern("EEEE, MMM d, yyyy", Locale.getDefault())
val shortDateFormat: DateTimeFormatter get() = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
val monthYearFormat: DateTimeFormatter get() = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())
val longDateFormat: DateTimeFormatter get() = DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.getDefault())

/** "Today", "Yesterday", or "Friday, Dec 4" (with the year when it isn't this year). */
fun friendlyDate(date: LocalDate, today: LocalDate = LocalDate.now()): String = when (date) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> date.format(if (date.year == today.year) dayHeaderFormat else dayHeaderWithYearFormat)
}
