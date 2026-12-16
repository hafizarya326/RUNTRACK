package com.runtrack.app.feature.profile

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.runtrack.app.core.util.AppUpdateChecker
import com.runtrack.app.core.util.UpdateCheckResult
import com.runtrack.app.domain.model.RunSession
import com.runtrack.app.domain.model.UserSettings
import com.runtrack.app.domain.repository.RunRepository
import com.runtrack.app.export.BackupManager
import com.runtrack.app.export.BackupManifest
import com.runtrack.app.export.GpxExporter
import com.runtrack.app.export.StagedBackup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProfileUiState(
    val settings: UserSettings = UserSettings(),
    val totalRuns: Int = 0,
    val totalDistanceKm: Double = 0.0,
    val longestRunKm: Double = 0.0,
    val finishedRuns: List<RunSession> = emptyList()
)

enum class BackupBusyAction {
    NONE,
    EXPORTING_GPX,
    CREATING_BACKUP,
    INSPECTING_BACKUP,
    RESTORING_BACKUP
}

data class BackupUiState(
    val busyAction: BackupBusyAction = BackupBusyAction.NONE,
    val pendingRestore: StagedBackup? = null,
    val restoreRevision: Int = 0
) {
    val isBusy: Boolean get() = busyAction != BackupBusyAction.NONE
}

data class UpdateUiState(
    val isChecking: Boolean = false,
    val result: UpdateCheckResult? = null
)

