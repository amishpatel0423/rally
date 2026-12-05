package com.rally.tracker.data.repo

import com.rally.tracker.data.DataChangeNotifier
import com.rally.tracker.data.db.BodyMetricEntity
import com.rally.tracker.data.db.PhysioCheckEntity
import com.rally.tracker.data.db.RallyDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MetricsRepository @Inject constructor(
    db: RallyDatabase,
    private val notifier: DataChangeNotifier,
) {
    private val dao = db.metricsDao()

    val bodyMetrics: Flow<List<BodyMetricEntity>> = dao.observeBodyMetrics()

    suspend fun addBodyMetric(date: LocalDate, weightLb: Double?, waistIn: Double?) {
        if (weightLb == null && waistIn == null) return
        dao.upsertBodyMetric(BodyMetricEntity(UUID.randomUUID().toString(), date.toString(), weightLb, waistIn))
    }

    suspend fun deleteBodyMetric(id: String) = dao.deleteBodyMetric(id)

    /** Physio checklist state for [date], keyed by item key. Resets daily because it is stored per date. */
    fun physio(date: LocalDate): Flow<Map<String, Boolean>> =
        dao.observePhysio(date.toString()).map { rows -> rows.associate { it.itemKey to it.done } }

    suspend fun setPhysio(date: LocalDate, itemKey: String, done: Boolean) {
        dao.upsertPhysio(PhysioCheckEntity(date.toString(), itemKey, done))
        notifier.onWorkoutDataChanged()
    }
}
