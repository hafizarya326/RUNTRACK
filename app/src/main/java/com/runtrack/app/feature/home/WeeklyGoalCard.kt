package com.runtrack.app.feature.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.runtrack.app.R
import com.runtrack.app.core.theme.*
import java.text.NumberFormat
import java.util.Locale
import com.runtrack.app.domain.usecase.WeeklyGoal

@Composable
fun WeeklyGoalCard(goal: Double?, progress: Float, error: Boolean, save: (Double?) -> Unit) {
    var editing by rememberSaveable { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(20.dp), color = RunTrackSurface) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.goal_title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { editing = true }) {
                    Text(stringResource(if (goal == null) R.string.goal_set else R.string.goal_edit))
                }
            }
            if (goal != null) {
                val color = if (progress >= 1f) RunTrackSuccess else RunTrackAccent
                LinearProgressIndicator(
                    progress = { progress }, modifier = Modifier.fillMaxWidth(),
                    color = color, trackColor = RunTrackOutline
                )
                Text(
                    stringResource(
                        if (progress >= 1f) R.string.goal_reached else R.string.goal_progress,
                        NumberFormat.getNumberInstance(Locale.forLanguageTag("id-ID")).format(goal), (progress * 100).toInt()
                    ),
                    Modifier.padding(vertical = 8.dp), color = color
                )
            }
            if (error) Text(stringResource(R.string.goal_error), color = RunTrackError)
        }
    }
    if (editing) {
        var input by rememberSaveable { mutableStateOf(goal?.toString()?.replace('.', ',').orEmpty()) }
        val km = WeeklyGoal.parse(input)
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text(stringResource(R.string.goal_title)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = input, onValueChange = { input = it }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        label = { Text(stringResource(R.string.goal_label)) },
                        supportingText = { Text(stringResource(R.string.goal_hint)) },
                        isError = input.isNotBlank() && km == null
                    )
                    if (goal != null) TextButton(onClick = { save(null); editing = false }) {
                        Text(stringResource(R.string.goal_remove), color = RunTrackError)
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = km != null, onClick = { save(km); editing = false }) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { editing = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}
