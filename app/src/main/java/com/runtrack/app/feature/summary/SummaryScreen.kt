package com.runtrack.app.feature.summary

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.runtrack.app.R
import com.runtrack.app.core.theme.RunTrackTheme
import com.runtrack.app.core.util.DateFormatter
import com.runtrack.app.core.util.PaceFormatter
import com.runtrack.app.domain.model.UserSettings
import com.runtrack.app.feature.history.DeleteActivityConfirmDialog
import com.runtrack.app.feature.history.DetailHeroDistanceCard
import com.runtrack.app.feature.history.DetailMetricTile
import com.runtrack.app.feature.history.DetailStatsGridRow
import com.runtrack.app.feature.history.EditCountedTextField
import com.runtrack.app.feature.history.ShareCardEntryButton
import com.runtrack.app.feature.map.RunRouteMap
import com.runtrack.app.feature.statistics.PaceChartCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SummaryScreen(
    runId: Long,
    viewModel: SummaryViewModel,
    onSavedToHome: () -> Unit,
    onDeletedToHome: () -> Unit,
    onShareCardClick: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val runFlow = remember(runId) { viewModel.observeRun(runId) }
    val pointsFlow = remember(runId) { viewModel.observeTrackPoints(runId) }
    val splitsFlow = remember(runId) { viewModel.observePaceSplits(runId) }
    val run by runFlow.collectAsStateWithLifecycle(initialValue = null)
    val trackPoints by pointsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val paceSplits by splitsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    var nameInput by rememberSaveable(runId) { mutableStateOf("") }
    var notesInput by rememberSaveable(runId) { mutableStateOf("") }
    var initialized by rememberSaveable(runId) { mutableStateOf(false) }
    var showDeleteDialog by rememberSaveable(runId) { mutableStateOf(false) }

    androidx.activity.compose.BackHandler(enabled = initialized && !showDeleteDialog) {
        viewModel.saveAndClose(runId, nameInput, notesInput, onSavedToHome)
    }

    LaunchedEffect(run) {
        val loaded = run
        if (loaded != null && !initialized) {
            nameInput = loaded.name
            notesInput = loaded.notes.orEmpty()
            initialized = true
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(id = R.string.summary_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { innerPadding ->
        val currentRun = run
        if (currentRun == null || currentRun.status != com.runtrack.app.domain.model.RunStatus.FINISHED) {
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding).padding(24.dp),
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

        val caloriesValue = currentRun.calories?.let {
            "${PaceFormatter.formatCalories(it)} ${stringResource(id = R.string.unit_kcal)}"
        } ?: stringResource(id = R.string.dash_placeholder)
        val caloriesSubtitle = stringResource(
            id = if (currentRun.calories != null) R.string.metric_estimate_note else R.string.detail_calories_missing_hint
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(RunTrackTheme.extendedColors.successSubtle)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = stringResource(id = R.string.summary_saved_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = RunTrackTheme.extendedColors.success
                )
            }
            Text(
                text = DateFormatter.formatRunDateTime(currentRun.startTime),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            RunRouteMap(routePoints = trackPoints)

            DetailHeroDistanceCard(currentRun.distanceMeters, currentRun.durationSeconds)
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
            PaceChartCard(
                splits = paceSplits,
                averagePaceSecondsPerKm = currentRun.averagePace.takeIf { it > 0.0 },
                bestPaceSecondsPerKm = currentRun.bestPace
            )
            EditCountedTextField(
                label = stringResource(id = R.string.edit_name_label),
                value = nameInput,
                maxLength = UserSettings.MAX_ACTIVITY_NAME_LENGTH,
                placeholder = stringResource(id = R.string.edit_name_placeholder),
                helperText = stringResource(id = R.string.edit_name_helper),
                singleLine = true,
                onValueChange = { nameInput = it }
            )
            EditCountedTextField(
                label = stringResource(id = R.string.edit_notes_label),
                value = notesInput,
                maxLength = UserSettings.MAX_ACTIVITY_NOTES_LENGTH,
                placeholder = stringResource(id = R.string.edit_notes_placeholder),
                helperText = stringResource(id = R.string.edit_notes_helper),
                singleLine = false,
                onValueChange = { notesInput = it }
            )

            ShareCardEntryButton(onClick = { onShareCardClick(runId) })

            Button(
                onClick = { viewModel.saveAndClose(runId, nameInput, notesInput, onSavedToHome) },
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(imageVector = Icons.Rounded.Check, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = stringResource(id = R.string.summary_save_button), style = MaterialTheme.typography.titleMedium)
            }

            OutlinedButton(
                onClick = { showDeleteDialog = true },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
            ) {
                Icon(imageVector = Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = stringResource(id = R.string.summary_discard_button), color = MaterialTheme.colorScheme.error)
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        if (showDeleteDialog) {
            DeleteActivityConfirmDialog(
                activityName = nameInput.ifBlank { currentRun.name },
                onConfirm = {
                    showDeleteDialog = false
                    viewModel.deleteAndClose(runId, onDeletedToHome)
                },
                onDismiss = { showDeleteDialog = false }
            )
        }
    }
}
