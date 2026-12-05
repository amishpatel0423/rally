package com.rally.tracker.ui.exercise

import com.rally.tracker.R
import com.rally.tracker.data.library.ExerciseLibrary
import com.rally.tracker.data.library.LibraryExercise
import com.rally.tracker.data.seed.SeedPlan
import com.rally.tracker.domain.Muscle
import com.rally.tracker.domain.Muscle.ABDUCTORS
import com.rally.tracker.domain.Muscle.ABS
import com.rally.tracker.domain.Muscle.ADDUCTORS
import com.rally.tracker.domain.Muscle.BICEPS
import com.rally.tracker.domain.Muscle.CALVES
import com.rally.tracker.domain.Muscle.CHEST
import com.rally.tracker.domain.Muscle.FOREARMS
import com.rally.tracker.domain.Muscle.GLUTES
import com.rally.tracker.domain.Muscle.HAMSTRINGS
import com.rally.tracker.domain.Muscle.LATS
import com.rally.tracker.domain.Muscle.LOWER_BACK
import com.rally.tracker.domain.Muscle.MIDDLE_BACK
import com.rally.tracker.domain.Muscle.QUADS
import com.rally.tracker.domain.Muscle.SHOULDERS
import com.rally.tracker.domain.Muscle.TRAPS
import com.rally.tracker.domain.Muscle.TRICEPS

/**
 * Start and end photos plus the muscles an exercise works.
 * Photos come from the public-domain Free Exercise DB (github.com/yuhonas/free-exercise-db).
 */
data class ExerciseVisual(
    /** Drawable resource ids (bundled) or image URLs (exercise database, loaded on demand). */
    val photos: List<Any>,
    val primary: List<Muscle>,
    val secondary: List<Muscle> = emptyList(),
    val instructions: List<String> = emptyList(),
    val equipment: String? = null,
)

fun LibraryExercise.toVisual(): ExerciseVisual =
    ExerciseVisual(photoUrls, primary, secondary, instructions, equipmentLabel)

/** Visuals keyed by exercise id. Exercises the user types in themselves have none. */
object ExerciseCatalog {
    private fun v(start: Int?, end: Int?, primary: List<Muscle>, secondary: List<Muscle> = emptyList()) =
        ExerciseVisual(listOfNotNull(start, end), primary, secondary)

