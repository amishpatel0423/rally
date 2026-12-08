package com.rally.tracker.ui.health

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rally.tracker.data.DateProvider
import com.rally.tracker.data.db.BloodPressureEntity
import com.rally.tracker.data.prefs.BpReminderSettings
import com.rally.tracker.data.prefs.SettingsRepository
import com.rally.tracker.data.repo.MetricsRepository
import com.rally.tracker.domain.BloodPressure
import com.rally.tracker.domain.BpCategory
import com.rally.tracker.domain.BpGuidance
import com.rally.tracker.domain.BpReading
import com.rally.tracker.domain.ChartPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class BpCheck(
    val id: String,
    val date: LocalDate,
    val takenAt: Long,
    val readings: List<BpReading>,
    val average: BpReading,
    val category: BpCategory,
    val note: String,
)

data class BloodPressureUiState(
    val checks: List<BpCheck> = emptyList(),
    val age: Int? = null,
    val guidance: BpGuidance = BloodPressure.guidance(null),
    val reminder: BpReminderSettings = BpReminderSettings(),
) {
    val systolic: List<ChartPoint> get() = checks.map { ChartPoint(it.date, it.average.systolic.toDouble()) }
    val diastolic: List<ChartPoint> get() = checks.map { ChartPoint(it.date, it.average.diastolic.toDouble()) }
}

fun BloodPressureEntity.toCheck(): BpCheck {
    val readings = BloodPressure.readings(this)
    val average = BloodPressure.average(readings)
    return BpCheck(id, LocalDate.parse(date), takenAt, readings, average, BloodPressure.categorize(average), note)
}

@HiltViewModel
class BloodPressureViewModel @Inject constructor(
    private val metrics: MetricsRepository,
    private val settings: SettingsRepository,
    private val dates: DateProvider,
) : ViewModel() {
    val state: StateFlow<BloodPressureUiState> = combine(metrics.bloodPressure, settings.settings) { rows, s ->
        val age = s.age(dates.today())
        BloodPressureUiState(rows.map { it.toCheck() }, age, BloodPressure.guidance(age), s.bpReminder)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BloodPressureUiState())

    fun add(readings: List<BpReading>, note: String) {
        if (readings.isEmpty()) return
        viewModelScope.launch { metrics.addBloodPressure(dates.today(), dates.nowMillis(), readings.take(3), note) }
    }

    fun delete(id: String) {
        viewModelScope.launch { metrics.deleteBloodPressure(id) }
    }

    fun setReminder(value: BpReminderSettings) {
        viewModelScope.launch { settings.setBpReminder(value) }
    }

    fun setAge(age: Int?) {
        viewModelScope.launch { settings.setBirthYear(age?.let { dates.today().year - it }) }
    }
}
