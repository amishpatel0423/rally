package com.rally.tracker.data

import com.rally.tracker.data.backup.BEntry
import com.rally.tracker.data.backup.BExercise
import com.rally.tracker.data.backup.BSession
import com.rally.tracker.data.backup.BSessionExercise
import com.rally.tracker.data.backup.BSet
import com.rally.tracker.data.backup.BWorkoutDay
import com.rally.tracker.data.backup.BackupFile
import com.rally.tracker.data.coach.TrainingSummary
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TrainingSummaryTest {
    @Test
    fun summary_listsPlanAndRecentWorkouts_only() {
        val file = BackupFile(
            schemaVersion = 1,
            appVersion = "t",
            exportedAt = 0,
            sessions = listOf(BSession("s1", "Upper A", "sky", "", 0)),
            exercises = listOf(BExercise("e1", "Lat pulldown", "WEIGHT", false, null, 3, 10)),
            sessionExercises = listOf(BSessionExercise("s1", "e1", 0)),
            workoutDays = listOf(
                BWorkoutDay("d1", "2026-12-01", "s1"),
                BWorkoutDay("d0", "2026-01-01", "s1"),
            ),
            entries = listOf(
                BEntry("n1", "d1", "e1", "DONE", note = "shoulder ok", painFlag = true, createdAt = 1, updatedAt = 1),
                BEntry("n0", "d0", "e1", "DONE", createdAt = 1, updatedAt = 1),
            ),
            sets = listOf(BSet("x1", "n1", 1, 92.5, 10, null, 8.0, true)),
        )
        val text = TrainingSummary.build(file, LocalDate.of(2026, 12, 4))
        assertTrue(text.contains("- Lat pulldown (3 × 10)"))
        assertTrue(text.contains("### 2026-12-01 — Upper A"))
        assertTrue(text.contains("92.5 lb × 10 RPE 8 PR"))
        assertTrue(text.contains("[PAIN FLAGGED]"))
        assertFalse("workouts older than 8 weeks are left out", text.contains("2026-01-01"))
    }
}
