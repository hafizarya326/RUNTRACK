package com.runtrack.app.domain.usecase

import com.runtrack.app.domain.model.TrackPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GpsNoiseFilterAndDistanceTest {

    private val filter = GpsNoiseFilter()
    private val calculateDistance = CalculateDistance()

    private fun point(
        lat: Double,
        lon: Double,
        ts: Long,
        accuracy: Float = 8f,
        segmentIndex: Int = 0,
        altitude: Double = 0.0,
        hasAltitude: Boolean = false
    ): TrackPoint = TrackPoint(
        latitude = lat,
        longitude = lon,
        altitude = altitude,
        hasAltitude = hasAltitude,
        timestamp = ts,
        accuracy = accuracy,
        speed = 0f,
        segmentIndex = segmentIndex
    )

    @Test
    fun stationaryJitter_doesNotAccumulateDistance() {
        // 60 detik berdiri diam dengan jitter acak ±1.5 meter pada akurasi 8 m (threshold = 4 m)
        val rawPoints = (0 until 60).map { sec ->
            val offsetLat = if (sec % 2 == 0) 0.000010 else -0.000010 // ~1.1 m
            val offsetLon = if (sec % 3 == 0) 0.000010 else -0.000008
            point(
                lat = -6.200000 + offsetLat,
                lon = 106.800000 + offsetLon,
                ts = 1_000L + sec * 1_000L,
                accuracy = 8f
            )
        }

        val valid = filter.filterPoints(rawPoints)
        val distance = calculateDistance(valid)

        assertEquals(1, valid.size) // Hanya titik anchor pertama diterima
        assertEquals(0.0, distance, 1e-6)
    }

    @Test
    fun gpsSpike_over10MpsIsRejected() {
        val anchor = point(lat = -6.2000, lon = 106.8000, ts = 1_000L, accuracy = 6f)
        // Lonjakan ~500 m dalam 1 detik (500 m/s >> 10 m/s)
        val spike = point(lat = -6.1955, lon = 106.8000, ts = 2_000L, accuracy = 6f)
        // Langkah lari normal ~6 m dalam 2 detik (3 m/s) dari anchor
        val normalStep = point(lat = -6.199945, lon = 106.8000, ts = 3_000L, accuracy = 6f)

        val spikeResult = filter.evaluate(spike, anchor)
        assertTrue(spikeResult is GpsFilterResult.Rejected)
        assertEquals(
            GpsFilterRejectReason.IMPOSSIBLE_SPEED,
            (spikeResult as GpsFilterResult.Rejected).reason
        )

        val valid = filter.filterPoints(listOf(anchor, spike, normalStep))
        assertEquals(2, valid.size)
        assertEquals(6.1, calculateDistance(valid), 0.5)
    }

    @Test
    fun poorAccuracyAndNonIncreasingTimestamp_areRejected() {
        val poor = point(lat = -6.2000, lon = 106.8000, ts = 1_000L, accuracy = 30f)
        val zeroAcc = point(lat = -6.2000, lon = 106.8000, ts = 2_000L, accuracy = 0f)
        val nanAcc = point(lat = -6.2000, lon = 106.8000, ts = 3_000L, accuracy = Float.NaN)
        val valid1 = point(lat = -6.2000, lon = 106.8000, ts = 4_000L, accuracy = 10f)
        val duplicateTs = point(lat = -6.1999, lon = 106.8000, ts = 4_000L, accuracy = 10f)
        val olderTs = point(lat = -6.1999, lon = 106.8000, ts = 3_500L, accuracy = 10f)

        assertEquals(emptyList<TrackPoint>(), filter.filterPoints(listOf(poor, zeroAcc, nanAcc)))
        val accepted = filter.filterPoints(listOf(poor, valid1, duplicateTs, olderTs))
        assertEquals(1, accepted.size)
        assertEquals(0.0, calculateDistance(accepted), 0.0)
    }

    @Test
    fun pauseResume_neverCalculatesDistanceAcrossDifferentSegmentIndex() {
        // Segmen 0: lari ~100 m (0.0009 deg dalam 30 detik -> 3.33 m/s)
        val seg0Start = point(lat = -6.2000, lon = 106.8000, ts = 0L, accuracy = 6f, segmentIndex = 0)
        val seg0End = point(lat = -6.1991, lon = 106.8000, ts = 30_000L, accuracy = 6f, segmentIndex = 0)

        // User Pause, berpindah 2 km jauhnya, lalu Resume (segmentIndex = 1) dan lari ~100 m lagi
        val seg1Start = point(lat = -6.1810, lon = 106.8000, ts = 300_000L, accuracy = 6f, segmentIndex = 1)
        val seg1End = point(lat = -6.1801, lon = 106.8000, ts = 330_000L, accuracy = 6f, segmentIndex = 1)

        val valid = filter.filterPoints(listOf(seg0Start, seg0End, seg1Start, seg1End))
        assertEquals(4, valid.size)

        val totalMeters = calculateDistance(valid)
        // Harus ~200 m (100 m + 100 m), BUKAN ~2200 m!
        assertEquals(200.15, totalMeters, 1.5)
    }

    @Test
    fun edgeCases_emptySinglePointAndElevationGain() {
        assertEquals(0.0, calculateDistance(emptyList()), 0.0)
        assertEquals(0.0, calculateDistance(listOf(point(-6.2, 106.8, 1_000L))), 0.0)
        assertNull(calculateDistance.calculateElevationGainMeters(listOf(point(-6.2, 106.8, 1_000L, hasAltitude = false))))

        val hilly = listOf(
            point(-6.2000, 106.8000, 1_000L, altitude = 100.0, hasAltitude = true, segmentIndex = 0),
            point(-6.1998, 106.8000, 10_000L, altitude = 101.0, hasAltitude = true, segmentIndex = 0), // noise < 3m
            point(-6.1996, 106.8000, 20_000L, altitude = 112.0, hasAltitude = true, segmentIndex = 0), // +12m
            point(-6.1994, 106.8000, 30_000L, altitude = 105.0, hasAltitude = true, segmentIndex = 0), // turun
            point(-6.1992, 106.8000, 40_000L, altitude = 115.0, hasAltitude = true, segmentIndex = 0)  // +10m
        )
        assertEquals(22.0, calculateDistance.calculateElevationGainMeters(hilly) ?: -1.0, 0.1)
    }
}
