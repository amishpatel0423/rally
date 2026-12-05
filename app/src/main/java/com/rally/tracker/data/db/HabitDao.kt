package com.rally.tracker.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface HabitDao {
    // ---- Habits ----
    @Query("SELECT * FROM habits WHERE archived = 0 ORDER BY sortOrder, createdAt")
    fun observeHabits(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habits WHERE archived = 0 ORDER BY sortOrder, createdAt")
    suspend fun habits(): List<HabitEntity>

    @Query("SELECT * FROM habits WHERE id = :id")
    suspend fun habit(id: String): HabitEntity?

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM habits")
    suspend fun nextSortOrder(): Int

    @Upsert suspend fun upsertHabit(habit: HabitEntity)

    @Query("DELETE FROM habit_checks WHERE habitId = :id")
    suspend fun deleteChecksFor(id: String)

    @Query("DELETE FROM habits WHERE id = :id")
    suspend fun deleteHabitRow(id: String)

    @Transaction
    suspend fun deleteHabit(id: String) {
        deleteChecksFor(id)
        deleteHabitRow(id)
    }

    // ---- Checks ----
    @Query("SELECT * FROM habit_checks WHERE date >= :from")
    fun observeChecksSince(from: String): Flow<List<HabitCheckEntity>>

    @Query("SELECT * FROM habit_checks WHERE habitId = :habitId AND date = :date")
    suspend fun check(habitId: String, date: String): HabitCheckEntity?

    @Upsert suspend fun upsertCheck(check: HabitCheckEntity)
}
