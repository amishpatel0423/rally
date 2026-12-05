package com.rally.tracker.data.backup

import com.rally.tracker.data.db.ExerciseEntity
import com.rally.tracker.data.db.ExerciseType
import com.rally.tracker.data.db.SessionEntity
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/** One set read from a CSV export. Weights are already converted to pounds. */
data class CsvSetRow(
    val date: LocalDate,
    val exercise: String,
    val session: String?,
    val weightLb: Double?,
    val reps: Int?,
    val seconds: Int?,
    val rpe: Double?,
    val note: String,
    val pain: Boolean,
    /** Row order in the file, to keep sets and exercises in their logged order. */
    val order: Int,
)

data class CsvParseResult(val rows: List<CsvSetRow>, val skippedRows: Int, val format: String)

/**
 * Reads workout history exported as CSV by Rally, Strong or Hevy (or any CSV with date, exercise,
 * weight and reps columns) and turns it into a [BackupFile] that can be merged like a JSON backup.
 */
object CsvImporter {
    private const val KG_TO_LB = 2.2046226218

    class UnsupportedCsv(message: String) : Exception(message)

    fun parse(text: String): CsvParseResult {
        val clean = text.removePrefix("\uFEFF")
        val firstLine = clean.lineSequence().firstOrNull().orEmpty()
        val delimiter = if (firstLine.count { it == ';' } > firstLine.count { it == ',' }) ';' else ','
        val table = readCsv(clean, delimiter).filter { row -> row.any { it.isNotBlank() } }
        if (table.size < 2) throw UnsupportedCsv("The file has no rows to import.")

        val header = table.first().map { it.trim().lowercase(Locale.ROOT) }
        fun col(vararg names: String): Int? = names.firstNotNullOfOrNull { n -> header.indexOf(n).takeIf { it >= 0 } }

        val dateCol = col("date", "start_time", "workout date", "start time") ?: throw UnsupportedCsv("No date column found.")
        val exerciseCol = col("exercise", "exercise name", "exercise_title", "exercise_name") ?: throw UnsupportedCsv("No exercise column found.")
        val lbCol = col("weight_lb", "weight_lbs", "weight (lbs)", "weight (lb)")
        val kgCol = col("weight_kg", "weight (kg)")
        val plainWeightCol = col("weight")
        val unitCol = col("weight unit", "weight_unit", "unit")
        val repsCol = col("reps")
        val secondsCol = col("seconds", "duration_seconds", "duration (s)", "time")
        val rpeCol = col("rpe")
        val sessionCol = col("session", "workout name", "title", "workout")
        val noteCol = col("note", "notes", "exercise_notes")
        val painCol = col("pain")
        val setTypeCol = col("set_type")

        val format = when {
            "exercise_title" in header -> "Hevy"
            "exercise name" in header -> "Strong"
            "set_number" in header && "session" in header -> "Rally"
            else -> "CSV"
        }

        val rows = mutableListOf<CsvSetRow>()
        var skipped = 0
        table.drop(1).forEachIndexed { index, cells ->
            fun cell(i: Int?) = i?.let { cells.getOrNull(it)?.trim() }.orEmpty()
            val date = parseDate(cell(dateCol))
            val exercise = cell(exerciseCol)
            if (date == null || exercise.isEmpty()) {
                skipped++
                return@forEachIndexed
            }
            if (cell(setTypeCol).equals("warmup", ignoreCase = true)) {
                skipped++
                return@forEachIndexed
            }
            val weightLb = when {
                lbCol != null -> number(cell(lbCol))
                kgCol != null -> number(cell(kgCol))?.times(KG_TO_LB)
                plainWeightCol != null -> number(cell(plainWeightCol))?.let { w ->
                    if (cell(unitCol).lowercase(Locale.ROOT).startsWith("kg")) w * KG_TO_LB else w
                }
                else -> null
            }?.takeIf { it > 0 }?.let { Math.round(it * 10) / 10.0 }
            val reps = number(cell(repsCol))?.toInt()?.takeIf { it > 0 }
            val seconds = number(cell(secondsCol))?.toInt()?.takeIf { it > 0 }
            if (weightLb == null && reps == null && seconds == null) {
                skipped++
                return@forEachIndexed
            }
            rows += CsvSetRow(
                date = date,
                exercise = exercise,
                session = cell(sessionCol).ifBlank { null },
                weightLb = weightLb,
                reps = reps,
                seconds = seconds,
                rpe = number(cell(rpeCol)),
                note = cell(noteCol),
                pain = cell(painCol).equals("true", ignoreCase = true),
                order = index,
            )
        }
        if (rows.isEmpty()) throw UnsupportedCsv("No sets with weight, reps or time were found.")
        return CsvParseResult(rows, skipped, format)
    }

