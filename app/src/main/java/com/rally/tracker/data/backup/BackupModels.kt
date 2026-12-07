package com.rally.tracker.data.backup

import com.rally.tracker.data.db.BloodPressureEntity
import com.rally.tracker.data.db.BodyMetricEntity
import com.rally.tracker.data.db.EntryEntity
import com.rally.tracker.data.db.EntryStatus
import com.rally.tracker.data.db.HabitCheckEntity
import com.rally.tracker.data.db.HabitEntity
import com.rally.tracker.data.db.HabitReminderMode
import com.rally.tracker.data.db.PhysioItemEntity
import com.rally.tracker.data.db.ExerciseEntity
import com.rally.tracker.data.db.ExerciseType
import com.rally.tracker.data.db.PhysioCheckEntity
import com.rally.tracker.data.db.ScheduleEntity
import com.rally.tracker.data.db.ScheduleMode
import com.rally.tracker.data.db.SessionEntity
import com.rally.tracker.data.db.SessionExerciseEntity
import com.rally.tracker.data.db.SetLogEntity
import com.rally.tracker.data.db.SwapSuggestionEntity
import com.rally.tracker.data.db.WorkoutDayEntity
import kotlinx.serialization.Serializable

/**
 * The backup file format. These classes are deliberately separate from the Room entities so the
 * database can evolve without breaking old backups; bump [CURRENT_SCHEMA] when the format changes.
 */
@Serializable
data class BackupFile(
    val schemaVersion: Int,
    val app: String = "Rally",
    val appVersion: String,
    val exportedAt: Long,
    val account: String? = null,
    val sessions: List<BSession>,
    val exercises: List<BExercise>,
    val sessionExercises: List<BSessionExercise>,
    val schedule: BSchedule? = null,
    val swaps: List<BSwap> = emptyList(),
    val workoutDays: List<BWorkoutDay>,
    val entries: List<BEntry>,
    val sets: List<BSet>,
    val bodyMetrics: List<BBodyMetric> = emptyList(),
    val physioChecks: List<BPhysioCheck> = emptyList(),
    /** Null in backups made before physio exercises were editable: the current ones are kept then. */
    val physioItems: List<BPhysioItem>? = null,
    val habits: List<BHabit> = emptyList(),
    val habitChecks: List<BHabitCheck> = emptyList(),
    val bloodPressure: List<BBloodPressure> = emptyList(),
    val settings: Map<String, String> = emptyMap(),
) {
    companion object {
        const val CURRENT_SCHEMA = 1
    }
}

@Serializable data class BSession(val id: String, val name: String, val colorToken: String, val warmup: String, val sortOrder: Int)

@Serializable
data class BExercise(
    val id: String,
    val name: String,
    val type: String,
    val perSide: Boolean,
    val sideLabel: String? = null,
    val defaultSets: Int,
    val targetReps: Int? = null,
    val targetSeconds: Int? = null,
    val formTip: String? = null,
    val safetyNote: String? = null,
    val progressionStepLb: Double = 2.5,
    val isArchived: Boolean = false,
)

@Serializable data class BSessionExercise(val sessionId: String, val exerciseId: String, val sortOrder: Int)

@Serializable
data class BSchedule(
    val mode: String,
    val days: Map<String, String> = emptyMap(),
    val rotationOrder: List<String>,
    val rotationStartDate: String,
    val shiftFromDate: String? = null,
    val shiftOffset: Int = 0,
)

@Serializable data class BSwap(val exerciseId: String, val alternativeExerciseId: String)

@Serializable data class BWorkoutDay(val id: String, val date: String, val sessionId: String? = null, val notes: String = "", val place: String? = null)

