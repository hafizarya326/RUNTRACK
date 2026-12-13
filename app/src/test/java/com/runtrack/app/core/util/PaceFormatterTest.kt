package com.runtrack.app.core.util

import org.junit.Assert.assertEquals
import org.junit.Test

class PaceFormatterTest {

    @Test
    fun formatPace_formatsValidPaceCorrectly() {
        assertEquals("5:45 /km", PaceFormatter.formatPace(345.0))
        assertEquals("4:05 /km", PaceFormatter.formatPace(245.0))
        assertEquals("6:00 /km", PaceFormatter.formatPace(359.6))
    }

    @Test
    fun formatPace_handlesInvalidAndZeroEdgeCases() {
        assertEquals("--:--", PaceFormatter.formatPace(null))
        assertEquals("--:--", PaceFormatter.formatPace(0.0))
        assertEquals("--:--", PaceFormatter.formatPace(-10.0))
        assertEquals("--:--", PaceFormatter.formatPace(Double.NaN))
        assertEquals("--:--", PaceFormatter.formatPace(Double.POSITIVE_INFINITY))
    }

    @Test
    fun formatDuration_formatsMinutesAndHours() {
        assertEquals("00:00", PaceFormatter.formatDuration(0L))
        assertEquals("05:09", PaceFormatter.formatDuration(309L))
        assertEquals("1:05:09", PaceFormatter.formatDuration(3909L))
    }

    @Test
    fun formatDistanceAndCalories_handlesNullableAndInvalid() {
        assertEquals("5.25", PaceFormatter.formatDistanceKm(5250.0))
        assertEquals("0.00", PaceFormatter.formatDistanceKm(Double.NaN))
        assertEquals("--", PaceFormatter.formatCalories(null))
        assertEquals("412", PaceFormatter.formatCalories(412))
        assertEquals("--", PaceFormatter.formatElevationMeters(null))
        assertEquals("+48 m", PaceFormatter.formatElevationMeters(47.8))
    }
}
