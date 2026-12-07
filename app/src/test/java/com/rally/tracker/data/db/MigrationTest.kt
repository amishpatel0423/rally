package com.rally.tracker.data.db

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rally.tracker.data.seed.SeedPlan
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Builds a real database from an exported old schema, then lets Room open it: Room runs the
 * migrations and checks every table against the current schema, failing on any mismatch.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    private fun createAtVersion(name: String, version: Int, fill: SQLiteDatabase.() -> Unit) {
        val schema = File("schemas/${RallyDatabase::class.java.name}/$version.json").takeIf { it.exists() }
            ?: File("app/schemas/${RallyDatabase::class.java.name}/$version.json")
        val db = Json.parseToJsonElement(schema.readText()).jsonObject["database"]!!.jsonObject
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs(); delete() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { sql ->
            db["entities"]!!.jsonArray.forEach { e ->
                val table = e.jsonObject["tableName"]!!.jsonPrimitive.content
                sql.execSQL(e.jsonObject["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                e.jsonObject["indices"]?.jsonArray?.forEach { i ->
                    sql.execSQL(i.jsonObject["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                }
            }
            db["setupQueries"]!!.jsonArray.forEach { sql.execSQL(it.jsonPrimitive.content) }
            sql.version = version
            sql.fill()
        }
    }

    @Test fun `2 to 3 keeps data, adds habit tables and seeds physio exercises`() = runTest {
        createAtVersion(DB, 2) {
            execSQL("INSERT INTO workout_days (id, date, sessionId, notes, place) VALUES ('d1', '2026-12-01', NULL, '', 'Gym')")
            execSQL("INSERT INTO physio_checks (date, itemKey, done) VALUES ('2026-12-01', 'ankle_pumps', 1)")
        }
        val room = Room.databaseBuilder(context, RallyDatabase::class.java, DB)
            .addMigrations(*RallyDatabase.MIGRATIONS)
            .addCallback(RallyDatabase.CALLBACK)
            .allowMainThreadQueries()
            .build()
        try {
            val sql = room.openHelper.writableDatabase
            assertEquals(RallyDatabase.VERSION, sql.version)
            sql.query("SELECT place FROM workout_days WHERE id = 'd1'").use { c ->
                c.moveToFirst()
                assertEquals("Gym", c.getString(0))
            }
            assertEquals(SeedPlan.physioItems.map { it.key }, room.metricsDao().physioItems().map { it.key })
            assertEquals(1, room.backupDao().physioChecks().size)
            assertEquals(emptyList<HabitEntity>(), room.habitDao().observeHabits().first())
        } finally {
            room.close()
        }
    }

    @Test fun `3 to 4 keeps the schedule and starts it unshifted`() = runTest {
        createAtVersion(DB, 3) {
            execSQL(
                "INSERT INTO schedule (id, mode, mondaySessionId, tuesdaySessionId, wednesdaySessionId, thursdaySessionId, " +
                    "fridaySessionId, saturdaySessionId, sundaySessionId, rotationOrder, rotationStartDate) " +
                    "VALUES (0, 'FIXED', 'a', 'b', NULL, NULL, NULL, NULL, NULL, 'a,b', '2026-12-01')",
            )
        }
        val room = Room.databaseBuilder(context, RallyDatabase::class.java, DB)
            .addMigrations(*RallyDatabase.MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            val schedule = room.planDao().getSchedule()!!
            assertEquals("a", schedule.mondaySessionId)
            assertEquals(null, schedule.shiftFromDate)
            assertEquals(0, schedule.shiftOffset)
        } finally {
            room.close()
        }
    }

    @Test fun `4 to 5 adds blood pressure and keeps body metrics`() = runTest {
        createAtVersion(DB, 4) {
            execSQL("INSERT INTO body_metrics (id, date, weightLb, waistIn) VALUES ('m1', '2026-12-01', 180.0, NULL)")
        }
        val room = Room.databaseBuilder(context, RallyDatabase::class.java, DB)
            .addMigrations(*RallyDatabase.MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            assertEquals(1, room.metricsDao().observeBodyMetrics().first().size)
            assertEquals(0, room.metricsDao().observeBloodPressure().first().size)
        } finally {
            room.close()
        }
    }

    private companion object {
        const val DB = "migration-test.db"
    }
}
