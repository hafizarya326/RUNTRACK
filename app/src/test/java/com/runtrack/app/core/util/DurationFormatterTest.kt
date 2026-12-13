package com.runtrack.app.core.util

import org.junit.Assert.assertEquals
import org.junit.Test

class DurationFormatterTest {

    @Test
    fun `formatCompact formats zero and negative durations safely`() {
        assertEquals("0m 00d", DurationFormatter.formatCompact(0L))
        assertEquals("0m 00d", DurationFormatter.formatCompact(-15L))
    }

    @Test
    fun `formatCompact formats under one hour as minutes and padded seconds`() {
        assertEquals("0m 45d", DurationFormatter.formatCompact(45L))
        assertEquals("17m 51d", DurationFormatter.formatCompact(17L * 60L + 51L))
        assertEquals("59m 09d", DurationFormatter.formatCompact(59L * 60L + 9L))
    }

    @Test
    fun `formatCompact formats one hour or more including over ten hours`() {
        assertEquals("1j 00m 00d", DurationFormatter.formatCompact(3600L))
        assertEquals("1j 05m 12d", DurationFormatter.formatCompact(3600L + 5L * 60L + 12L))
        assertEquals("12j 03m 04d", DurationFormatter.formatCompact(12L * 3600L + 3L * 60L + 4L))
    }

    @Test
    fun `indonesian distance and speed formatters use comma decimal`() {
        assertEquals("2,08 km", PaceFormatter.formatDistanceKmIndonesian(2080.0))
        assertEquals("0,00 km", PaceFormatter.formatDistanceKmIndonesian(0.0))
        assertEquals("10,5 km/jam", PaceFormatter.formatSpeedKmhIndonesian(10.5))
        assertEquals("--", PaceFormatter.formatSpeedKmhIndonesian(0.0))
    }
}
