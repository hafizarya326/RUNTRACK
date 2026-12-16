package com.runtrack.app.feature.tracking

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.runtrack.app.R
import com.runtrack.app.core.theme.RunTrackTheme
import com.runtrack.app.core.util.PaceFormatter
import com.runtrack.app.domain.model.RunTarget
import com.runtrack.app.domain.model.RunTargetType
import com.runtrack.app.domain.usecase.PaceTargetStatus
import com.runtrack.app.domain.usecase.RunTargetEvaluator
import com.runtrack.app.service.AudioCueAnnouncer
import com.runtrack.app.service.TrackingState
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val COUNTDOWN_START_SECONDS = 3
private const val COUNTDOWN_TICK_MS = 1_000L
private const val UNLOCK_HOLD_DURATION_MS = 1_200L
private const val UNLOCK_POLL_MS = 30L

@Composable
fun RunTargetSelectorCard(
    selectedTarget: RunTarget,
    onSelectType: (RunTargetType) -> Unit,
    onSelectTarget: (RunTarget) -> Unit,
    onAdjustStep: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Flag,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(id = R.string.target_section_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val tabs = listOf(
                    RunTargetType.NONE to R.string.target_type_none,
                    RunTargetType.DISTANCE_KM to R.string.target_type_distance,
                    RunTargetType.DURATION_MINUTES to R.string.target_type_duration,
                    RunTargetType.PACE_SECONDS_PER_KM to R.string.target_type_pace
                )
                tabs.forEach { (type, labelRes) ->
                    val selected = selectedTarget.type == type
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary
                                else RunTrackTheme.extendedColors.surfaceElevated
                            )
                            .clickable { onSelectType(type) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(id = labelRes),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (selectedTarget.isActive) {
                TargetValueStepperRow(
                    target = selectedTarget,
                    onAdjustStep = onAdjustStep
                )
                TargetPresetRow(
                    target = selectedTarget,
                    onSelectTarget = onSelectTarget
                )
            }
        }
    }
}

@Composable
private fun TargetValueStepperRow(
    target: RunTarget,
    onAdjustStep: (Int) -> Unit
) {
    val displayValue = when (target.type) {
        RunTargetType.DISTANCE_KM -> "${formatCompactKm(target.distanceMeters)} ${stringResource(id = R.string.unit_km)}"
        RunTargetType.DURATION_MINUTES -> "${target.durationSeconds / 60L} ${stringResource(id = R.string.target_unit_min)}"
        RunTargetType.PACE_SECONDS_PER_KM -> PaceFormatter.formatPace(target.paceSecondsPerKm.toDouble())
        RunTargetType.NONE -> ""
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(RunTrackTheme.extendedColors.surfaceElevated)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(onClick = { onAdjustStep(-1) }) {
            Icon(
                imageVector = Icons.Rounded.Remove,
                contentDescription = stringResource(id = R.string.target_decrease_cd),
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
        Text(
            text = displayValue,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        IconButton(onClick = { onAdjustStep(1) }) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = stringResource(id = R.string.target_increase_cd),
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun TargetPresetRow(
    target: RunTarget,
    onSelectTarget: (RunTarget) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        when (target.type) {
            RunTargetType.DISTANCE_KM -> RunTarget.PRESET_DISTANCES_METERS.forEach { meters ->
                val selected = abs(target.distanceMeters - meters) < 1.0
                TargetPresetChip(
                    label = "${formatCompactKm(meters)} ${stringResource(id = R.string.unit_km)}",
                    selected = selected,
                    onClick = { onSelectTarget(RunTarget(RunTargetType.DISTANCE_KM, distanceMeters = meters)) },
                    modifier = Modifier.weight(1f)
                )
            }
            RunTargetType.DURATION_MINUTES -> RunTarget.PRESET_DURATIONS_SECONDS.forEach { sec ->
                val selected = target.durationSeconds == sec
                TargetPresetChip(
                    label = "${sec / 60L} ${stringResource(id = R.string.target_unit_min)}",
                    selected = selected,
                    onClick = { onSelectTarget(RunTarget(RunTargetType.DURATION_MINUTES, durationSeconds = sec)) },
                    modifier = Modifier.weight(1f)
                )
            }
            RunTargetType.PACE_SECONDS_PER_KM -> RunTarget.PRESET_PACES_SECONDS_PER_KM.forEach { paceSec ->
                val selected = target.paceSecondsPerKm == paceSec
                TargetPresetChip(
                    label = formatPaceMinutesSeconds(paceSec),
                    selected = selected,
                    onClick = { onSelectTarget(RunTarget.pace(paceSec)) },
                    modifier = Modifier.weight(1f)
                )
            }
            RunTargetType.NONE -> Unit
        }
    }
}

@Composable
private fun TargetPresetChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (selected) RunTrackTheme.extendedColors.accentSubtle
                else RunTrackTheme.extendedColors.surfaceElevated
            )
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun LiveTargetProgressCard(
    state: TrackingState,
    modifier: Modifier = Modifier
) {
    val referencePace = state.currentPaceSecondsPerKm ?: state.averagePaceSecondsPerKm
    val progress = RunTargetEvaluator.evaluate(
        target = state.activeTarget,
        distanceMeters = state.distanceMeters,
        durationSeconds = state.durationSeconds,
        referencePaceSecondsPerKm = referencePace
    ) ?: return

    val isPositive = progress.isReached ||
        progress.paceStatus == PaceTargetStatus.AHEAD ||
        progress.paceStatus == PaceTargetStatus.ON_TARGET
    val highlightColor = if (isPositive) {
        RunTrackTheme.extendedColors.success
    } else {
        MaterialTheme.colorScheme.primary
    }

    val headerLabel = when (progress.target.type) {
        RunTargetType.DISTANCE_KM -> stringResource(
            id = R.string.target_banner_distance,
            formatCompactKm(progress.target.distanceMeters)
        )
        RunTargetType.DURATION_MINUTES -> stringResource(
            id = R.string.target_banner_duration,
            PaceFormatter.formatDuration(progress.target.durationSeconds)
        )
        RunTargetType.PACE_SECONDS_PER_KM -> stringResource(
            id = R.string.target_banner_pace,
            PaceFormatter.formatPace(progress.target.paceSecondsPerKm.toDouble())
        )
        RunTargetType.NONE -> ""
    }

    val detailText = when (progress.target.type) {
        RunTargetType.DISTANCE_KM -> if (progress.isReached) {
            stringResource(id = R.string.target_reached_badge)
        } else {
            stringResource(
                id = R.string.target_remaining_distance,
                PaceFormatter.formatDistanceKm(progress.remainingDistanceMeters ?: 0.0)
            )
        }
        RunTargetType.DURATION_MINUTES -> if (progress.isReached) {
            stringResource(id = R.string.target_reached_badge)
        } else {
            stringResource(
                id = R.string.target_remaining_duration,
                PaceFormatter.formatDuration(progress.remainingDurationSeconds ?: 0L)
            )
        }
        RunTargetType.PACE_SECONDS_PER_KM -> {
            val delta = progress.paceDeltaSecondsPerKm
            when (progress.paceStatus) {
                PaceTargetStatus.WAITING -> stringResource(id = R.string.target_pace_waiting)
                PaceTargetStatus.ON_TARGET -> stringResource(id = R.string.target_pace_on_target)
                PaceTargetStatus.AHEAD -> stringResource(
                    id = R.string.target_pace_ahead,
                    formatShortDelta(abs(delta ?: 0))
                )
                PaceTargetStatus.BEHIND -> stringResource(
                    id = R.string.target_pace_behind,
                    formatShortDelta(abs(delta ?: 0))
                )
            }
        }
        RunTargetType.NONE -> ""
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, if (isPositive) highlightColor else MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = headerLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (progress.isReached && progress.target.type != RunTargetType.PACE_SECONDS_PER_KM) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = highlightColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = detailText,
                        style = MaterialTheme.typography.labelMedium,
                        color = highlightColor
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(RunTrackTheme.extendedColors.surfaceElevated)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.progressFraction.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .background(highlightColor)
                )
            }
        }
    }
}

