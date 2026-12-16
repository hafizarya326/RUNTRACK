package com.runtrack.app.domain.usecase

import com.runtrack.app.domain.model.RunTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RunTargetEvaluatorTest {

    @Test
    fun returnsNullWhenTargetIsNone() {
        assertNull(RunTargetEvaluator.evaluate(RunTarget.none(), 1_000.0, 300L, 300.0))
    }

    @Test
    fun evaluatesDistanceTargetProgressAndCompletion() {
        val target = RunTarget.distanceKm(5.0)
        val mid = RunTargetEvaluator.evaluate(target, 2_500.0, 750L, 300.0)
        assertNotNull(mid)
        assertEquals(0.5f, mid!!.progressFraction, 0.001f)
        assertEquals(2_500.0, mid.remainingDistanceMeters!!, 0.01)
        assertFalse(mid.isReached)

        val done = RunTargetEvaluator.evaluate(target, 5_120.0, 1_520L, 297.0)
        assertNotNull(done)
        assertEquals(1.0f, done!!.progressFraction, 0.001f)
        assertEquals(0.0, done.remainingDistanceMeters!!, 0.01)
        assertTrue(done.isReached)
    }

    @Test
    fun evaluatesDurationTargetProgressAndCompletion() {
        val target = RunTarget.durationMinutes(30)
        val mid = RunTargetEvaluator.evaluate(target, 3_000.0, 900L, 300.0)
        assertNotNull(mid)
        assertEquals(0.5f, mid!!.progressFraction, 0.001f)
        assertEquals(900L, mid.remainingDurationSeconds)
        assertFalse(mid.isReached)

        val done = RunTargetEvaluator.evaluate(target, 6_000.0, 1_820L, 303.0)
        assertNotNull(done)
        assertEquals(1.0f, done!!.progressFraction, 0.001f)
        assertEquals(0L, done.remainingDurationSeconds)
        assertTrue(done.isReached)
    }

    @Test
    fun evaluatesPaceTargetAheadOnTargetAndBehind() {
        val target = RunTarget.pace(330) // 5:30 /km

        val waiting = RunTargetEvaluator.evaluate(target, 10.0, 5L, null)
        assertEquals(PaceTargetStatus.WAITING, waiting?.paceStatus)
        assertNull(waiting?.paceDeltaSecondsPerKm)

        val ahead = RunTargetEvaluator.evaluate(target, 1_000.0, 322L, 322.0)
        assertEquals(PaceTargetStatus.AHEAD, ahead?.paceStatus)
        assertEquals(-8, ahead?.paceDeltaSecondsPerKm)

        val onTarget = RunTargetEvaluator.evaluate(target, 1_000.0, 331L, 331.0)
        assertEquals(PaceTargetStatus.ON_TARGET, onTarget?.paceStatus)
        assertEquals(1, onTarget?.paceDeltaSecondsPerKm)

        val behind = RunTargetEvaluator.evaluate(target, 1_000.0, 345L, 345.0)
        assertEquals(PaceTargetStatus.BEHIND, behind?.paceStatus)
        assertEquals(15, behind?.paceDeltaSecondsPerKm)
    }

    @Test
    fun fromRawSanitizesInvalidTargetToNone() {
        assertFalse(RunTarget.fromRaw("DISTANCE_KM", 0.0, 0L, 0).isActive)
        assertFalse(RunTarget.fromRaw("UNKNOWN", 5_000.0, 0L, 0).isActive)
        assertTrue(RunTarget.fromRaw("PACE_SECONDS_PER_KM", 0.0, 0L, 330).isActive)
    }
}
