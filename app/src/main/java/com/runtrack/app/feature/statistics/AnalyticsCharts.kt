package com.runtrack.app.feature.statistics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.runtrack.app.R
import com.runtrack.app.core.theme.RunTrackTheme
import com.runtrack.app.core.util.PaceFormatter
import com.runtrack.app.domain.model.MonthlyDistance
import com.runtrack.app.domain.model.PaceSplit
import kotlin.math.max

private val PaceCurveHeight = 128.dp
private val SplitBarHeight = 10.dp
private val MonthBarMaxHeight = 96.dp
private val MonthBarMinHeight = 8.dp
private const val MIN_BAR_FRACTION = 0.22f

/**
 * Grafik pace & split per kilometer bergaya Strava Dark Premium (murni Compose Canvas, tanpa library tambahan).
 * Digunakan di Run Summary dan Activity Detail (ATURAN.md Bagian 10.2).
 */
@Composable
fun PaceChartCard(
    splits: List<PaceSplit>,
    averagePaceSecondsPerKm: Double?,
    bestPaceSecondsPerKm: Double?,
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
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(id = R.string.pace_chart_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (splits.isNotEmpty()) {
                    Text(
                        text = stringResource(id = R.string.pace_chart_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (splits.isEmpty()) {
                Text(
                    text = stringResource(id = R.string.pace_chart_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                return@Column
            }

            val fastestPace = splits.minOf { it.paceSecondsPerKm }
            val slowestPace = splits.maxOf { it.paceSecondsPerKm }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (averagePaceSecondsPerKm != null && averagePaceSecondsPerKm > 0.0) {
                    LegendPill(
                        text = stringResource(
                            id = R.string.pace_chart_avg_legend,
                            PaceFormatter.formatPace(averagePaceSecondsPerKm)
                        ),
                        textColor = MaterialTheme.colorScheme.primary,
                        containerColor = RunTrackTheme.extendedColors.accentSubtle
                    )
                }
                val displayBest = bestPaceSecondsPerKm ?: fastestPace
                LegendPill(
                    text = stringResource(
                        id = R.string.pace_chart_best_legend,
                        PaceFormatter.formatPace(displayBest)
                    ),
                    textColor = RunTrackTheme.extendedColors.success,
                    containerColor = RunTrackTheme.extendedColors.successSubtle
                )
            }

            if (splits.size >= 2) {
                PaceTrendCanvas(
                    splits = splits,
                    fastestPace = fastestPace,
                    slowestPace = slowestPace,
                    averagePace = averagePaceSecondsPerKm
                )
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                splits.forEach { split ->
                    val isFastest = split.paceSecondsPerKm <= fastestPace + 0.5 && splits.size > 1
                    val speedFraction = computeFasterBarFraction(
                        pace = split.paceSecondsPerKm,
                        fastest = fastestPace,
                        slowest = slowestPace
                    )
                    val label = if (split.isPartial) {
                        stringResource(
                            id = R.string.pace_split_partial_label,
                            PaceFormatter.formatDistanceKm(split.distanceMeters)
                        )
                    } else {
                        stringResource(id = R.string.pace_split_km_label, split.splitNumber)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(56.dp)
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(SplitBarHeight)
                                .clip(RoundedCornerShape(50))
                                .background(RunTrackTheme.extendedColors.surfaceElevated)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(speedFraction)
                                    .height(SplitBarHeight)
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        if (isFastest) {
                                            RunTrackTheme.extendedColors.success
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        }
                                    )
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = PaceFormatter.formatPaceShort(split.paceSecondsPerKm),
                            style = MaterialTheme.typography.titleMedium,
                            color = if (isFastest) {
                                RunTrackTheme.extendedColors.success
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PaceTrendCanvas(
    splits: List<PaceSplit>,
    fastestPace: Double,
    slowestPace: Double,
    averagePace: Double?
) {
    val accentColor = MaterialTheme.colorScheme.primary
    val accentSubtle = RunTrackTheme.extendedColors.accentSubtle
    val successColor = RunTrackTheme.extendedColors.success
    val gridColor = MaterialTheme.colorScheme.outline
    val surfaceColor = MaterialTheme.colorScheme.surface

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(PaceCurveHeight)
            .clip(RoundedCornerShape(12.dp))
            .background(RunTrackTheme.extendedColors.surfaceElevated)
            .padding(horizontal = 12.dp, vertical = 14.dp)
    ) {
        val w = size.width
        val h = size.height
        val paceSpan = (slowestPace - fastestPace).coerceAtLeast(15.0)
        val minBound = fastestPace - paceSpan * 0.15
        val maxBound = slowestPace + paceSpan * 0.15
        val totalBound = (maxBound - minBound).coerceAtLeast(1.0)

        fun yForPace(pace: Double): Float {
            // Lebih cepat (angka pace lebih kecil) digambar lebih TINGGI seperti Strava
            val normalized = ((pace - minBound) / totalBound).toFloat().coerceIn(0f, 1f)
            return normalized * h
        }

        // Garis kisi horizontal halus
        for (i in 0..2) {
            val y = h * i / 2f
            drawLine(color = gridColor, start = Offset(0f, y), end = Offset(w, y), strokeWidth = 1f)
        }

        // Garis putus-putus pace rata-rata
        if (averagePace != null && averagePace.isFinite() && averagePace > 0.0) {
            val avgY = yForPace(averagePace)
            drawLine(
                color = accentColor.copy(alpha = 0.65f),
                start = Offset(0f, avgY),
                end = Offset(w, avgY),
                strokeWidth = 2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            )
        }

        val stepX = w / (splits.size - 1).coerceAtLeast(1)
        val points = splits.mapIndexed { idx, split ->
            Offset(x = idx * stepX, y = yForPace(split.paceSecondsPerKm))
        }

        val linePath = Path().apply {
            moveTo(points.first().x, points.first().y)
            for (i in 1 until points.size) {
                lineTo(points[i].x, points[i].y)
            }
        }
        val fillPath = Path().apply {
            addPath(linePath)
            lineTo(points.last().x, h)
            lineTo(points.first().x, h)
            close()
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(accentSubtle, surfaceColor.copy(alpha = 0f))
            )
        )
        drawPath(
            path = linePath,
            color = accentColor,
            style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        val fastestIdx = splits.indices.minByOrNull { splits[it].paceSecondsPerKm } ?: 0
        points.forEachIndexed { idx, pt ->
            val dotColor = if (idx == fastestIdx) successColor else accentColor
            drawCircle(color = dotColor, radius = if (idx == fastestIdx) 8f else 5f, center = pt)
        }
    }
}

@Composable
fun MonthlyDistanceBarCard(
    monthlyDistances: List<MonthlyDistance>,
    periodSummaryText: String,
    modifier: Modifier = Modifier
) {
    val maxKm = max(monthlyDistances.maxOfOrNull { it.distanceKm } ?: 1.0, 1.0)
    val monthLabelResIds = listOf(
        R.string.month_jan,
        R.string.month_feb,
        R.string.month_mar,
        R.string.month_apr,
        R.string.month_may,
        R.string.month_jun,
        R.string.month_jul,
        R.string.month_aug,
        R.string.month_sep,
        R.string.month_oct,
        R.string.month_nov,
        R.string.month_dec
    )

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(id = R.string.stats_monthly_chart_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = periodSummaryText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                monthlyDistances.forEachIndexed { idx, month ->
                    val ratio = (month.distanceKm / maxKm).toFloat().coerceIn(0f, 1f)
                    val height = if (month.distanceKm > 0.0) {
                        MonthBarMinHeight + (MonthBarMaxHeight - MonthBarMinHeight) * ratio
                    } else {
                        MonthBarMinHeight
                    }
                    val isCurrentMonth = idx == monthlyDistances.lastIndex
                    val labelRes = monthLabelResIds.getOrElse(month.monthNumber - 1) { R.string.month_jan }

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (month.distanceKm > 0.0) {
                            Text(
                                text = PaceFormatter.formatKmValue(month.distanceKm),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                        Box(
                            modifier = Modifier.height(MonthBarMaxHeight),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(24.dp)
                                    .height(height)
                                    .clip(RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                                    .background(
                                        when {
                                            month.distanceKm <= 0.0 -> MaterialTheme.colorScheme.outline
                                            isCurrentMonth -> MaterialTheme.colorScheme.primary
                                            else -> RunTrackTheme.extendedColors.success
                                        }
                                    )
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(id = labelRes),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isCurrentMonth) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendPill(
    text: String,
    textColor: androidx.compose.ui.graphics.Color,
    containerColor: androidx.compose.ui.graphics.Color
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(containerColor)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = textColor
        )
    }
}

private fun computeFasterBarFraction(
    pace: Double,
    fastest: Double,
    slowest: Double
): Float {
    val range = slowest - fastest
    if (range <= 1.0) return 0.85f
    // Pace lebih cepat (angka lebih kecil) mendapatkan bar lebih panjang
    val normalizedFast = ((slowest - pace) / range).toFloat().coerceIn(0f, 1f)
    return MIN_BAR_FRACTION + (1f - MIN_BAR_FRACTION) * normalizedFast
}
