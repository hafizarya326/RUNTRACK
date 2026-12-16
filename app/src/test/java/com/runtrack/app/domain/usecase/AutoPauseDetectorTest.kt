package com.runtrack.app.domain.usecase

import org.junit.Assert.assertEquals
import org.junit.Test

class AutoPauseDetectorTest {

    @Test
    fun doesNotAutoPauseBeforeMinimumActiveDistanceAtStartLine() {
        val detector = AutoPauseDetector()
        var now = 1_000L

        repeat(10) {
            val decision = detector.onSample(
                latitude = -6.2000,
                longitude = 106.8000,
                accuracyMeters = 6f,
                speedMps = 0f,
                hasSpeed = true,
                nowElapsedMs = now,
                totalDistanceMeters = 5.0,
                isAutoPaused = false
            )
            assertEquals(AutoPauseDecision.NONE, decision)
            now += 1_000L
        }
    }

    @Test
    fun triggersAutoPauseAfterFiveSecondsStationaryOnceRunning() {
        val detector = AutoPauseDetector()
        // Bergerak aktif pada t=10s
        assertEquals(
            AutoPauseDecision.NONE,
            detector.onSample(-6.2000, 106.8000, 6f, 3.0f, true, 10_000L, 120.0, false)
        )
        // Berhenti mulai t=11s hingga t=14s (belum 5 detik)
        for (t in 11_000L..14_000L step 1_000L) {
            assertEquals(
                AutoPauseDecision.NONE,
                detector.onSample(-6.2000, 106.8000, 6f, 0.2f, true, t, 120.0, false)
            )
        }
        // Tepat 5 detik sejak gerak terakhir (t=15s) -> AUTO_PAUSE
        assertEquals(
            AutoPauseDecision.AUTO_PAUSE,
            detector.onSample(-6.2000, 106.8000, 6f, 0.1f, true, 15_000L, 120.0, false)
        )
    }

    @Test
    fun ignoresPoorAccuracyAndSingleSpeedSpikeWhileAutoPausedThenResumesOnTwoMovingSamples() {
        val detector = AutoPauseDetector()
        // Masuk kondisi AUTO_PAUSE
        detector.onSample(-6.2000, 106.8000, 6f, 3.0f, true, 10_000L, 200.0, false)
        assertEquals(
            AutoPauseDecision.AUTO_PAUSE,
            detector.onSample(-6.2000, 106.8000, 6f, 0.0f, true, 15_000L, 200.0, false)
        )

        // Akurasi buruk 45m -> abaikan
        assertEquals(
            AutoPauseDecision.NONE,
            detector.onSample(-6.1995, 106.8000, 45f, 3.5f, true, 16_000L, 200.0, true)
        )
        // 1 spike gerak lalu berhenti lagi -> tidak resume (anti-jitter di lampu merah)
        assertEquals(
            AutoPauseDecision.NONE,
            detector.onSample(-6.2000, 106.8000, 6f, 2.0f, true, 17_000L, 200.0, true)
        )
        assertEquals(
            AutoPauseDecision.NONE,
            detector.onSample(-6.2000, 106.8000, 6f, 0.2f, true, 18_000L, 200.0, true)
        )

        // 2 sampel bergerak beruntun -> AUTO_RESUME
        assertEquals(
            AutoPauseDecision.NONE,
            detector.onSample(-6.19995, 106.8000, 6f, 2.2f, true, 19_000L, 200.0, true)
        )
        assertEquals(
            AutoPauseDecision.AUTO_RESUME,
            detector.onSample(-6.19990, 106.8000, 6f, 2.5f, true, 20_000L, 200.0, true)
        )
    }

    @Test
    fun resumesByDisplacementEvenWhenChipReportsNoSpeed() {
        val detector = AutoPauseDetector()
        detector.onSample(-6.2000, 106.8000, 6f, 0f, false, 10_000L, 150.0, false)
        assertEquals(
            AutoPauseDecision.AUTO_PAUSE,
            detector.onSample(-6.2000, 106.8000, 6f, 0f, false, 15_000L, 150.0, false)
        )

        // Pindah ~16 meter ke utara tanpa field speed (2 sampel beruntun)
        assertEquals(
            AutoPauseDecision.NONE,
            detector.onSample(-6.19985, 106.8000, 6f, 0f, false, 18_000L, 150.0, true)
        )
        assertEquals(
            AutoPauseDecision.AUTO_RESUME,
            detector.onSample(-6.19980, 106.8000, 6f, 0f, false, 19_000L, 150.0, true)
        )
    }

    @Test
    fun timerTickDoesNotFalsePauseWhenGpsSignalLostInTunnel() {
        val detector = AutoPauseDetector()
        detector.onSample(-6.2000, 106.8000, 6f, 3.0f, true, 10_000L, 300.0, false)
        // Tidak ada sampel baru selama 10 detik (simulasi masuk terowongan) -> jangan false-pause
        assertEquals(
            AutoPauseDecision.NONE,
            detector.onTimerTick(nowElapsedMs = 20_000L, totalDistanceMeters = 300.0, isAutoPaused = false)
        )
    }

    @Test
    fun timerTickTriggersAutoPauseWhenRecentStationarySampleExceededHoldWindow() {
        val detector = AutoPauseDetector()
        detector.onSample(-6.2000, 106.8000, 6f, 3.0f, true, 10_000L, 300.0, false)
        // Sampel berhenti masuk pada t=13s (belum 5 detik)
        assertEquals(
            AutoPauseDecision.NONE,
            detector.onSample(-6.2000, 106.8000, 6f, 0.1f, true, 13_000L, 300.0, false)
        )
        // Pada t=15s (hanya 2s sejak sampel terakhir, 5s sejak gerak terakhir) -> AUTO_PAUSE
        assertEquals(
            AutoPauseDecision.AUTO_PAUSE,
            detector.onTimerTick(nowElapsedMs = 15_000L, totalDistanceMeters = 300.0, isAutoPaused = false)
        )
    }
}
