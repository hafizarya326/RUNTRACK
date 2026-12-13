package com.runtrack.app.export

import com.runtrack.app.domain.model.RunSession
import com.runtrack.app.domain.model.RunStatus
import com.runtrack.app.domain.model.TrackPoint
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GpxExporterTest {

    private val exporter = GpxExporter()

    @Test
    fun `buildGpxXml writes separate trkseg blocks per segmentIndex`() {
        val run = sampleRun(name = "Lari Pagi & Sore <Test>", notes = "Cuaca \"cerah\" & berangin")
        val points = listOf(
            TrackPoint(
                latitude = -6.200000,
                longitude = 106.816666,
                altitude = 12.4,
                hasAltitude = true,
                timestamp = 1_700_000_000_000L,
                accuracy = 5f,
                speed = 3.0f,
                segmentIndex = 0
            ),
            TrackPoint(
                latitude = -6.200500,
                longitude = 106.817000,
                altitude = 13.0,
                hasAltitude = true,
                timestamp = 1_700_000_010_000L,
                accuracy = 5f,
                speed = 3.1f,
                segmentIndex = 0
            ),
            TrackPoint(
                latitude = -6.205000,
                longitude = 106.820000,
                altitude = 0.0,
                hasAltitude = false,
                timestamp = 1_700_000_300_000L,
                accuracy = 6f,
                speed = 2.8f,
                segmentIndex = 1
            ),
            TrackPoint(
                latitude = -6.205400,
                longitude = 106.820500,
                altitude = 15.2,
                hasAltitude = true,
                timestamp = 1_700_000_310_000L,
                accuracy = 6f,
                speed = 2.9f,
                segmentIndex = 1
            )
        )

        val xml = exporter.buildGpxXml(run = run, points = points, creatorName = "RUNTRACK 1.0.0")

        assertTrue(xml.startsWith("<?xml version=\"1.0\" encoding=\"UTF-8\"?>"))
        assertTrue(xml.contains("<gpx version=\"1.1\" creator=\"RUNTRACK 1.0.0\""))
        assertTrue(xml.contains("<type>running</type>"))

        // XML escaping on title and notes
        assertTrue(xml.contains("<name>Lari Pagi &amp; Sore &lt;Test&gt;</name>"))
        assertTrue(xml.contains("<desc>Cuaca &quot;cerah&quot; &amp; berangin</desc>"))

        // Pause/resume produces exactly two <trkseg> blocks
        val segOpenCount = Regex("<trkseg>").findAll(xml).count()
        val segCloseCount = Regex("</trkseg>").findAll(xml).count()
        assertEquals(2, segOpenCount)
        assertEquals(2, segCloseCount)

        // Locale.US decimal separator (dot, never comma)
        assertTrue(xml.contains("lat=\"-6.200000\" lon=\"106.816666\""))
        assertFalse(xml.contains("lat=\"-6,200000\""))

        // <ele> written only when hasAltitude == true (3 out of 4 points)
        assertEquals(3, Regex("<ele>").findAll(xml).count())
        assertTrue(xml.contains("<ele>12.4</ele>"))
        assertTrue(xml.contains("<ele>15.2</ele>"))

        // ISO-8601 UTC timestamp
        assertTrue(xml.contains("<time>2023-11-14T22:13:20Z</time>"))
    }

    @Test
    fun `buildGpxXml omits desc when notes blank and orders points inside each segment`() {
        val run = sampleRun(name = "Tempo Run", notes = "   ")
        val points = listOf(
            TrackPoint(
                latitude = -6.200200,
                longitude = 106.816800,
                altitude = 10.0,
                hasAltitude = false,
                timestamp = 1_700_000_020_000L,
                accuracy = 5f,
                speed = 3f,
                segmentIndex = 0
            ),
            TrackPoint(
                latitude = -6.200100,
                longitude = 106.816700,
                altitude = 10.0,
                hasAltitude = false,
                timestamp = 1_700_000_010_000L,
                accuracy = 5f,
                speed = 3f,
                segmentIndex = 0
            )
        )

        val xml = exporter.buildGpxXml(run = run, points = points, creatorName = "RUNTRACK 1.0.0")

        assertFalse(xml.contains("<desc>"))
        val firstIndex = xml.indexOf("-6.200100")
        val secondIndex = xml.indexOf("-6.200200")
        assertTrue(firstIndex in 0 until secondIndex)
    }

    @Test
    fun `suggestedFileName sanitizes special characters and ends with gpx`() {
        val run = sampleRun(name = "Lari Pagi / GBK #1!", notes = null).copy(startTime = 1_700_000_000_000L)
        val fileName = exporter.suggestedFileName(run = run, zoneId = ZoneOffset.UTC)

        assertEquals("RUNTRACK_20231114_2213_Lari_Pagi_GBK_1.gpx", fileName)
    }

    @Test
    fun `escapeXml escapes all five XML entities`() {
        assertEquals("&amp;&lt;&gt;&quot;&apos;", GpxExporter.escapeXml("&<>\"'"))
    }

    private fun sampleRun(name: String, notes: String?): RunSession = RunSession(
        id = 10L,
        startTime = 1_700_000_000_000L,
        endTime = 1_700_001_800_000L,
        distanceMeters = 5_000.0,
        durationSeconds = 1_800L,
        averagePace = 360.0,
        averageSpeed = 10.0,
        calories = 340,
        status = RunStatus.FINISHED,
        name = name,
        notes = notes,
        bestPace = 330.0,
        elevationGainMeters = 25.0
    )
}
