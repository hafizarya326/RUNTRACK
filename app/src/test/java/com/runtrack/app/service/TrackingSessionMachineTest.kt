package com.runtrack.app.service

import com.runtrack.app.core.location.GpsSignalStrength
import com.runtrack.app.core.location.LocationSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackingSessionMachineTest {
    @Test fun paceWaitsForFreshSegmentAfterResume() {
        val machine = TrackingSessionMachine({ 12000L }, { 12000L })
        machine.start(1)
        for (i in 0..10) machine.onLocationSample(sampleAt(0.0, i * 0.00003, 1000L + i * 1000, 3f))
        assertNotNull(machine.tick().currentPaceSecondsPerKm)
        machine.pause()
        machine.resume()
        assertNull(machine.tick().currentPaceSecondsPerKm)
        assertNull(machine.onLocationSample(sampleAt(0.0, 0.0, 12001L, 70f)).currentPaceSecondsPerKm)
    }

    @Test fun recoveredTargetsPreserveTypeAndReachedState() {
        val machine = TrackingSessionMachine({ 1000L }, { 1000L })
        val target = com.runtrack.app.domain.model.RunTarget.durationMinutes(5)
        val restored = machine.restoreAndResume(1, 1, 310, emptyList(), 1, null, target)
        assertEquals(target, restored.activeTarget)
        assertTrue(restored.isTargetReached)
        val pacer = com.runtrack.app.domain.model.RunTarget.pace(360)
        val next = machine.restoreAndResume(2, 2, 310, emptyList(), 1, null, pacer)
        assertEquals(pacer, next.activeTarget)
        assertFalse(next.isTargetReached)
    }

    @Test
    fun pauseDuringStartIsAppliedOnlyAfterIdAndFinishBlocksFurtherCommands() {
        val commands = SessionCommands()
        commands.starting = true
        val events = mutableListOf<String>()
        for (action in listOf("pause", "resume", "finish", "discard")) assertTrue(commands.defer(action))
        commands.ready {
            events.add(it)
            if (it == "finish") commands.closing = true
        }
        assertEquals(listOf("pause", "resume", "finish"), events)
        assertTrue(commands.defer("finish"))
        commands.reset()
        assertFalse(commands.defer("start"))
    }

    @Test
    fun failedStartClearsPendingControls() {
        val commands = SessionCommands()
        commands.starting = true
        commands.defer("discard")
        commands.reset()
        commands.ready { error("Stale action reached next run") }
    }

    @Test
    fun failedSaveRemainsPausedWithIdAndCanRetry() = kotlinx.coroutines.runBlocking {
        val machine = TrackingSessionMachine(elapsedRealtimeProvider = { 100L }, wallClockProvider = { 500L })
        machine.start(gpsIntervalSeconds = 1, runId = 9L)
        machine.onLocationSample(sampleAt(-6.0, 106.0, 1_000L))
        val failed = machine.finishAfterSave { throw java.io.IOException("disk full") }
        assertEquals(TrackingSessionStatus.PAUSED, failed.status)
        assertEquals(9L, failed.activeRunId)
        assertEquals(TrackingError.DATABASE_FAILURE, failed.error)
        assertNull(failed.finishedRunId)
        val retried = machine.finishAfterSave {
            assertEquals(1, machine.snapshotPoints().size)
            assertEquals(TrackingSessionStatus.PAUSED, machine.state.status)
        }
        assertEquals(TrackingSessionStatus.FINISHED, retried.status)
        assertEquals(9L, retried.finishedRunId)
    }


    private fun sampleAt(lat: Double, lon: Double, ts: Long, accuracy: Float = 8f): LocationSample =
        LocationSample(
            latitude = lat,
            longitude = lon,
            altitude = 50.0,
            hasAltitude = true,
            timestamp = ts,
            accuracy = accuracy,
            speed = 3.0f,
            hasSpeed = true
        )

    @Test
    fun activeDuration_usesElapsedRealtimeAndIgnoresWallClockJumpAndPauseTime() {
        var elapsedMs = 10_000L
        var wallMs = 1_700_000_000_000L
        val machine = TrackingSessionMachine(
            elapsedRealtimeProvider = { elapsedMs },
            wallClockProvider = { wallMs }
        )

        machine.start(gpsIntervalSeconds = 1)
        elapsedMs += 30_000L
        wallMs -= 3_600_000L // Simulasi jam HP berubah mundur 1 jam
        assertEquals(30L, machine.tick().durationSeconds)

        // Pause selama 120 detik — durasi aktif TIDAK boleh bertambah
        machine.pause()
        elapsedMs += 120_000L
        assertEquals(30L, machine.state.durationSeconds)
        assertEquals(30L, machine.tick().durationSeconds)

        // Resume lalu lari 15 detik lagi -> total aktif = 45 detik
        machine.resume()
        elapsedMs += 15_000L
        val finished = machine.finish()
        assertEquals(TrackingSessionStatus.FINISHED, finished.status)
        assertEquals(45L, finished.durationSeconds)
    }

    @Test
    fun segmentIndex_andPauseResumeDoNotAddGapDistance() {
        var elapsedMs = 1_000L
        var wallMs = 1_000L
        val machine = TrackingSessionMachine(
            elapsedRealtimeProvider = { elapsedMs },
            wallClockProvider = { wallMs }
        )

        machine.start(gpsIntervalSeconds = 1, weightKg = null)
        // Segmen 0: anchor + gerak ~100 m dalam 30 detik
        machine.onLocationSample(sampleAt(-6.2000, 106.8000, 1_000L))
        elapsedMs += 30_000L
        wallMs += 30_000L
        machine.onLocationSample(sampleAt(-6.1991, 106.8000, 31_000L))
        assertEquals(0, machine.state.segmentIndex)
        assertEquals(2, machine.state.recordedPointsCount)
        assertEquals(100.1, machine.state.distanceMeters, 1.5)
        assertNull(machine.state.estimatedCalories) // Berat null -> kalori tetap null

        // Pause: titik tidak dicatat
        machine.pause()
        machine.onLocationSample(sampleAt(-6.1800, 106.8000, 60_000L))
        assertEquals(2, machine.state.recordedPointsCount)

        // Resume: segmentIndex naik ke 1, lokasi baru jauh 2 km TIDAK menambah jarak
        machine.resume()
        assertEquals(1, machine.state.segmentIndex)
        elapsedMs += 5_000L
        wallMs += 90_000L
        machine.onLocationSample(sampleAt(-6.1800, 106.8000, 121_000L))
        assertEquals(3, machine.state.recordedPointsCount)
        assertEquals(100.1, machine.state.distanceMeters, 1.5)
        assertEquals(listOf(0, 0, 1), machine.snapshotPoints().map { it.segmentIndex })
        assertEquals(GpsSignalStrength.STRONG, machine.state.gpsSignalStrength)
    }

    @Test
    fun noiseFilteringAndCalories_workEndToEndInSessionMachine() {
        var elapsedMs = 0L
        var wallMs = 10_000L
        val machine = TrackingSessionMachine(
            elapsedRealtimeProvider = { elapsedMs },
            wallClockProvider = { wallMs }
        )

        machine.start(gpsIntervalSeconds = 1, weightKg = 65.0)
        machine.onLocationSample(sampleAt(-6.2000, 106.8000, 10_000L, accuracy = 6f))
        // Titik akurasi buruk 40 m -> ditolak
        machine.onLocationSample(sampleAt(-6.1995, 106.8000, 11_000L, accuracy = 40f))
        // Titik jitter 1 m -> ditolak
        machine.onLocationSample(sampleAt(-6.199991, 106.8000, 12_000L, accuracy = 6f))
        assertEquals(1, machine.state.recordedPointsCount)
        assertEquals(2, machine.state.filteredOutPointsCount)
        assertEquals(0.0, machine.state.distanceMeters, 0.0)

        // Gerak valid ~100 m dalam 30 detik
        elapsedMs += 30_000L
        wallMs += 30_000L
        machine.onLocationSample(sampleAt(-6.1991, 106.8000, 40_000L, accuracy = 6f))
        assertEquals(2, machine.state.recordedPointsCount)
        assertEquals(100.1, machine.state.distanceMeters, 1.5)
        assertNotNull(machine.state.averagePaceSecondsPerKm)
        assertEquals(7, machine.state.estimatedCalories) // 65 * 0.1 * 1.036 ≈ 6.73 -> 7
    }

    @Test
    fun restoreAndResume_loadsSavedDistanceAndIncrementsSegmentIndexToAvoidGapJump() {
        var elapsedMs = 50_000L
        val machine = TrackingSessionMachine(
            elapsedRealtimeProvider = { elapsedMs },
            wallClockProvider = { 1_700_000_500_000L }
        )
        val savedPoints = listOf(
            com.runtrack.app.domain.model.TrackPoint(-6.2000, 106.8000, 50.0, true, 10_000L, 6f, 3f, segmentIndex = 0),
            com.runtrack.app.domain.model.TrackPoint(-6.1991, 106.8000, 52.0, true, 40_000L, 6f, 3f, segmentIndex = 0)
        )

        val restored = machine.restoreAndResume(
            runId = 7L,
            startTimeEpochMs = 10_000L,
            savedDurationSeconds = 30L,
            savedPoints = savedPoints,
            gpsIntervalSeconds = 1,
            weightKg = null
        )

        assertEquals(TrackingSessionStatus.RUNNING, restored.status)
        assertEquals(7L, restored.activeRunId)
        assertEquals(1, restored.segmentIndex) // Naik ke segmen baru agar tidak melompati jeda force-close
        assertEquals(30L, restored.durationSeconds)
        assertEquals(100.1, restored.distanceMeters, 1.5)

        // Titik pertama setelah pemulihan jauh 1 km -> menjadi anchor segmen 1, jarak tidak melonjak!
        elapsedMs += 10_000L
        val afterResumePoint = machine.onLocationSample(sampleAt(-6.1900, 106.8000, 200_000L, accuracy = 6f))
        assertEquals(100.1, afterResumePoint.distanceMeters, 1.5)
        assertEquals(40L, afterResumePoint.durationSeconds)
        assertEquals(3, afterResumePoint.recordedPointsCount)
    }

    @Test
    fun reset_clearsSessionToIdle() {
        val machine = TrackingSessionMachine(
            elapsedRealtimeProvider = { 5_000L },
            wallClockProvider = { 1_700_000_000_000L }
        )
        machine.start(gpsIntervalSeconds = 2)
        machine.onLocationSample(sampleAt(-6.2, 106.8, 5_000L))

        val cleared = machine.reset()
        assertEquals(TrackingSessionStatus.IDLE, cleared.status)
        assertEquals(0, cleared.recordedPointsCount)
        assertEquals(0L, cleared.durationSeconds)
        assertEquals(0.0, cleared.distanceMeters, 0.0)
        assertEquals(0, cleared.segmentIndex)
        assertEquals(0, machine.snapshotPoints().size)
    }

    @Test
    fun autoPauseAndResume_tracksFlagOverridesWithManualPauseAndIncrementsSegment() {
        var elapsedMs = 1_000L
        val machine = TrackingSessionMachine(
            elapsedRealtimeProvider = { elapsedMs },
            wallClockProvider = { 1_700_000_000_000L }
        )

        machine.start(gpsIntervalSeconds = 1)
        elapsedMs += 20_000L
        val autoPaused = machine.pause(autoPaused = true)
        assertEquals(TrackingSessionStatus.PAUSED, autoPaused.status)
        assertTrue(autoPaused.isAutoPaused)
        assertEquals(20L, autoPaused.durationSeconds)

        // Manual pause override clears autoPaused without adding duration
        elapsedMs += 10_000L
        val manualPaused = machine.pause(autoPaused = false)
        assertEquals(TrackingSessionStatus.PAUSED, manualPaused.status)
        assertFalse(manualPaused.isAutoPaused)
        assertEquals(20L, manualPaused.durationSeconds)

        // Resume clears autoPaused and advances segmentIndex
        val resumed = machine.resume()
        assertEquals(TrackingSessionStatus.RUNNING, resumed.status)
        assertFalse(resumed.isAutoPaused)
        assertEquals(1, resumed.segmentIndex)
    }

    @Test
    fun activeTarget_preservedOnStartAndMarkedReached() {
        val machine = TrackingSessionMachine(
            elapsedRealtimeProvider = { 1_000L },
            wallClockProvider = { 1_700_000_000_000L }
        )
        val target = com.runtrack.app.domain.model.RunTarget.distanceKm(5.0)
        val started = machine.start(gpsIntervalSeconds = 1, target = target)
        assertEquals(target, started.activeTarget)
        assertFalse(started.isTargetReached)

        val reached = machine.markTargetReached()
        assertTrue(reached.isTargetReached)
    }
}
