package com.runtrack.app.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DistanceCalculatorTest {

    @Test
    fun haversineMeters_samePointReturnsZero() {
        assertEquals(0.0, DistanceCalculator.haversineMeters(-6.175392, 106.827153, -6.175392, 106.827153), 1e-6)
    }

    @Test
    fun haversineMeters_oneDegreeLatitudeMatchesEarthRadiusFormula() {
        // 1 derajat lintang pada radius bumi 6.371.000 m = pi * R / 180 ≈ 111.194,93 m
        val meters = DistanceCalculator.haversineMeters(0.0, 0.0, 1.0, 0.0)
        assertEquals(111_194.93, meters, 1.0)
    }

    @Test
    fun haversineMeters_knownShortRunningStepIsAccurate() {
        // ~100 meter ke utara dekat ekuator (0.0009 derajat ≈ 100.075 m)
        val meters = DistanceCalculator.haversineMeters(-6.2000, 106.8000, -6.1991, 106.8000)
        assertEquals(100.075, meters, 0.5)
    }

    @Test
    fun haversineMeters_invalidAndNaNCoordinatesReturnZeroSafely() {
        assertEquals(0.0, DistanceCalculator.haversineMeters(Double.NaN, 106.8, -6.2, 106.8), 0.0)
        assertEquals(0.0, DistanceCalculator.haversineMeters(-6.2, Double.POSITIVE_INFINITY, -6.2, 106.8), 0.0)
        assertEquals(0.0, DistanceCalculator.haversineMeters(95.0, 106.8, -6.2, 106.8), 0.0)
        assertFalse(DistanceCalculator.isValidCoordinate(-91.0, 0.0))
        assertTrue(DistanceCalculator.isValidCoordinate(-6.2, 106.8))
    }
}
