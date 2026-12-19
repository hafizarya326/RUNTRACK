package com.runtrack.app.domain.usecase

import com.runtrack.app.domain.model.RunRouteSummary
import com.runtrack.app.domain.model.RunSession
import com.runtrack.app.domain.model.RunStatistics
import com.runtrack.app.domain.model.RunStatus
import com.runtrack.app.domain.model.TrackPoint
import com.runtrack.app.domain.model.RunTarget
import com.runtrack.app.domain.model.UserSettings
import com.runtrack.app.domain.repository.RunRepository
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SaveRunTest {

    @Test fun startPassesDistanceTargetForRecovery() = runBlocking {
        val repo = FakeRunRepository()
        val target = RunTarget.distanceKm(5.0)
        SaveRun(repo).startNewRun(1000L, target)
        assertEquals(target, repo.activeTarget(1000L))
    }

    private val zone = ZoneId.of("Asia/Jakarta")

    private class FakeRunRepository : RunRepository {
        private var nextId = 1L
        val runs = MutableStateFlow<List<RunSession>>(emptyList())
        val pointsByRun = mutableMapOf<Long, MutableList<TrackPoint>>()
        val settings = MutableStateFlow(UserSettings())

        override fun observeFinishedRuns(): Flow<List<RunSession>> =
            runs.map { list -> list.filter { it.status == RunStatus.FINISHED }.sortedByDescending { it.startTime } }

        override fun observeRecentExploreRoutes(limit: Int): Flow<List<RunRouteSummary>> =
            observeFinishedRuns().map { list ->
                list.take(limit).map { run ->
                    val pts = pointsByRun[run.id].orEmpty()
                    RunRouteSummary(
                        run = run,
                        startPoint = pts.firstOrNull(),
                        endPoint = pts.lastOrNull(),
                        segments = pts.groupBy { it.segmentIndex }.toSortedMap().values.toList()
                    )
                }
            }

        override fun observeRunById(runId: Long): Flow<RunSession?> =
            runs.map { list -> list.firstOrNull { it.id == runId } }

        override suspend fun getRunById(runId: Long): RunSession? =
            runs.value.firstOrNull { it.id == runId }

        override fun observeTrackPoints(runId: Long): Flow<List<TrackPoint>> =
            runs.map { pointsByRun[runId].orEmpty() }

        override suspend fun getTrackPoints(runId: Long): List<TrackPoint> =
            pointsByRun[runId].orEmpty()

        override fun observeUnfinishedRun(): Flow<RunSession?> =
            runs.map { list -> list.firstOrNull { it.status != RunStatus.FINISHED } }

        override suspend fun getLatestUnfinishedRun(): RunSession? =
            runs.value.firstOrNull { it.status != RunStatus.FINISHED }

        override suspend fun countTrackPoints(runId: Long): Int =
            pointsByRun[runId]?.size ?: 0

        override fun observeStatistics(): Flow<RunStatistics> =
            throw UnsupportedOperationException("Not used in SaveRunTest")

        override fun observeUserSettings(): Flow<UserSettings> = settings

        private var savedTarget = RunTarget.none()
        override suspend fun activeTarget(startTimeMillis: Long) = savedTarget
        override suspend fun createActiveRun(startTimeMillis: Long, defaultName: String, target: RunTarget): Long {
            savedTarget = target
            val id = nextId++
            runs.value = runs.value + RunSession(
                id = id,
                startTime = startTimeMillis,
                endTime = 0L,
                distanceMeters = 0.0,
                durationSeconds = 0L,
                averagePace = 0.0,
                averageSpeed = 0.0,
                calories = null,
                status = RunStatus.RUNNING,
                name = defaultName,
                notes = null
            )
            return id
        }

        override suspend fun insertTrackPointsBatch(runId: Long, points: List<TrackPoint>) {
            pointsByRun.getOrPut(runId) { mutableListOf() }.addAll(points)
        }

        override suspend fun updateActiveRunProgress(
            runId: Long,
            distanceMeters: Double,
            durationSeconds: Long,
            averagePace: Double,
            averageSpeed: Double,
            calories: Int?,
            status: RunStatus,
            points: List<TrackPoint>
        ) {
            insertTrackPointsBatch(runId, points)
            runs.value = runs.value.map {
                if (it.id == runId) {
                    it.copy(
                        distanceMeters = distanceMeters,
                        durationSeconds = durationSeconds,
                        averagePace = averagePace,
                        averageSpeed = averageSpeed,
                        calories = calories,
                        status = status
                    )
                } else it
            }
        }

        override suspend fun finalizeRun(run: RunSession) {
            runs.value = runs.value.map { if (it.id == run.id) run else it }
        }

        override suspend fun updateRunDetails(runId: Long, name: String, notes: String?) {
            runs.value = runs.value.map { if (it.id == runId) it.copy(name = name, notes = notes) else it }
        }

        override suspend fun deleteFinishedRun(runId: Long): Boolean {
            val target = runs.value.firstOrNull { it.id == runId && it.status == RunStatus.FINISHED }
                ?: return false
            runs.value = runs.value - target
            pointsByRun.remove(runId)
            return true
        }

        override suspend fun discardUnfinishedRun(runId: Long): Boolean {
            val target = runs.value.firstOrNull { it.id == runId && it.status != RunStatus.FINISHED }
                ?: return false
            runs.value = runs.value - target
            pointsByRun.remove(runId)
            return true
        }

        override suspend fun updateWeeklyGoal(km: Double?) {
            settings.value = settings.value.copy(weeklyGoalKm = km)
        }

        override suspend fun updateUserSettings(transform: (UserSettings) -> UserSettings) {
            settings.value = transform(settings.value)
        }
    }

    @Test
    fun startNewRun_createsRunningRowWithDefaultIndonesianName() = runBlocking {
        val repo = FakeRunRepository()
        // 2026-12-13T06:30:00+07:00
        val morningMs = 1797118200000L
        val saveRun = SaveRun(repo, zoneId = zone, nowProvider = { morningMs })

        val id = saveRun.startNewRun(morningMs)
        val created = repo.getRunById(id)

        assertNotNull(created)
        assertEquals(RunStatus.RUNNING, created?.status)
        assertEquals(0L, created?.endTime)
        assertEquals("Lari Pagi", created?.name)
        assertNull(created?.calories)
    }

    @Test
    fun finalizeRecoveredRun_recomputesDistanceDurationAndNullableCaloriesFromSavedPoints() = runBlocking {
        val repo = FakeRunRepository()
        val startMs = 1797118200000L
        val saveRun = SaveRun(repo, zoneId = zone, nowProvider = { startMs + 600_000L })

        val runId = saveRun.startNewRun(startMs)
        // Segmen 0: ~100 m dalam 30 detik; Pause 120 detik & pindah 2 km; Segmen 1: ~100 m dalam 30 detik
        repo.insertTrackPointsBatch(
            runId,
            listOf(
                TrackPoint(-6.2000, 106.8000, 50.0, true, startMs, 6f, 3f, segmentIndex = 0),
                TrackPoint(-6.1991, 106.8000, 55.0, true, startMs + 30_000L, 6f, 3f, segmentIndex = 0),
                TrackPoint(-6.1810, 106.8000, 55.0, true, startMs + 150_000L, 6f, 3f, segmentIndex = 1),
                TrackPoint(-6.1801, 106.8000, 60.0, true, startMs + 180_000L, 6f, 3f, segmentIndex = 1)
            )
        )

        // Berat belum diisi -> calories wajib null
        val recovered = saveRun.finalizeRecoveredRun(runId)

        assertNotNull(recovered)
        assertEquals(RunStatus.FINISHED, recovered?.status)
        assertEquals(60L, recovered?.durationSeconds) // 30s + 30s (tanpa 120s pause)
        assertEquals(200.15, recovered?.distanceMeters ?: 0.0, 1.5)
        assertNull(recovered?.calories)
    }

    @Test
    fun updateMetadata_enforcesLimitsAndNeverModifiesTrackPoints() = runBlocking {
        val repo = FakeRunRepository()
        val startMs = 1797118200000L
        val saveRun = SaveRun(repo, zoneId = zone)
        val runId = saveRun.startNewRun(startMs)
        val originalPoints = listOf(
            TrackPoint(-6.2000, 106.8000, 40.0, true, startMs, 6f, 3f, segmentIndex = 0)
        )
        repo.insertTrackPointsBatch(runId, originalPoints)

        // Nama kosong -> fallback default waktu lari
        saveRun.updateMetadata(runId, "   ", "  Catatan lari  ")
        assertEquals("Lari Pagi", repo.getRunById(runId)?.name)
        assertEquals("Catatan lari", repo.getRunById(runId)?.notes)

        // Nama & catatan terlalu panjang -> di-clamp 60 & 500
        saveRun.updateMetadata(runId, "X".repeat(100), "Y".repeat(650))
        assertEquals(UserSettings.MAX_ACTIVITY_NAME_LENGTH, repo.getRunById(runId)?.name?.length)
        assertEquals(UserSettings.MAX_ACTIVITY_NOTES_LENGTH, repo.getRunById(runId)?.notes?.length)

        // Track points mentah tetap identik
        assertEquals(originalPoints, repo.getTrackPoints(runId))
    }

    @Test
    fun deleteFinishedRun_rejectsUnfinishedAndDeletesFinishedWithCascade() = runBlocking {
        val repo = FakeRunRepository()
        val startMs = 1797118200000L
        val saveRun = SaveRun(repo, zoneId = zone)
        val runId = saveRun.startNewRun(startMs)

        // Masih RUNNING -> deleteFinishedRun harus gagal (ATURAN.md Bagian 7.6)
        assertFalse(saveRun.deleteFinishedRun(runId))

        // Selesaikan lalu hapus -> berhasil
        saveRun.finishActiveRun(
            runId = runId,
            startTimeMillis = startMs,
            endTimeMillis = startMs + 60_000L,
            activeDurationSeconds = 60L,
            validPoints = emptyList(),
            weightKg = 68.0
        )
        assertTrue(saveRun.deleteFinishedRun(runId))
        assertNull(repo.getRunById(runId))
    }
}
