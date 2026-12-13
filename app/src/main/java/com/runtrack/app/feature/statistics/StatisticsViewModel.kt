package com.runtrack.app.feature.statistics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.runtrack.app.domain.model.RunStatistics
import com.runtrack.app.domain.repository.RunRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class StatisticsViewModel(
    runRepository: RunRepository
) : ViewModel() {

    val uiState: StateFlow<RunStatistics> = runRepository.observeStatistics()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = RunStatistics(
                weeklyDistanceKm = 0.0,
                monthlyDistanceKm = 0.0,
                totalDistanceKm = 0.0,
                weeklyRuns = 0,
                totalRuns = 0,
                averagePaceSecondsPerKm = 0.0,
                weeklyAveragePaceSecondsPerKm = 0.0,
                longestRunKm = 0.0,
                weeklyDailyDistances = emptyList(),
                personalRecords = emptyList()
            )
        )

    companion object {
        private const val STOP_TIMEOUT_MS = 5_000L

        fun factory(runRepository: RunRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    StatisticsViewModel(runRepository) as T
            }
    }
}
