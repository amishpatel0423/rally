package com.rally.tracker.domain

import kotlin.math.abs
import kotlin.math.roundToLong

enum class WeightUnit(val label: String) { LB("lb"), KG("kg") }

/** All weights are stored in lb; these convert for display and input. */
object Units {
    const val LB_PER_KG = 2.20462262185

    fun lbToKg(lb: Double): Double = lb / LB_PER_KG

    fun kgToLb(kg: Double): Double = kg * LB_PER_KG

    fun toDisplay(lb: Double, unit: WeightUnit): Double = when (unit) {
        WeightUnit.LB -> lb
        WeightUnit.KG -> lbToKg(lb)
    }

    fun fromDisplay(value: Double, unit: WeightUnit): Double = when (unit) {
        WeightUnit.LB -> value
        WeightUnit.KG -> kgToLb(value)
    }

    /** Stepper increment in the display unit. */
    fun step(unit: WeightUnit): Double = when (unit) {
        WeightUnit.LB -> 2.5
        WeightUnit.KG -> 1.0
    }

    /** Rounds to one decimal place, which is the precision shown everywhere. */
    fun round1(value: Double): Double = (value * 10).roundToLong() / 10.0
}

/** "80", "82.5", "37.2" — at most one decimal, no trailing ".0". */
fun formatNumber(value: Double): String {
    val rounded = Units.round1(value)
    return if (abs(rounded - rounded.roundToLong()) < 1e-9) rounded.roundToLong().toString() else rounded.toString()
}

/** Weight stored in lb, formatted in [unit] without the unit suffix. */
fun formatWeight(lb: Double, unit: WeightUnit): String = formatNumber(Units.toDisplay(lb, unit))

/** Epley estimated one-rep max: w × (1 + reps / 30). */
fun estimatedOneRepMax(weight: Double, reps: Int): Double = if (reps <= 0) weight else weight * (1 + reps / 30.0)
