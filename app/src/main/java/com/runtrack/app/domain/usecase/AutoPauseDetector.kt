package com.runtrack.app.domain.usecase

import com.runtrack.app.core.util.DistanceCalculator
import kotlin.math.max

/**
 * Seluruh ambang batas deteksi Auto-Pause terpusat agar mudah dituning saat uji lapangan.
 */
object AutoPauseConfig {
    const val MIN_ACTIVE_DISTANCE_METERS = 15.0
    const val MAX_ACCURACY_METERS = GpsFilterConfig.MAX_ACCURACY_METERS
    const val STOP_SPEED_THRESHOLD_MPS = 0.8f
    const val RESUME_SPEED_THRESHOLD_MPS = 1.4f
    const val MAX_PLAUSIBLE_SPEED_MPS = 10.0f
    const val STOP_HOLD_DURATION_MS = 5_000L
    const val RECENT_SAMPLE_WINDOW_MS = 3_000L
    const val MOVEMENT_DISPLACEMENT_METERS = 4.0
    const val RESUME_DISPLACEMENT_METERS = 12.0
    const val RESUME_CONSECUTIVE_SAMPLES = 2
}

enum class AutoPauseDecision {
    NONE,
    AUTO_PAUSE,
    AUTO_RESUME
}

/**
 * Detektor Auto-Pause / Auto-Resume murni Kotlin berbasis kecepatan GPS dan perpindahan koordinat.
 * Menggunakan histeresis (jeda 5 detik berhenti untuk pause; 2 sampel bergerak beruntun untuk resume)
 * agar tidak memicu jeda/lanjut palsu akibat noise GPS atau berhenti sejenak di garis start.
 */
class AutoPauseDetector {

    private var lastSampleElapsedMs: Long? = null
    private var lastMovementElapsedMs: Long? = null
    private var movementAnchorLat: Double? = null
    private var movementAnchorLon: Double? = null
    private var pauseAnchorLat: Double? = null
    private var pauseAnchorLon: Double? = null
    private var previousDisplacement = 0.0
    private var consecutiveResumeMovingSamples: Int = 0

    fun reset() {
        lastSampleElapsedMs = null
        lastMovementElapsedMs = null
        movementAnchorLat = null
        movementAnchorLon = null
        pauseAnchorLat = null
        pauseAnchorLon = null
        consecutiveResumeMovingSamples = 0
    }

    /**
     * Dipanggil saat pengguna melanjutkan sesi secara manual agar diberi masa tenggang baru.
     */
    fun onManualResume(nowElapsedMs: Long) {
        lastMovementElapsedMs = nowElapsedMs
        lastSampleElapsedMs = null
        movementAnchorLat = null
        movementAnchorLon = null
        pauseAnchorLat = null
        pauseAnchorLon = null
        consecutiveResumeMovingSamples = 0
    }

    fun onSample(
        latitude: Double,
        longitude: Double,
        accuracyMeters: Float,
        speedMps: Float,
        hasSpeed: Boolean,
        nowElapsedMs: Long,
        totalDistanceMeters: Double,
        isAutoPaused: Boolean
    ): AutoPauseDecision {
        if (!DistanceCalculator.isValidCoordinate(latitude, longitude)) {
            return AutoPauseDecision.NONE
        }
        if (!accuracyMeters.isFinite() ||
            accuracyMeters <= 0f ||
            accuracyMeters > AutoPauseConfig.MAX_ACCURACY_METERS
        ) {
            return AutoPauseDecision.NONE
        }

        lastSampleElapsedMs = nowElapsedMs
        return if (!isAutoPaused) {
            evaluateWhileRunning(
                latitude = latitude,
                longitude = longitude,
                accuracyMeters = accuracyMeters,
                speedMps = speedMps,
                hasSpeed = hasSpeed,
                nowElapsedMs = nowElapsedMs,
                totalDistanceMeters = totalDistanceMeters
            )
        } else {
            evaluateWhileAutoPaused(
                latitude = latitude,
                longitude = longitude,
                accuracyMeters = accuracyMeters,
                speedMps = speedMps,
                hasSpeed = hasSpeed,
                nowElapsedMs = nowElapsedMs
            )
        }
    }

    /**
     * Memastikan transisi AUTO_PAUSE tetap presisi 5 detik saat interval GPS lebih lambat (3-5 detik),
     * namun tidak salah memicu jeda saat pelari masuk terowongan dan tidak ada sinyal GPS sama sekali.
     */
    fun onTimerTick(
        nowElapsedMs: Long,
        totalDistanceMeters: Double,
        isAutoPaused: Boolean
    ): AutoPauseDecision {
        if (isAutoPaused || totalDistanceMeters < AutoPauseConfig.MIN_ACTIVE_DISTANCE_METERS) {
            return AutoPauseDecision.NONE
        }
        val lastSample = lastSampleElapsedMs ?: return AutoPauseDecision.NONE
        val lastMove = lastMovementElapsedMs ?: return AutoPauseDecision.NONE
        val sampleIsRecent = (nowElapsedMs - lastSample) in 0L..AutoPauseConfig.RECENT_SAMPLE_WINDOW_MS
        if (sampleIsRecent && (nowElapsedMs - lastMove) >= AutoPauseConfig.STOP_HOLD_DURATION_MS) {
            pauseAnchorLat = movementAnchorLat
            pauseAnchorLon = movementAnchorLon
            consecutiveResumeMovingSamples = 0
            return AutoPauseDecision.AUTO_PAUSE
        }
        return AutoPauseDecision.NONE
    }

