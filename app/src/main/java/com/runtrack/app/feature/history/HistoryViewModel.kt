package com.runtrack.app.feature.history

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.runtrack.app.domain.model.PaceSplit
import com.runtrack.app.domain.model.RunSession
import com.runtrack.app.domain.model.TrackPoint
import com.runtrack.app.domain.repository.RunRepository
import com.runtrack.app.domain.usecase.CalculatePace
import com.runtrack.app.export.GpxExporter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HistoryUiState(
    val runs: List<RunSession> = emptyList(),
    val totalDistanceKm: Double = 0.0
)

class HistoryViewModel(
    private val runRepository: RunRepository,
    private val gpxExporter: GpxExporter,
    private val calculatePace: CalculatePace = CalculatePace()
) : ViewModel() {

    private val _isExportingGpx = MutableStateFlow(false)
    val isExportingGpx: StateFlow<Boolean> = _isExportingGpx.asStateFlow()

    val uiState: StateFlow<HistoryUiState> = runRepository.observeFinishedRuns()
        .map { runs ->
            HistoryUiState(
                runs = runs,
                totalDistanceKm = runs.sumOf { it.distanceMeters } / METERS_PER_KM
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = HistoryUiState()
        )

    fun observeRun(runId: Long): Flow<RunSession?> = runRepository.observeRunById(runId)

    fun observeTrackPoints(runId: Long): Flow<List<TrackPoint>> = runRepository.observeTrackPoints(runId)

    fun observePaceSplits(runId: Long): Flow<List<PaceSplit>> =
        runRepository.observeTrackPoints(runId).map { points ->
            calculatePace.kilometerSplits(points)
        }

    fun suggestedGpxFileName(run: RunSession): String = gpxExporter.suggestedFileName(run)

    fun exportRunToGpx(
        context: Context,
        outputUri: Uri,
        runId: Long,
        onResult: (Result<String>) -> Unit
    ) {
        if (_isExportingGpx.value) return
        viewModelScope.launch {
            _isExportingGpx.value = true
            try {
                val run = runRepository.getRunById(runId)
                if (run == null) {
                    onResult(Result.failure(IllegalStateException("Aktivitas tidak ditemukan.")))
                    return@launch
                }
                val points = runRepository.getTrackPoints(runId)
                if (points.isEmpty()) {
                    onResult(Result.failure(IllegalStateException("Belum ada titik GPS untuk diekspor.")))
                    return@launch
                }
                val result = gpxExporter.exportToUri(
                    context = context,
                    outputUri = outputUri,
                    run = run,
                    points = points
                ).map { gpxExporter.suggestedFileName(run) }
                onResult(result)
            } finally {
                _isExportingGpx.value = false
            }
        }
    }

    fun saveRunDetails(runId: Long, name: String, notes: String?, onSaved: () -> Unit) {
        viewModelScope.launch {
            runRepository.updateRunDetails(runId = runId, name = name, notes = notes)
            onSaved()
        }
    }

    fun deleteRun(runId: Long, onDeleted: () -> Unit) {
        viewModelScope.launch {
            val deleted = runRepository.deleteFinishedRun(runId)
            if (deleted) {
                onDeleted()
            }
        }
    }

    companion object {
        private const val METERS_PER_KM = 1000.0
        private const val STOP_TIMEOUT_MS = 5_000L

        fun factory(
            runRepository: RunRepository,
            gpxExporter: GpxExporter
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    HistoryViewModel(runRepository = runRepository, gpxExporter = gpxExporter) as T
            }
    }
}
