package com.rally.tracker.ui.showcase

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rally.tracker.data.repo.SampleDataSeeder
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ShowcaseViewModel @Inject constructor(private val seeder: SampleDataSeeder) : ViewModel() {
    private val _sampleStatus = MutableStateFlow<String?>(null)
    val sampleStatus: StateFlow<String?> = _sampleStatus.asStateFlow()

    fun loadSampleData() {
        if (_sampleStatus.value != null) return
        _sampleStatus.value = "Adding sample workouts…"
        viewModelScope.launch {
            seeder.seed()
            _sampleStatus.value = "Sample workouts added"
        }
    }
}
