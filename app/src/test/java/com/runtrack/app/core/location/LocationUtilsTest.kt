package com.runtrack.app.core.location

import org.junit.Assert.assertEquals
import org.junit.Test

class LocationUtilsTest {

    @Test
    fun classifySignal_categorizesAccuraciesProperly() {
        assertEquals(GpsSignalStrength.UNAVAILABLE, LocationUtils.classifySignal(null))
        assertEquals(GpsSignalStrength.UNAVAILABLE, LocationUtils.classifySignal(0f))
        assertEquals(GpsSignalStrength.UNAVAILABLE, LocationUtils.classifySignal(Float.NaN))
        assertEquals(GpsSignalStrength.STRONG, LocationUtils.classifySignal(6.5f))
        assertEquals(GpsSignalStrength.STRONG, LocationUtils.classifySignal(10f))
        assertEquals(GpsSignalStrength.FAIR, LocationUtils.classifySignal(15f))
        assertEquals(GpsSignalStrength.FAIR, LocationUtils.classifySignal(20f))
        assertEquals(GpsSignalStrength.WEAK, LocationUtils.classifySignal(28f))
    }
}
