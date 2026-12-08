package com.rally.tracker.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface MetricsDao {
    @Query("SELECT * FROM body_metrics ORDER BY date")
    fun observeBodyMetrics(): Flow<List<BodyMetricEntity>>

    @Upsert
    suspend fun upsertBodyMetric(metric: BodyMetricEntity)

    @Query("DELETE FROM body_metrics WHERE id = :id")
    suspend fun deleteBodyMetric(id: String)

    @Query("SELECT * FROM physio_checks WHERE date = :date")
    fun observePhysio(date: String): Flow<List<PhysioCheckEntity>>

    @Upsert
    suspend fun upsertPhysio(check: PhysioCheckEntity)

    @Query("SELECT * FROM physio_items ORDER BY sortOrder, title")
    fun observePhysioItems(): Flow<List<PhysioItemEntity>>

    @Query("SELECT * FROM physio_items ORDER BY sortOrder, title")
    suspend fun physioItems(): List<PhysioItemEntity>

    @Upsert
    suspend fun upsertPhysioItems(items: List<PhysioItemEntity>)

    @Query("DELETE FROM physio_items WHERE `key` = :key")
    suspend fun deletePhysioItem(key: String)

    @Query("SELECT * FROM bp_checks ORDER BY takenAt")
    fun observeBloodPressure(): Flow<List<BloodPressureEntity>>

    @Upsert
    suspend fun upsertBloodPressure(check: BloodPressureEntity)

    @Query("DELETE FROM bp_checks WHERE id = :id")
    suspend fun deleteBloodPressure(id: String)

    @Query("SELECT MAX(takenAt) FROM bp_checks")
    suspend fun latestBloodPressureTakenAt(): Long?
}
