package com.rally.tracker.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rally.tracker.data.db.RallyDatabase
import com.rally.tracker.data.repo.HabitRepository
import com.rally.tracker.data.repo.MetricsRepository
import com.rally.tracker.data.seed.SeedPlan
import com.rally.tracker.testutil.CountingNotifier
import com.rally.tracker.testutil.FakeDates
import com.rally.tracker.testutil.inMemoryDb
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HabitRepositoryTest {
    private val db: RallyDatabase = inMemoryDb()
    private val dates = FakeDates()
    private val habits = HabitRepository(db, dates)
    private val metrics = MetricsRepository(db, CountingNotifier())

    @After fun close() = db.close()

    @Test fun `counts stay between zero and the daily target`() = runTest {
        val water = habits.blank(HabitRepository.templates.first { it.name == "Drink water" })
        habits.save(water)
        repeat(10) { habits.addToCount(water.id, 1) }
        assertEquals(8, habits.count(water.id))
        repeat(10) { habits.addToCount(water.id, -1) }
        assertEquals(0, habits.count(water.id))
    }

    @Test fun `deleting a habit removes its checks`() = runTest {
        val read = habits.blank(HabitRepository.templates.first { it.name == "Read" })
        habits.save(read)
        habits.addToCount(read.id, 1)
        habits.delete(read.id)
        assertNull(habits.habit(read.id))
        assertTrue(habits.countsSince(dates.date.minusDays(1)).first().isEmpty())
    }

    @Test fun `physio exercises start from the defaults and can be edited and reordered`() = runTest {
        assertEquals(SeedPlan.physioItems.map { it.key }, metrics.physioItems.first().map { it.key })

        metrics.savePhysioItem(null, "Heel raises", "2 × 15")
        val added = metrics.physioItems.first().last()
        assertEquals("Heel raises", added.title)

        metrics.movePhysioItem(added.key, -1)
        assertEquals(added.key, metrics.physioItems.first()[SeedPlan.physioItems.size - 1].key)

        metrics.savePhysioItem(added.key, "Heel raises", "3 × 12")
        assertEquals("3 × 12", metrics.physioItems.first().first { it.key == added.key }.detail)

        metrics.deletePhysioItem(added.key)
        assertEquals(SeedPlan.physioItems.size, metrics.physioItems.first().size)
    }
}
