package com.runtrack.app.data.repository

import com.runtrack.app.domain.model.PrCategory
import com.runtrack.app.domain.model.RunSession
import com.runtrack.app.domain.model.RunStatus
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RunRepositoryImplTest {

    private val fixedZone = ZoneId.of("Asia/Jakarta")
    private val fixedNow = 1797134400000L // Minggu 2026-12-13T11:00:00+07:00

    private fun finishedRun(
        id: Long,
        startTime: Long,
        distanceMeters: Double,
        durationSeconds: Long
    ): RunSession {
        val km = distanceMeters / 1000.0
        return RunSession(
            id = id,
            startTime = startTime,
            endTime = startTime + durationSeconds * 1000L,
            distanceMeters = distanceMeters,
            durationSeconds = durationSeconds,
            averagePace = if (km > 0.0) durationSeconds / km else 0.0,
            averageSpeed = if (durationSeconds > 0L) km / (durationSeconds / 3600.0) else 0.0,
            calories = null,
            status = RunStatus.FINISHED,
            name = "Lari Pagi",
            notes = null
        )
    }

    @Test
    fun computeStatistics_emptyRunsReturnsZeroedStatsSafely() {
        val stats = RunRepositoryImpl.computeStatistics(emptyList(), fixedNow, fixedZone)
        assertEquals(0.0, stats.weeklyDistanceKm, 0.0)
        assertEquals(0.0, stats.monthlyDistanceKm, 0.0)
        assertEquals(0.0, stats.totalDistanceKm, 0.0)
        assertEquals(0, stats.totalRuns)
        assertEquals(0.0, stats.averagePaceSecondsPerKm, 0.0)
        assertTrue(stats.personalRecords.isEmpty())
    }

    @Test
    fun computeStatistics_aggregatesWeeklyMonthlyTotalAndPersonalRecordsAccurately() {
        val dayMs = 86_400_000L
        val runs = listOf(
            finishedRun(1L, fixedNow - 2 * 3_600_000L, 5_000.0, 1_500L), // Minggu ini (5 km, 5:00/km)
            finishedRun(2L, fixedNow - 2 * dayMs, 10_000.0, 3_300L),     // Minggu ini (10 km, 5:30/km)
            finishedRun(3L, fixedNow - 10 * dayMs, 6_000.0, 2_100L)      // Bulan ini, minggu lalu (6 km)
        )

        val stats = RunRepositoryImpl.computeStatistics(runs, fixedNow, fixedZone)

        assertEquals(15.0, stats.weeklyDistanceKm, 1e-6)
        assertEquals(2, stats.weeklyRuns)
        assertEquals(21.0, stats.monthlyDistanceKm, 1e-6)
        assertEquals(3, stats.monthlyRuns)
        assertEquals(21.0, stats.totalDistanceKm, 1e-6)
        assertEquals(3, stats.totalRuns)
        assertEquals(10.0, stats.longestRunKm, 1e-6)
        assertEquals(6, stats.monthlyDistances.size)
        assertEquals(12, stats.monthlyDistances.last().monthNumber)
        assertEquals(21.0, stats.monthlyDistances.last().distanceKm, 1e-6)
        assertEquals(3, stats.monthlyDistances.last().runCount)
        assertEquals((1_500L + 3_300L + 2_100L) / 21.0, stats.monthlyAveragePaceSecondsPerKm, 1e-6)
        assertEquals(4, stats.personalRecords.size)
        assertTrue(stats.personalRecords.any { it.category == PrCategory.LONGEST_RUN && it.valueText == "10.00 km" })
    }
}