class ProfileViewModel(
    private val runRepository: RunRepository,
    private val gpxExporter: GpxExporter,
    private val backupManager: BackupManager,
    private val updateChecker: AppUpdateChecker
) : ViewModel() {

    private val _backupState = MutableStateFlow(BackupUiState())
    val backupState: StateFlow<BackupUiState> = _backupState.asStateFlow()

    private val _updateState = MutableStateFlow(UpdateUiState())
    val updateState: StateFlow<UpdateUiState> = _updateState.asStateFlow()

    val uiState: StateFlow<ProfileUiState> = combine(
        runRepository.observeUserSettings(),
        runRepository.observeStatistics(),
        runRepository.observeFinishedRuns()
    ) { settings, stats, finishedRuns ->
        ProfileUiState(
            settings = settings,
            totalRuns = stats.totalRuns,
            totalDistanceKm = stats.totalDistanceKm,
            longestRunKm = stats.longestRunKm,
            finishedRuns = finishedRuns
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = ProfileUiState()
    )

    fun updateUserName(name: String) {
        val current = uiState.value.settings
        viewModelScope.launch {
            runRepository.updateUserSettings(current.copy(userName = name))
        }
    }

    fun updateWeightKg(weightKg: Double?) {
        val current = uiState.value.settings
        viewModelScope.launch {
            runRepository.updateUserSettings(current.copy(weightKg = weightKg))
        }
    }

    fun updateGpsIntervalSeconds(intervalSeconds: Int) {
        val current = uiState.value.settings
        viewModelScope.launch {
            runRepository.updateUserSettings(current.copy(gpsIntervalSeconds = intervalSeconds))
        }
    }

    fun updateAudioCueEnabled(enabled: Boolean) {
        val current = uiState.value.settings
        viewModelScope.launch {
            runRepository.updateUserSettings(current.copy(audioCueEnabled = enabled))
        }
    }

    fun updateAutoPauseEnabled(enabled: Boolean) {
        val current = uiState.value.settings
        viewModelScope.launch {
            runRepository.updateUserSettings(current.copy(autoPauseEnabled = enabled))
        }
    }

    fun updateCountdownEnabled(enabled: Boolean) {
        val current = uiState.value.settings
        viewModelScope.launch {
            runRepository.updateUserSettings(current.copy(countdownEnabled = enabled))
        }
    }

    fun suggestedGpxFileName(run: RunSession): String = gpxExporter.suggestedFileName(run)

    fun suggestedBackupFileName(): String = backupManager.suggestedBackupFileName()

    fun checkHasTrackPoints(runId: Long, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            onResult(runRepository.countTrackPoints(runId) > 0)
        }
    }

    fun exportRunToGpx(
        context: Context,
        outputUri: Uri,
        runId: Long,
        onResult: (Result<String>) -> Unit
    ) {
        if (_backupState.value.isBusy) return
        viewModelScope.launch {
            _backupState.update { it.copy(busyAction = BackupBusyAction.EXPORTING_GPX) }
            try {
                val run = runRepository.getRunById(runId)
                if (run == null) {
                    onResult(Result.failure(IllegalStateException("Aktivitas tidak ditemukan.")))
                    return@launch
                }
                val points = runRepository.getTrackPoints(runId)
                if (points.isEmpty()) {
                    onResult(Result.failure(IllegalStateException("Aktivitas ini belum memiliki titik GPS.")))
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
                _backupState.update { it.copy(busyAction = BackupBusyAction.NONE) }
            }
        }
    }

    fun createBackupZip(
        outputUri: Uri,
        onResult: (Result<BackupManifest>) -> Unit
    ) {
        if (_backupState.value.isBusy) return
        viewModelScope.launch {
            _backupState.update { it.copy(busyAction = BackupBusyAction.CREATING_BACKUP) }
            try {
                val result = backupManager.createBackupZip(outputUri)
                onResult(result)
            } finally {
                _backupState.update { it.copy(busyAction = BackupBusyAction.NONE) }
            }
        }
    }

    fun inspectBackupZip(
        inputUri: Uri,
        onError: (Throwable) -> Unit
    ) {
        if (_backupState.value.isBusy) return
        viewModelScope.launch {
            _backupState.value.pendingRestore?.let { backupManager.discardStagedRestore(it) }
            _backupState.update {
                it.copy(busyAction = BackupBusyAction.INSPECTING_BACKUP, pendingRestore = null)
            }
            val result = backupManager.inspectBackupZip(inputUri)
            result.fold(
                onSuccess = { staged ->
                    _backupState.update {
                        it.copy(busyAction = BackupBusyAction.NONE, pendingRestore = staged)
                    }
                },
                onFailure = { error ->
                    _backupState.update { it.copy(busyAction = BackupBusyAction.NONE) }
                    onError(error)
                }
            )
        }
    }

    fun confirmStagedRestore(onResult: (Result<BackupManifest>) -> Unit) {
        val staged = _backupState.value.pendingRestore ?: return
        if (_backupState.value.isBusy) return
        viewModelScope.launch {
            _backupState.update {
                it.copy(busyAction = BackupBusyAction.RESTORING_BACKUP, pendingRestore = null)
            }
            val result = backupManager.applyStagedRestore(staged)
            _backupState.update { state ->
                state.copy(
                    busyAction = BackupBusyAction.NONE,
                    restoreRevision = if (result.isSuccess) state.restoreRevision + 1 else state.restoreRevision
                )
            }
            onResult(result)
        }
    }

    fun dismissStagedRestore() {
        val staged = _backupState.value.pendingRestore ?: return
        backupManager.discardStagedRestore(staged)
        _backupState.update { it.copy(pendingRestore = null) }
    }

    fun checkForUpdate() {
        if (_updateState.value.isChecking) return
        viewModelScope.launch {
            _updateState.value = UpdateUiState(isChecking = true, result = null)
            val result = updateChecker.checkForUpdate()
            _updateState.value = UpdateUiState(isChecking = false, result = result)
        }
    }

    override fun onCleared() {
        super.onCleared()
        _backupState.value.pendingRestore?.let { backupManager.discardStagedRestore(it) }
    }

    companion object {
        private const val STOP_TIMEOUT_MS = 5_000L

        fun factory(
            runRepository: RunRepository,
            gpxExporter: GpxExporter,
            backupManager: BackupManager,
            updateChecker: AppUpdateChecker
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    ProfileViewModel(
                        runRepository = runRepository,
                        gpxExporter = gpxExporter,
                        backupManager = backupManager,
                        updateChecker = updateChecker
                    ) as T
            }
    }
}
