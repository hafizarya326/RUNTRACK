package com.runtrack.app.export

import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareCardRendererTest {

    private val renderer = ShareCardRenderer()

    @Test
    fun `suggestedFileName follows runtrack_yyyyMMdd_runId png format`() {
        val name = renderer.suggestedFileName(
            runId = 42L,
            startTimeMillis = 1_700_000_000_000L,
            zoneId = ZoneOffset.UTC
        )
        assertEquals("runtrack_20231114_42.png", name)
    }

    @Test
    fun `default config matches ATURAN Bagian 18 specification`() {
        val cfg = ShareCardConfig()
        assertTrue(cfg.showDistance)
        assertTrue(cfg.showPace)
        assertTrue(cfg.showDuration)
        assertTrue(cfg.showRoute)
        assertFalse(cfg.showDate)
        assertFalse(cfg.showName)
        assertFalse(cfg.showSpeed)
        assertFalse(cfg.showCalories)
        assertEquals(ShareCardBackground.TRANSPARENT, cfg.background)
        assertEquals(ShareCardColorOption.WHITE, cfg.textColor)
        assertEquals(ShareCardColorOption.ACCENT, cfg.routeColor)
        assertEquals(ShareCardAspect.PORTRAIT_9_16, cfg.aspect)
        assertEquals(1080, ShareCardAspect.PORTRAIT_9_16.widthPx)
        assertEquals(1920, ShareCardAspect.PORTRAIT_9_16.heightPx)
        assertEquals(1080, ShareCardAspect.SQUARE_1_1.widthPx)
        assertEquals(1080, ShareCardAspect.SQUARE_1_1.heightPx)
    }
}
