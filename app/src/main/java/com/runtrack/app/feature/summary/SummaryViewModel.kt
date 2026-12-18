package com.runtrack.app.feature.summary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.runtrack.app.domain.model.PaceSplit
import com.runtrack.app.domain.model.RunSession
import com.runtrack.app.domain.model.TrackPoint
import com.runtrack.app.domain.repository.RunRepository
import com.runtrack.app.domain.usecase.CalculatePace
import com.runtrack.app.domain.usecase.SaveRun
import com.runtrack.app.service.TrackingStateHolder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class SummaryViewModel(
    private val runRepository: RunRepository,
    private val saveRun: SaveRun,
    private val trackingStateHolder: TrackingStateHolder,
    private val calculatePace: CalculatePace = CalculatePace()
) : ViewModel() {

    fun observeRun(runId: Long): Flow<RunSession?> = runRepository.observeRunById(runId)

    fun observeTrackPoints(runId: Long): Flow<List<TrackPoint>> = runRepository.observeTrackPoints(runId)

    fun observePaceSplits(runId: Long): Flow<List<PaceSplit>> =
        runRepository.observeTrackPoints(runId).map { points ->
            calculatePace.kilometerSplits(points)
        }

    fun saveAndClose(
        runId: Long,
        name: String,
        notes: String?,
        onSaved: () -> Unit
    ) {
        viewModelScope.launch {
            saveRun.updateMetadata(runId = runId, rawName = name, rawNotes = notes)
            trackingStateHolder.clearFinishedSession()
            onSaved()
        }
    }

    fun deleteAndClose(
        runId: Long,
        onDeleted: () -> Unit
    ) {
        viewModelScope.launch {
            if (!saveRun.deleteFinishedRun(runId)) return@launch
            trackingStateHolder.clearFinishedSession()
            onDeleted()
        }
    }

    companion object {
        fun factory(
            runRepository: RunRepository,
            saveRun: SaveRun,
            trackingStateHolder: TrackingStateHolder
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    SummaryViewModel(runRepository, saveRun, trackingStateHolder) as T
            }
    }
}
