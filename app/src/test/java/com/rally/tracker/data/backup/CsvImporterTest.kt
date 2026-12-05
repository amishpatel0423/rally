package com.rally.tracker.data.backup

import com.rally.tracker.data.db.ExerciseEntity
import com.rally.tracker.data.db.ExerciseType
import com.rally.tracker.data.db.SessionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CsvImporterTest {
    @Test
    fun strongExport_withKgUnit_convertsToPounds() {
        val csv = """
            Date;Workout Name;Duration;Exercise Name;Set Order;Weight;Weight Unit;Reps;Distance;Seconds;Notes
            2025-03-01 18:12:44;Push day;1h;Bench Press (Barbell);1;60;kg;8;0;0;"felt good; easy"
            2025-03-01 18:12:44;Push day;1h;Bench Press (Barbell);2;62.5;kg;6;0;0;
            2025-03-03 07:00:00;Legs;1h;Plank;1;0;kg;0;0;45;
        """.trimIndent()
        val result = CsvImporter.parse(csv)
        assertEquals("Strong", result.format)
        assertEquals(3, result.rows.size)
        val first = result.rows[0]
        assertEquals(LocalDate.of(2025, 3, 1), first.date)
        assertEquals(132.3, first.weightLb!!, 0.05)
        assertEquals(8, first.reps)
        assertEquals("felt good; easy", first.note)
        assertNull(result.rows[2].weightLb)
        assertEquals(45, result.rows[2].seconds)
    }

    @Test
    fun hevyExport_skipsWarmups_andParsesDates() {
        val csv = """
            "title","start_time","end_time","description","exercise_title","superset_id","exercise_notes","set_index","set_type","weight_lbs","reps","distance_miles","duration_seconds","rpe"
            "Upper","21 Jan 2025, 10:30","21 Jan 2025, 11:30","","Lat Pulldown (Cable)","","","0","warmup","50","12","","",""
            "Upper","21 Jan 2025, 10:30","21 Jan 2025, 11:30","","Lat Pulldown (Cable)","","","1","normal","100","10","","","8"
        """.trimIndent()
        val result = CsvImporter.parse(csv)
        assertEquals("Hevy", result.format)
        assertEquals(1, result.rows.size)
        assertEquals(1, result.skippedRows)
        assertEquals(LocalDate.of(2025, 1, 21), result.rows[0].date)
        assertEquals(100.0, result.rows[0].weightLb!!, 0.0)
        assertEquals(8.0, result.rows[0].rpe!!, 0.0)
    }

    @Test
    fun rallyExport_roundTrips_andMatchesExistingExercisesAndSessions() {
        val csv = CsvExporter.HEADER.joinToString(",") + "\n" +
            "2026-11-30,Upper A,Lat pulldown,1,90,10,,,false,\n" +
            "2026-11-30,Upper A,Lat pulldown,2,90,9,,,true,\"wrist, sore\"\n" +
            "2026-11-30,Upper A,Brand new move,1,,15,,,false,\n"
        val parsed = CsvImporter.parse(csv)
        assertEquals("Rally", parsed.format)
        val existing = listOf(exercise("ex1", "Lat Pulldown"))
        val sessions = listOf(SessionEntity("s1", "Upper A", "sky", "", 0))
        val file = CsvImporter.toBackup(parsed.rows, existing, sessions, { null }, now = 1L, appVersion = "t")

        assertEquals(1, file.workoutDays.size)
        assertEquals("s1", file.workoutDays[0].sessionId)
        assertEquals(2, file.entries.size)
        val lat = file.entries.first { it.exerciseId == "ex1" }
        assertTrue(lat.painFlag)
        assertEquals("wrist, sore", lat.note)
        assertEquals(2, file.sets.count { it.entryId == lat.id })
        // Unknown names become new exercises; reps without weight means bodyweight.
        assertEquals(1, file.exercises.size)
        assertEquals("BODYWEIGHT", file.exercises[0].type)
    }

    @Test(expected = CsvImporter.UnsupportedCsv::class)
    fun missingColumns_isRejected() {
        CsvImporter.parse("foo,bar\n1,2\n")
    }

    @Test
    fun parseDate_acceptsCommonFormats() {
        val expected = LocalDate.of(2025, 2, 3)
        listOf("2025-02-03", "2025-02-03 09:15:00", "2/3/2025", "3 Feb 2025, 09:15", "Feb 3, 2025").forEach {
            assertEquals(it, expected, CsvImporter.parseDate(it))
        }
        assertNull(CsvImporter.parseDate("yesterday"))
    }

    private fun exercise(id: String, name: String) = ExerciseEntity(
        id, name, ExerciseType.WEIGHT, false, null, 3, 10, null, null, null, 2.5, false,
    )
}
