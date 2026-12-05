package com.rally.tracker.data

import com.rally.tracker.data.db.ExerciseType
import com.rally.tracker.data.library.ExerciseLibrary
import com.rally.tracker.domain.Muscle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ExerciseLibraryTest {
    private val all = ExerciseLibrary.parse(File("src/main/assets/exercise_db.json").readText())

    @Test
    fun bundledDatabase_isComplete() {
        assertTrue("expected the full database, got ${all.size}", all.size > 850)
        assertEquals(all.size, all.map { it.id }.toSet().size)
        // A handful of upstream entries lack muscles or photos; the UI copes, but it should stay rare.
        assertTrue(all.count { it.primary.isEmpty() || it.imageCount == 0 } <= 5)
    }

    @Test
    fun search_matchesNameMuscleAndEquipment() {
        val results = ExerciseLibrary.search("dumbbell chest", all)
        assertTrue(results.any { it.name == "Dumbbell Bench Press" })
        assertTrue(results.all { Muscle.CHEST in it.primary + it.secondary })
        assertTrue(ExerciseLibrary.search("hamstrings", all).size > 20)
    }

    @Test
    fun toEntity_infersTypeAndTargets() {
        val plank = all.first { it.name == "Plank" }
        assertEquals(ExerciseType.BODYWEIGHT, plank.toEntity().type)
        val squat = all.first { it.name == "Barbell Squat" }
        assertEquals(ExerciseType.WEIGHT, squat.toEntity().type)
        assertEquals(5.0, squat.toEntity().progressionStepLb, 0.0)
        assertTrue(squat.toEntity().id.startsWith(ExerciseLibrary.ID_PREFIX))
        assertTrue(squat.photoUrls.first().startsWith("https://"))
    }
}
