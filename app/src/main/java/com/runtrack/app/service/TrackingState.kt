package com.runtrack.app.service

import android.os.SystemClock
import com.runtrack.app.core.location.GpsSignalStrength
import com.runtrack.app.core.location.LocationSample
import com.runtrack.app.core.location.LocationUtils
import com.runtrack.app.domain.model.RunTarget
import com.runtrack.app.domain.model.RunTargetType
import com.runtrack.app.domain.model.TrackPoint
import com.runtrack.app.domain.model.UserSettings
import com.runtrack.app.domain.usecase.CalculateDistance
import com.runtrack.app.domain.usecase.CalculatePace
import com.runtrack.app.domain.usecase.CalculateSpeed
import com.runtrack.app.domain.usecase.GpsFilterResult
import com.runtrack.app.domain.usecase.GpsNoiseFilter
import com.runtrack.app.domain.usecase.SaveRun
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class TrackingSessionStatus {
    IDLE,
    RUNNING,
    PAUSED,
    FINISHED
}

enum class TrackingError {
    NONE,
    MISSING_PERMISSION,
    GPS_DISABLED,
    PROVIDER_FAILURE,
    FOREGROUND_START_FAILED,
    DATABASE_FAILURE
}

data class TrackingState(
    val status: TrackingSessionStatus = TrackingSessionStatus.IDLE,
    val activeRunId: Long? = null,
    val finishedRunId: Long? = null,
    val startTimeEpochMs: Long = 0L,
    val endTimeEpochMs: Long = 0L,
    val durationSeconds: Long = 0L,
    val distanceMeters: Double = 0.0,
    val averagePaceSecondsPerKm: Double? = null,
    val currentPaceSecondsPerKm: Double? = null,
    val bestPaceSecondsPerKm: Double? = null,
    val averageSpeedKmh: Double = 0.0,
    val currentSpeedKmh: Double? = null,
    val elevationGainMeters: Double? = null,
    val estimatedCalories: Int? = null,
    val segmentIndex: Int = 0,
    val recordedPointsCount: Int = 0,
    val filteredOutPointsCount: Int = 0,
    val activeRoutePoints: List<TrackPoint> = emptyList(),
    val latestPoint: TrackPoint? = null,
    val latestAccuracyMeters: Float? = null,
    val gpsSignalStrength: GpsSignalStrength = GpsSignalStrength.UNAVAILABLE,
    val gpsIntervalSeconds: Int = UserSettings.DEFAULT_GPS_INTERVAL_SECONDS,
    val isAutoPaused: Boolean = false,
    val activeTarget: RunTarget = RunTarget.none(),
    val isTargetReached: Boolean = false,
    val error: TrackingError = TrackingError.NONE
) {
    val isActiveSession: Boolean
        get() = status == TrackingSessionStatus.RUNNING || status == TrackingSessionStatus.PAUSED
}

data class LocationUpdateOutcome(
    val state: TrackingState,
    val acceptedPoint: TrackPoint?
)

/**
 * Pure, deterministic tracking session state machine.
 * Uses elapsedRealtime (monotonic clock) for active duration (ATURAN.md Bagian 8.2.3),
 * increments segmentIndex on every Resume & Recovery (ATURAN.md Bagian 8.2.4 & 14.3),
 * and runs all incoming GPS points through GpsNoiseFilter & domain use cases.
 */
