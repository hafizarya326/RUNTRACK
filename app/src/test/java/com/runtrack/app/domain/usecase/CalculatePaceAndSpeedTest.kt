package com.runtrack.app.domain.usecase

import com.runtrack.app.domain.model.TrackPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CalculatePaceAndSpeedTest {

    private val calculatePace = CalculatePace()
    private val calculateSpeed = CalculateSpeed()

    private fun syntheticTrack(
        pointCount: Int,
        metersPerStep: Double,
        stepMillis: Long,
        startLat: Double = -6.2,
        startTs: Long = 0L,
        segmentIndex: Int = 0
    ): List<TrackPoint> {
        // 1 derajat lintang ≈ 111.194,93 m
        val degPerMeter = 1.0 / 111_194.93
        return (0 until pointCount).map { i ->
            TrackPoint(
                latitude = startLat + i * metersPerStep * degPerMeter,
                longitude = 106.8,
                altitude = 0.0,
                hasAltitude = false,
                timestamp = startTs + i * stepMillis,
                accuracy = 6f,
                speed = (metersPerStep / (stepMillis / 1000.0)).toFloat(),
                segmentIndex = segmentIndex
            )
        }
    }

    @Test
    fun averagePaceAndSpeed_computesExactValuesAndHandlesEdgeCases() {
        // 5 km dalam 25 menit (1500 detik) -> 300 dtk/km (5:00 /km), 12.0 km/jam
        assertEquals(300.0, calculatePace.averagePaceSecondsPerKm(5_000.0, 1_500L) ?: -1.0, 1e-6)
        assertEquals(12.0, calculateSpeed.averageSpeedKmh(5_000.0, 1_500L), 1e-6)

        // Edge cases
        assertNull(calculatePace.averagePaceSecondsPerKm(0.0, 100L))
        assertNull(calculatePace.averagePaceSecondsPerKm(1_000.0, 0L))
        assertNull(calculatePace.averagePaceSecondsPerKm(Double.NaN, 100L))
        assertNull(calculatePace.averagePaceSecondsPerKm(Double.POSITIVE_INFINITY, 100L))
        assertEquals(0.0, calculateSpeed.averageSpeedKmh(0.0, 100L), 0.0)
        assertEquals(0.0, calculateSpeed.averageSpeedKmh(Double.NaN, 100L), 0.0)
        assertNull(calculateSpeed.currentSpeedKmh(null))
        assertNull(calculateSpeed.currentSpeedKmh(0.0))
        assertEquals(12.0, calculateSpeed.currentSpeedKmh(300.0) ?: -1.0, 1e-6)
    }

    @Test
    fun currentPace_smoothRollingWindowAndStaleReset() {
        // Lari stabil 3.333 m/s (5:00 /km = 300 dtk/km) selama 20 detik (step 2 dtk = 6.6667 m)
        val track = syntheticTrack(pointCount = 11, metersPerStep = 10.0 / 3.0 * 2.0, stepMillis = 2_000L)
        val latestTs = track.last().timestamp

        val currentPace = calculatePace.currentPaceSecondsPerKm(track, referenceTimestampMs = latestTs)
        assertNotNull(currentPace)
        assertEquals(300.0, currentPace ?: 0.0, 2.0)

        // Jika berhenti > 15 detik tanpa titik baru -> null (tidak membekukan pace lama)
        assertNull(calculatePace.currentPaceSecondsPerKm(track, referenceTimestampMs = latestTs + 20_000L))
    }

    @Test
    fun bestPace_picksFastestFullKmSplitAcrossSegments() {
        // Km 1 (segmen 0): 1000 m pada 360 dtk/km (6:00 /km), 50 langkah × 20 m tiap 7.2 detik
        val km1 = syntheticTrack(pointCount = 51, metersPerStep = 20.0, stepMillis = 7_200L, startLat = -6.20, startTs = 0L, segmentIndex = 0)
        // Km 2 (segmen 1 setelah pause): 1000 m pada 300 dtk/km (5:00 /km), 50 langkah × 20 m tiap 6.0 detik
        val km2 = syntheticTrack(pointCount = 51, metersPerStep = 20.0, stepMillis = 6_000L, startLat = -6.10, startTs = 500_000L, segmentIndex = 1)

        val bestPace = calculatePace.bestPaceSecondsPerKm(km1 + km2)
        assertNotNull(bestPace)
        assertEquals(300.0, bestPace ?: 0.0, 1.5)
    }

    @Test
    fun bestPace_shortRunUses200mRollingWindowAndReturnsNullUnder200m() {
        // Lari singkat 300 m pada 270 dtk/km (4:30 /km) -> 15 langkah × 20 m tiap 5.4 detik
        val shortRun = syntheticTrack(pointCount = 16, metersPerStep = 20.0, stepMillis = 5_400L)
        val shortBest = calculatePace.bestPaceSecondsPerKm(shortRun)
        assertNotNull(shortBest)
        assertEquals(270.0, shortBest ?: 0.0, 1.5)

        // Di bawah 200 m -> null
        val tinyRun = syntheticTrack(pointCount = 5, metersPerStep = 20.0, stepMillis = 5_000L)
        assertNull(calculatePace.bestPaceSecondsPerKm(tinyRun))
    }

    @Test
    fun kilometerSplits_buildsFullAndPartialSplitsIgnoringPauseGaps() {
        // Segmen 0: 1000 m pada 360 dtk/km (6:00 /km)
        val km1 = syntheticTrack(pointCount = 51, metersPerStep = 20.0, stepMillis = 7_200L, startLat = -6.20, startTs = 0L, segmentIndex = 0)
        // Pause 10 menit & pindah tempat -> Segmen 1: 1500 m pada 300 dtk/km (5:00 /km)
        val km2AndHalf = syntheticTrack(pointCount = 76, metersPerStep = 20.0, stepMillis = 6_000L, startLat = -6.10, startTs = 1_000_000L, segmentIndex = 1)

        val splits = calculatePace.kilometerSplits(km1 + km2AndHalf)

        assertEquals(3, splits.size)
        assertEquals(1, splits[0].splitNumber)
        assertEquals(false, splits[0].isPartial)
        assertEquals(360.0, splits[0].paceSecondsPerKm, 1.5)

        assertEquals(2, splits[1].splitNumber)
        assertEquals(false, splits[1].isPartial)
        assertEquals(300.0, splits[1].paceSecondsPerKm, 1.5)

        assertEquals(3, splits[2].splitNumber)
        assertEquals(true, splits[2].isPartial)
        assertEquals(500.0, splits[2].distanceMeters, 2.0)
        assertEquals(300.0, splits[2].paceSecondsPerKm, 1.5)

        // Di bawah 100 m -> kosong
        val tiny = syntheticTrack(pointCount = 4, metersPerStep = 20.0, stepMillis = 5_000L)
        assertEquals(0, calculatePace.kilometerSplits(tiny).size)
    }

    @Test
    fun estimateCalories_returnsNullWithoutWeightAndExactFormulaWithWeight() {
        // Berat belum diisi -> WAJIB null (tidak ada default 60 kg!)
        assertNull(calculateSpeed.estimateCalories(weightKg = null, distanceMeters = 10_000.0))
        // Berat di luar rentang 20-300 kg -> null
        assertNull(calculateSpeed.estimateCalories(weightKg = 10.0, distanceMeters = 5_000.0))
        assertNull(calculateSpeed.estimateCalories(weightKg = 350.0, distanceMeters = 5_000.0))

        // 70 kg × 10 km × 1.036 = 725.2 -> 725 kkal
        assertEquals(725, calculateSpeed.estimateCalories(weightKg = 70.0, distanceMeters = 10_000.0))
        assertEquals(0, calculateSpeed.estimateCalories(weightKg = 70.0, distanceMeters = 0.0))
    }
}
