package com.rally.tracker.data.backup

import com.rally.tracker.data.db.EntryStatus

/** One CSV row per logged set: date, session, exercise, set_number, weight_lb, reps, seconds, rpe, pain, note. */
object CsvExporter {
    val HEADER = listOf("date", "session", "exercise", "set_number", "weight_lb", "reps", "seconds", "rpe", "pain", "note")

    fun export(file: BackupFile): String {
        val sessions = file.sessions.associate { it.id to it.name }
        val exercises = file.exercises.associate { it.id to it.name }
        val days = file.workoutDays.associateBy { it.id }
        val setsByEntry = file.sets.groupBy { it.entryId }

        val rows = file.entries
            .filter { it.status == EntryStatus.DONE.name }
            .sortedWith(compareBy({ days[it.workoutDayId]?.date }, { it.createdAt }))
            .flatMap { entry ->
                val day = days[entry.workoutDayId]
                setsByEntry[entry.id].orEmpty().sortedBy { it.setNumber }.map { set ->
                    listOf(
                        day?.date.orEmpty(),
                        day?.sessionId?.let { sessions[it] }.orEmpty(),
                        exercises[entry.exerciseId].orEmpty(),
                        set.setNumber.toString(),
                        set.weightLb?.let(::plain).orEmpty(),
                        set.reps?.toString().orEmpty(),
                        set.seconds?.toString().orEmpty(),
                        set.rpe?.let(::plain).orEmpty(),
                        entry.painFlag.toString(),
                        entry.note,
                    )
                }
            }
        return (listOf(HEADER) + rows).joinToString("\r\n", postfix = "\r\n") { row -> row.joinToString(",") { escape(it) } }
    }

    private fun plain(value: Double): String =
        if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()

    /** RFC 4180 quoting: wrap in quotes when needed and double any quotes inside. */
    fun escape(value: String): String =
        if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + value.replace("\"", "\"\"") + "\"" else value
}
