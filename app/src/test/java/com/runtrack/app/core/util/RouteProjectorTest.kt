package com.runtrack.app.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteProjectorTest {

    @Test
    fun `project returns non-drawable for zero or single point`() {
        val empty = RouteProjector.project(emptyList(), 800f, 400f, 40f)
        assertFalse(empty.hasDrawableRoute)
        assertTrue(empty.segments.isEmpty())

        val single = RouteProjector.project(
            listOf(RouteInputPoint(-6.2, 106.8, 0)),
            800f,
            400f,
            40f
        )
        assertFalse(single.hasDrawableRoute)
        assertFalse(RouteProjector.hasDrawableRoute(listOf(RouteInputPoint(-6.2, 106.8, 0))))
    }

    @Test
    fun `project preserves aspect ratio and fits within padded bounding box`() {
        val points = listOf(
            RouteInputPoint(-6.2000, 106.8000, 0),
            RouteInputPoint(-6.2000, 106.8040, 0),
            RouteInputPoint(-6.2020, 106.8040, 0),
            RouteInputPoint(-6.2020, 106.8000, 0)
        )

        val result = RouteProjector.project(points, boxWidth = 800f, boxHeight = 400f, padding = 40f)

        assertTrue(result.hasDrawableRoute)
        assertEquals(1, result.segments.size)
        val pts = result.segments.first()
        assertEquals(4, pts.size)
        pts.forEach { pt ->
            assertTrue(pt.x.isFinite() && pt.y.isFinite())
            assertTrue("x=${pt.x} outside padded box", pt.x in 39.9f..760.1f)
            assertTrue("y=${pt.y} outside padded box", pt.y in 39.9f..360.1f)
        }
        // North (-6.2000) must be above South (-6.2020), i.e. smaller Y
        assertTrue(pts[0].y < pts[2].y)
        // West (106.8000) must be left of East (106.8040), i.e. smaller X
        assertTrue(pts[0].x < pts[1].x)
    }

    @Test
    fun `project separates segments by segmentIndex across pauses`() {
        val points = listOf(
            RouteInputPoint(-6.2000, 106.8000, segmentIndex = 0),
            RouteInputPoint(-6.2010, 106.8010, segmentIndex = 0),
            RouteInputPoint(-6.2050, 106.8050, segmentIndex = 1),
            RouteInputPoint(-6.2060, 106.8060, segmentIndex = 1)
        )

        val result = RouteProjector.project(points, 600f, 600f, 30f)

        assertTrue(result.hasDrawableRoute)
        assertEquals(2, result.segments.size)
        assertEquals(2, result.segments[0].size)
        assertEquals(2, result.segments[1].size)
    }

    @Test
    fun `project handles straight vertical, horizontal, and identical points without NaN`() {
        val vertical = listOf(
            RouteInputPoint(-6.2000, 106.8000, 0),
            RouteInputPoint(-6.2030, 106.8000, 0)
        )
        val vResult = RouteProjector.project(vertical, 600f, 400f, 40f)
        assertTrue(vResult.hasDrawableRoute)
        vResult.segments.first().forEach { pt ->
            assertTrue(pt.x.isFinite() && pt.y.isFinite())
            assertEquals(300f, pt.x, 0.5f)
        }

        val horizontal = listOf(
            RouteInputPoint(-6.2000, 106.8000, 0),
            RouteInputPoint(-6.2000, 106.8030, 0)
        )
        val hResult = RouteProjector.project(horizontal, 600f, 400f, 40f)
        assertTrue(hResult.hasDrawableRoute)
        hResult.segments.first().forEach { pt ->
            assertTrue(pt.x.isFinite() && pt.y.isFinite())
            assertEquals(200f, pt.y, 0.5f)
        }

        val identical = listOf(
            RouteInputPoint(-6.2000, 106.8000, 0),
            RouteInputPoint(-6.2000, 106.8000, 0)
        )
        val zResult = RouteProjector.project(identical, 600f, 400f, 40f)
        assertTrue(zResult.hasDrawableRoute)
        zResult.segments.first().forEach { pt ->
            assertTrue(pt.x.isFinite() && pt.y.isFinite())
            assertEquals(300f, pt.x, 0.5f)
            assertEquals(200f, pt.y, 0.5f)
        }
    }

    @Test
    fun `project simplifies very long routes without overflow`() {
        val longRoute = (0 until 12_000).map { i ->
            RouteInputPoint(
                latitude = -6.2000 + i * 0.00001,
                longitude = 106.8000 + if (i % 500 == 0) 0.0005 else 0.0,
                segmentIndex = 0
            )
        }

        val result = RouteProjector.project(longRoute, 900f, 500f, 50f)

        assertTrue(result.hasDrawableRoute)
        assertTrue(result.segments.first().size < longRoute.size)
        assertTrue(result.segments.first().size >= 2)
    }
}
