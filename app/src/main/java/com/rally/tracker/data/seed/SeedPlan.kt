package com.rally.tracker.data.seed

import com.rally.tracker.data.db.ExerciseEntity
import com.rally.tracker.data.db.ExerciseType
import com.rally.tracker.data.db.ScheduleEntity
import com.rally.tracker.data.db.ScheduleMode
import com.rally.tracker.data.db.SessionEntity
import com.rally.tracker.data.db.SessionExerciseEntity
import com.rally.tracker.data.db.SwapSuggestionEntity
import java.util.UUID

/** A stable UUID derived from a name, so seeded rows have the same id on every install. */
fun stableId(key: String): String = UUID.nameUUIDFromBytes("rally/$key".toByteArray()).toString()

data class PhysioItem(val key: String, val title: String, val detail: String)

/** The default plan from the spec (Section 7). */
object SeedPlan {
    private const val LOWER_BACK = "Skip or go light if your lower back is sore."
    private const val SHIN_CALF = "Skip if shin or calf symptoms appear."
    private const val SHOULDER = "Stop if the shoulder hurts."

    val UPPER_A = stableId("session/upper_a")
    val LOWER = stableId("session/lower")
    val UPPER_B = stableId("session/upper_b")
    val FULL_BODY = stableId("session/full_body")

    val sessions = listOf(
        SessionEntity(UPPER_A, "Upper A", "coral", "8 min bike + shoulder mobility", 0),
        SessionEntity(LOWER, "Lower", "mint", "10 min bike + hip mobility", 1),
        SessionEntity(UPPER_B, "Upper B", "sky", "8 min bike + band pull-aparts", 2),
        SessionEntity(FULL_BODY, "Full body + conditioning", "sunshine", "5 min bike + hip mobility", 3),
    )

    private fun ex(
        name: String,
        type: ExerciseType = ExerciseType.WEIGHT,
        reps: Int? = null,
        seconds: Int? = null,
        side: String? = null,
        sets: Int = 3,
        tip: String,
        safety: String? = null,
        stepLb: Double = 2.5,
    ) = ExerciseEntity(
        id = exerciseId(name),
        name = name,
        type = type,
        perSide = side != null,
        sideLabel = side,
        defaultSets = sets,
        targetReps = reps,
        targetSeconds = seconds,
        formTip = tip,
        safetyNote = safety,
        progressionStepLb = stepLb,
        isArchived = false,
    )

    fun exerciseId(name: String): String = stableId("exercise/${name.lowercase()}")

    private val upperA = listOf(
        ex("Chest press (machine)", reps = 10, tip = "Shoulder blades back and down. Press without locking the elbows."),
        ex("Lat pulldown", reps = 10, tip = "Pull the bar to your upper chest, elbows down and back."),
        ex("Incline dumbbell press", reps = 10, tip = "Wrists over elbows. Lower slowly to chest level.", safety = SHOULDER),
        ex("Seated cable row", reps = 10, tip = "Sit tall and squeeze your shoulder blades. Don't rock."),
        ex("Cable external rotation", reps = 12, side = "arm", tip = "Elbow tucked to your side. Rotate slowly."),
        ex("Triceps pushdown", reps = 12, tip = "Elbows pinned, full lockout, slow return."),
        ex("Wrist curl / reverse wrist curl", reps = 15, tip = "Forearms on your thighs. Small, controlled range."),
    )

    private val lower = listOf(
        ex("Goblet squat", reps = 10, tip = "Chest up, elbows inside knees, sit between your heels.", safety = LOWER_BACK, stepLb = 5.0),
        ex("Romanian deadlift (dumbbells)", reps = 10, tip = "Hinge at the hips, soft knees, dumbbells close to your legs.", safety = LOWER_BACK, stepLb = 5.0),
        ex("Seated leg curl", reps = 12, tip = "Pause when the legs are bent. Slow on the way back."),
        ex("Low step-up", reps = 8, side = "leg", tip = "Drive through the whole foot of the top leg.", safety = SHIN_CALF),
        ex("Glute bridge", reps = 12, tip = "Ribs down. Squeeze your glutes for a second at the top."),
        ex("Side-lying adductor raise", ExerciseType.BODYWEIGHT, reps = 10, side = "side", tip = "Top leg bent in front. Lift the bottom leg slowly."),
        ex("Dead bug", ExerciseType.BODYWEIGHT, reps = 10, side = "side", tip = "Low back pressed into the floor. Move slowly."),
    )

    private val upperB = listOf(
        ex("Single-arm dumbbell row", reps = 10, side = "arm", tip = "Pull toward your hip and keep your back flat."),
        ex("Neutral-grip lat pulldown", reps = 10, tip = "Palms facing. Drive your elbows toward your ribs."),
        ex("Push-up or dumbbell bench press", reps = 10, tip = "Elbows about 45° from your body. Control the lowering."),
        ex("Face pull", reps = 12, tip = "Pull to eye level, elbows high, thumbs back.", safety = SHOULDER),
        ex("Dumbbell biceps curl", reps = 12, tip = "Elbows still. No swinging."),
        ex("Dumbbell pronation/supination", reps = 12, side = "arm", tip = "Hold one end of a light dumbbell and rotate slowly."),
        ex("Pallof press", reps = 10, side = "side", tip = "Brace, press straight out and resist the twist."),
    )