@Serializable
data class BEntry(
    val id: String,
    val workoutDayId: String,
    val exerciseId: String,
    val status: String,
    val note: String = "",
    val painFlag: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
data class BSet(
    val id: String,
    val entryId: String,
    val setNumber: Int,
    val weightLb: Double? = null,
    val reps: Int? = null,
    val seconds: Int? = null,
    val rpe: Double? = null,
    val isPr: Boolean = false,
)

@Serializable data class BBodyMetric(val id: String, val date: String, val weightLb: Double? = null, val waistIn: Double? = null)

@Serializable data class BPhysioCheck(val date: String, val itemKey: String, val done: Boolean)

// ---- Mapping ----

fun SessionEntity.toBackup() = BSession(id, name, colorToken, warmup, sortOrder)
fun BSession.toEntity() = SessionEntity(id, name, colorToken, warmup, sortOrder)

fun ExerciseEntity.toBackup() = BExercise(
    id, name, type.name, perSide, sideLabel, defaultSets, targetReps, targetSeconds, formTip, safetyNote, progressionStepLb, isArchived,
)
fun BExercise.toEntity() = ExerciseEntity(
    id = id,
    name = name,
    type = runCatching { ExerciseType.valueOf(type) }.getOrDefault(ExerciseType.WEIGHT),
    perSide = perSide,
    sideLabel = sideLabel,
    defaultSets = defaultSets,
    targetReps = targetReps,
    targetSeconds = targetSeconds,
    formTip = formTip,
    safetyNote = safetyNote,
    progressionStepLb = progressionStepLb,
    isArchived = isArchived,
)

fun SessionExerciseEntity.toBackup() = BSessionExercise(sessionId, exerciseId, sortOrder)
fun BSessionExercise.toEntity() = SessionExerciseEntity(sessionId, exerciseId, sortOrder)

private val dayKeys = listOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday")

fun ScheduleEntity.toBackup() = BSchedule(
    mode = mode.name,
    days = dayKeys.zip(
        listOf(mondaySessionId, tuesdaySessionId, wednesdaySessionId, thursdaySessionId, fridaySessionId, saturdaySessionId, sundaySessionId),
    ).mapNotNull { (k, v) -> v?.let { k to it } }.toMap(),
    rotationOrder = rotationOrder,
    rotationStartDate = rotationStartDate,
    shiftFromDate = shiftFromDate,
    shiftOffset = shiftOffset,
)
fun BSchedule.toEntity() = ScheduleEntity(
    mode = runCatching { ScheduleMode.valueOf(mode) }.getOrDefault(ScheduleMode.FIXED),
    mondaySessionId = days["monday"],
    tuesdaySessionId = days["tuesday"],
    wednesdaySessionId = days["wednesday"],
    thursdaySessionId = days["thursday"],
    fridaySessionId = days["friday"],
    saturdaySessionId = days["saturday"],
    sundaySessionId = days["sunday"],
    rotationOrder = rotationOrder,
    rotationStartDate = rotationStartDate,
    shiftFromDate = shiftFromDate,
    shiftOffset = shiftOffset,
)

fun SwapSuggestionEntity.toBackup() = BSwap(exerciseId, alternativeExerciseId)
fun BSwap.toEntity() = SwapSuggestionEntity(exerciseId, alternativeExerciseId)

fun WorkoutDayEntity.toBackup() = BWorkoutDay(id, date, sessionId, notes, place)
fun BWorkoutDay.toEntity() = WorkoutDayEntity(id, date, sessionId, notes, place)

fun EntryEntity.toBackup() = BEntry(id, workoutDayId, exerciseId, status.name, note, painFlag, createdAt, updatedAt)
fun BEntry.toEntity() = EntryEntity(
    id, workoutDayId, exerciseId,
    runCatching { EntryStatus.valueOf(status) }.getOrDefault(EntryStatus.DONE),
    note, painFlag, createdAt, updatedAt,
)

fun SetLogEntity.toBackup() = BSet(id, entryId, setNumber, weightLb, reps, seconds, rpe, isPr)
fun BSet.toEntity() = SetLogEntity(id, entryId, setNumber, weightLb, reps, seconds, rpe, isPr)

fun BodyMetricEntity.toBackup() = BBodyMetric(id, date, weightLb, waistIn)
fun BBodyMetric.toEntity() = BodyMetricEntity(id, date, weightLb, waistIn)

fun PhysioCheckEntity.toBackup() = BPhysioCheck(date, itemKey, done)
fun BPhysioCheck.toEntity() = PhysioCheckEntity(date, itemKey, done)

@Serializable data class BPhysioItem(val key: String, val title: String, val detail: String, val sortOrder: Int)

@Serializable
data class BHabit(
    val id: String,
    val name: String,
    val emoji: String,
    val colorToken: String,
    val days: Int = 127,
    val targetPerDay: Int = 1,
    val reminderMode: String = "NONE",
    val reminderTimes: List<String> = emptyList(),
    val intervalMinutes: Int = 120,
    val windowStart: String = "09:00",
    val windowEnd: String = "21:00",
    val sortOrder: Int = 0,
    val archived: Boolean = false,
    val createdAt: Long = 0,
)

@Serializable data class BHabitCheck(val habitId: String, val date: String, val count: Int, val updatedAt: Long = 0)

fun PhysioItemEntity.toBackup() = BPhysioItem(key, title, detail, sortOrder)
fun BPhysioItem.toEntity() = PhysioItemEntity(key, title, detail, sortOrder)

fun HabitEntity.toBackup() = BHabit(
    id, name, emoji, colorToken, days, targetPerDay, reminderMode.name, reminderTimes,
    intervalMinutes, windowStart, windowEnd, sortOrder, archived, createdAt,
)
fun BHabit.toEntity() = HabitEntity(
    id, name, emoji, colorToken, days, targetPerDay.coerceAtLeast(1),
    runCatching { HabitReminderMode.valueOf(reminderMode) }.getOrDefault(HabitReminderMode.NONE),
    reminderTimes, intervalMinutes.coerceAtLeast(15), windowStart, windowEnd, sortOrder, archived, createdAt,
)

fun HabitCheckEntity.toBackup() = BHabitCheck(habitId, date, count, updatedAt)
fun BHabitCheck.toEntity() = HabitCheckEntity(habitId, date, count, updatedAt)

@Serializable
data class BBloodPressure(
    val id: String,
    val date: String,
    val takenAt: Long,
    val sys1: Int,
    val dia1: Int,
    val pulse1: Int? = null,
    val sys2: Int? = null,
    val dia2: Int? = null,
    val pulse2: Int? = null,
    val sys3: Int? = null,
    val dia3: Int? = null,
    val pulse3: Int? = null,
    val note: String = "",
)

fun BloodPressureEntity.toBackup() = BBloodPressure(id, date, takenAt, sys1, dia1, pulse1, sys2, dia2, pulse2, sys3, dia3, pulse3, note)
fun BBloodPressure.toEntity() = BloodPressureEntity(id, date, takenAt, sys1, dia1, pulse1, sys2, dia2, pulse2, sys3, dia3, pulse3, note)
