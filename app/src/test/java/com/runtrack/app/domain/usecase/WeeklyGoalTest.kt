package com.runtrack.app.domain.usecase

import org.junit.Assert.*
import org.junit.Test

class WeeklyGoalTest {
    @Test fun acceptsDecimalDistanceOnly() {
        assertEquals(12.25, WeeklyGoal.parse("12,25"))
        assertEquals(0.01, WeeklyGoal.parse("0.01"))
        listOf("", "0", "-1", "1.234", "NaN", "1000", "1e2").forEach {
            assertNull(WeeklyGoal.parse(it))
        }
    }

    @Test fun progressIsBounded() {
        assertEquals(0f, WeeklyGoal.progress(2.0, 0.0), 0f)
        assertEquals(0.5f, WeeklyGoal.progress(5.0, 10.0), 0f)
        assertEquals(1f, WeeklyGoal.progress(15.0, 10.0), 0f)
    }
}
