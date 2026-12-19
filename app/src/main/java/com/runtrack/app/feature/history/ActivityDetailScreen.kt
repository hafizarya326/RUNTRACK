package com.runtrack.app.feature.history

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Edit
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.runtrack.app.R
import com.runtrack.app.core.util.PaceFormatter
import com.runtrack.app.feature.map.RunRouteMap
import com.runtrack.app.feature.statistics.PaceChartCard
import kotlinx.coroutines.launch

private const val GPX_MIME_TYPE = "application/gpx+xml"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityDetailScreen(
    runId: Long,
    viewModel: HistoryViewModel,
    onBackClick: () -> Unit,
    onEditClick: (Long) -> Unit,
    onShareCardClick: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val runFlow = remember(runId) { viewModel.observeRun(runId) }
    val pointsFlow = remember(runId) { viewModel.observeTrackPoints(runId) }
    val splitsFlow = remember(runId) { viewModel.observePaceSplits(runId) }
    val run by runFlow.collectAsStateWithLifecycle(initialValue = null)
    val trackPoints by pointsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val paceSplits by splitsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val isExportingGpx by viewModel.isExportingGpx.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val noPointsMessage = stringResource(id = R.string.gpx_export_no_points)
    val unknownErrorMessage = stringResource(id = R.string.backup_error_unknown)

    val gpxExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(GPX_MIME_TYPE)
    ) { outputUri ->
        if (outputUri != null) {
            viewModel.exportRunToGpx(
                context = context,
                outputUri = outputUri,
                runId = runId
            ) { result ->
                val message = result.fold(
                    onSuccess = { fileName -> resources.getString(R.string.gpx_export_success, fileName) },
                    onFailure = { err ->
                        resources.getString(R.string.gpx_export_error, err.message ?: unknownErrorMessage)
                    }
                )
                scope.launch { snackbarHostState.showSnackbar(message) }
            }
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
                        text = stringResource(id = R.string.detail_title),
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
                actions = {
                    if (run != null) {
                        IconButton(onClick = { onEditClick(runId) }) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = stringResource(id = R.string.cd_edit),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        val currentRun = run
        if (currentRun == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(id = R.string.detail_not_found),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return@Scaffold
        }

        val caloriesValue = if (currentRun.calories != null) {
            "${PaceFormatter.formatCalories(currentRun.calories)} ${stringResource(id = R.string.unit_kcal)}"
        } else {
            stringResource(id = R.string.dash_placeholder)
        }
        val caloriesSubtitle = if (currentRun.calories != null) {
            stringResource(id = R.string.metric_estimate_note)
        } else {
            stringResource(id = R.string.detail_calories_missing_hint)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            DetailHeaderBlock(
                runName = currentRun.name,
                startTimeMillis = currentRun.startTime
            )

            RunRouteMap(routePoints = trackPoints)

            DetailHeroDistanceCard(
                distanceMeters = currentRun.distanceMeters,
                durationSeconds = currentRun.durationSeconds
            )

            DetailStatsGridRow(
                leftLabel = stringResource(id = R.string.metric_avg_pace),
                leftValue = PaceFormatter.formatPace(currentRun.averagePace),
                rightLabel = stringResource(id = R.string.metric_best_pace),
                rightValue = PaceFormatter.formatPace(currentRun.bestPace)
            )

            DetailStatsGridRow(
                leftLabel = stringResource(id = R.string.metric_avg_speed),
                leftValue = "${PaceFormatter.formatSpeedKmh(currentRun.averageSpeed)} ${stringResource(id = R.string.unit_kmh)}",
                rightLabel = stringResource(id = R.string.metric_elevation),
                rightValue = PaceFormatter.formatElevationMeters(currentRun.elevationGainMeters)
            )

            DetailMetricTile(
                label = stringResource(id = R.string.metric_calories_est),
                value = caloriesValue,
                subtitle = caloriesSubtitle,
                modifier = Modifier.fillMaxWidth()
            )

            DetailInfoSectionCard(
                title = stringResource(id = R.string.detail_notes_title),
                body = currentRun.notes?.takeIf { it.isNotBlank() }
                    ?: stringResource(id = R.string.detail_notes_empty)
            )

            PaceChartCard(
                splits = paceSplits,
                averagePaceSecondsPerKm = currentRun.averagePace.takeIf { it > 0.0 },
                bestPaceSecondsPerKm = currentRun.bestPace
            )

            ShareCardEntryButton(onClick = { onShareCardClick(runId) })

            DetailExportGpxButton(
                isExporting = isExportingGpx,
                onClick = {
                    if (trackPoints.isEmpty()) {
                        scope.launch { snackbarHostState.showSnackbar(noPointsMessage) }
                    } else {
                        gpxExportLauncher.launch(viewModel.suggestedGpxFileName(currentRun))
                    }
                }
            )

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
