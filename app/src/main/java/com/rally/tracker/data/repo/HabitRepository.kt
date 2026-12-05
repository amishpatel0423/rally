package com.rally.tracker.data.repo

import com.rally.tracker.data.DateProvider
import com.rally.tracker.data.db.HabitCheckEntity
import com.rally.tracker.data.db.HabitEntity
import com.rally.tracker.data.db.HabitReminderMode
import com.rally.tracker.data.db.RallyDatabase
import com.rally.tracker.domain.ALL_DAYS
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** A ready-made habit the user can add in one tap. */
data class HabitTemplate(
    val name: String,
    val emoji: String,
    val colorToken: String,
    val targetPerDay: Int,
    val reminderMode: HabitReminderMode,
    val reminderTimes: List<String> = emptyList(),
    val intervalMinutes: Int = 120,
    val windowStart: String = "09:00",
    val windowEnd: String = "21:00",
)

@Singleton
class HabitRepository @Inject constructor(
    db: RallyDatabase,
    private val dates: DateProvider,
) {
    private val dao = db.habitDao()

    val habits: Flow<List<HabitEntity>> = dao.observeHabits()

    /** Check counts per habit per date, from [from] on. */
    fun countsSince(from: LocalDate): Flow<Map<String, Map<LocalDate, Int>>> =
        dao.observeChecksSince(from.toString()).map { rows ->
            rows.groupBy { it.habitId }.mapValues { (_, list) ->
                list.mapNotNull { c -> runCatching { LocalDate.parse(c.date) }.getOrNull()?.let { it to c.count } }.toMap()
            }
        }

    suspend fun habit(id: String): HabitEntity? = dao.habit(id)

    suspend fun allHabits(): List<HabitEntity> = dao.habits()

    /** A new, unsaved habit with sensible defaults. */
    fun blank(template: HabitTemplate? = null): HabitEntity = HabitEntity(
        id = UUID.randomUUID().toString(),
        name = template?.name.orEmpty(),
        emoji = template?.emoji ?: "✨",
        colorToken = template?.colorToken ?: "sky",
        days = ALL_DAYS,
        targetPerDay = template?.targetPerDay ?: 1,
        reminderMode = template?.reminderMode ?: HabitReminderMode.TIMES,
        reminderTimes = template?.reminderTimes ?: listOf("08:00"),
        intervalMinutes = template?.intervalMinutes ?: 120,
        windowStart = template?.windowStart ?: "09:00",
        windowEnd = template?.windowEnd ?: "21:00",
        sortOrder = 0,
        archived = false,
        createdAt = dates.nowMillis(),
    )

    suspend fun save(habit: HabitEntity) {
        val existing = dao.habit(habit.id)
        val sortOrder = existing?.sortOrder ?: dao.nextSortOrder()
        dao.upsertHabit(habit.copy(name = habit.name.trim(), sortOrder = sortOrder, targetPerDay = habit.targetPerDay.coerceIn(1, 99)))
    }

    suspend fun delete(id: String) = dao.deleteHabit(id)

    suspend fun count(id: String, date: LocalDate = dates.today()): Int = dao.check(id, date.toString())?.count ?: 0

    /** Changes today's count by [delta], kept between 0 and the daily target. Returns the new count. */
    suspend fun addToCount(id: String, delta: Int, date: LocalDate = dates.today()): Int {
        val habit = dao.habit(id) ?: return 0
        val next = (count(id, date) + delta).coerceIn(0, habit.targetPerDay.coerceAtLeast(1))
        dao.upsertCheck(HabitCheckEntity(id, date.toString(), next, dates.nowMillis()))
        return next
    }

    companion object {
        val templates = listOf(
            HabitTemplate("Meditate", "🧘", "grape", 1, HabitReminderMode.TIMES, listOf("07:00")),
            HabitTemplate("Read", "📚", "sky", 1, HabitReminderMode.TIMES, listOf("21:00")),
            HabitTemplate("Drink water", "💧", "sky", 8, HabitReminderMode.INTERVAL, intervalMinutes = 120, windowStart = "09:00", windowEnd = "21:00"),
            HabitTemplate("Walk", "🚶", "mint", 1, HabitReminderMode.TIMES, listOf("18:00")),
            HabitTemplate("Journal", "📝", "sunshine", 1, HabitReminderMode.TIMES, listOf("22:00")),
            HabitTemplate("Stretch", "🤸", "coral", 1, HabitReminderMode.TIMES, listOf("08:00")),
        )
    }
}
