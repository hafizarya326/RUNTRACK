package com.runtrack.app.feature.map

import com.runtrack.app.domain.model.RunRouteSummary
import com.runtrack.app.domain.model.RunSession
import com.runtrack.app.domain.model.RunStatus
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class ExploreViewModelTest {

    private val fixedZone = ZoneId.of("Asia/Jakarta")
    private val fixedNow = 1797134400000L // Minggu 2026-12-13T11:00:00+07:00
    private val dayMs = 86_400_000L

    private fun route(id: Long, startTime: Long): RunRouteSummary =
        RunRouteSummary(
            run = RunSession(
                id = id,
                startTime = startTime,
                endTime = startTime + 1_800_000L,
                distanceMeters = 5_000.0,
                durationSeconds = 1_800L,
                averagePace = 360.0,
                averageSpeed = 10.0,
                calories = null,
                status = RunStatus.FINISHED,
                name = "Lari #$id",
                notes = null
            ),
            startPoint = null,
            endPoint = null,
            segments = emptyList()
        )

    @Test
    fun filterByTimeRange_filtersWeekMonthAndAllAccurately() {
        val routes = listOf(
            route(1L, fixedNow - 2 * 3_600_000L),  // Hari ini (minggu ini & bulan ini)
            route(2L, fixedNow - 8 * dayMs),       // 5 Des 2026 (bulan ini, bukan minggu ini)
            route(3L, fixedNow - 25 * dayMs)       // 18 Nov 2026 (bulan lalu)
        )

        val week = ExploreViewModel.filterByTimeRange(routes, ExploreTimeFilter.THIS_WEEK, fixedNow, fixedZone)
        val month = ExploreViewModel.filterByTimeRange(routes, ExploreTimeFilter.THIS_MONTH, fixedNow, fixedZone)
        val all = ExploreViewModel.filterByTimeRange(routes, ExploreTimeFilter.ALL, fixedNow, fixedZone)

        assertEquals(listOf(1L), week.map { it.run.id })
        assertEquals(listOf(1L, 2L), month.map { it.run.id })
        assertEquals(listOf(1L, 2L, 3L), all.map { it.run.id })
    }
}
