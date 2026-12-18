package com.runtrack.app.feature.statistics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.runtrack.app.R
import com.runtrack.app.core.theme.*
import com.runtrack.app.domain.model.RunStatistics
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val indonesia = Locale.forLanguageTag("id-ID")
private val monthFormat = DateTimeFormatter.ofPattern("MMMM yyyy", indonesia)
private val dayFormat = DateTimeFormatter.ofPattern("d MMMM", indonesia)

@Composable
fun ActivityCalendar(stats: RunStatistics) {
    val first = stats.today.withDayOfMonth(1)
    val offset = first.dayOfWeek.value - 1
    val maxKm = stats.activityKm.values.maxOrNull() ?: 0.0
    Surface(shape = RoundedCornerShape(20.dp), color = RunTrackSurface) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.calendar_title, first.format(monthFormat)), style = MaterialTheme.typography.titleMedium)
            Row {
                DayOfWeek.values().forEach {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(it.getDisplayName(TextStyle.SHORT, indonesia), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            for (week in 0 until (offset + first.lengthOfMonth() + 6) / 7) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(7) { weekday ->
                        val number = week * 7 + weekday + 1 - offset
                        if (number !in 1..first.lengthOfMonth()) {
                            Spacer(Modifier.weight(1f))
                        } else {
                            val date = first.withDayOfMonth(number)
                            val km = stats.activityKm[date]
                            val ratio = if (km != null && maxKm > 0) (km / maxKm).toFloat() else 0f
                            val tint = if (km == null) RunTrackSurfaceElevated
                                else RunTrackAccent.copy(alpha = 0.25f + 0.75f * ratio)
                            val label = stringResource(R.string.calendar_day, date.format(dayFormat), String.format(indonesia, "%.2f", km ?: 0.0))
                            Box(
                                Modifier.weight(1f).background(tint, RoundedCornerShape(8.dp))
                                    .clearAndSetSemantics { contentDescription = label }.padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(number.toString(), style = MaterialTheme.typography.labelMedium,
                                    color = when {
                                        date > stats.today -> RunTrackTextSecondary
                                        ratio > 0.55f -> RunTrackBackground
                                        else -> RunTrackTextPrimary
                                    })
                            }
                        }
                    }
                }
            }
            Text(stringResource(R.string.calendar_legend), style = MaterialTheme.typography.bodySmall, color = RunTrackTextSecondary)
        }
    }
}

@Composable
fun AchievementBadges(stats: RunStatistics) {
    Surface(shape = RoundedCornerShape(20.dp), color = RunTrackSurface) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.badges_title), style = MaterialTheme.typography.titleMedium)
            BadgeRow(stringResource(R.string.badge_first), stats.hasFirst5K)
            BadgeRow(stringResource(R.string.badge_total), stats.has100Km)
        }
    }
}

@Composable
private fun BadgeRow(title: String, earned: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f))
        Text(
            stringResource(if (earned) R.string.badge_done else R.string.badge_locked),
            Modifier.background(if (earned) RunTrackSuccessSubtle else RunTrackSurfaceElevated, RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            color = if (earned) RunTrackSuccess else RunTrackTextSecondary,
            style = MaterialTheme.typography.labelMedium
        )
    }
}