    /**
     * Builds a backup from parsed rows. Exercise names are matched to [existing] exercises first
     * (ignoring case), then to [libraryLookup] (the bundled exercise database), and otherwise a new
     * exercise is made. Session names that match a plan session are linked to it.
     */
    fun toBackup(
        rows: List<CsvSetRow>,
        existing: List<ExerciseEntity>,
        sessions: List<SessionEntity>,
        libraryLookup: (String) -> ExerciseEntity?,
        now: Long,
        appVersion: String,
    ): BackupFile {
        val byName = existing.associateBy { it.name.trim().lowercase(Locale.ROOT) }.toMutableMap()
        val newExercises = mutableListOf<ExerciseEntity>()
        fun exerciseFor(name: String, sample: List<CsvSetRow>): ExerciseEntity {
            val key = name.trim().lowercase(Locale.ROOT)
            byName[key]?.let { return it }
            val made = libraryLookup(name) ?: ExerciseEntity(
                id = UUID.randomUUID().toString(),
                name = name.trim(),
                type = when {
                    sample.any { it.weightLb != null } -> ExerciseType.WEIGHT
                    sample.any { it.reps != null } -> ExerciseType.BODYWEIGHT
                    else -> ExerciseType.TIMED
                },
                perSide = false,
                sideLabel = null,
                defaultSets = 3,
                targetReps = sample.mapNotNull { it.reps }.takeIf { it.isNotEmpty() }?.let { it.sum() / it.size },
                targetSeconds = sample.mapNotNull { it.seconds }.takeIf { it.isNotEmpty() }?.let { it.sum() / it.size },
                formTip = null,
                safetyNote = null,
                progressionStepLb = 2.5,
                isArchived = false,
            )
            byName[key] = made
            newExercises += made
            return made
        }

        val sessionByName = sessions.associateBy { it.name.trim().lowercase(Locale.ROOT) }
        val rowsByName = rows.groupBy { it.exercise.trim().lowercase(Locale.ROOT) }
        val days = mutableListOf<BWorkoutDay>()
        val entries = mutableListOf<BEntry>()
        val sets = mutableListOf<BSet>()
        rows.groupBy { it.date }.toSortedMap().forEach { (date, dayRows) ->
            val sessionId = dayRows.firstNotNullOfOrNull { it.session }?.let { sessionByName[it.trim().lowercase(Locale.ROOT)]?.id }
            val day = BWorkoutDay(UUID.randomUUID().toString(), date.toString(), sessionId, "")
            days += day
            val baseTime = date.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() + 12 * 3_600_000L
            dayRows.groupBy { it.exercise.trim().lowercase(Locale.ROOT) }.entries
                .sortedBy { (_, list) -> list.minOf { it.order } }
                .forEachIndexed { i, (key, exerciseRows) ->
                    val exercise = exerciseFor(exerciseRows.first().exercise, rowsByName[key].orEmpty())
                    val entryId = UUID.randomUUID().toString()
                    val time = baseTime + i * 60_000L
                    entries += BEntry(
                        id = entryId,
                        workoutDayId = day.id,
                        exerciseId = exercise.id,
                        status = "DONE",
                        note = exerciseRows.map { it.note }.filter { it.isNotBlank() }.distinct().joinToString(" · "),
                        painFlag = exerciseRows.any { it.pain },
                        createdAt = time,
                        updatedAt = time,
                    )
                    exerciseRows.sortedBy { it.order }.forEachIndexed { n, r ->
                        sets += BSet(UUID.randomUUID().toString(), entryId, n + 1, r.weightLb, r.reps, r.seconds, r.rpe, false)
                    }
                }
        }
        return BackupFile(
            schemaVersion = BackupFile.CURRENT_SCHEMA,
            appVersion = appVersion,
            exportedAt = now,
            sessions = emptyList(),
            exercises = newExercises.map { it.toBackup() },
            sessionExercises = emptyList(),
            workoutDays = days,
            entries = entries,
            sets = sets,
        )
    }

    private fun number(s: String): Double? = s.replace(',', '.').toDoubleOrNull()

    private val dateTimeFormats = listOf(
        "yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd HH:mm", "yyyy-MM-dd'T'HH:mm:ss", "d MMM yyyy, HH:mm", "d MMM yyyy HH:mm",
        "MMM d, yyyy, h:mm a", "M/d/yyyy H:mm", "M/d/yyyy h:mm a",
    ).map { DateTimeFormatter.ofPattern(it, Locale.ENGLISH) }
    private val dateFormats = listOf("yyyy-MM-dd", "M/d/yyyy", "d MMM yyyy", "MMM d, yyyy", "dd.MM.yyyy")
        .map { DateTimeFormatter.ofPattern(it, Locale.ENGLISH) }

    fun parseDate(raw: String): LocalDate? {
        val s = raw.trim().trim('"')
        if (s.isEmpty()) return null
        if (s.length >= 10 && s[4] == '-' && s[7] == '-') runCatching { return LocalDate.parse(s.substring(0, 10)) }
        dateTimeFormats.forEach { f -> runCatching { return LocalDateTime.parse(s, f).toLocalDate() } }
        dateFormats.forEach { f -> runCatching { return LocalDate.parse(s, f) } }
        return null
    }

    /** RFC 4180 reader: quoted fields may contain the delimiter, quotes ("") and line breaks. */
    fun readCsv(text: String, delimiter: Char = ','): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') {
                        field.append('"'); i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(c)
                }
            } else {
                when (c) {
                    '"' -> inQuotes = true
                    delimiter -> { row.add(field.toString()); field.clear() }
                    '\r' -> {}
                    '\n' -> { row.add(field.toString()); field.clear(); rows.add(row); row = mutableListOf() }
                    else -> field.append(c)
                }
            }
            i++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) {
            row.add(field.toString()); rows.add(row)
        }
        return rows
    }
}
