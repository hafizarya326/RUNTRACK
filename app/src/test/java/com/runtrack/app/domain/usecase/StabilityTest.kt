package com.runtrack.app.domain.usecase

import com.runtrack.app.domain.model.PrCategory
import com.runtrack.app.domain.model.TrackPoint
import org.junit.Assert.*
import org.junit.Test

class StabilityTest {
    private fun point(meters: Int, seconds: Long, segment: Int = 0) = TrackPoint(
        0.0, Math.toDegrees(meters / 6371000.0), 0.0, false, seconds * 1000, 3f, 3f, segment
    )

    @Test fun weeklyPercentDoesNotTruncateBinaryRoundingOrCompleteEarly() {
        for (n in 0..100) assertEquals(n, WeeklyGoal.percent(n.toDouble(), 100.0))
        assertEquals(99, WeeklyGoal.percent(99.99999999, 100.0))
        assertEquals(100, WeeklyGoal.percent(10.1, 10.0))
        assertEquals(0, WeeklyGoal.percent(Double.NaN, 10.0))
    }

    @Test fun repeatedStationaryDriftDoesNotResume() {
        for (hasSpeed in listOf(true, false)) {
            val detector = AutoPauseDetector()
            detector.onSample(0.0, 0.0, 4f, 0f, hasSpeed, 0, 20.0, false)
            assertEquals(AutoPauseDecision.AUTO_PAUSE,
                detector.onSample(0.0, 0.0, 4f, 0f, hasSpeed, 5000, 20.0, false))
            for (time in 6L..10L) assertEquals(AutoPauseDecision.NONE,
                detector.onSample(0.0, 0.0002, 4f, 0f, hasSpeed, time * 1000, 20.0, true))
        }
    }

    @Test fun unevenTenKilometersUsesActualFastHalf() {
        val times = CalculatePace().recordTimes(listOf(point(0, 0), point(5000, 1200), point(10000, 3600)))
        assertEquals(1200.0, times.getValue(PrCategory.FASTEST_5K), 0.001)
        assertEquals(3600.0, times.getValue(PrCategory.FASTEST_10K), 0.001)
        assertEquals(240.0, times.getValue(PrCategory.FASTEST_1K), 0.001)
    }

    @Test fun slidingWindowInterpolatesInsideStepsAndExcludesPause() {
        val times = CalculatePace().recordTimes(listOf(
            point(0, 0), point(700, 350), point(1200, 450), point(9000, 3600, 1), point(9800, 3840, 1)
        ))
        assertEquals(250.0, times.getValue(PrCategory.FASTEST_1K), 0.001)
        assertNull(times[PrCategory.FASTEST_5K])
        assertTrue(CalculatePace().recordTimes(emptyList()).isEmpty())
    }
}
