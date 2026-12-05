package com.rally.tracker.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rally.tracker.data.DateProvider
import com.rally.tracker.data.db.DaySummary
import com.rally.tracker.data.prefs.SettingsRepository
import com.rally.tracker.data.repo.WorkoutRepository
import com.rally.tracker.domain.WeightUnit
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

enum class HistoryMode { LIST, CALENDAR }

data class HistoryUiState(
    val loading: Boolean = true,
    val days: List<DaySummary> = emptyList(),
    val unit: WeightUnit = WeightUnit.LB,
    val mode: HistoryMode = HistoryMode.LIST,
    val month: YearMonth = YearMonth.now(),
    val today: LocalDate = LocalDate.now(),
) {
    val byDate: Map<LocalDate, DaySummary> by lazy { days.associateBy { LocalDate.parse(it.date) } }
}

@HiltViewModel
class HistoryViewModel @Inject constructor(
    workouts: WorkoutRepository,
    settings: SettingsRepository,
    private val dates: DateProvider,
) : ViewModel() {
    private val mode = MutableStateFlow(HistoryMode.LIST)
    private val month = MutableStateFlow(YearMonth.from(dates.today()))

    val state: StateFlow<HistoryUiState> = combine(
        workouts.daySummaries,
        settings.settings,
        mode,
        month,
    ) { days, appSettings, m, ym ->
        HistoryUiState(false, days, appSettings.unit, m, ym, dates.today())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState())

    fun setMode(newMode: HistoryMode) = mode.update { newMode }

    fun shiftMonth(delta: Long) = month.update { it.plusMonths(delta) }
}
