package com.runtrack.app.feature.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.runtrack.app.R
import com.runtrack.app.core.location.LocationUtils
import com.runtrack.app.core.util.AppUpdateChecker
import com.runtrack.app.domain.model.UserSettings
import kotlinx.coroutines.launch

private const val GPX_MIME_TYPE = "application/gpx+xml"
private const val ZIP_MIME_TYPE = "application/zip"
private val ZIP_OPEN_MIME_TYPES = arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: ProfileViewModel,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val backupState by viewModel.backupState.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var nameInput by rememberSaveable { mutableStateOf("") }
    var weightInput by rememberSaveable { mutableStateOf("") }
    var weightError by rememberSaveable { mutableStateOf(false) }
    var initialized by rememberSaveable { mutableStateOf(false) }
    var syncedRestoreRevision by rememberSaveable { mutableIntStateOf(0) }
    var showGpxPicker by rememberSaveable { mutableStateOf(false) }
    var pendingGpxRunId by rememberSaveable { mutableStateOf<Long?>(null) }
    var isIgnoringBattery by remember { mutableStateOf(LocationUtils.isIgnoringBatteryOptimizations(context)) }

    fun showMessage(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    val gpxCreateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(GPX_MIME_TYPE)
    ) { outputUri ->
        val runId = pendingGpxRunId
        pendingGpxRunId = null
        if (outputUri != null && runId != null) {
            viewModel.exportRunToGpx(context, outputUri, runId) { result ->
                val unknown = resources.getString(R.string.backup_error_unknown)
                showMessage(
                    result.fold(
                        onSuccess = { name -> resources.getString(R.string.gpx_export_success, name) },
                        onFailure = { err -> resources.getString(R.string.gpx_export_error, err.message ?: unknown) }
                    )
                )
            }
        }
    }

    val backupCreateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ZIP_MIME_TYPE)
    ) { outputUri ->
        if (outputUri != null) {
            viewModel.createBackupZip(outputUri) { result ->
                val unknown = resources.getString(R.string.backup_error_unknown)
                showMessage(
                    result.fold(
                        onSuccess = { m -> resources.getString(R.string.backup_create_success, m.activityCount, m.trackPointCount) },
                        onFailure = { err -> resources.getString(R.string.backup_create_error, err.message ?: unknown) }
                    )
                )
            }
        }
    }

    val backupRestoreOpenLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { inputUri ->
        if (inputUri != null) {
            viewModel.inspectBackupZip(inputUri) { err ->
                val unknown = resources.getString(R.string.backup_error_unknown)
                showMessage(resources.getString(R.string.backup_restore_error, err.message ?: unknown))
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isIgnoringBattery = LocationUtils.isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val saveError by viewModel.saveError.collectAsStateWithLifecycle()
    val errorMessage = stringResource(R.string.settings_save_failed)
    val savedMessage = stringResource(R.string.settings_weight_saved)
    LaunchedEffect(saveError) {
        if (saveError) {
            showMessage(errorMessage)
            viewModel.clearSaveError()
        }
    }
    LaunchedEffect(uiState.loaded, uiState.settings, backupState.restoreRevision) {
        if (!uiState.loaded) return@LaunchedEffect
        if (!initialized || syncedRestoreRevision != backupState.restoreRevision) {
            nameInput = uiState.settings.userName
            weightInput = uiState.settings.weightKg?.let { kg ->
                if (kg % 1.0 == 0.0) kg.toInt().toString() else kg.toString()
            }.orEmpty()
            weightError = false
            initialized = true
            syncedRestoreRevision = backupState.restoreRevision
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(id = R.string.settings_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(id = R.string.cd_back),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { innerPadding ->
        SettingsSectionsContent(
            nameInput = nameInput,
            weightInput = weightInput,
            weightError = weightError,
            settings = uiState.settings,
            isIgnoringBatteryOptimizations = isIgnoringBattery,
            backupBusyAction = backupState.busyAction,
            updateState = updateState,
            onNameChange = { nameInput = it },
            onWeightChange = { weightInput = it; weightError = false },
            onSaveProfileClick = {
                val normalized = weightInput.trim().replace(',', '.')
                val parsed = normalized.takeIf { it.isNotEmpty() }?.toDoubleOrNull()
                if (normalized.isNotEmpty() && (parsed == null || parsed !in UserSettings.MIN_WEIGHT_KG..UserSettings.MAX_WEIGHT_KG)) {
                    weightError = true
                } else {
                    weightError = false
                    if (initialized) viewModel.saveProfile(nameInput, parsed) { showMessage(savedMessage) }
                }
            },
            onSelectGpsInterval = viewModel::updateGpsIntervalSeconds,
            onAudioCueChange = viewModel::updateAudioCueEnabled,
            onAutoPauseChange = viewModel::updateAutoPauseEnabled,
            onCountdownChange = viewModel::updateCountdownEnabled,
            onOpenBatterySettings = { LocationUtils.openBatteryOptimizationSettings(context) },
            onExportGpxClick = {
                if (uiState.finishedRuns.isEmpty()) showMessage(resources.getString(R.string.gpx_picker_empty))
                else showGpxPicker = true
            },
            onCreateBackupClick = { backupCreateLauncher.launch(viewModel.suggestedBackupFileName()) },
            onRestoreBackupClick = { backupRestoreOpenLauncher.launch(ZIP_OPEN_MIME_TYPES) },
            onCheckUpdateClick = { viewModel.checkForUpdate() },
            onOpenUpdateDownload = { url -> AppUpdateChecker.openDownloadPage(context, url) },
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp)
        )
    }

    if (showGpxPicker) {
        GpxRunPickerDialog(
            runs = uiState.finishedRuns,
            onSelectRun = { run ->
                showGpxPicker = false
                viewModel.checkHasTrackPoints(run.id) { hasPoints ->
                    if (!hasPoints) showMessage(resources.getString(R.string.gpx_export_no_points))
                    else {
                        pendingGpxRunId = run.id
                        gpxCreateLauncher.launch(viewModel.suggestedGpxFileName(run))
                    }
                }
            },
            onDismiss = { showGpxPicker = false }
        )
    }

    backupState.pendingRestore?.let { staged ->
        RestoreBackupConfirmDialog(
            manifest = staged.manifest,
            onConfirm = {
                viewModel.confirmStagedRestore { result ->
                    val unknown = resources.getString(R.string.backup_error_unknown)
                    showMessage(
                        result.fold(
                            onSuccess = { m -> resources.getString(R.string.backup_restore_success, m.activityCount) },
                            onFailure = { err -> resources.getString(R.string.backup_restore_error, err.message ?: unknown) }
                        )
                    )
                }
            },
            onDismiss = { viewModel.dismissStagedRestore() }
        )
    }
}
