package com.runtrack.app.feature.statistics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.runtrack.app.R
import com.runtrack.app.core.util.PaceFormatter
import com.runtrack.app.feature.history.DetailMetricTile
import com.runtrack.app.feature.history.DetailStatsGridRow

private enum class StatsChartTab {
    WEEKLY,
    MONTHLY
}

@Composable
fun StatisticsScreen(
    viewModel: StatisticsViewModel,
    onOpenHistoryClick: () -> Unit,
    onActivityClick: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val stats by viewModel.uiState.collectAsStateWithLifecycle()
    var activeChartTab by rememberSaveable { mutableStateOf(StatsChartTab.WEEKLY) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(id = R.string.stats_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = stringResource(id = R.string.stats_see_history),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenHistoryClick)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        item {
            PeriodDistanceRow(
                weeklyKm = stats.weeklyDistanceKm,
                monthlyKm = stats.monthlyDistanceKm,
                totalKm = stats.totalDistanceKm
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    StatsChartTab.WEEKLY to R.string.stats_chart_tab_weekly,
                    StatsChartTab.MONTHLY to R.string.stats_chart_tab_monthly
                ).forEach { (tab, labelRes) ->
                    val selected = activeChartTab == tab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
                            )
                            .clickable { activeChartTab = tab }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(id = labelRes),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }
            }
        }

        item {
            when (activeChartTab) {
                StatsChartTab.WEEKLY -> {
                    val weeklySummary = stringResource(
                        id = R.string.stats_period_summary_format,
                        stats.weeklyRuns,
                        PaceFormatter.formatPace(stats.weeklyAveragePaceSecondsPerKm)
                    )
                    WeeklyDistanceBarCard(
                        dailyDistances = stats.weeklyDailyDistances,
                        periodSummaryText = weeklySummary
                    )
                }
                StatsChartTab.MONTHLY -> {
                    val monthlySummary = stringResource(
                        id = R.string.stats_period_summary_format,
                        stats.monthlyRuns,
                        PaceFormatter.formatPace(stats.monthlyAveragePaceSecondsPerKm)
                    )
                    MonthlyDistanceBarCard(
                        monthlyDistances = stats.monthlyDistances,
                        periodSummaryText = monthlySummary
                    )
                }
            }
        }

        item {
            DetailStatsGridRow(
                leftLabel = stringResource(id = R.string.stats_total_runs),
                leftValue = "${stats.totalRuns}",
                rightLabel = stringResource(id = R.string.stats_avg_pace),
                rightValue = PaceFormatter.formatPace(stats.averagePaceSecondsPerKm)
            )
        }

        item {
            DetailMetricTile(
                label = stringResource(id = R.string.stats_longest_run),
                value = "${PaceFormatter.formatKmValue(stats.longestRunKm)} ${stringResource(id = R.string.unit_km)}",
                modifier = Modifier.fillMaxWidth()
            )
        }

        item { ActivityCalendar(stats) }
        item { AchievementBadges(stats) }

        item {
            Text(
                text = stringResource(id = R.string.stats_pr_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        if (stats.personalRecords.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp)
                    ) {
                        Text(
                            text = stringResource(id = R.string.stats_pr_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(stats.personalRecords, key = { it.category.name }) { record ->
                PersonalRecordRowCard(
                    record = record,
                    onClick = { onActivityClick(record.runId) }
                )
            }
        }
    }
}
