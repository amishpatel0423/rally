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
}
