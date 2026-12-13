package com.runtrack.app.domain.usecase

import com.runtrack.app.core.util.DistanceCalculator
import com.runtrack.app.domain.model.TrackPoint
import kotlin.math.max

/**
 * Seluruh konstanta filter noise GPS terpusat di satu objek agar mudah dituning saat uji lapangan
 * (ATURAN.md Bagian 8.4).
 */
object GpsFilterConfig {
    const val MAX_ACCURACY_METERS = 25f
    const val READY_ACCURACY_METERS = 20f
    const val MAX_IMPLIED_SPEED_MPS = 10.0 // ±36 km/jam
    const val MIN_DISPLACEMENT_METERS = 2.0
    const val ACCURACY_JITTER_FACTOR = 0.5
    const val ELEVATION_GAIN_MIN_DELTA_METERS = 3.0
    private const val MILLIS_PER_SECOND = 1000.0

    fun jitterThresholdMeters(accuracyMeters: Float): Double =
        max(MIN_DISPLACEMENT_METERS, ACCURACY_JITTER_FACTOR * accuracyMeters.toDouble())

    fun millisToSeconds(millis: Long): Double = millis / MILLIS_PER_SECOND
}

enum class GpsFilterRejectReason {
    INVALID_COORDINATE,
    POOR_ACCURACY,
    NON_INCREASING_TIMESTAMP,
    IMPOSSIBLE_SPEED,
    STATIONARY_JITTER
}

sealed class GpsFilterResult {
    data class Accepted(
        val point: TrackPoint,
        val distanceDeltaMeters: Double
    ) : GpsFilterResult()

    data class Rejected(
        val reason: GpsFilterRejectReason
    ) : GpsFilterResult()
}

/**
 * Mengevaluasi titik GPS baru terhadap titik valid terakhir.
 * Menjamin jarak TIDAK pernah dihitung melintasi segmen pause (segmentIndex berbeda).
 */
class GpsNoiseFilter {
    fun evaluate(candidate: TrackPoint, lastAccepted: TrackPoint?): GpsFilterResult {
        if (!DistanceCalculator.isValidCoordinate(candidate.latitude, candidate.longitude)) {
            return GpsFilterResult.Rejected(GpsFilterRejectReason.INVALID_COORDINATE)
        }
        if (!candidate.accuracy.isFinite() ||
            candidate.accuracy <= 0f ||
            candidate.accuracy > GpsFilterConfig.MAX_ACCURACY_METERS
        ) {
            return GpsFilterResult.Rejected(GpsFilterRejectReason.POOR_ACCURACY)
        }
        if (lastAccepted != null && candidate.timestamp <= lastAccepted.timestamp) {
            return GpsFilterResult.Rejected(GpsFilterRejectReason.NON_INCREASING_TIMESTAMP)
        }

        // Titik pertama atau titik pertama setelah Resume (segmentIndex baru) menjadi anchor segmen
        if (lastAccepted == null || candidate.segmentIndex != lastAccepted.segmentIndex) {
            return GpsFilterResult.Accepted(point = candidate, distanceDeltaMeters = 0.0)
        }

        val distanceMeters = DistanceCalculator.haversineMeters(
            startLat = lastAccepted.latitude,
            startLon = lastAccepted.longitude,
            endLat = candidate.latitude,
            endLon = candidate.longitude
        )
        val deltaSeconds = GpsFilterConfig.millisToSeconds(candidate.timestamp - lastAccepted.timestamp)
        if (deltaSeconds <= 0.0) {
            return GpsFilterResult.Rejected(GpsFilterRejectReason.NON_INCREASING_TIMESTAMP)
        }

        val impliedSpeedMps = distanceMeters / deltaSeconds
        if (!impliedSpeedMps.isFinite() || impliedSpeedMps > GpsFilterConfig.MAX_IMPLIED_SPEED_MPS) {
            return GpsFilterResult.Rejected(GpsFilterRejectReason.IMPOSSIBLE_SPEED)
        }

        val minJitterMeters = GpsFilterConfig.jitterThresholdMeters(candidate.accuracy)
        if (distanceMeters < minJitterMeters) {
            return GpsFilterResult.Rejected(GpsFilterRejectReason.STATIONARY_JITTER)
        }

        return GpsFilterResult.Accepted(point = candidate, distanceDeltaMeters = distanceMeters)
    }

    fun filterPoints(rawPoints: List<TrackPoint>): List<TrackPoint> {
        if (rawPoints.isEmpty()) return emptyList()
        val accepted = mutableListOf<TrackPoint>()
        var lastAccepted: TrackPoint? = null
        for (point in rawPoints) {
            val result = evaluate(point, lastAccepted)
            if (result is GpsFilterResult.Accepted) {
                accepted.add(result.point)
                lastAccepted = result.point
            }
        }
        return accepted
    }
}

/**
 * Menghitung total jarak dan elevation gain dari daftar titik valid berurutan.
 * Hanya menjumlahkan pasangan titik dengan segmentIndex yang sama (ATURAN.md Bagian 9 & 14.3).
 */
class CalculateDistance {

    operator fun invoke(validPoints: List<TrackPoint>): Double {
        if (validPoints.size < 2) return 0.0
        var totalMeters = 0.0
        for (index in 1 until validPoints.size) {
            val prev = validPoints[index - 1]
            val curr = validPoints[index]
            if (curr.segmentIndex != prev.segmentIndex) continue
            totalMeters += DistanceCalculator.haversineMeters(
                startLat = prev.latitude,
                startLon = prev.longitude,
                endLat = curr.latitude,
                endLon = curr.longitude
            )
        }
        return if (totalMeters.isFinite() && totalMeters >= 0.0) totalMeters else 0.0
    }

    fun calculateElevationGainMeters(validPoints: List<TrackPoint>): Double? {
        val hasAnyAltitude = validPoints.any { it.hasAltitude && it.altitude.isFinite() }
        if (!hasAnyAltitude) return null

        var totalGain = 0.0
        var lastAnchorAlt: Double? = null
        var lastSegment: Int? = null

        for (point in validPoints) {
            if (!point.hasAltitude || !point.altitude.isFinite()) continue
            if (lastSegment != point.segmentIndex || lastAnchorAlt == null) {
                lastAnchorAlt = point.altitude
                lastSegment = point.segmentIndex
                continue
            }
            val diff = point.altitude - lastAnchorAlt
            if (diff >= GpsFilterConfig.ELEVATION_GAIN_MIN_DELTA_METERS) {
                totalGain += diff
                lastAnchorAlt = point.altitude
            } else if (diff <= -GpsFilterConfig.ELEVATION_GAIN_MIN_DELTA_METERS) {
                lastAnchorAlt = point.altitude
            }
        }
        return totalGain
    }
}