@Composable
fun RunCountdownCard(
    audioCueEnabled: Boolean,
    onCountdownComplete: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var remainingSeconds by remember { mutableIntStateOf(COUNTDOWN_START_SECONDS) }
    val announcer = remember(audioCueEnabled) {
        if (audioCueEnabled) AudioCueAnnouncer(context).apply { ensureInitialized() } else null
    }

    DisposableEffect(announcer) {
        onDispose { announcer?.shutdown() }
    }

    LaunchedEffect(Unit) {
        val spokenNumbers = mapOf(3 to "Tiga", 2 to "Dua", 1 to "Satu")
        for (tick in COUNTDOWN_START_SECONDS downTo 1) {
            remainingSeconds = tick
            announcer?.speak(spokenNumbers[tick].orEmpty())
            delay(COUNTDOWN_TICK_MS)
        }
        announcer?.shutdown()
        onCountdownComplete()
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(id = R.string.countdown_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Box(
                modifier = Modifier
                    .size(120.dp)
                    .clip(CircleShape)
                    .background(RunTrackTheme.extendedColors.accentSubtle),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = remainingSeconds.toString(),
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = 64.sp),
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = stringResource(id = R.string.countdown_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Text(
                    text = stringResource(id = R.string.countdown_cancel),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
fun RunLockedControlsBar(
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var holdProgress by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            val holdJob = scope.launch {
                                val steps = (UNLOCK_HOLD_DURATION_MS / UNLOCK_POLL_MS).toInt().coerceAtLeast(1)
                                for (step in 1..steps) {
                                    delay(UNLOCK_POLL_MS)
                                    holdProgress = step.toFloat() / steps.toFloat()
                                }
                                holdProgress = 0f
                                onUnlock()
                            }
                            tryAwaitRelease()
                            holdJob.cancel()
                            holdProgress = 0f
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            if (holdProgress > 0f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxWidth(holdProgress.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(RunTrackTheme.extendedColors.accentSubtle)
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(id = R.string.run_lock_hold_hint),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
        Text(
            text = stringResource(id = R.string.run_lock_active_badge),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

private fun formatCompactKm(distanceMeters: Double): String {
    val km = distanceMeters / 1_000.0
    return if (abs(km - km.toInt().toDouble()) < 0.01) {
        km.toInt().toString()
    } else {
        String.format(Locale.US, "%.1f", km)
    }
}

private fun formatPaceMinutesSeconds(paceSeconds: Int): String {
    val minutes = paceSeconds / 60
    val seconds = paceSeconds % 60
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}

private fun formatShortDelta(seconds: Int): String {
    return if (seconds < 60) {
        "$seconds dtk"
    } else {
        val m = seconds / 60
        val s = seconds % 60
        if (s == 0) "$m mnt" else "$m mnt $s dtk"
    }
}
