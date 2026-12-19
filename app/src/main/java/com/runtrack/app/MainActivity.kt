package com.runtrack.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.rememberNavController
import com.runtrack.app.core.navigation.AppNavigation
import com.runtrack.app.core.navigation.Screen
import com.runtrack.app.core.theme.RunTrackTheme
import com.runtrack.app.core.util.DateFormatter
import com.runtrack.app.feature.history.ActivityDetailScreen
import com.runtrack.app.feature.history.EditActivityScreen
import com.runtrack.app.feature.history.HistoryScreen
import com.runtrack.app.feature.history.HistoryViewModel
import com.runtrack.app.feature.home.HomeScreen
import com.runtrack.app.feature.home.HomeViewModel
import com.runtrack.app.feature.map.ExploreViewModel
import com.runtrack.app.feature.map.RunMapScreen
import com.runtrack.app.feature.profile.ProfileScreen
import com.runtrack.app.feature.profile.ProfileViewModel
import com.runtrack.app.feature.profile.SettingsScreen
import com.runtrack.app.feature.share.ShareCardScreen
import com.runtrack.app.feature.share.ShareCardViewModel
import com.runtrack.app.feature.statistics.StatisticsScreen
import com.runtrack.app.feature.statistics.StatisticsViewModel
import com.runtrack.app.feature.summary.SummaryScreen
import com.runtrack.app.feature.summary.SummaryViewModel
import com.runtrack.app.feature.tracking.RunScreen
import com.runtrack.app.feature.tracking.RunViewModel
import com.runtrack.app.feature.tracking.SessionRecoveryDialog

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        val appContainer = (application as RunTrackApplication).container
        val runRepository = appContainer.runRepository

        setContent {
            RunTrackTheme {
                val navController = rememberNavController()
                val homeViewModel: HomeViewModel = viewModel(
                    factory = HomeViewModel.factory(
                        runRepository = runRepository,
                        updateChecker = appContainer.appUpdateChecker
                    )
                )
                val historyViewModel: HistoryViewModel = viewModel(
                    factory = HistoryViewModel.factory(
                        runRepository = runRepository,
                        gpxExporter = appContainer.gpxExporter
                    )
                )
                val statisticsViewModel: StatisticsViewModel = viewModel(
                    factory = StatisticsViewModel.factory(runRepository)
                )
                val profileViewModel: ProfileViewModel = viewModel(
                    factory = ProfileViewModel.factory(
                        runRepository = runRepository,
                        gpxExporter = appContainer.gpxExporter,
                        backupManager = appContainer.backupManager,
                        updateChecker = appContainer.appUpdateChecker
                    )
                )
                val runViewModel: RunViewModel = viewModel(
                    factory = RunViewModel.factory(
                        trackingStateHolder = appContainer.trackingStateHolder,
                        locationClient = appContainer.locationClient,
                        runRepository = runRepository,
                        saveRun = appContainer.saveRun
                    )
                )
                val summaryViewModel: SummaryViewModel = viewModel(
                    factory = SummaryViewModel.factory(
                        runRepository = runRepository,
                        saveRun = appContainer.saveRun,
                        trackingStateHolder = appContainer.trackingStateHolder
                    )
                )
                val exploreViewModel: ExploreViewModel = viewModel(
                    factory = ExploreViewModel.factory(runRepository)
                )
                val shareCardViewModel: ShareCardViewModel = viewModel(
                    factory = ShareCardViewModel.factory(
                        runRepository = runRepository,
                        renderer = appContainer.shareCardRenderer
                    )
                )

                val recoverable by runViewModel.recoverableRun.collectAsStateWithLifecycle()

                AppNavigation(
                    navController = navController,
                    homeContent = { onStartRun, onOpenHistory, onOpenActivity ->
                        HomeScreen(
                            viewModel = homeViewModel,
                            onStartRunClick = onStartRun,
                            onSeeAllHistoryClick = onOpenHistory,
                            onActivityClick = onOpenActivity
                        )
                    },
                    exploreContent = { onOpenActivity ->
                        RunMapScreen(
                            viewModel = exploreViewModel,
                            onActivityClick = onOpenActivity
                        )
                    },
                    runContent = { onOpenSummary ->
                        RunScreen(
                            viewModel = runViewModel,
                            onOpenSummary = onOpenSummary
                        )
                    },
                    statsContent = { onOpenHistory, onOpenActivity ->
                        StatisticsScreen(
                            viewModel = statisticsViewModel,
                            onOpenHistoryClick = onOpenHistory,
                            onActivityClick = onOpenActivity
                        )
                    },
                    profileContent = { onOpenSettings ->
                        ProfileScreen(
                            viewModel = profileViewModel,
                            onOpenSettingsClick = onOpenSettings
                        )
                    },
                    historyContent = { onBack, onOpenActivity ->
                        HistoryScreen(
                            viewModel = historyViewModel,
                            onBackClick = onBack,
                            onActivityClick = onOpenActivity
                        )
                    },
                    activityDetailContent = { runId, onBack, onEdit, onShareCard ->
                        ActivityDetailScreen(
                            runId = runId,
                            viewModel = historyViewModel,
                            onBackClick = onBack,
                            onEditClick = onEdit,
                            onShareCardClick = onShareCard
                        )
                    },
                    editActivityContent = { runId, onBack, onDeleted ->
                        EditActivityScreen(
                            runId = runId,
                            viewModel = historyViewModel,
                            onBackClick = onBack,
                            onDeleted = onDeleted
                        )
                    },
                    summaryContent = { runId, onDoneToHome, onShareCard ->
                        SummaryScreen(
                            runId = runId,
                            viewModel = summaryViewModel,
                            onSavedToHome = onDoneToHome,
                            onDeletedToHome = onDoneToHome,
                            onShareCardClick = onShareCard
                        )
                    },
                    shareCardContent = { runId, onBack ->
                        ShareCardScreen(
                            runId = runId,
                            viewModel = shareCardViewModel,
                            onBackClick = onBack
                        )
                    },
                    settingsContent = { onBack ->
                        SettingsScreen(
                            viewModel = profileViewModel,
                            onBackClick = onBack
                        )
                    }
                )

                val pendingRecovery = recoverable
                if (pendingRecovery != null) {
                    SessionRecoveryDialog(
                        runName = pendingRecovery.run.name,
                        formattedStartTime = DateFormatter.formatRunDateTime(pendingRecovery.run.startTime),
                        distanceMeters = pendingRecovery.run.distanceMeters,
                        durationSeconds = pendingRecovery.run.durationSeconds,
                        savedPointsCount = pendingRecovery.savedPointsCount,
                        onResumeClick = {
                            runViewModel.resumeRecoveredRun(this@MainActivity, pendingRecovery.run.id)
                            navController.navigate(Screen.Run.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onFinishClick = {
                            runViewModel.finalizeRecoveredRun(pendingRecovery.run.id, onFailure = {
                                android.widget.Toast.makeText(
                                    this@MainActivity, R.string.tracking_error_database, android.widget.Toast.LENGTH_LONG
                                ).show()
                            }) { finishedId ->
                                navController.navigate(Screen.summaryRoute(finishedId)) {
                                    launchSingleTop = true
                                }
                            }
                        },
                        onDiscardClick = {
                            runViewModel.discardRecoveredRun(pendingRecovery.run.id)
                        }
                    )
                }
            }
        }
    }
}
