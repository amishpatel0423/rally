package com.rally.tracker.data.db

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

enum class ExerciseType { WEIGHT, BODYWEIGHT, TIMED, CARDIO }

enum class EntryStatus { DONE, SKIPPED }

enum class ScheduleMode { FIXED, ROTATING }

/** One of the four plan sessions (Upper A, Lower, ...). */
@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val colorToken: String,
    val warmup: String,
    val sortOrder: Int,
)

@Entity(tableName = "exercises", indices = [Index("name")])
data class ExerciseEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: ExerciseType,
    val perSide: Boolean,
    /** "arm", "leg" or "side" when [perSide] is true. */
    val sideLabel: String?,
    val defaultSets: Int,
    val targetReps: Int?,
    /** Target hold time for TIMED, or duration for CARDIO. */
    val targetSeconds: Int?,
    val formTip: String?,
    val safetyNote: String?,
    /** Weight jump when every set hits the target: 5 lb for lower-body compounds, otherwise 2.5 lb. */
    val progressionStepLb: Double,
    val isArchived: Boolean,
)

/** Plan membership: which exercises a session contains, in order. */
@Entity(
    tableName = "session_exercises",
    primaryKeys = ["sessionId", "exerciseId"],
    foreignKeys = [
        ForeignKey(SessionEntity::class, ["id"], ["sessionId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(ExerciseEntity::class, ["id"], ["exerciseId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("exerciseId")],
)
data class SessionExerciseEntity(
    val sessionId: String,
    val exerciseId: String,
    val sortOrder: Int,
)

/** Single-row table (id = 0) holding the weekly schedule. */
@Entity(tableName = "schedule")
data class ScheduleEntity(
    @PrimaryKey val id: Int = 0,
    val mode: ScheduleMode,
    val mondaySessionId: String?,
    val tuesdaySessionId: String?,
    val wednesdaySessionId: String?,
    val thursdaySessionId: String?,
    val fridaySessionId: String?,
    val saturdaySessionId: String?,
    val sundaySessionId: String?,
    val rotationOrder: List<String>,
    /** yyyy-MM-dd; day 0 of the rotation. */
    val rotationStartDate: String,
    /**
     * yyyy-MM-dd from which [shiftOffset] applies. Set when the user switches a day's session, so the
     * following training days carry on in sequence from it. Added in schema 4.
     */
    val shiftFromDate: String? = null,
    /** How many places along the session cycle each training day moves, from [shiftFromDate] on. */
    @ColumnInfo(defaultValue = "0") val shiftOffset: Int = 0,
)

/** Stored as a day's [WorkoutDayEntity.sessionId] when the user turns a training day into a rest day. */
const val REST_DAY_SESSION_ID = "rest"

/** A calendar day on which something was logged. [sessionId] is what was trained (may differ from schedule). */
@Entity(tableName = "workout_days", indices = [Index(value = ["date"], unique = true)])
data class WorkoutDayEntity(
    @PrimaryKey val id: String,
    /** yyyy-MM-dd */
    val date: String,
    val sessionId: String?,
    val notes: String,
    /** Where the workout happened ("Gym" or a town), when location tagging is on. Added in schema 2. */
    val place: String? = null,
)

@Entity(
    tableName = "entries",
    foreignKeys = [ForeignKey(WorkoutDayEntity::class, ["id"], ["workoutDayId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("workoutDayId"), Index("exerciseId")],
)
data class EntryEntity(
    @PrimaryKey val id: String,
    val workoutDayId: String,
    val exerciseId: String,
    val status: EntryStatus,
    val note: String,
    val painFlag: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "set_logs",
    foreignKeys = [ForeignKey(EntryEntity::class, ["id"], ["entryId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("entryId")],
)
data class SetLogEntity(
    @PrimaryKey val id: String,
    val entryId: String,
    val setNumber: Int,
    val weightLb: Double?,
    val reps: Int?,
    val seconds: Int?,
    val rpe: Double?,
    val isPr: Boolean,
)

@Entity(tableName = "body_metrics", indices = [Index("date")])
data class BodyMetricEntity(
    @PrimaryKey val id: String,
    /** yyyy-MM-dd */
    val date: String,
    val weightLb: Double?,
    val waistIn: Double?,
)

@Entity(tableName = "physio_checks", primaryKeys = ["date", "itemKey"])
data class PhysioCheckEntity(
    val date: String,
    val itemKey: String,
    val done: Boolean,
)

/** One of the user's daily physio exercises (editable in Plan). Checks refer to it by [key]. */
@Entity(tableName = "physio_items")
data class PhysioItemEntity(
    @PrimaryKey val key: String,
    val title: String,
    val detail: String,
    val sortOrder: Int,
)

enum class HabitReminderMode { NONE, TIMES, INTERVAL }

/** A good habit the user builds, such as meditating or reading, with its own reminders. */
@Entity(tableName = "habits")
data class HabitEntity(
    @PrimaryKey val id: String,
    val name: String,
    val emoji: String,
    val colorToken: String,
    /** Days the habit is due: bit 0 = Monday ... bit 6 = Sunday. 127 = every day. */
    val days: Int,
    /** How many times a day counts as done (e.g. 8 glasses of water). */
    val targetPerDay: Int,
    val reminderMode: HabitReminderMode,
    /** For [HabitReminderMode.TIMES]: "HH:mm" times of day. */
    val reminderTimes: List<String>,
    /** For [HabitReminderMode.INTERVAL]: remind every this many minutes between the window times. */
    val intervalMinutes: Int,
    val windowStart: String,
    val windowEnd: String,
    val sortOrder: Int,
    val archived: Boolean,
    val createdAt: Long,
)

@Entity(tableName = "habit_checks", primaryKeys = ["habitId", "date"], indices = [Index("date")])
data class HabitCheckEntity(
    val habitId: String,
    /** yyyy-MM-dd */
    val date: String,
    val count: Int,
    val updatedAt: Long,
)

@Entity(
    tableName = "swap_suggestions",
    primaryKeys = ["exerciseId", "alternativeExerciseId"],
    indices = [Index("alternativeExerciseId")],
)
data class SwapSuggestionEntity(
    val exerciseId: String,
    val alternativeExerciseId: String,
)

// ---- Query projections ----

data class EntryWithSets(
    @Embedded val entry: EntryEntity,
    @Relation(parentColumn = "id", entityColumn = "entryId")
    val rawSets: List<SetLogEntity>,
) {
    val sets: List<SetLogEntity> get() = rawSets.sortedBy { it.setNumber }
}

/** An entry together with the date of its workout day. */
data class DatedEntry(
    @Embedded val entry: EntryEntity,
    val date: String,
    @Relation(parentColumn = "id", entityColumn = "entryId")
    val rawSets: List<SetLogEntity>,
) {
    val sets: List<SetLogEntity> get() = rawSets.sortedBy { it.setNumber }
}

/** One row of the History list. */
data class DaySummary(
    val id: String,
    val date: String,
    val sessionId: String?,
    val sessionName: String?,
    val colorToken: String?,
    val doneCount: Int,
    val skippedCount: Int,
    val setCount: Int,
    val volumeLb: Double,
)

data class SessionExerciseCount(val sessionId: String, val count: Int)

/**
 * One blood pressure check: up to three readings taken a minute apart. The average is what counts.
 * Reading 1 is required; 2 and 3 are optional so a quick single reading can still be logged.
 */
@Entity(tableName = "bp_checks", indices = [Index("date")])
data class BloodPressureEntity(
    @PrimaryKey val id: String,
    /** yyyy-MM-dd */
    val date: String,
    /** Epoch millis when it was taken. */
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
