package com.runtrack.app.feature.home

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.runtrack.app.R
import com.runtrack.app.core.theme.RunTrackTheme
import com.runtrack.app.core.util.AppUpdateChecker
import com.runtrack.app.core.util.AppUpdateInfo
import com.runtrack.app.core.util.DateFormatter
import com.runtrack.app.core.util.TimeOfDayBucket

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onStartRunClick: () -> Unit,
    onSeeAllHistoryClick: () -> Unit,
    onActivityClick: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.LaunchedEffect(lifecycle, viewModel) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val manager = context.getSystemService(ConnectivityManager::class.java) ?: return@repeatOnLifecycle
            callbackFlow<Boolean> {
                val callback = object : ConnectivityManager.NetworkCallback() {
                    override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                        trySend(caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
                    }

                    override fun onLost(network: Network) { trySend(false) }
                }
                try {
                    manager.registerDefaultNetworkCallback(callback)
                } catch (_: RuntimeException) {
                    trySend(true)
                    close()
                    return@callbackFlow
                }
                awaitClose { manager.unregisterNetworkCallback(callback) }
            }.distinctUntilChanged().collect { online ->
                if (online) viewModel.checkForUpdate()
            }
        }
    }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val availableUpdate by viewModel.availableUpdate.collectAsStateWithLifecycle()
    val nowMillis = remember { System.currentTimeMillis() }
    val formattedDate = remember(nowMillis) { DateFormatter.formatFullDate(nowMillis) }
    val greetingPrefixRes = remember(nowMillis) {
        when (DateFormatter.currentTimeOfDay(nowMillis)) {
            TimeOfDayBucket.MORNING -> R.string.greeting_morning
            TimeOfDayBucket.AFTERNOON -> R.string.greeting_afternoon
            TimeOfDayBucket.EVENING -> R.string.greeting_evening
            TimeOfDayBucket.NIGHT -> R.string.greeting_night
        }
    }

    HomeContent(
        uiState = uiState,
        goalError = viewModel.goalError.collectAsStateWithLifecycle().value,
        saveGoal = viewModel::saveGoal,
        availableUpdate = availableUpdate,
        greetingPrefix = stringResource(id = greetingPrefixRes),
        formattedDate = formattedDate,
        onStartRunClick = onStartRunClick,
        onSeeAllHistoryClick = onSeeAllHistoryClick,
        onActivityClick = onActivityClick,
        onOpenUpdateUrl = { url -> AppUpdateChecker.openDownloadPage(context, url) },
        onDismissUpdate = viewModel::dismissUpdateBanner,
        modifier = modifier
    )
}

@Composable
private fun HomeContent(
    uiState: HomeUiState,
    goalError: Boolean,
    saveGoal: (Double?) -> Unit,
    availableUpdate: AppUpdateInfo?,
    greetingPrefix: String,
    formattedDate: String,
    onStartRunClick: () -> Unit,
    onSeeAllHistoryClick: () -> Unit,
    onActivityClick: (Long) -> Unit,
    onOpenUpdateUrl: (String) -> Unit,
    onDismissUpdate: () -> Unit,
    modifier: Modifier = Modifier
) {
    val displayName = uiState.userName.ifBlank { stringResource(id = R.string.default_runner_name) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$greetingPrefix, $displayName",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = formattedDate,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(RunTrackTheme.extendedColors.successSubtle)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(RunTrackTheme.extendedColors.success)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(id = R.string.badge_offline),
                        style = MaterialTheme.typography.labelSmall,
                        color = RunTrackTheme.extendedColors.success
                    )
                }
            }
        }

        if (availableUpdate != null) {
            item {
                UpdateAvailableBanner(
                    info = availableUpdate,
                    onOpenDownloadClick = { onOpenUpdateUrl(availableUpdate.downloadPageUrl) },
                    onDismissClick = onDismissUpdate
                )
            }
        }

        item {
            WeeklyHeroCard(
                weeklyDistanceKm = uiState.weeklyDistanceKm,
                weeklyRuns = uiState.weeklyRuns,
                weeklyAvgPace = uiState.weeklyAveragePaceSecondsPerKm,
                dailyDistances = uiState.weeklyDailyDistances
            )
        }

        item {
            WeeklyGoalCard(uiState.weeklyGoalKm, uiState.goalProgress, uiState.goalPercent, goalError, saveGoal)
        }

        item {
            StartRunButton(onClick = onStartRunClick)
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(id = R.string.home_recent_activities),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = stringResource(id = R.string.action_see_all),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onSeeAllHistoryClick)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        if (uiState.recentRuns.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(id = R.string.home_empty_activities_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(id = R.string.home_empty_activities_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(uiState.recentRuns, key = { it.id }) { run ->
                ActivityFeedCard(
                    run = run,
                    onClick = { onActivityClick(run.id) }
                )
            }
        }
    }
}
