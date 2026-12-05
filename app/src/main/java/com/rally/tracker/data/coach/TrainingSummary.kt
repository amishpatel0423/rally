package com.rally.tracker.data.coach

import com.rally.tracker.data.backup.BackupFile
import java.time.LocalDate

/**
 * Plain-text digest of the user's plan and recent training, small enough to hand to Claude
 * (in-app coach or the share sheet) without sending the whole database.
 */
object TrainingSummary {
    fun build(file: BackupFile, today: LocalDate, weeks: Int = 8, unitLabel: String = "lb"): String = buildString {
        val exercises = file.exercises.associateBy { it.id }
        val sessions = file.sessions.sortedBy { it.sortOrder }
        val sessionNames = sessions.associate { it.id to it.name }

        appendLine("# Rally training summary (exported $today)")
        appendLine("Weights are in pounds (lb). The user's display unit is $unitLabel.")
        appendLine()

        appendLine("## Current plan")
        sessions.forEach { s ->
            appendLine("### ${s.name}")
            file.sessionExercises.filter { it.sessionId == s.id }.sortedBy { it.sortOrder }.forEach { link ->
                val e = exercises[link.exerciseId] ?: return@forEach
                val target = when {
                    e.targetReps != null -> "${e.defaultSets} × ${e.targetReps}${if (e.perSide) " per ${e.sideLabel ?: "side"}" else ""}"
                    e.targetSeconds != null && e.type == "CARDIO" -> "${e.targetSeconds / 60} min"
                    e.targetSeconds != null -> "${e.defaultSets} × ${e.targetSeconds}s"
                    else -> "${e.defaultSets} sets"
                }
                append("- ${e.name} ($target)")
                e.safetyNote?.let { append(" — note: $it") }
                appendLine()
            }
        }
        file.schedule?.let { sch ->
            appendLine()
            if (sch.mode == "ROTATING") {
                appendLine("Schedule: rotating ${sch.rotationOrder.joinToString(" → ") { sessionNames[it] ?: "Rest" }}")
            } else {
                appendLine("Schedule: " + sch.days.entries.joinToString { (day, id) -> "${day.replaceFirstChar { it.uppercase() }} ${sessionNames[id] ?: "rest"}" })
            }
        }
        appendLine()

        val since = today.minusWeeks(weeks.toLong())
        val days = file.workoutDays.filter { runCatching { LocalDate.parse(it.date) }.getOrNull()?.let { d -> d > since } == true }
            .sortedBy { it.date }
        val entriesByDay = file.entries.groupBy { it.workoutDayId }
        val setsByEntry = file.sets.groupBy { it.entryId }
        appendLine("## Workouts in the last $weeks weeks (${days.size} days)")
        if (days.isEmpty()) appendLine("No workouts logged yet.")
        days.forEach { day ->
            appendLine("### ${day.date} — ${day.sessionId?.let { sessionNames[it] } ?: "Extra"}")
            if (day.notes.isNotBlank()) appendLine("Notes: ${day.notes}")
            entriesByDay[day.id].orEmpty().sortedBy { it.createdAt }.forEach { entry ->
                val name = exercises[entry.exerciseId]?.name ?: "Unknown exercise"
                if (entry.status == "SKIPPED") {
                    appendLine("- $name: skipped${entry.note.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""}")
                    return@forEach
                }
                val sets = setsByEntry[entry.id].orEmpty().sortedBy { it.setNumber }.joinToString(", ") { s ->
                    listOfNotNull(
                        s.weightLb?.let { w -> "${plain(w)} lb" },
                        s.reps?.let { "× $it" },
                        s.seconds?.let { "${it}s" },
                        s.rpe?.let { "RPE ${plain(it)}" },
                        "PR".takeIf { s.isPr },
                    ).joinToString(" ")
                }
                append("- $name: $sets")
                if (entry.painFlag) append(" [PAIN FLAGGED]")
                if (entry.note.isNotBlank()) append(" — ${entry.note}")
                appendLine()
            }
        }

        val metrics = file.bodyMetrics.sortedBy { it.date }.takeLast(6)
        if (metrics.isNotEmpty()) {
            appendLine()
            appendLine("## Body measurements (latest)")
            metrics.forEach { m ->
                appendLine("- ${m.date}: " + listOfNotNull(m.weightLb?.let { "${plain(it)} lb" }, m.waistIn?.let { "waist ${plain(it)} in" }).joinToString(", "))
            }
        }
    }.trimEnd()

    private fun plain(v: Double): String = if (v % 1.0 == 0.0) v.toLong().toString() else String.format(java.util.Locale.US, "%.1f", v)
}