    private fun evaluateWhileRunning(
        latitude: Double,
        longitude: Double,
        accuracyMeters: Float,
        speedMps: Float,
        hasSpeed: Boolean,
        nowElapsedMs: Long,
        totalDistanceMeters: Double
    ): AutoPauseDecision {
        if (totalDistanceMeters < AutoPauseConfig.MIN_ACTIVE_DISTANCE_METERS) {
            lastMovementElapsedMs = nowElapsedMs
            movementAnchorLat = latitude
            movementAnchorLon = longitude
            return AutoPauseDecision.NONE
        }

        val anchorLat = movementAnchorLat
        val anchorLon = movementAnchorLon
        if (anchorLat == null || anchorLon == null) {
            movementAnchorLat = latitude
            movementAnchorLon = longitude
            lastMovementElapsedMs = nowElapsedMs
            return AutoPauseDecision.NONE
        }

        val displacementMeters = DistanceCalculator.haversineMeters(
            startLat = anchorLat,
            startLon = anchorLon,
            endLat = latitude,
            endLon = longitude
        )
        val minDisplacement = max(
            AutoPauseConfig.MOVEMENT_DISPLACEMENT_METERS,
            GpsFilterConfig.ACCURACY_JITTER_FACTOR * accuracyMeters.toDouble()
        )
        val isMoving = if (hasSpeed && speedMps.isFinite()) {
            speedMps >= AutoPauseConfig.STOP_SPEED_THRESHOLD_MPS ||
                displacementMeters >= AutoPauseConfig.RESUME_DISPLACEMENT_METERS
        } else {
            displacementMeters >= minDisplacement
        }

        if (isMoving) {
            lastMovementElapsedMs = nowElapsedMs
            movementAnchorLat = latitude
            movementAnchorLon = longitude
            return AutoPauseDecision.NONE
        }

        val lastMove = lastMovementElapsedMs ?: nowElapsedMs.also { lastMovementElapsedMs = it }
        return if ((nowElapsedMs - lastMove) >= AutoPauseConfig.STOP_HOLD_DURATION_MS) {
            pauseAnchorLat = latitude
            pauseAnchorLon = longitude
            consecutiveResumeMovingSamples = 0
            AutoPauseDecision.AUTO_PAUSE
        } else {
            AutoPauseDecision.NONE
        }
    }

    private fun evaluateWhileAutoPaused(
        latitude: Double,
        longitude: Double,
        accuracyMeters: Float,
        speedMps: Float,
        hasSpeed: Boolean,
        nowElapsedMs: Long
    ): AutoPauseDecision {
        val anchorLat = pauseAnchorLat
        val anchorLon = pauseAnchorLon
        if (anchorLat == null || anchorLon == null) {
            pauseAnchorLat = latitude
            pauseAnchorLon = longitude
            consecutiveResumeMovingSamples = 0
            return AutoPauseDecision.NONE
        }

        val displacementFromPause = DistanceCalculator.haversineMeters(
            startLat = anchorLat,
            startLon = anchorLon,
            endLat = latitude,
            endLon = longitude
        )
        val speedIndicatesResume = hasSpeed &&
            speedMps.isFinite() &&
            speedMps >= AutoPauseConfig.RESUME_SPEED_THRESHOLD_MPS &&
            speedMps <= AutoPauseConfig.MAX_PLAUSIBLE_SPEED_MPS
        val displacementIndicatesResume = displacementFromPause >= max(
            AutoPauseConfig.RESUME_DISPLACEMENT_METERS,
            accuracyMeters.toDouble()
        ) && displacementFromPause <= MAX_PLAUSIBLE_SINGLE_JUMP_METERS &&
            (!hasSpeed || !speedMps.isFinite()) &&
            (consecutiveResumeMovingSamples == 0 ||
                displacementFromPause >= previousDisplacement + GpsFilterConfig.MIN_DISPLACEMENT_METERS)
        previousDisplacement = displacementFromPause

        if (speedIndicatesResume || displacementIndicatesResume) {
            consecutiveResumeMovingSamples++
            if (consecutiveResumeMovingSamples >= AutoPauseConfig.RESUME_CONSECUTIVE_SAMPLES) {
                pauseAnchorLat = null
                pauseAnchorLon = null
                movementAnchorLat = latitude
                movementAnchorLon = longitude
                lastMovementElapsedMs = nowElapsedMs
                consecutiveResumeMovingSamples = 0
                return AutoPauseDecision.AUTO_RESUME
            }
        } else {
            consecutiveResumeMovingSamples = 0
        }
        return AutoPauseDecision.NONE
    }

    companion object {
        private const val MAX_PLAUSIBLE_SINGLE_JUMP_METERS = 150.0
    }
}
