package com.runtrack.app.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PolylineSimplifierTest {

    @Test
    fun simplify_reducesCollinearPointsWhilePreservingStartAndEnd() {
        val degPerMeter = 1.0 / 111_194.93
        // 100 titik lurus ke utara tiap 5 meter
        val straightLine = (0 until 100).map { i ->
            GeoPoint(latitude = -6.2000 + i * 5.0 * degPerMeter, longitude = 106.8000)
        }

        val simplified = PolylineSimplifier.simplify(straightLine, toleranceMeters = 4.0)

        assertEquals(2, simplified.size)
        assertEquals(straightLine.first(), simplified.first())
        assertEquals(straightLine.last(), simplified.last())
    }

    @Test
    fun simplify_preservesSharpCorner() {
        val degPerMeter = 1.0 / 111_194.93
        val lShape = listOf(
            GeoPoint(-6.2000, 106.8000),
            GeoPoint(-6.2000 + 50 * degPerMeter, 106.8000),
            GeoPoint(-6.2000 + 100 * degPerMeter, 106.8000), // sudut 90 derajat
            GeoPoint(-6.2000 + 100 * degPerMeter, 106.8000 + 50 * degPerMeter),
            GeoPoint(-6.2000 + 100 * degPerMeter, 106.8000 + 100 * degPerMeter)
        )

        val simplified = PolylineSimplifier.simplify(lShape, toleranceMeters = 4.0)

        assertEquals(3, simplified.size)
        assertEquals(lShape[0], simplified[0])
        assertEquals(lShape[2], simplified[1])
        assertEquals(lShape[4], simplified[2])
    }

    @Test
    fun simplify_handlesTinyListsWithoutError() {
        assertTrue(PolylineSimplifier.simplify(emptyList()).isEmpty())
        val single = listOf(GeoPoint(-6.2, 106.8))
        assertEquals(single, PolylineSimplifier.simplify(single))
    }
}
