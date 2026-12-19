package com.runtrack.app.feature.tracking

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.GpsNotFixed
import androidx.compose.material.icons.rounded.GpsOff
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.runtrack.app.R
import com.runtrack.app.core.location.GpsSignalStrength
import com.runtrack.app.core.theme.RunTrackTheme
import com.runtrack.app.core.util.PaceFormatter
import com.runtrack.app.feature.map.LiveRunMap
import com.runtrack.app.service.TrackingError
import com.runtrack.app.service.TrackingSessionStatus
import com.runtrack.app.service.TrackingState
import kotlin.math.roundToInt

private val PrimaryActionHeight = 56.dp

@Composable
fun RunStatusHeader(
    status: TrackingSessionStatus,
    isAutoPaused: Boolean = false,
    modifier: Modifier = Modifier
) {
    val statusBadgeText = when {
        status == TrackingSessionStatus.RUNNING -> stringResource(id = R.string.tracking_status_running)
        status == TrackingSessionStatus.PAUSED && isAutoPaused -> stringResource(id = R.string.tracking_status_auto_paused)
        status == TrackingSessionStatus.PAUSED -> stringResource(id = R.string.tracking_status_paused)
        status == TrackingSessionStatus.FINISHED -> stringResource(id = R.string.tracking_status_finished)
        else -> stringResource(id = R.string.tracking_status_ready)
    }
    val statusBadgeColor = when (status) {
        TrackingSessionStatus.RUNNING -> RunTrackTheme.extendedColors.success
        TrackingSessionStatus.PAUSED -> MaterialTheme.colorScheme.primary
        TrackingSessionStatus.FINISHED -> RunTrackTheme.extendedColors.success
        TrackingSessionStatus.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(id = R.string.nav_run),
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(
                text = statusBadgeText,
                style = MaterialTheme.typography.labelSmall,
                color = statusBadgeColor
            )
        }
    }
}

@Composable
fun GpsSignalBanner(
    signalStrength: GpsSignalStrength,
    accuracyMeters: Float?,
    modifier: Modifier = Modifier
) {
    val (bgColor, tintColor, icon, text) = when (signalStrength) {
        GpsSignalStrength.STRONG -> Quadruple(
            RunTrackTheme.extendedColors.successSubtle,
            RunTrackTheme.extendedColors.success,
            Icons.Rounded.GpsFixed,
            stringResource(id = R.string.tracking_gps_strong, accuracyMeters?.roundToInt() ?: 0)
        )
        GpsSignalStrength.FAIR -> Quadruple(
            RunTrackTheme.extendedColors.accentSubtle,
            MaterialTheme.colorScheme.primary,
            Icons.Rounded.GpsFixed,
            stringResource(id = R.string.tracking_gps_fair, accuracyMeters?.roundToInt() ?: 0)
        )
        GpsSignalStrength.WEAK -> Quadruple(
            RunTrackTheme.extendedColors.surfaceElevated,
            MaterialTheme.colorScheme.primary,
            Icons.Rounded.GpsNotFixed,
            stringResource(id = R.string.tracking_gps_weak, accuracyMeters?.roundToInt() ?: 0)
        )
        GpsSignalStrength.UNAVAILABLE -> Quadruple(
            RunTrackTheme.extendedColors.surfaceElevated,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Rounded.GpsNotFixed,
            stringResource(id = R.string.tracking_gps_searching)
        )
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tintColor,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = tintColor
        )
    }
}

