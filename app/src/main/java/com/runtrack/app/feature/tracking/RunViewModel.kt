package com.runtrack.app.feature.tracking

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.runtrack.app.core.location.GpsSignalStrength
import com.runtrack.app.core.location.LocationClient
import com.runtrack.app.core.location.LocationSample
import com.runtrack.app.core.location.LocationUtils
import com.runtrack.app.domain.model.RunSession
import com.runtrack.app.domain.model.UserSettings
import com.runtrack.app.domain.repository.RunRepository
import com.runtrack.app.domain.usecase.SaveRun
import com.runtrack.app.service.TrackingService
import com.runtrack.app.service.TrackingSessionStatus
import com.runtrack.app.service.TrackingState
import com.runtrack.app.service.TrackingStateHolder
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RecoverableRunUi(
    val run: RunSession,
    val savedPointsCount: Int
)

data class RunUiState(
    val tracking: TrackingState = TrackingState(),
    val configuredIntervalSeconds: Int = UserSettings.DEFAULT_GPS_INTERVAL_SECONDS,
    val audioCueEnabled: Boolean = UserSettings.DEFAULT_AUDIO_CUE_ENABLED,
    val autoPauseEnabled: Boolean = UserSettings.DEFAULT_AUTO_PAUSE_ENABLED,
    val previewSample: LocationSample? = null,
    val previewSignalStrength: GpsSignalStrength = GpsSignalStrength.UNAVAILABLE
) {
    val activeSignalStrength: GpsSignalStrength
        get() = if (tracking.status == TrackingSessionStatus.IDLE) {
            previewSignalStrength
        } else {
            tracking.gpsSignalStrength
        }

    val activeAccuracyMeters: Float?
        get() = if (tracking.status == TrackingSessionStatus.IDLE) {
            previewSample?.accuracy
        } else {
            tracking.latestAccuracyMeters
        }
}

/**
 * ViewModel tipis yang hanya mengamati TrackingState dari TrackingService dan meneruskan aksi user.
 * Seluruh logika timer & pelacakan GPS hidup di TrackingService (ATURAN.md Bagian 3.3 & 8.2.1).
 */
class RunViewModel(
    private val trackingStateHolder: TrackingStateHolder,
    private val locationClient: LocationClient,
    private val runRepository: RunRepository,
    private val saveRun: SaveRun
) : ViewModel() {

    private val previewSampleFlow = MutableStateFlow<LocationSample?>(null)
    private var warmupJob: Job? = null

    val uiState: StateFlow<RunUiState> = combine(
        trackingStateHolder.state,
        runRepository.observeUserSettings(),
        previewSampleFlow
    ) { trackingState, settings, preview ->
        RunUiState(
            tracking = trackingState,
            configuredIntervalSeconds = settings.gpsIntervalSeconds,
            audioCueEnabled = settings.audioCueEnabled,
            autoPauseEnabled = settings.autoPauseEnabled,
            previewSample = preview,
            previewSignalStrength = LocationUtils.classifySignal(preview?.accuracy)
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = RunUiState()
    )

    val recoverableRun: StateFlow<RecoverableRunUi?> = combine(
        runRepository.observeUnfinishedRun(),
        trackingStateHolder.state
    ) { unfinishedRun, trackingState ->
        if (unfinishedRun != null && !trackingState.isActiveSession) {
            val pointsCount = runCatching { runRepository.countTrackPoints(unfinishedRun.id) }
                .getOrDefault(0)
            RecoverableRunUi(run = unfinishedRun, savedPointsCount = pointsCount)
        } else {
            null
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = null
    )

    fun startGpsWarmupPreview() {
        if (trackingStateHolder.state.value.isActiveSession) return
        if (warmupJob?.isActive == true) return
        warmupJob = viewModelScope.launch {
            locationClient.locationUpdates(WARMUP_INTERVAL_MS)
                .catch { previewSampleFlow.value = null }
                .collect { sample ->
                    if (trackingStateHolder.state.value.status == TrackingSessionStatus.IDLE) {
                        previewSampleFlow.value = sample
                    } else {
                        stopGpsWarmupPreview()
                    }
                }
        }
    }

    fun stopGpsWarmupPreview() {
        warmupJob?.cancel()
        warmupJob = null
    }

    fun startRun(context: Context) {
        stopGpsWarmupPreview()
        TrackingService.startTracking(context)
    }

    fun resumeRecoveredRun(context: Context, runId: Long) {
        stopGpsWarmupPreview()
        TrackingService.resumeRecoveredTracking(context, runId)
    }

    fun finalizeRecoveredRun(runId: Long, onFinalized: (Long) -> Unit) {
        viewModelScope.launch {
            val finished = saveRun.finalizeRecoveredRun(runId)
            if (finished != null) {
                onFinalized(finished.id)
            }
        }
    }

    fun discardRecoveredRun(runId: Long) {
        viewModelScope.launch {
            saveRun.discardUnfinishedRun(runId)
        }
    }

    fun pauseRun(context: Context) {
        TrackingService.pauseTracking(context)
    }

    fun resumeRun(context: Context) {
        TrackingService.resumeTracking(context)
    }

    fun finishRun(context: Context) {
        TrackingService.finishTracking(context)
    }

    fun discardRun(context: Context) {
        TrackingService.discardTracking(context)
    }

    fun clearFinishedSession() {
        trackingStateHolder.clearFinishedSession()
    }

    override fun onCleared() {
        stopGpsWarmupPreview()
        super.onCleared()
    }

    companion object {
        private const val WARMUP_INTERVAL_MS = 2_000L
        private const val STOP_TIMEOUT_MS = 5_000L

        fun factory(
            trackingStateHolder: TrackingStateHolder,
            locationClient: LocationClient,
            runRepository: RunRepository,
            saveRun: SaveRun
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    RunViewModel(trackingStateHolder, locationClient, runRepository, saveRun) as T
            }
    }
}
