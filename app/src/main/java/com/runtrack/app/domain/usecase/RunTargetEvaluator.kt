package com.runtrack.app.domain.usecase

import com.runtrack.app.domain.model.RunTarget
import com.runtrack.app.domain.model.RunTargetType
import kotlin.math.abs
import kotlin.math.roundToInt

enum class PaceTargetStatus {
    ON_TARGET,
    AHEAD,
    BEHIND,
    WAITING
}

data class RunTargetProgress(
    val target: RunTarget,
    val progressFraction: Float,
    val isReached: Boolean,
    val remainingDistanceMeters: Double? = null,
    val remainingDurationSeconds: Long? = null,
    val paceDeltaSecondsPerKm: Int? = null,
    val paceStatus: PaceTargetStatus = PaceTargetStatus.WAITING
)

/**
 * Evaluator murni Kotlin untuk menghitung progres target lari (jarak, waktu, atau pace pacer).
 */
object RunTargetEvaluator {

    const val ON_TARGET_TOLERANCE_SECONDS = 2

    fun evaluate(
        target: RunTarget,
        distanceMeters: Double,
        durationSeconds: Long,
        referencePaceSecondsPerKm: Double?
    ): RunTargetProgress? {
        if (!target.isActive) return null
        val safeDistance = if (distanceMeters.isFinite() && distanceMeters >= 0.0) distanceMeters else 0.0
        val safeDuration = durationSeconds.coerceAtLeast(0L)

        return when (target.type) {
            RunTargetType.NONE -> null
            RunTargetType.DISTANCE_KM -> {
                val fraction = (safeDistance / target.distanceMeters).coerceIn(0.0, 1.0).toFloat()
                val remaining = (target.distanceMeters - safeDistance).coerceAtLeast(0.0)
                RunTargetProgress(
                    target = target,
                    progressFraction = fraction,
                    isReached = safeDistance >= target.distanceMeters,
                    remainingDistanceMeters = remaining
                )
            }
            RunTargetType.DURATION_MINUTES -> {
                val fraction = (safeDuration.toDouble() / target.durationSeconds.toDouble())
                    .coerceIn(0.0, 1.0)
                    .toFloat()
                val remaining = (target.durationSeconds - safeDuration).coerceAtLeast(0L)
                RunTargetProgress(
                    target = target,
                    progressFraction = fraction,
                    isReached = safeDuration >= target.durationSeconds,
                    remainingDurationSeconds = remaining
                )
            }
            RunTargetType.PACE_SECONDS_PER_KM -> {
                val validPace = referencePaceSecondsPerKm?.takeIf { it.isFinite() && it > 0.0 }
                if (validPace == null) {
                    RunTargetProgress(
                        target = target,
                        progressFraction = 0f,
                        isReached = false,
                        paceDeltaSecondsPerKm = null,
                        paceStatus = PaceTargetStatus.WAITING
                    )
                } else {
                    val delta = (validPace - target.paceSecondsPerKm.toDouble()).roundToInt()
                    val status = classifyPaceDelta(delta)
                    val fraction = (target.paceSecondsPerKm.toDouble() / validPace)
                        .coerceIn(0.0, 1.0)
                        .toFloat()
                    RunTargetProgress(
                        target = target,
                        progressFraction = fraction,
                        isReached = status != PaceTargetStatus.BEHIND,
                        paceDeltaSecondsPerKm = delta,
                        paceStatus = status
                    )
                }
            }
        }
    }

    /**
     * Negatif berarti lebih cepat dari target; positif berarti lebih lambat dari target.
     */
    fun computePaceDeltaSeconds(actualPaceSecondsPerKm: Long, targetPaceSecondsPerKm: Int): Int? {
        if (actualPaceSecondsPerKm <= 0L || targetPaceSecondsPerKm <= 0) return null
        return (actualPaceSecondsPerKm - targetPaceSecondsPerKm.toLong()).toInt()
    }

    fun classifyPaceDelta(deltaSeconds: Int): PaceTargetStatus = when {
        abs(deltaSeconds) <= ON_TARGET_TOLERANCE_SECONDS -> PaceTargetStatus.ON_TARGET
        deltaSeconds < 0 -> PaceTargetStatus.AHEAD
        else -> PaceTargetStatus.BEHIND
    }
}
