package com.rally.tracker.ui.history

import com.rally.tracker.data.db.REST_DAY_SESSION_ID
import com.rally.tracker.data.db.ScheduleEntity
import com.rally.tracker.data.db.ScheduleMode
import com.rally.tracker.data.db.SessionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ProjectWorkoutsTest {
    // 2026-12-07 is a Monday.
    private val monday = LocalDate.of(2026, 12, 7)

    private val sessions = listOf(
        SessionEntity("a", "Upper", "sky", "", 0),
        SessionEntity("b", "Lower", "mint", "", 1),
    )

    /** Upper on Monday, Lower on Wednesday, rest otherwise. */
    private val fixed = ScheduleEntity(
        mode = ScheduleMode.FIXED,
        mondaySessionId = "a", tuesdaySessionId = null, wednesdaySessionId = "b",
        thursdaySessionId = null, fridaySessionId = null, saturdaySessionId = null, sundaySessionId = null,
        rotationOrder = emptyList(), rotationStartDate = monday.toString(),
    )

    private fun project(
        schedule: ScheduleEntity? = fixed,
        through: LocalDate = monday.plusDays(13),
        logged: Set<LocalDate> = emptySet(),
        todaySwitch: String? = null,
    ) = projectWorkouts(monday, through, schedule, sessions, logged, todaySwitch)

    @Test fun `fixed schedule projects planned days only`() {
        val result = project()
        assertEquals(
            listOf(monday, monday.plusDays(2), monday.plusDays(7), monday.plusDays(9)),
            result.map { it.date },
        )
        assertEquals(listOf("Upper", "Lower", "Upper", "Lower"), result.map { it.sessionName })
    }

    @Test fun `logged days are left out`() {
        val result = project(logged = setOf(monday))
        assertEquals(monday.plusDays(2), result.first().date)
    }

    @Test fun `switching today to rest drops it`() {
        val result = project(todaySwitch = REST_DAY_SESSION_ID)
        assertEquals(monday.plusDays(2), result.first().date)
    }

    @Test fun `switching today to another session uses it`() {
        assertEquals("Lower", project(todaySwitch = "b").first().sessionName)
    }

    @Test fun `switching a rest day to a session adds it`() {
        val tuesday = monday.plusDays(1)
        val result = projectWorkouts(tuesday, tuesday.plusDays(7), fixed, sessions, emptySet(), "a")
        assertEquals(tuesday to "Upper", result.first().let { it.date to it.sessionName })
    }

    @Test fun `rotation trains every other day in order`() {
        val rotating = fixed.copy(mode = ScheduleMode.ROTATING, rotationOrder = listOf("a", "b"))
        val result = project(schedule = rotating, through = monday.plusDays(6))
        assertEquals(listOf(0L, 2L, 4L, 6L).map { monday.plusDays(it) }, result.map { it.date })
        assertEquals(listOf("Upper", "Lower", "Upper", "Lower"), result.map { it.sessionName })
    }

    @Test fun `no schedule projects nothing`() {
        assertTrue(project(schedule = null).isEmpty())
    }
}
