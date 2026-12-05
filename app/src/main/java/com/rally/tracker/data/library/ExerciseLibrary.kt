package com.rally.tracker.data.library

import android.content.Context
import com.rally.tracker.data.db.ExerciseEntity
import com.rally.tracker.data.db.ExerciseType
import com.rally.tracker.domain.Muscle
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * One exercise from the bundled Free Exercise DB (public domain, github.com/yuhonas/free-exercise-db).
 * The JSON field names are short to keep the asset small.
 */
@Serializable
data class LibraryExercise(
    val id: String,
    @SerialName("n") val name: String,
    @SerialName("c") val category: String,
    @SerialName("q") val equipment: String? = null,
    @SerialName("l") val level: String,
    @SerialName("p") val primaryMuscles: List<String>,
    @SerialName("s") val secondaryMuscles: List<String> = emptyList(),
    @SerialName("i") val instructions: List<String> = emptyList(),
    @SerialName("m") val imageCount: Int = 0,
) {
    /** Id of the Rally exercise created when this one is added to a plan. */
    val exerciseId: String get() = ExerciseLibrary.ID_PREFIX + id

    val primary: List<Muscle> get() = primaryMuscles.mapNotNull(::muscleOf).distinct()
    val secondary: List<Muscle> get() = (secondaryMuscles.mapNotNull(::muscleOf) - primary.toSet()).distinct()

    val photoUrls: List<String> get() = (0 until imageCount.coerceAtMost(2)).map { "${ExerciseLibrary.IMAGE_BASE}$id/$it.jpg" }

    val equipmentLabel: String
        get() = when (equipment) {
            null, "other" -> "Other"
            "body only" -> "Bodyweight"
            "e-z curl bar" -> "EZ bar"
            else -> equipment.replaceFirstChar { it.uppercase() }
        }

    val type: ExerciseType
        get() = when {
            category == "cardio" -> ExerciseType.CARDIO
            category == "stretching" -> ExerciseType.TIMED
            equipment == "body only" || equipment == null -> ExerciseType.BODYWEIGHT
            else -> ExerciseType.WEIGHT
        }

    /** A plan exercise with sensible starting targets for this movement. */
    fun toEntity(): ExerciseEntity {
        val lowerCompound = primary.any { it == Muscle.QUADS || it == Muscle.HAMSTRINGS || it == Muscle.GLUTES } &&
            (equipment == "barbell" || equipment == "machine")
        return ExerciseEntity(
            id = exerciseId,
            name = name,
            type = type,
            perSide = false,
            sideLabel = null,
            defaultSets = when (type) {
                ExerciseType.CARDIO -> 1
                ExerciseType.TIMED -> 2
                else -> 3
            },
            targetReps = when (type) {
                ExerciseType.WEIGHT -> 10
                ExerciseType.BODYWEIGHT -> 12
                else -> null
            },
            targetSeconds = when (type) {
                ExerciseType.TIMED -> 30
                ExerciseType.CARDIO -> 15 * 60
                else -> null
            },
            formTip = instructions.firstOrNull(),
            safetyNote = null,
            progressionStepLb = if (lowerCompound) 5.0 else 2.5,
            isArchived = false,
        )
    }
}

private fun muscleOf(name: String): Muscle? = when (name) {
    "abdominals" -> Muscle.ABS
    "hamstrings" -> Muscle.HAMSTRINGS
    "adductors" -> Muscle.ADDUCTORS
    "abductors" -> Muscle.ABDUCTORS
    "quadriceps" -> Muscle.QUADS
    "biceps" -> Muscle.BICEPS
    "shoulders" -> Muscle.SHOULDERS
    "chest" -> Muscle.CHEST
    "middle back" -> Muscle.MIDDLE_BACK
    "calves" -> Muscle.CALVES
    "glutes" -> Muscle.GLUTES
    "lower back" -> Muscle.LOWER_BACK
    "lats" -> Muscle.LATS
    "triceps" -> Muscle.TRICEPS
    "traps", "neck" -> Muscle.TRAPS
    "forearms" -> Muscle.FOREARMS
    else -> null
}

/** The bundled exercise database, loaded once from assets on first use. */
object ExerciseLibrary {
    const val ID_PREFIX = "lib-"
    const val IMAGE_BASE = "https://raw.githubusercontent.com/yuhonas/free-exercise-db/main/exercises/"
    private const val ASSET = "exercise_db.json"

    private val json = Json { ignoreUnknownKeys = true }

    @Volatile private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    /** Loads from a JSON string (used by tests). */
    fun parse(text: String): List<LibraryExercise> = json.decodeFromString(text)

    val all: List<LibraryExercise> by lazy {
        val context = appContext ?: return@lazy emptyList()
        runCatching { context.assets.open(ASSET).bufferedReader().use { parse(it.readText()) } }
            .getOrDefault(emptyList())
            .sortedBy { it.name.lowercase() }
    }

    private val byExerciseId: Map<String, LibraryExercise> by lazy { all.associateBy { it.exerciseId } }
    private val byLowerName: Map<String, LibraryExercise> by lazy { all.associateBy { it.name.lowercase() } }

    fun forExerciseId(exerciseId: String): LibraryExercise? =
        if (exerciseId.startsWith(ID_PREFIX)) byExerciseId[exerciseId] else null

    fun byName(name: String): LibraryExercise? = byLowerName[name.trim().lowercase()]

    /** Matches name, muscle or equipment; every word of [query] has to match something. */
    fun search(query: String, source: List<LibraryExercise> = all): List<LibraryExercise> {
        val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return source
        return source.filter { e ->
            val haystack = buildString {
                append(e.name.lowercase()).append(' ')
                append(e.equipmentLabel.lowercase()).append(' ')
                (e.primary + e.secondary).forEach { append(it.label.lowercase()).append(' ') }
                e.primaryMuscles.forEach { append(it).append(' ') }
            }
            words.all { it in haystack }
        }.sortedBy { if (it.name.lowercase().startsWith(words.first())) 0 else 1 }
    }
}
