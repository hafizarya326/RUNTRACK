package com.runtrack.app.domain.usecase

import com.runtrack.app.domain.model.RunSession
import com.runtrack.app.domain.model.RunStatus
import com.runtrack.app.domain.model.TrackPoint
import com.runtrack.app.domain.model.RunTarget
import com.runtrack.app.domain.model.UserSettings
import com.runtrack.app.domain.repository.RunRepository
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.first

/**
 * Use case murni Kotlin untuk memulai, menyimpan bertahap, menyelesaikan, memulihkan,
 * dan memperbarui metadata sesi lari (ATURAN.md Bagian 7, 8.3, 14.2, 14.6).
 */
class SaveRun(
    private val runRepository: RunRepository,
    private val calculateDistance: CalculateDistance = CalculateDistance(),
    private val calculatePace: CalculatePace = CalculatePace(),
    private val calculateSpeed: CalculateSpeed = CalculateSpeed(),
    private val zoneId: ZoneId = ZoneId.systemDefault(),
    private val nowProvider: () -> Long = { System.currentTimeMillis() }
) {

    suspend fun startNewRun(startTimeMillis: Long = nowProvider(), target: RunTarget = RunTarget.none()): Long {
        val defaultName = defaultRunNameForStartTime(startTimeMillis, zoneId)
        return runRepository.createActiveRun(
            startTimeMillis = startTimeMillis,
            defaultName = defaultName,
            target = target
        )
    }

    suspend fun finishActiveRun(
        runId: Long,
        startTimeMillis: Long,
        endTimeMillis: Long,
        activeDurationSeconds: Long,
        validPoints: List<TrackPoint>,
        weightKg: Double?
    ): RunSession {
        val existing = runRepository.getRunById(runId)
        val distanceMeters = calculateDistance(validPoints)
        val safeDuration = activeDurationSeconds.coerceAtLeast(0L)
        val avgPace = calculatePace.averagePaceSecondsPerKm(distanceMeters, safeDuration) ?: 0.0
        val avgSpeed = calculateSpeed.averageSpeedKmh(distanceMeters, safeDuration)
        val bestPace = calculatePace.bestPaceSecondsPerKm(validPoints)
        val elevationGain = calculateDistance.calculateElevationGainMeters(validPoints)
        val calories = calculateSpeed.estimateCalories(weightKg, distanceMeters)
        val runName = existing?.name?.takeIf { it.isNotBlank() }
            ?: defaultRunNameForStartTime(startTimeMillis, zoneId)

        val finished = RunSession(
            id = runId,
            startTime = startTimeMillis,
            endTime = endTimeMillis.coerceAtLeast(startTimeMillis),
            distanceMeters = distanceMeters,
            durationSeconds = safeDuration,
            averagePace = avgPace,
            averageSpeed = avgSpeed,
            bestPace = bestPace,
            elevationGainMeters = elevationGain,
            calories = calories,
            status = RunStatus.FINISHED,
            name = runName,
            notes = existing?.notes
        )
        runRepository.finalizeRun(finished)
        return finished
    }

    /**
     * Memulihkan sesi yang terhenti dengan pilihan "Selesaikan" (ATURAN.md Bagian 8.3):
     * menghitung ulang statistik dari track_points yang sudah tersimpan di Room.
     */
    suspend fun finalizeRecoveredRun(runId: Long): RunSession? {
        val existing = runRepository.getRunById(runId) ?: return null
        if (existing.status == RunStatus.FINISHED) return existing

        val savedPoints = runRepository.getTrackPoints(runId)
        val settings = runRepository.observeUserSettings().first()
        val distanceMeters = calculateDistance(savedPoints)
        val pointsDurationSeconds = computeActiveDurationFromPoints(savedPoints)
        val finalDurationSeconds = maxOf(existing.durationSeconds, pointsDurationSeconds).coerceAtLeast(0L)
        val avgPace = calculatePace.averagePaceSecondsPerKm(distanceMeters, finalDurationSeconds) ?: 0.0
        val avgSpeed = calculateSpeed.averageSpeedKmh(distanceMeters, finalDurationSeconds)
        val bestPace = calculatePace.bestPaceSecondsPerKm(savedPoints)
        val elevationGain = calculateDistance.calculateElevationGainMeters(savedPoints)
        val calories = calculateSpeed.estimateCalories(settings.weightKg, distanceMeters)
        val endTime = savedPoints.lastOrNull()?.timestamp?.coerceAtLeast(existing.startTime)
            ?: nowProvider().coerceAtLeast(existing.startTime)

        val finished = existing.copy(
            endTime = endTime,
            distanceMeters = distanceMeters,
            durationSeconds = finalDurationSeconds,
            averagePace = avgPace,
            averageSpeed = avgSpeed,
            bestPace = bestPace,
            elevationGainMeters = elevationGain,
            calories = calories,
            status = RunStatus.FINISHED,
            name = existing.name.ifBlank { defaultRunNameForStartTime(existing.startTime, zoneId) }
        )
        runRepository.finalizeRun(finished)
        return finished
    }

    suspend fun updateMetadata(runId: Long, rawName: String, rawNotes: String?) {
        val existing = runRepository.getRunById(runId) ?: return
        val trimmedName = rawName.trim().take(UserSettings.MAX_ACTIVITY_NAME_LENGTH)
        val safeName = trimmedName.ifEmpty { defaultRunNameForStartTime(existing.startTime, zoneId) }
        val safeNotes = rawNotes?.trim()
            ?.take(UserSettings.MAX_ACTIVITY_NOTES_LENGTH)
            ?.ifEmpty { null }
        runRepository.updateRunDetails(runId = runId, name = safeName, notes = safeNotes)
    }

    suspend fun discardUnfinishedRun(runId: Long): Boolean =
        runRepository.discardUnfinishedRun(runId)

    suspend fun deleteFinishedRun(runId: Long): Boolean =
        runRepository.deleteFinishedRun(runId)

    companion object {
        private const val MILLIS_PER_SECOND = 1_000L

        fun defaultRunNameForStartTime(
            startTimeMillis: Long,
            zoneId: ZoneId = ZoneId.systemDefault()
        ): String {
            val hour = Instant.ofEpochMilli(startTimeMillis).atZone(zoneId).hour
            return when (hour) {
                in 4..10 -> "Lari Pagi"
                in 11..14 -> "Lari Siang"
                in 15..18 -> "Lari Sore"
                else -> "Lari Malam"
            }
        }

        /**
         * Menghitung durasi aktif dari daftar track_points dengan menjumlahkan rentang waktu
         * tiap segmen terpisah (tidak pernah menyertakan jeda antar segmentIndex).
         */
        fun computeActiveDurationFromPoints(points: List<TrackPoint>): Long {
            if (points.size < 2) return 0L
            var totalActiveMs = 0L
            val bySegment = points.groupBy { it.segmentIndex }
            for (segmentPoints in bySegment.values) {
                if (segmentPoints.size < 2) continue
                val firstTs = segmentPoints.first().timestamp
                val lastTs = segmentPoints.last().timestamp
                if (lastTs > firstTs) {
                    totalActiveMs += (lastTs - firstTs)
                }
            }
            return totalActiveMs / MILLIS_PER_SECOND
        }
    }
}