    private val byName: Map<String, ExerciseVisual> = mapOf(
        // Upper A
        "Chest press (machine)" to v(R.drawable.ex_chest_press_machine_0, R.drawable.ex_chest_press_machine_1, listOf(CHEST), listOf(SHOULDERS, TRICEPS)),
        "Lat pulldown" to v(R.drawable.ex_lat_pulldown_0, R.drawable.ex_lat_pulldown_1, listOf(LATS), listOf(BICEPS, MIDDLE_BACK)),
        "Incline dumbbell press" to v(R.drawable.ex_incline_dumbbell_press_0, R.drawable.ex_incline_dumbbell_press_1, listOf(CHEST), listOf(SHOULDERS, TRICEPS)),
        "Seated cable row" to v(R.drawable.ex_seated_cable_row_0, R.drawable.ex_seated_cable_row_1, listOf(MIDDLE_BACK), listOf(LATS, BICEPS, SHOULDERS)),
        "Cable external rotation" to v(R.drawable.ex_cable_external_rotation_0, R.drawable.ex_cable_external_rotation_1, listOf(SHOULDERS)),
        "Triceps pushdown" to v(R.drawable.ex_triceps_pushdown_0, R.drawable.ex_triceps_pushdown_1, listOf(TRICEPS)),
        "Wrist curl / reverse wrist curl" to v(R.drawable.ex_wrist_curl_0, R.drawable.ex_wrist_curl_1, listOf(FOREARMS)),
        // Lower
        "Goblet squat" to v(R.drawable.ex_goblet_squat_0, R.drawable.ex_goblet_squat_1, listOf(QUADS, GLUTES), listOf(HAMSTRINGS, ABS)),
        "Romanian deadlift (dumbbells)" to v(R.drawable.ex_romanian_deadlift_0, R.drawable.ex_romanian_deadlift_1, listOf(HAMSTRINGS, GLUTES), listOf(LOWER_BACK)),
        "Seated leg curl" to v(R.drawable.ex_seated_leg_curl_0, R.drawable.ex_seated_leg_curl_1, listOf(HAMSTRINGS), listOf(CALVES)),
        "Low step-up" to v(R.drawable.ex_low_step_up_0, R.drawable.ex_low_step_up_1, listOf(QUADS, GLUTES), listOf(HAMSTRINGS, CALVES)),
        "Glute bridge" to v(R.drawable.ex_glute_bridge_0, R.drawable.ex_glute_bridge_1, listOf(GLUTES), listOf(HAMSTRINGS)),
        "Side-lying adductor raise" to v(null, null, listOf(ADDUCTORS), listOf(ABS)),
        "Dead bug" to v(R.drawable.ex_dead_bug_0, R.drawable.ex_dead_bug_1, listOf(ABS)),
        // Upper B
        "Single-arm dumbbell row" to v(R.drawable.ex_single_arm_dumbbell_row_0, R.drawable.ex_single_arm_dumbbell_row_1, listOf(MIDDLE_BACK, LATS), listOf(BICEPS, SHOULDERS)),
        "Neutral-grip lat pulldown" to v(R.drawable.ex_neutral_grip_pulldown_0, R.drawable.ex_neutral_grip_pulldown_1, listOf(LATS), listOf(BICEPS, MIDDLE_BACK)),
        "Push-up or dumbbell bench press" to v(R.drawable.ex_push_up_0, R.drawable.ex_push_up_1, listOf(CHEST), listOf(SHOULDERS, TRICEPS, ABS)),
        "Face pull" to v(R.drawable.ex_face_pull_0, R.drawable.ex_face_pull_1, listOf(SHOULDERS), listOf(MIDDLE_BACK, TRAPS)),
        "Dumbbell biceps curl" to v(R.drawable.ex_dumbbell_biceps_curl_0, R.drawable.ex_dumbbell_biceps_curl_1, listOf(BICEPS), listOf(FOREARMS)),
        "Dumbbell pronation/supination" to v(R.drawable.ex_pronation_supination_0, R.drawable.ex_pronation_supination_1, listOf(FOREARMS)),
        "Pallof press" to v(R.drawable.ex_pallof_press_0, R.drawable.ex_pallof_press_1, listOf(ABS), listOf(SHOULDERS)),
        // Full body + conditioning
        "Light kettlebell deadlift" to v(R.drawable.ex_kettlebell_deadlift_0, R.drawable.ex_kettlebell_deadlift_1, listOf(GLUTES, HAMSTRINGS), listOf(LOWER_BACK, QUADS, FOREARMS)),
        "Lateral band walk" to v(R.drawable.ex_lateral_band_walk_0, R.drawable.ex_lateral_band_walk_1, listOf(ABDUCTORS, GLUTES)),
        "Cable woodchop" to v(R.drawable.ex_cable_woodchop_0, R.drawable.ex_cable_woodchop_1, listOf(ABS), listOf(SHOULDERS)),
        "Side plank" to v(R.drawable.ex_side_plank_0, R.drawable.ex_side_plank_1, listOf(ABS), listOf(SHOULDERS, ABDUCTORS)),
        "Bird dog" to v(null, null, listOf(LOWER_BACK, GLUTES), listOf(ABS, SHOULDERS)),
        "Band pull-apart" to v(R.drawable.ex_band_pull_apart_0, R.drawable.ex_band_pull_apart_1, listOf(SHOULDERS), listOf(MIDDLE_BACK, TRAPS)),
        "Stationary bike" to v(R.drawable.ex_stationary_bike_0, R.drawable.ex_stationary_bike_1, listOf(QUADS), listOf(HAMSTRINGS, GLUTES, CALVES)),
        // Swaps and extras
        "Leg extension" to v(R.drawable.ex_leg_extension_0, R.drawable.ex_leg_extension_1, listOf(QUADS)),
        "Leg press" to v(R.drawable.ex_leg_press_0, R.drawable.ex_leg_press_1, listOf(QUADS, GLUTES), listOf(HAMSTRINGS, CALVES)),
        "Lying leg curl" to v(R.drawable.ex_lying_leg_curl_0, R.drawable.ex_lying_leg_curl_1, listOf(HAMSTRINGS), listOf(CALVES)),
        "Machine row" to v(R.drawable.ex_machine_row_0, R.drawable.ex_machine_row_1, listOf(MIDDLE_BACK, LATS), listOf(BICEPS)),
        "Chest-supported dumbbell row" to v(R.drawable.ex_chest_supported_row_0, R.drawable.ex_chest_supported_row_1, listOf(MIDDLE_BACK), listOf(LATS, BICEPS)),
        "Reverse pec deck" to v(R.drawable.ex_reverse_pec_deck_0, R.drawable.ex_reverse_pec_deck_1, listOf(SHOULDERS), listOf(MIDDLE_BACK, TRAPS)),
        "Bent-over rear delt fly" to v(R.drawable.ex_rear_delt_fly_0, R.drawable.ex_rear_delt_fly_1, listOf(SHOULDERS), listOf(MIDDLE_BACK)),
        "Assisted pull-up" to v(R.drawable.ex_assisted_pull_up_0, R.drawable.ex_assisted_pull_up_1, listOf(LATS), listOf(BICEPS, MIDDLE_BACK)),
        "Straight-arm cable pulldown" to v(R.drawable.ex_straight_arm_pulldown_0, R.drawable.ex_straight_arm_pulldown_1, listOf(LATS), listOf(TRICEPS)),
        "Dumbbell bench press" to v(R.drawable.ex_dumbbell_bench_press_0, R.drawable.ex_dumbbell_bench_press_1, listOf(CHEST), listOf(SHOULDERS, TRICEPS)),
        "Half-kneeling cable chop" to v(R.drawable.ex_cable_woodchop_0, R.drawable.ex_cable_woodchop_1, listOf(ABS), listOf(SHOULDERS)),
        "Hip abduction machine" to v(R.drawable.ex_hip_abduction_0, R.drawable.ex_hip_abduction_1, listOf(ABDUCTORS), listOf(GLUTES)),
        "Hip adduction machine" to v(R.drawable.ex_hip_adduction_0, R.drawable.ex_hip_adduction_1, listOf(ADDUCTORS)),
        "Bench press" to v(R.drawable.ex_bench_press_0, R.drawable.ex_bench_press_1, listOf(CHEST), listOf(SHOULDERS, TRICEPS)),
        "Shoulder press" to v(R.drawable.ex_shoulder_press_0, R.drawable.ex_shoulder_press_1, listOf(SHOULDERS), listOf(TRICEPS)),
        "Biceps curl (cable)" to v(R.drawable.ex_cable_biceps_curl_0, R.drawable.ex_cable_biceps_curl_1, listOf(BICEPS), listOf(FOREARMS)),
        "Push-up" to v(R.drawable.ex_push_up_0, R.drawable.ex_push_up_1, listOf(CHEST), listOf(SHOULDERS, TRICEPS, ABS)),
    )

    private val byId: Map<String, ExerciseVisual> = byName.mapKeys { (name, _) -> SeedPlan.exerciseId(name) }

    /** Seeded exercises use bundled photos; exercises added from the database use its photos and muscles. */
    fun forId(exerciseId: String): ExerciseVisual? =
        byId[exerciseId] ?: ExerciseLibrary.forExerciseId(exerciseId)?.toVisual()

    /** Every exercise name in the catalogue, for tests. */
    val names: Set<String> get() = byName.keys
}