@Composable
fun PermissionOrGpsBlockerCard(
    icon: ImageVector,
    title: String,
    description: String,
    buttonLabel: String,
    onActionClick: () -> Unit,
    secondaryButtonLabel: String? = null,
    onSecondaryActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .clip(CircleShape)
                    .background(RunTrackTheme.extendedColors.accentSubtle),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onActionClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text(text = buttonLabel, style = MaterialTheme.typography.labelLarge)
            }
            if (secondaryButtonLabel != null && onSecondaryActionClick != null) {
                TextButton(onClick = onSecondaryActionClick) {
                    Text(
                        text = secondaryButtonLabel,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun NotificationDeniedBanner(
    onRequestClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.NotificationsOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(id = R.string.tracking_notif_denied_warning),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onRequestClick) {
                Text(
                    text = stringResource(id = R.string.tracking_notif_request_action),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
fun TrackingErrorBanner(
    error: TrackingError,
    modifier: Modifier = Modifier
) {
    if (error == TrackingError.NONE) return
    val messageRes = when (error) {
        TrackingError.MISSING_PERMISSION -> R.string.tracking_error_permission
        TrackingError.GPS_DISABLED -> R.string.tracking_error_gps_disabled
        TrackingError.PROVIDER_FAILURE -> R.string.tracking_error_provider
        TrackingError.FOREGROUND_START_FAILED -> R.string.tracking_error_foreground
        TrackingError.DATABASE_FAILURE -> R.string.tracking_error_database
        TrackingError.NONE -> return
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.WarningAmber,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = stringResource(id = messageRes),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error
        )
    }
}

@Composable
fun RunPrepCard(
    uiState: RunUiState,
    onSelectTargetType: (com.runtrack.app.domain.model.RunTargetType) -> Unit,
    onSelectTarget: (com.runtrack.app.domain.model.RunTarget) -> Unit,
    onAdjustTargetStep: (Int) -> Unit,
    onStartClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val signalStrength = uiState.activeSignalStrength
    val isReady = signalStrength == GpsSignalStrength.STRONG || signalStrength == GpsSignalStrength.FAIR

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        RunTargetSelectorCard(
            selectedTarget = uiState.selectedTarget,
            onSelectType = onSelectTargetType,
            onSelectTarget = onSelectTarget,
            onAdjustStep = onAdjustTargetStep
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PrepFeatureChip(
                        label = stringResource(id = R.string.tracking_interval_badge, uiState.configuredIntervalSeconds),
                        highlighted = false
                    )
                    if (uiState.audioCueEnabled) {
                        PrepFeatureChip(
                            label = stringResource(id = R.string.tracking_chip_audio_cue),
                            highlighted = true
                        )
                    }
                    if (uiState.autoPauseEnabled) {
                        PrepFeatureChip(
                            label = stringResource(id = R.string.tracking_chip_auto_pause),
                            highlighted = true
                        )
                    }
                    if (uiState.countdownEnabled) {
                        PrepFeatureChip(
                            label = stringResource(id = R.string.tracking_chip_countdown),
                            highlighted = true
                        )
                    }
                }

            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = PaceFormatter.formatDistanceKm(0.0),
                    style = MaterialTheme.typography.displayLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(id = R.string.unit_km),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            Text(
                text = stringResource(
                    id = if (isReady) R.string.tracking_gps_ready_hint else R.string.tracking_gps_wait_hint
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Button(
                onClick = onStartClick,
                enabled = isReady,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(PrimaryActionHeight),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.DirectionsRun,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(id = R.string.tracking_action_start),
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }
        }
    }
}

@Composable
private fun PrepFeatureChip(
    label: String,
    highlighted: Boolean
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(
                if (highlighted) {
                    RunTrackTheme.extendedColors.accentSubtle
                } else {
                    RunTrackTheme.extendedColors.surfaceElevated
                }
            )
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (highlighted) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}

@Composable
fun LiveTrackingDashboard(
    state: TrackingState,
    isScreenLocked: Boolean,
    onToggleLock: (Boolean) -> Unit,
    onPauseClick: () -> Unit,
    onResumeClick: () -> Unit,
    onFinishClick: () -> Unit,
    onDiscardClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isPaused = state.status == TrackingSessionStatus.PAUSED
    val latestPoint = state.latestPoint
    val displaySpeedKmh = state.currentSpeedKmh ?: state.averageSpeedKmh.takeIf { it > 0.0 }
    val speedText = if (displaySpeedKmh != null) {
        "${PaceFormatter.formatSpeedKmh(displaySpeedKmh)} ${stringResource(id = R.string.unit_kmh)}"
    } else {
        stringResource(id = R.string.dash_placeholder)
    }
    val elevationText = PaceFormatter.formatElevationMeters(state.elevationGainMeters)
    val accuracyText = state.latestAccuracyMeters?.let {
        stringResource(id = R.string.tracking_metric_accuracy_value, it.roundToInt())
    } ?: stringResource(id = R.string.dash_placeholder)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Peta realtime Google Maps terisolasi (otomatis fallback offline/tanpa API key tanpa crash)
        LiveRunMap(
            routePoints = state.activeRoutePoints,
            latestPoint = latestPoint,
            segmentIndex = state.segmentIndex
        )

        if (state.activeTarget.isActive) {
            LiveTargetProgressCard(state = state)
        }

        // Strava-style Hero Distance & Active Duration Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(
                width = 1.dp,
                color = if (isPaused) MaterialTheme.colorScheme.primary else RunTrackTheme.extendedColors.success
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(id = R.string.metric_distance).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = PaceFormatter.formatDistanceKm(state.distanceMeters),
                            style = MaterialTheme.typography.displayLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(id = R.string.unit_km),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(id = R.string.metric_active_duration).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = PaceFormatter.formatDuration(state.durationSeconds),
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // 2x2 Live Metrics Grid: Current Pace, Average Pace, Speed, Elevation
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LiveStatTile(
                label = stringResource(id = R.string.tracking_metric_current_pace),
                value = PaceFormatter.formatPace(state.currentPaceSecondsPerKm),
                modifier = Modifier.weight(1f)
            )
            LiveStatTile(
                label = stringResource(id = R.string.metric_avg_pace),
                value = PaceFormatter.formatPace(state.averagePaceSecondsPerKm),
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LiveStatTile(
                label = stringResource(id = R.string.tracking_metric_speed),
                value = speedText,
                modifier = Modifier.weight(1f)
            )
            LiveStatTile(
                label = stringResource(id = R.string.metric_elevation),
                value = elevationText,
                modifier = Modifier.weight(1f)
            )
        }

        Text(
            text = stringResource(
                id = R.string.tracking_telemetry_footer,
                state.recordedPointsCount,
                state.filteredOutPointsCount,
                accuracyText
            ),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (isPaused && state.isAutoPaused) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(RunTrackTheme.extendedColors.accentSubtle)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(
                    text = stringResource(id = R.string.tracking_auto_paused_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        if (isScreenLocked) {
            RunLockedControlsBar(onUnlock = { onToggleLock(false) })
        } else {
            LiveTrackingControls(
                isPaused = isPaused,
                onPauseClick = onPauseClick,
                onResumeClick = onResumeClick,
                onFinishClick = onFinishClick,
                onDiscardClick = onDiscardClick
            )
            OutlinedButton(
                onClick = { onToggleLock(true) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Icon(
                    imageVector = Icons.Rounded.LockOpen,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(id = R.string.run_lock_action),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun LiveTrackingControls(
    isPaused: Boolean,
    onPauseClick: () -> Unit,
    onResumeClick: () -> Unit,
    onFinishClick: () -> Unit,
    onDiscardClick: () -> Unit
) {
    if (isPaused) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onResumeClick,
                modifier = Modifier
                    .weight(1f)
                    .height(PrimaryActionHeight),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = RunTrackTheme.extendedColors.success,
                    contentColor = MaterialTheme.colorScheme.background
                )
            ) {
                Icon(imageVector = Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(id = R.string.tracking_action_resume),
                    style = MaterialTheme.typography.titleMedium
                )
            }

            Button(
                onClick = onFinishClick,
                modifier = Modifier
                    .weight(1f)
                    .height(PrimaryActionHeight),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(imageVector = Icons.Rounded.Stop, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(id = R.string.tracking_action_finish),
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }

        OutlinedButton(
            onClick = onDiscardClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
        ) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(id = R.string.tracking_action_discard),
                color = MaterialTheme.colorScheme.error
            )
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onPauseClick,
                modifier = Modifier
                    .weight(1.4f)
                    .height(PrimaryActionHeight),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(imageVector = Icons.Rounded.Pause, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(id = R.string.tracking_action_pause),
                    style = MaterialTheme.typography.titleMedium
                )
            }

            OutlinedButton(
                onClick = onFinishClick,
                modifier = Modifier
                    .weight(1f)
                    .height(PrimaryActionHeight),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Stop,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(id = R.string.tracking_action_finish),
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }
    }
}

@Composable
fun FinishedTrackingCard(
    state: TrackingState,
    onNewSessionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val caloriesText = if (state.estimatedCalories != null) {
        "${state.estimatedCalories} ${stringResource(id = R.string.unit_kcal)}"
    } else {
        stringResource(id = R.string.dash_placeholder)
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, RunTrackTheme.extendedColors.success)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = RunTrackTheme.extendedColors.success,
                modifier = Modifier.size(40.dp)
            )
            Text(
                text = stringResource(id = R.string.tracking_finished_summary_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = PaceFormatter.formatDistanceKm(state.distanceMeters),
                    style = MaterialTheme.typography.displayLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(id = R.string.unit_km),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LiveStatTile(
                    label = stringResource(id = R.string.metric_active_duration),
                    value = PaceFormatter.formatDuration(state.durationSeconds),
                    modifier = Modifier.weight(1f)
                )
                LiveStatTile(
                    label = stringResource(id = R.string.metric_avg_pace),
                    value = PaceFormatter.formatPace(state.averagePaceSecondsPerKm),
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LiveStatTile(
                    label = stringResource(id = R.string.metric_best_pace),
                    value = PaceFormatter.formatPace(state.bestPaceSecondsPerKm),
                    modifier = Modifier.weight(1f)
                )
                LiveStatTile(
                    label = stringResource(id = R.string.metric_avg_speed),
                    value = "${PaceFormatter.formatSpeedKmh(state.averageSpeedKmh)} ${stringResource(id = R.string.unit_kmh)}",
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LiveStatTile(
                    label = stringResource(id = R.string.metric_calories_est),
                    value = caloriesText,
                    modifier = Modifier.weight(1f)
                )
                LiveStatTile(
                    label = stringResource(id = R.string.metric_elevation),
                    value = PaceFormatter.formatElevationMeters(state.elevationGainMeters),
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = stringResource(id = R.string.tracking_phase5_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Button(
                onClick = onNewSessionClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text(text = stringResource(id = R.string.tracking_action_new_session))
            }
        }
    }
}

@Composable
fun RunConfirmationDialogs(
    showFinishDialog: Boolean,
    showDiscardDialog: Boolean,
    onConfirmFinish: () -> Unit,
    onDismissFinish: () -> Unit,
    onConfirmDiscard: () -> Unit,
    onDismissDiscard: () -> Unit
) {
    if (showFinishDialog) {
        TrackingConfirmDialog(
            title = stringResource(id = R.string.tracking_finish_dialog_title),
            body = stringResource(id = R.string.tracking_finish_dialog_body),
            confirmLabel = stringResource(id = R.string.tracking_action_finish),
            isDestructive = false,
            onConfirm = onConfirmFinish,
            onDismiss = onDismissFinish
        )
    }
    if (showDiscardDialog) {
        TrackingConfirmDialog(
            title = stringResource(id = R.string.tracking_discard_dialog_title),
            body = stringResource(id = R.string.tracking_discard_dialog_body),
            confirmLabel = stringResource(id = R.string.tracking_action_discard),
            isDestructive = true,
            onConfirm = onConfirmDiscard,
            onDismiss = onDismissDiscard
        )
    }
}

@Composable
private fun TrackingConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    isDestructive: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isDestructive) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    contentColor = if (isDestructive) {
                        MaterialTheme.colorScheme.onError
                    } else {
                        MaterialTheme.colorScheme.onPrimary
                    }
                )
            ) {
                Text(text = confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(id = R.string.action_cancel),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    )
}

@Composable
private fun LiveStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = RunTrackTheme.extendedColors.surfaceElevated),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)

val GpsOffIcon: ImageVector = Icons.Rounded.GpsOff
val GpsFixedIcon: ImageVector = Icons.Rounded.GpsFixed

enum class RunBlockerReason {
    APPROXIMATE_ONLY,
    PERMANENTLY_DENIED,
    MISSING_PERMISSION,
    GPS_DISABLED
}

@Composable
fun RunBlockerCard(
    reason: RunBlockerReason,
    onRequestLocation: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (reason) {
        RunBlockerReason.APPROXIMATE_ONLY -> PermissionOrGpsBlockerCard(
            icon = GpsOffIcon,
            title = stringResource(id = R.string.tracking_perm_approx_title),
            description = stringResource(id = R.string.tracking_perm_approx_desc),
            buttonLabel = stringResource(id = R.string.tracking_perm_approx_button),
            onActionClick = onRequestLocation,
            secondaryButtonLabel = stringResource(id = R.string.tracking_perm_open_settings),
            onSecondaryActionClick = onOpenAppSettings,
            modifier = modifier
        )
        RunBlockerReason.PERMANENTLY_DENIED -> PermissionOrGpsBlockerCard(
            icon = GpsOffIcon,
            title = stringResource(id = R.string.tracking_perm_denied_title),
            description = stringResource(id = R.string.tracking_perm_denied_desc),
            buttonLabel = stringResource(id = R.string.tracking_perm_open_settings),
            onActionClick = onOpenAppSettings,
            modifier = modifier
        )
        RunBlockerReason.MISSING_PERMISSION -> PermissionOrGpsBlockerCard(
            icon = GpsFixedIcon,
            title = stringResource(id = R.string.tracking_perm_title),
            description = stringResource(id = R.string.tracking_perm_desc),
            buttonLabel = stringResource(id = R.string.tracking_perm_button),
            onActionClick = onRequestLocation,
            modifier = modifier
        )
        RunBlockerReason.GPS_DISABLED -> PermissionOrGpsBlockerCard(
            icon = GpsOffIcon,
            title = stringResource(id = R.string.tracking_gps_off_title),
            description = stringResource(id = R.string.tracking_gps_off_desc),
            buttonLabel = stringResource(id = R.string.tracking_gps_open_settings),
            onActionClick = onOpenLocationSettings,
            modifier = modifier
        )
    }
}

@Composable
fun SessionRecoveryDialog(
    runName: String,
    formattedStartTime: String,
    distanceMeters: Double,
    durationSeconds: Long,
    savedPointsCount: Int,
    onResumeClick: () -> Unit,
    onFinishClick: () -> Unit,
    onDiscardClick: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { /* Wajib memilih salah satu aksi pemulihan sesuai ATURAN.md 8.3 */ },
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = stringResource(id = R.string.recovery_dialog_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(
                        id = R.string.recovery_dialog_body,
                        runName,
                        formattedStartTime,
                        PaceFormatter.formatDistanceKm(distanceMeters),
                        PaceFormatter.formatDuration(durationSeconds),
                        savedPointsCount
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onResumeClick,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RunTrackTheme.extendedColors.success,
                        contentColor = MaterialTheme.colorScheme.background
                    )
                ) {
                    Text(text = stringResource(id = R.string.recovery_action_resume))
                }
                Button(
                    onClick = onFinishClick,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text(text = stringResource(id = R.string.recovery_action_finish))
                }
                OutlinedButton(
                    onClick = onDiscardClick,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                ) {
                    Text(
                        text = stringResource(id = R.string.recovery_action_discard),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {}
    )
}