    private val fullBody = listOf(
        ex("Light kettlebell deadlift", reps = 10, tip = "Hinge with a flat back. Stand tall by squeezing your glutes.", safety = LOWER_BACK, stepLb = 5.0),
        ex("Lateral band walk", ExerciseType.BODYWEIGHT, reps = 12, side = "side", tip = "Knees soft, toes forward, steady band tension.", safety = SHIN_CALF),
        ex("Cable woodchop", reps = 10, side = "side", tip = "Rotate through hips and torso. Arms stay long."),
        ex("Side plank", ExerciseType.TIMED, seconds = 25, side = "side", tip = "Hips high, one straight line from head to feet."),
        ex("Bird dog", ExerciseType.BODYWEIGHT, reps = 8, side = "side", tip = "Reach long, keep hips level, pause each rep."),
        ex("Band pull-apart", ExerciseType.BODYWEIGHT, reps = 15, tip = "Arms straight. Squeeze your shoulder blades together."),
        ex("Stationary bike", ExerciseType.CARDIO, seconds = 15 * 60, sets = 1, tip = "Easy to moderate pace. You should be able to talk."),
    )

    private val extras = listOf(
        ex("Leg extension", reps = 12, tip = "Pause at the top. Lower slowly."),
        ex("Leg press", reps = 10, tip = "Feet shoulder-width. Don't let your lower back lift off the pad.", safety = LOWER_BACK, stepLb = 5.0),
        ex("Lying leg curl", reps = 12, tip = "Hips pressed down. Slow on the way back."),
        ex("Machine row", reps = 10, tip = "Chest on the pad. Squeeze your shoulder blades."),
        ex("Chest-supported dumbbell row", reps = 10, tip = "Chest on an incline bench. Pull to your hips."),
        ex("Reverse pec deck", reps = 12, tip = "Slight bend in the elbows. Lead with the backs of your hands."),
        ex("Bent-over rear delt fly", reps = 12, tip = "Hinge forward, flat back, light weight."),
        ex("Assisted pull-up", ExerciseType.BODYWEIGHT, reps = 8, tip = "Full hang to chin over bar. Use as much help as you need."),
        ex("Straight-arm cable pulldown", reps = 12, tip = "Arms long. Sweep the bar down to your thighs."),
        ex("Dumbbell bench press", reps = 10, tip = "Feet planted. Lower to chest level with control."),
        ex("Half-kneeling cable chop", reps = 10, side = "side", tip = "Inside knee down. Chop across without twisting your hips."),
        ex("Hip abduction machine", reps = 12, tip = "Sit tall and push out slowly."),
        ex("Hip adduction machine", reps = 12, tip = "Squeeze in slowly. Don't let the weights slam."),
        ex("Bench press", reps = 8, tip = "Shoulder blades pinched. Bar to your lower chest.", safety = SHOULDER),
        ex("Shoulder press", reps = 10, tip = "Ribs down. Press overhead without arching.", safety = SHOULDER),
        ex("Biceps curl (cable)", reps = 12, tip = "Elbows by your sides. Squeeze at the top."),
        ex("Push-up", ExerciseType.BODYWEIGHT, reps = 10, tip = "Body in one line. Use an incline to make it easier."),
    )

    val exercises: List<ExerciseEntity> = upperA + lower + upperB + fullBody + extras

    val sessionExercises: List<SessionExerciseEntity> = listOf(
        UPPER_A to upperA,
        LOWER to lower,
        UPPER_B to upperB,
        FULL_BODY to fullBody,
    ).flatMap { (sessionId, list) ->
        list.mapIndexed { index, exercise -> SessionExerciseEntity(sessionId, exercise.id, index) }
    }

    private val swapNames = mapOf(
        "Seated cable row" to listOf("Single-arm dumbbell row", "Chest-supported dumbbell row", "Machine row"),
        "Face pull" to listOf("Reverse pec deck", "Band pull-apart", "Bent-over rear delt fly"),
        "Lat pulldown" to listOf("Assisted pull-up", "Straight-arm cable pulldown"),
        "Chest press (machine)" to listOf("Dumbbell bench press", "Push-up"),
        "Goblet squat" to listOf("Leg press", "Leg extension"),
        "Romanian deadlift (dumbbells)" to listOf("Seated leg curl", "Glute bridge"),
        "Seated leg curl" to listOf("Lying leg curl"),
        "Cable woodchop" to listOf("Half-kneeling cable chop", "Pallof press"),
    )

    val swaps: List<SwapSuggestionEntity> = swapNames.flatMap { (from, alternatives) ->
        alternatives.map { SwapSuggestionEntity(exerciseId(from), exerciseId(it)) }
    }

    fun defaultSchedule(startDate: String) = ScheduleEntity(
        mode = ScheduleMode.FIXED,
        mondaySessionId = UPPER_A,
        tuesdaySessionId = LOWER,
        wednesdaySessionId = UPPER_B,
        thursdaySessionId = null,
        fridaySessionId = FULL_BODY,
        saturdaySessionId = null,
        sundaySessionId = null,
        rotationOrder = listOf(UPPER_A, LOWER, UPPER_B, FULL_BODY),
        rotationStartDate = startDate,
    )

    val physioItems = listOf(
        PhysioItem("ankle_pumps", "Ankle pumps", "8 to 10 reps, 2 to 3 times a day"),
        PhysioItem("wall_calf_stretch", "Wall calf stretch", "3 × 10 sec, only if painless"),
        PhysioItem("ball_release", "Ball release", "20 to 30 sec per sore spot, gentle"),
    )
}
