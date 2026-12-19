package com.runtrack.app.feature.tracking

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.runtrack.app.core.location.LocationUtils
import com.runtrack.app.service.TrackingError
import com.runtrack.app.service.TrackingSessionStatus

@Composable
fun RunScreen(
    viewModel: RunViewModel,
    onOpenSummary: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val view = LocalView.current

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val tracking = uiState.tracking

    var hasFinePermission by remember { mutableStateOf(LocationUtils.hasFineLocationPermission(context)) }
    var hasApproxOnly by remember { mutableStateOf(LocationUtils.hasApproximateOnlyPermission(context)) }
    var isGpsEnabled by remember { mutableStateOf(LocationUtils.isLocationEnabled(context)) }
    var hasNotificationPermission by remember { mutableStateOf(LocationUtils.hasNotificationPermission(context)) }
    var hasRequestedLocationOnce by rememberSaveable { mutableStateOf(false) }
    var hasRequestedNotificationOnce by rememberSaveable { mutableStateOf(false) }
    var showFinishDialog by rememberSaveable { mutableStateOf(false) }
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }
    var isCountingDown by rememberSaveable { mutableStateOf(false) }
    var isScreenLocked by rememberSaveable { mutableStateOf(false) }

    fun readyToStart(): Boolean {
        val accuracy = viewModel.uiState.value.previewSample?.accuracy ?: return false
        return accuracy > 0f && accuracy <= LocationUtils.READY_ACCURACY_METERS &&
            LocationUtils.hasFineLocationPermission(context) && LocationUtils.isLocationEnabled(context)
    }

    fun refreshDeviceState() {
        hasFinePermission = LocationUtils.hasFineLocationPermission(context)
        hasApproxOnly = LocationUtils.hasApproximateOnlyPermission(context)
        isGpsEnabled = LocationUtils.isLocationEnabled(context)
        hasNotificationPermission = LocationUtils.hasNotificationPermission(context)
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        hasRequestedNotificationOnce = true
        refreshDeviceState()
    }

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasRequestedLocationOnce = true
        refreshDeviceState()
        if (LocationUtils.hasFineLocationPermission(context) &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !LocationUtils.hasNotificationPermission(context) &&
            !hasRequestedNotificationOnce
        ) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val requestLocationPermissions = {
        locationLauncher.launch(
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        )
    }

    var resumed by remember { mutableStateOf(false) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshDeviceState()
                resumed = true
            } else if (event == Lifecycle.Event.ON_PAUSE) {
                resumed = false
                viewModel.stopGpsWarmupPreview()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.stopGpsWarmupPreview()
        }
    }

    // keepScreenOn hanya aktif saat layar Run tampil selama lari (ATURAN.md Bagian 10.1)
    DisposableEffect(view, tracking.isActiveSession) {
        view.keepScreenOn = tracking.isActiveSession
        onDispose { view.keepScreenOn = false }
    }

    LaunchedEffect(resumed, hasFinePermission, isGpsEnabled, tracking.status) {
        if (resumed && hasFinePermission && isGpsEnabled && tracking.status == TrackingSessionStatus.IDLE) {
            viewModel.startGpsWarmupPreview()
        } else {
            viewModel.stopGpsWarmupPreview()
        }
    }

    LaunchedEffect(tracking.status, tracking.finishedRunId) {
        if (!tracking.isActiveSession) {
            isScreenLocked = false
        } else {
            isCountingDown = false
        }
        val finishedId = tracking.finishedRunId
        if (tracking.status == TrackingSessionStatus.FINISHED && tracking.error == TrackingError.NONE && finishedId != null) {
            onOpenSummary(finishedId)
        }
    }

    val isPermanentlyDenied = hasRequestedLocationOnce &&
        !hasFinePermission &&
        !hasApproxOnly &&
        activity != null &&
        !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.ACCESS_FINE_LOCATION)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        RunStatusHeader(status = tracking.status, isAutoPaused = tracking.isAutoPaused)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            hasFinePermission &&
            !hasNotificationPermission
        ) {
            NotificationDeniedBanner(
                onRequestClick = { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
            )
        }

        TrackingErrorBanner(error = tracking.error)

        val blockerReason = when {
            hasApproxOnly -> RunBlockerReason.APPROXIMATE_ONLY
            isPermanentlyDenied -> RunBlockerReason.PERMANENTLY_DENIED
            !hasFinePermission -> RunBlockerReason.MISSING_PERMISSION
            !isGpsEnabled -> RunBlockerReason.GPS_DISABLED
            else -> null
        }

        when {
            tracking.status == TrackingSessionStatus.FINISHED -> {
                FinishedTrackingCard(
                    state = tracking,
                    onNewSessionClick = { viewModel.clearFinishedSession() }
                )
            }
            tracking.isActiveSession -> {
                GpsSignalBanner(uiState.activeSignalStrength, uiState.activeAccuracyMeters)
                LiveTrackingDashboard(
                    state = tracking,
                    isScreenLocked = isScreenLocked,
                    onToggleLock = { isScreenLocked = it },
                    onPauseClick = { viewModel.pauseRun(context) },
                    onResumeClick = {
                        refreshDeviceState()
                        viewModel.resumeRun(context)
                    },
                    onFinishClick = { showFinishDialog = true },
                    onDiscardClick = { showDiscardDialog = true }
                )
            }
            blockerReason != null -> RunBlockerCard(
                reason = blockerReason,
                onRequestLocation = requestLocationPermissions,
                onOpenAppSettings = { LocationUtils.openAppSettings(context) },
                onOpenLocationSettings = { LocationUtils.openLocationSettings(context) }
            )
            isCountingDown -> RunCountdownCard(
                audioCueEnabled = uiState.audioCueEnabled,
                onCountdownComplete = {
                    isCountingDown = false
                    refreshDeviceState()
                    if (readyToStart()) {
                        viewModel.startRun(context)
                    }
                },
                onCancel = { isCountingDown = false }
            )
            else -> {
                GpsSignalBanner(uiState.activeSignalStrength, uiState.activeAccuracyMeters)
                RunPrepCard(
                    uiState = uiState,
                    onSelectTargetType = viewModel::selectTargetType,
                    onSelectTarget = viewModel::updateSelectedTarget,
                    onAdjustTargetStep = viewModel::adjustSelectedTarget,
                    onStartClick = {
                        refreshDeviceState()
                        if (readyToStart()) {
                            if (uiState.countdownEnabled) isCountingDown = true else viewModel.startRun(context)
                        }
                    }
                )
            }
        }
    }

    RunConfirmationDialogs(
        showFinishDialog = showFinishDialog,
        showDiscardDialog = showDiscardDialog,
        onConfirmFinish = {
            showFinishDialog = false
            viewModel.finishRun(context)
        },
        onDismissFinish = { showFinishDialog = false },
        onConfirmDiscard = {
            showDiscardDialog = false
            viewModel.discardRun(context)
        },
        onDismissDiscard = { showDiscardDialog = false }
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
