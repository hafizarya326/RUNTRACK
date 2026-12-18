package com.runtrack.app.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.runtrack.app.core.util.AppUpdateChecker
import com.runtrack.app.core.util.AppUpdateInfo
import com.runtrack.app.core.util.UpdateCheckResult
import com.runtrack.app.domain.model.DailyDistance
import com.runtrack.app.domain.model.RunSession
import com.runtrack.app.domain.repository.RunRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.runtrack.app.domain.usecase.WeeklyGoal
import java.io.IOException

data class HomeUiState(
    val userName: String = "",
    val weeklyGoalKm: Double? = null,
    val goalProgress: Float = 0f,
    val weeklyDistanceKm: Double = 0.0,
    val weeklyRuns: Int = 0,
    val weeklyAveragePaceSecondsPerKm: Double = 0.0,
    val weeklyDailyDistances: List<DailyDistance> = emptyList(),
    val recentRuns: List<RunSession> = emptyList(),
    val totalRunsCount: Int = 0
)

class HomeViewModel(
    private val runRepository: RunRepository,
    private val updateChecker: AppUpdateChecker
) : ViewModel() {

    private val _availableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    val availableUpdate: StateFlow<AppUpdateInfo?> = _availableUpdate.asStateFlow()

    val uiState: StateFlow<HomeUiState> = combine(
        runRepository.observeUserSettings(),
        runRepository.observeStatistics(),
        runRepository.observeFinishedRuns()
    ) { settings, stats, runs ->
        HomeUiState(
            userName = settings.userName,
            weeklyGoalKm = settings.weeklyGoalKm,
            goalProgress = settings.weeklyGoalKm?.let { WeeklyGoal.progress(stats.weeklyDistanceKm, it) } ?: 0f,
            weeklyDistanceKm = stats.weeklyDistanceKm,
            weeklyRuns = stats.weeklyRuns,
            weeklyAveragePaceSecondsPerKm = stats.weeklyAveragePaceSecondsPerKm,
            weeklyDailyDistances = stats.weeklyDailyDistances,
            recentRuns = runs.take(MAX_RECENT_RUNS),
            totalRunsCount = runs.size
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = HomeUiState()
    )

    init {
        viewModelScope.launch {
            val result = updateChecker.checkForUpdate()
            if (result is UpdateCheckResult.UpdateAvailable) {
                _availableUpdate.value = result.info
            }
        }
    }

    private val _goalError = MutableStateFlow(false)
    val goalError = _goalError.asStateFlow()

    fun saveGoal(km: Double?) {
        viewModelScope.launch {
            _goalError.value = false
            try {
                runRepository.updateWeeklyGoal(km)
            } catch (_: IOException) {
                _goalError.value = true
            }
        }
    }

    fun dismissUpdateBanner() {
        _availableUpdate.value = null
    }

    companion object {
        private const val MAX_RECENT_RUNS = 3
        private const val STOP_TIMEOUT_MS = 5_000L

        fun factory(
            runRepository: RunRepository,
            updateChecker: AppUpdateChecker
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    HomeViewModel(runRepository, updateChecker) as T
            }
    }
}
