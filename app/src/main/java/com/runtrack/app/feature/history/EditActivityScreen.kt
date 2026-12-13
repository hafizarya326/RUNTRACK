package com.runtrack.app.feature.history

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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.runtrack.app.R
import com.runtrack.app.domain.model.RunStatus
import com.runtrack.app.domain.model.UserSettings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditActivityScreen(
    runId: Long,
    viewModel: HistoryViewModel,
    onBackClick: () -> Unit,
    onDeleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val runFlow = remember(runId) { viewModel.observeRun(runId) }
    val run by runFlow.collectAsStateWithLifecycle(initialValue = null)

    var nameInput by rememberSaveable(runId) { mutableStateOf("") }
    var notesInput by rememberSaveable(runId) { mutableStateOf("") }
    var initialized by rememberSaveable(runId) { mutableStateOf(false) }
    var showDeleteDialog by rememberSaveable(runId) { mutableStateOf(false) }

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
                        text = stringResource(id = R.string.edit_title),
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
                        TextButton(
                            onClick = {
                                viewModel.saveRunDetails(
                                    runId = runId,
                                    name = nameInput,
                                    notes = notesInput,
                                    onSaved = onBackClick
                                )
                            }
                        ) {
                            Text(
                                text = stringResource(id = R.string.action_save),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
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

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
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

            EditLockedSummaryCard(run = currentRun)

            if (currentRun.status == RunStatus.FINISHED) {
                OutlinedButton(
                    onClick = { showDeleteDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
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
                        text = stringResource(id = R.string.edit_delete_button),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        if (showDeleteDialog) {
            DeleteActivityConfirmDialog(
                activityName = currentRun.name,
                onConfirm = {
                    showDeleteDialog = false
                    viewModel.deleteRun(runId = runId, onDeleted = onDeleted)
                },
                onDismiss = { showDeleteDialog = false }
            )
        }
    }
}
