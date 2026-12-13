package com.runtrack.app.feature.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.runtrack.app.domain.model.RunRouteSummary
import com.runtrack.app.domain.repository.RunRepository
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

enum class ExploreTimeFilter {
    THIS_WEEK,
    THIS_MONTH,
    ALL
}

data class ExploreUiState(
    val filter: ExploreTimeFilter = ExploreTimeFilter.ALL,
    val totalSavedRoutes: Int = 0,
    val filteredRoutes: List<RunRouteSummary> = emptyList(),
    val selectedRunId: Long? = null
) {
    val selectedRoute: RunRouteSummary?
        get() = filteredRoutes.firstOrNull { it.run.id == selectedRunId }
}

/**
 * ViewModel layar Explore (peta aktivitas pribadi, tanpa fitur sosial — ATURAN.md Bagian 14.4).
 * Membatasi rute default hingga 50 terbaru untuk performa.
 */
class ExploreViewModel(
    runRepository: RunRepository,
    private val zoneId: ZoneId = ZoneId.systemDefault(),
    private val nowProvider: () -> Long = { System.currentTimeMillis() }
) : ViewModel() {

    private val filterFlow = MutableStateFlow(ExploreTimeFilter.ALL)
    private val selectedRunIdFlow = MutableStateFlow<Long?>(null)

    val uiState: StateFlow<ExploreUiState> = combine(
        runRepository.observeRecentExploreRoutes(RunRepository.DEFAULT_EXPLORE_LIMIT),
        filterFlow,
        selectedRunIdFlow
    ) { allRoutes, filter, selectedId ->
        val filtered = filterByTimeRange(allRoutes, filter, nowProvider(), zoneId)
        val validSelection = selectedId?.takeIf { id -> filtered.any { it.run.id == id } }
        ExploreUiState(
            filter = filter,
            totalSavedRoutes = allRoutes.size,
            filteredRoutes = filtered,
            selectedRunId = validSelection
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = ExploreUiState()
    )

    fun selectTimeFilter(filter: ExploreTimeFilter) {
        filterFlow.value = filter
    }

    fun selectRun(runId: Long?) {
        selectedRunIdFlow.value = runId
    }

    companion object {
        private const val STOP_TIMEOUT_MS = 5_000L

        fun filterByTimeRange(
            routes: List<RunRouteSummary>,
            filter: ExploreTimeFilter,
            nowMillis: Long,
            zoneId: ZoneId = ZoneId.systemDefault()
        ): List<RunRouteSummary> {
            if (filter == ExploreTimeFilter.ALL) return routes
            val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
            val startDate = when (filter) {
                ExploreTimeFilter.THIS_WEEK -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                ExploreTimeFilter.THIS_MONTH -> today.withDayOfMonth(1)
                ExploreTimeFilter.ALL -> return routes
            }
            return routes.filter { item ->
                val runDate = Instant.ofEpochMilli(item.run.startTime).atZone(zoneId).toLocalDate()
                !runDate.isBefore(startDate) && !runDate.isAfter(today)
            }
        }

        fun factory(runRepository: RunRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    ExploreViewModel(runRepository) as T
            }
    }
}
