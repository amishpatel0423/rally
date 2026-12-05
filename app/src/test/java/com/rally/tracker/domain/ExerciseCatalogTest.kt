package com.rally.tracker.domain

import com.rally.tracker.data.seed.SeedPlan
import com.rally.tracker.ui.exercise.ExerciseCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseCatalogTest {
    @Test fun `every seeded exercise has muscles and the catalogue has no strays`() {
        val seeded = SeedPlan.exercises.map { it.name }.toSet()
        assertEquals(seeded, ExerciseCatalog.names)
        SeedPlan.exercises.forEach { exercise ->
            val visual = ExerciseCatalog.forId(exercise.id)!!
            assertTrue("${exercise.name} has no primary muscle", visual.primary.isNotEmpty())
            assertTrue("${exercise.name} lists a muscle twice", (visual.primary + visual.secondary).let { it.size == it.toSet().size })
        }
    }
}
