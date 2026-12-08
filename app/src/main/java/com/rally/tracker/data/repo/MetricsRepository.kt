package com.rally.tracker.data.repo

import com.rally.tracker.data.DataChangeNotifier
import com.rally.tracker.data.db.BloodPressureEntity
import com.rally.tracker.data.db.BodyMetricEntity
import com.rally.tracker.data.db.PhysioCheckEntity
import com.rally.tracker.data.db.PhysioItemEntity
import com.rally.tracker.data.seed.PhysioItem
import com.rally.tracker.domain.BpReading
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

    val bloodPressure: Flow<List<BloodPressureEntity>> = dao.observeBloodPressure()

    /** Saves a check of one to three readings taken together. */
    suspend fun addBloodPressure(date: LocalDate, takenAt: Long, readings: List<BpReading>, note: String): String {
        require(readings.size in 1..3)
        val (r1, r2, r3) = listOf(readings[0], readings.getOrNull(1), readings.getOrNull(2))
        val id = UUID.randomUUID().toString()
        dao.upsertBloodPressure(
            BloodPressureEntity(
                id = id, date = date.toString(), takenAt = takenAt,
                sys1 = r1!!.systolic, dia1 = r1.diastolic, pulse1 = r1.pulse,
                sys2 = r2?.systolic, dia2 = r2?.diastolic, pulse2 = r2?.pulse,
                sys3 = r3?.systolic, dia3 = r3?.diastolic, pulse3 = r3?.pulse,
                note = note.trim(),
            ),
        )
        return id
    }

    suspend fun deleteBloodPressure(id: String) = dao.deleteBloodPressure(id)

    /** When the most recent check was taken, in epoch millis, or null if there are none. */
    suspend fun latestBloodPressureTakenAt(): Long? = dao.latestBloodPressureTakenAt()

    /** Physio checklist state for [date], keyed by item key. Resets daily because it is stored per date. */
    fun physio(date: LocalDate): Flow<Map<String, Boolean>> =
        dao.observePhysio(date.toString()).map { rows -> rows.associate { it.itemKey to it.done } }

    suspend fun setPhysio(date: LocalDate, itemKey: String, done: Boolean) {
        dao.upsertPhysio(PhysioCheckEntity(date.toString(), itemKey, done))
        notifier.onWorkoutDataChanged()
    }

    /** The user's physio exercises, in their chosen order. */
    val physioItems: Flow<List<PhysioItem>> =
        dao.observePhysioItems().map { rows -> rows.map { PhysioItem(it.key, it.title, it.detail) } }

    /** Adds a physio exercise ([key] null) or edits an existing one. */
    suspend fun savePhysioItem(key: String?, title: String, detail: String) {
        val items = dao.physioItems()
        val existing = items.firstOrNull { it.key == key }
        val item = existing?.copy(title = title.trim(), detail = detail.trim())
            ?: PhysioItemEntity(UUID.randomUUID().toString(), title.trim(), detail.trim(), (items.maxOfOrNull { it.sortOrder } ?: -1) + 1)
        dao.upsertPhysioItems(listOf(item))
        notifier.onWorkoutDataChanged()
    }

    suspend fun deletePhysioItem(key: String) {
        dao.deletePhysioItem(key)
        notifier.onWorkoutDataChanged()
    }

    /** Moves a physio exercise one place up ([by] = -1) or down ([by] = 1). */
    suspend fun movePhysioItem(key: String, by: Int) {
        val items = dao.physioItems().toMutableList()
        val from = items.indexOfFirst { it.key == key }
        val to = from + by
        if (from < 0 || to !in items.indices) return
        items.add(to, items.removeAt(from))
        dao.upsertPhysioItems(items.mapIndexed { i, it -> it.copy(sortOrder = i) })
        notifier.onWorkoutDataChanged()
    }
}
