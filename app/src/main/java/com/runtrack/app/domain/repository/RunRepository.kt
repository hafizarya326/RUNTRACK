package com.runtrack.app.domain.repository

import com.runtrack.app.domain.model.RunRouteSummary
import com.runtrack.app.domain.model.RunSession
import com.runtrack.app.domain.model.RunStatistics
import com.runtrack.app.domain.model.RunStatus
import com.runtrack.app.domain.model.TrackPoint
import com.runtrack.app.domain.model.RunTarget
import com.runtrack.app.domain.model.UserSettings
import kotlinx.coroutines.flow.Flow

interface RunRepository {
    fun observeFinishedRuns(): Flow<List<RunSession>>
    fun observeRecentExploreRoutes(limit: Int = DEFAULT_EXPLORE_LIMIT): Flow<List<RunRouteSummary>>
    fun observeRunById(runId: Long): Flow<RunSession?>
    suspend fun getRunById(runId: Long): RunSession?
    fun observeTrackPoints(runId: Long): Flow<List<TrackPoint>>
    suspend fun getTrackPoints(runId: Long): List<TrackPoint>
    fun observeUnfinishedRun(): Flow<RunSession?>
    suspend fun getLatestUnfinishedRun(): RunSession?
    suspend fun countTrackPoints(runId: Long): Int
    fun observeStatistics(): Flow<RunStatistics>
    fun observeUserSettings(): Flow<UserSettings>

    suspend fun activeTarget(startTimeMillis: Long): RunTarget
    suspend fun createActiveRun(startTimeMillis: Long, defaultName: String, target: RunTarget = RunTarget.none()): Long
    suspend fun insertTrackPointsBatch(runId: Long, points: List<TrackPoint>)
    suspend fun updateActiveRunProgress(
        runId: Long,
        distanceMeters: Double,
        durationSeconds: Long,
        averagePace: Double,
        averageSpeed: Double,
        calories: Int?,
        status: RunStatus,
        points: List<TrackPoint> = emptyList()
    )
    suspend fun finalizeRun(run: RunSession)
    suspend fun updateRunDetails(runId: Long, name: String, notes: String?)
    suspend fun deleteFinishedRun(runId: Long): Boolean
    suspend fun discardUnfinishedRun(runId: Long): Boolean
    suspend fun updateWeeklyGoal(km: Double?)
    suspend fun updateUserSettings(transform: (UserSettings) -> UserSettings)

    companion object {
        const val DEFAULT_EXPLORE_LIMIT = 50
    }
}