class TrackingSessionMachine(
    private val elapsedRealtimeProvider: () -> Long = { SystemClock.elapsedRealtime() },
    private val wallClockProvider: () -> Long = { System.currentTimeMillis() },
    private val gpsNoiseFilter: GpsNoiseFilter = GpsNoiseFilter(),
    private val calculateDistance: CalculateDistance = CalculateDistance(),
    private val calculatePace: CalculatePace = CalculatePace(),
    private val calculateSpeed: CalculateSpeed = CalculateSpeed()
) {
    private var accumulatedActiveMs: Long = 0L
    private var activeSegmentStartElapsedMs: Long? = null
    private var userWeightKg: Double? = null
    private var totalDistanceMeters: Double = 0.0
    private var filteredOutCount: Int = 0
    private val validPoints = mutableListOf<TrackPoint>()
    private var currentState: TrackingState = TrackingState()

    val state: TrackingState
        get() = currentState

    val currentWeightKg: Double?
        get() = userWeightKg

    fun snapshotPoints(): List<TrackPoint> = validPoints.toList()

    fun start(
        gpsIntervalSeconds: Int,
        weightKg: Double? = null,
        runId: Long? = null,
        target: RunTarget = RunTarget.none()
    ): TrackingState {
        accumulatedActiveMs = 0L
        activeSegmentStartElapsedMs = elapsedRealtimeProvider()
        userWeightKg = weightKg
        totalDistanceMeters = 0.0
        filteredOutCount = 0
        validPoints.clear()
        val sanitizedTarget = if (target.isActive) target else RunTarget.none()

        currentState = TrackingState(
            status = TrackingSessionStatus.RUNNING,
            activeRunId = runId,
            finishedRunId = null,
            startTimeEpochMs = wallClockProvider(),
            endTimeEpochMs = 0L,
            durationSeconds = 0L,
            distanceMeters = 0.0,
            averagePaceSecondsPerKm = null,
            currentPaceSecondsPerKm = null,
            bestPaceSecondsPerKm = null,
            averageSpeedKmh = 0.0,
            currentSpeedKmh = null,
            elevationGainMeters = null,
            estimatedCalories = calculateSpeed.estimateCalories(weightKg, 0.0),
            segmentIndex = 0,
            recordedPointsCount = 0,
            filteredOutPointsCount = 0,
            latestPoint = null,
            latestAccuracyMeters = null,
            gpsSignalStrength = GpsSignalStrength.UNAVAILABLE,
            gpsIntervalSeconds = gpsIntervalSeconds,
            isAutoPaused = false,
            activeTarget = sanitizedTarget,
            isTargetReached = false,
            error = TrackingError.NONE
        )
        return currentState
    }

    fun markTargetReached(): TrackingState {
        if (!currentState.activeTarget.isActive || currentState.isTargetReached) return currentState
        currentState = currentState.copy(isTargetReached = true)
        return currentState
    }

    /**
     * Memulihkan sesi yang terhenti dari Room lalu melanjutkannya pada segmentIndex baru (+1)
     * agar tidak ada garis lurus atau lonjakan jarak melintasi jeda force-close (ATURAN.md 8.3 & 14.3).
     */
    fun restoreAndResume(
        runId: Long,
        startTimeEpochMs: Long,
        savedDurationSeconds: Long,
        savedPoints: List<TrackPoint>,
        gpsIntervalSeconds: Int,
        weightKg: Double?,
        target: RunTarget = RunTarget.none()
    ): TrackingState {
        validPoints.clear()
        validPoints.addAll(savedPoints)
        userWeightKg = weightKg
        filteredOutCount = 0

        val pointsDurationSec = SaveRun.computeActiveDurationFromPoints(savedPoints)
        val restoredDurationSec = maxOf(savedDurationSeconds, pointsDurationSec).coerceAtLeast(0L)
        accumulatedActiveMs = restoredDurationSec * MILLIS_PER_SECOND
        activeSegmentStartElapsedMs = elapsedRealtimeProvider()
        totalDistanceMeters = calculateDistance(savedPoints)

        val nextSegment = (savedPoints.maxOfOrNull { it.segmentIndex } ?: -1) + 1

        currentState = TrackingState(
            status = TrackingSessionStatus.RUNNING,
            activeRunId = runId,
            finishedRunId = null,
            startTimeEpochMs = startTimeEpochMs,
            endTimeEpochMs = 0L,
            durationSeconds = restoredDurationSec,
            activeTarget = target,
            isTargetReached = (target.type == RunTargetType.DISTANCE_KM && totalDistanceMeters >= target.distanceMeters) ||
                (target.type == RunTargetType.DURATION_MINUTES && restoredDurationSec >= target.durationSeconds),
            distanceMeters = totalDistanceMeters,
            averagePaceSecondsPerKm = calculatePace.averagePaceSecondsPerKm(totalDistanceMeters, restoredDurationSec),
            currentPaceSecondsPerKm = null,
            bestPaceSecondsPerKm = calculatePace.bestPaceSecondsPerKm(savedPoints),
            averageSpeedKmh = calculateSpeed.averageSpeedKmh(totalDistanceMeters, restoredDurationSec),
            currentSpeedKmh = null,
            elevationGainMeters = calculateDistance.calculateElevationGainMeters(savedPoints),
            estimatedCalories = calculateSpeed.estimateCalories(weightKg, totalDistanceMeters),
            segmentIndex = nextSegment,
            recordedPointsCount = savedPoints.size,
            filteredOutPointsCount = 0,
            activeRoutePoints = savedPoints.toList(),
            latestPoint = savedPoints.lastOrNull(),
            latestAccuracyMeters = savedPoints.lastOrNull()?.accuracy,
            gpsSignalStrength = LocationUtils.classifySignal(savedPoints.lastOrNull()?.accuracy),
            gpsIntervalSeconds = gpsIntervalSeconds,
            isAutoPaused = false,
            error = TrackingError.NONE
        )
        return currentState
    }

    fun attachRunId(runId: Long): TrackingState {
        currentState = currentState.copy(activeRunId = runId)
        return currentState
    }

    fun applyUserConfig(
        gpsIntervalSeconds: Int,
        weightKg: Double?
    ): TrackingState {
        userWeightKg = weightKg
        currentState = currentState.copy(
            gpsIntervalSeconds = gpsIntervalSeconds,
            estimatedCalories = calculateSpeed.estimateCalories(weightKg, totalDistanceMeters)
        )
        return currentState
    }

    fun pause(autoPaused: Boolean = false): TrackingState {
        if (currentState.status == TrackingSessionStatus.PAUSED) {
            if (currentState.isAutoPaused && !autoPaused) {
                currentState = currentState.copy(isAutoPaused = false)
            }
            return currentState
        }
        if (currentState.status != TrackingSessionStatus.RUNNING) return currentState
        val segmentStart = activeSegmentStartElapsedMs
        if (segmentStart != null) {
            val delta = (elapsedRealtimeProvider() - segmentStart).coerceAtLeast(0L)
            accumulatedActiveMs += delta
        }
        activeSegmentStartElapsedMs = null

        val durationSec = accumulatedActiveMs / MILLIS_PER_SECOND
        currentState = currentState.copy(
            status = TrackingSessionStatus.PAUSED,
            durationSeconds = durationSec,
            averagePaceSecondsPerKm = calculatePace.averagePaceSecondsPerKm(totalDistanceMeters, durationSec),
            currentPaceSecondsPerKm = null,
            averageSpeedKmh = calculateSpeed.averageSpeedKmh(totalDistanceMeters, durationSec),
            currentSpeedKmh = null,
            isAutoPaused = autoPaused,
            error = TrackingError.NONE
        )
        return currentState
    }

    fun resume(): TrackingState {
        if (currentState.status != TrackingSessionStatus.PAUSED) return currentState
        activeSegmentStartElapsedMs = elapsedRealtimeProvider()

        currentState = currentState.copy(
            status = TrackingSessionStatus.RUNNING,
            segmentIndex = currentState.segmentIndex + 1,
            isAutoPaused = false,
            error = TrackingError.NONE
        )
        return currentState
    }

    private fun segmentPace(timestamp: Long): Double? {
        if (validPoints.lastOrNull()?.segmentIndex != currentState.segmentIndex) return null
        return calculatePace.currentPaceSecondsPerKm(validPoints, timestamp)
    }

    fun tick(): TrackingState {
        if (currentState.status != TrackingSessionStatus.RUNNING) return currentState
        val durationSec = computeCurrentActiveElapsedMs() / MILLIS_PER_SECOND
        val currentPace = segmentPace(wallClockProvider()
        )
        currentState = currentState.copy(
            durationSeconds = durationSec,
            averagePaceSecondsPerKm = calculatePace.averagePaceSecondsPerKm(totalDistanceMeters, durationSec),
            currentPaceSecondsPerKm = currentPace,
            averageSpeedKmh = calculateSpeed.averageSpeedKmh(totalDistanceMeters, durationSec),
            currentSpeedKmh = calculateSpeed.currentSpeedKmh(currentPace)
        )
        return currentState
    }

    fun onLocationSample(sample: LocationSample): TrackingState =
        processLocationSample(sample).state

    fun processLocationSample(sample: LocationSample): LocationUpdateOutcome {
        if (currentState.status != TrackingSessionStatus.RUNNING) {
            return LocationUpdateOutcome(currentState, null)
        }

        val candidate = TrackPoint(
            latitude = sample.latitude,
            longitude = sample.longitude,
            altitude = sample.altitude,
            hasAltitude = sample.hasAltitude,
            timestamp = sample.timestamp,
            accuracy = sample.accuracy,
            speed = sample.speed,
            segmentIndex = currentState.segmentIndex
        )
        val durationSec = computeCurrentActiveElapsedMs() / MILLIS_PER_SECOND
        val signalStrength = LocationUtils.classifySignal(sample.accuracy)

        return when (val result = gpsNoiseFilter.evaluate(candidate, validPoints.lastOrNull())) {
            is GpsFilterResult.Rejected -> {
                filteredOutCount++
                val currentPace = segmentPace(sample.timestamp)
                currentState = currentState.copy(
                    durationSeconds = durationSec,
                    currentPaceSecondsPerKm = currentPace,
                    currentSpeedKmh = calculateSpeed.currentSpeedKmh(currentPace),
                    filteredOutPointsCount = filteredOutCount,
                    latestAccuracyMeters = sample.accuracy,
                    gpsSignalStrength = signalStrength,
                    error = TrackingError.NONE
                )
                LocationUpdateOutcome(currentState, null)
            }
            is GpsFilterResult.Accepted -> {
                validPoints.add(result.point)
                totalDistanceMeters += result.distanceDeltaMeters

                val currentPace = segmentPace(result.point.timestamp)
                currentState = currentState.copy(
                    durationSeconds = durationSec,
                    distanceMeters = totalDistanceMeters,
                    averagePaceSecondsPerKm = calculatePace.averagePaceSecondsPerKm(totalDistanceMeters, durationSec),
                    currentPaceSecondsPerKm = currentPace,
                    bestPaceSecondsPerKm = calculatePace.bestPaceSecondsPerKm(validPoints),
                    averageSpeedKmh = calculateSpeed.averageSpeedKmh(totalDistanceMeters, durationSec),
                    currentSpeedKmh = calculateSpeed.currentSpeedKmh(currentPace),
                    elevationGainMeters = calculateDistance.calculateElevationGainMeters(validPoints),
                    estimatedCalories = calculateSpeed.estimateCalories(userWeightKg, totalDistanceMeters),
                    recordedPointsCount = validPoints.size,
                    filteredOutPointsCount = filteredOutCount,
                    activeRoutePoints = validPoints.toList(),
                    latestPoint = result.point,
                    latestAccuracyMeters = sample.accuracy,
                    gpsSignalStrength = signalStrength,
                    error = TrackingError.NONE
                )
                LocationUpdateOutcome(currentState, result.point)
            }
        }
    }

    suspend fun finishAfterSave(save: suspend () -> Unit): TrackingState {
        check(currentState.activeRunId != null)
        pause()
        return try {
            save()
            finish()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            onError(TrackingError.DATABASE_FAILURE)
        }
    }

    fun finish(): TrackingState {
        if (!currentState.isActiveSession) return currentState
        if (currentState.status == TrackingSessionStatus.RUNNING) {
            val segmentStart = activeSegmentStartElapsedMs
            if (segmentStart != null) {
                accumulatedActiveMs += (elapsedRealtimeProvider() - segmentStart).coerceAtLeast(0L)
            }
            activeSegmentStartElapsedMs = null
        }

        val durationSec = accumulatedActiveMs / MILLIS_PER_SECOND
        val recomputedDistance = calculateDistance(validPoints)
        totalDistanceMeters = recomputedDistance

        currentState = currentState.copy(
            status = TrackingSessionStatus.FINISHED,
            finishedRunId = currentState.activeRunId,
            activeRunId = null,
            endTimeEpochMs = wallClockProvider(),
            durationSeconds = durationSec,
            distanceMeters = recomputedDistance,
            averagePaceSecondsPerKm = calculatePace.averagePaceSecondsPerKm(recomputedDistance, durationSec),
            currentPaceSecondsPerKm = null,
            bestPaceSecondsPerKm = calculatePace.bestPaceSecondsPerKm(validPoints),
            averageSpeedKmh = calculateSpeed.averageSpeedKmh(recomputedDistance, durationSec),
            currentSpeedKmh = null,
            elevationGainMeters = calculateDistance.calculateElevationGainMeters(validPoints),
            estimatedCalories = calculateSpeed.estimateCalories(userWeightKg, recomputedDistance),
            isAutoPaused = false,
            error = TrackingError.NONE
        )
        return currentState
    }

    fun onError(error: TrackingError): TrackingState {
        currentState = currentState.copy(error = error)
        return currentState
    }

    fun reset(): TrackingState {
        accumulatedActiveMs = 0L
        activeSegmentStartElapsedMs = null
        userWeightKg = null
        totalDistanceMeters = 0.0
        filteredOutCount = 0
        validPoints.clear()
        currentState = TrackingState()
        return currentState
    }

    private fun computeCurrentActiveElapsedMs(): Long {
        val segmentStart = activeSegmentStartElapsedMs ?: return accumulatedActiveMs
        val delta = (elapsedRealtimeProvider() - segmentStart).coerceAtLeast(0L)
        return accumulatedActiveMs + delta
    }

    companion object {
        private const val MILLIS_PER_SECOND = 1_000L
    }
}

/**
 * Shared reactive state holder owned by AppContainer, written exclusively by TrackingService
 * and observed read-only by ViewModels/UI (ATURAN.md Bagian 3.3 & 8.2.1).
 */
class TrackingStateHolder {
    private val mutableState = MutableStateFlow(TrackingState())
    val state: StateFlow<TrackingState> = mutableState.asStateFlow()

    internal fun update(newState: TrackingState) {
        mutableState.value = newState
    }

    fun clearFinishedSession() {
        if (mutableState.value.status == TrackingSessionStatus.FINISHED) {
            mutableState.value = TrackingState()
        }
    }
}
