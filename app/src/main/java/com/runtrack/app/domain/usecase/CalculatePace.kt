package com.runtrack.app.domain.usecase

import com.runtrack.app.core.util.DistanceCalculator
import com.runtrack.app.domain.model.PaceSplit
import com.runtrack.app.domain.model.PrCategory
import com.runtrack.app.domain.model.TrackPoint

/**
 * Menghitung average pace, current pace (rolling window), dan best pace (per-kilometer split
 * atau jendela bergulir 200 m untuk lari singkat) dalam satuan detik/km (ATURAN.md Bagian 9).
 */
class CalculatePace {

    fun averagePaceSecondsPerKm(
        distanceMeters: Double,
        activeDurationSeconds: Long
    ): Double? {
        if (!distanceMeters.isFinite() || distanceMeters <= 0.0 || activeDurationSeconds <= 0L) {
            return null
        }
        val distanceKm = distanceMeters / METERS_PER_KM
        if (distanceKm <= 0.0) return null
        val pace = activeDurationSeconds.toDouble() / distanceKm
        return pace.takeIf { it.isFinite() && it > 0.0 }
    }

    /**
     * Current pace menggunakan rata-rata bergulir pada segmen aktif terakhir
     * (~12 detik terakhir atau minimal 30 meter terakhir, maks 20 detik) agar tidak meloncat-loncat.
     * Jika tidak ada titik valid baru selama > 15 detik dari [referenceTimestampMs], mengembalikan null.
     */
    fun currentPaceSecondsPerKm(
        validPoints: List<TrackPoint>,
        referenceTimestampMs: Long? = null
    ): Double? {
        if (validPoints.size < 2) return null
        val latest = validPoints.last()
        if (referenceTimestampMs != null &&
            referenceTimestampMs - latest.timestamp > STALE_WINDOW_MS
        ) {
            return null
        }

        val currentSegment = latest.segmentIndex
        var accumulatedDistance = 0.0
        var anchorPoint = latest

        for (index in validPoints.lastIndex - 1 downTo 0) {
            val candidate = validPoints[index]
            if (candidate.segmentIndex != currentSegment) break

            val elapsedFromCandidateMs = latest.timestamp - candidate.timestamp
            if (elapsedFromCandidateMs < 0L) break
            if (elapsedFromCandidateMs > MAX_ROLLING_WINDOW_MS && accumulatedDistance >= MIN_ROLLING_DISTANCE_METERS) {
                break
            }

            val stepMeters = DistanceCalculator.haversineMeters(
                startLat = candidate.latitude,
                startLon = candidate.longitude,
                endLat = anchorPoint.latitude,
                endLon = anchorPoint.longitude
            )
            accumulatedDistance += stepMeters
            anchorPoint = candidate

            if (elapsedFromCandidateMs >= TARGET_ROLLING_WINDOW_MS &&
                accumulatedDistance >= MIN_ROLLING_DISTANCE_METERS
            ) {
                break
            }
            if (elapsedFromCandidateMs >= MAX_ROLLING_WINDOW_MS) {
                break
            }
        }

        val windowSeconds = (latest.timestamp - anchorPoint.timestamp) / MILLIS_PER_SECOND
        if (accumulatedDistance < MIN_VALID_PACE_DISTANCE_METERS || windowSeconds <= 0.0) {
            return null
        }
        val pace = windowSeconds / (accumulatedDistance / METERS_PER_KM)
        return pace.takeIf { it.isFinite() && it > 0.0 }
    }

    /**
     * Best pace dihitung dari pace terbaik tiap split penuh 1 km (berdasarkan akumulasi jarak & waktu
     * aktif tanpa melintasi jeda). Jika total jarak < 1 km namun >= 200 m, digunakan jendela bergulir 200 m.
     */
    fun bestPaceSecondsPerKm(validPoints: List<TrackPoint>): Double? {
        if (validPoints.size < 2) return null
        val fullKmSplits = kilometerSplits(validPoints).filterNot { it.isPartial }
        if (fullKmSplits.isNotEmpty()) {
            return fullKmSplits.minOf { it.paceSecondsPerKm }
        }
        return computeBestRollingWindowPace(validPoints, SHORT_RUN_WINDOW_METERS)
    }

    /**
     * Menghasilkan daftar split pace per kilometer dari track_points valid secara akurat,
     * tanpa pernah menjumlahkan jarak atau waktu melintasi jeda pause (segmentIndex berbeda).
     * Sisa jarak terakhir >= 100 m disertakan sebagai split parsial (isPartial = true).
     */
    fun kilometerSplits(validPoints: List<TrackPoint>): List<PaceSplit> {
        if (validPoints.size < 2) return emptyList()

        val splits = mutableListOf<PaceSplit>()
        var splitDist = 0.0
        var splitDurationSec = 0.0
        var splitNumber = 1

        for (index in 1 until validPoints.size) {
            val prev = validPoints[index - 1]
            val curr = validPoints[index]
            if (curr.segmentIndex != prev.segmentIndex) continue

            val stepDist = DistanceCalculator.haversineMeters(
                prev.latitude,
                prev.longitude,
                curr.latitude,
                curr.longitude
            )
            val stepDurationSec = (curr.timestamp - prev.timestamp) / MILLIS_PER_SECOND
            if (stepDist <= 0.0 || stepDurationSec <= 0.0) continue

            var remainingDist = stepDist
            var remainingDuration = stepDurationSec
            while (splitDist + remainingDist >= FULL_KM_SPLIT_METERS - SPLIT_EPSILON_METERS) {
                val neededDist = (FULL_KM_SPLIT_METERS - splitDist).coerceAtLeast(0.0)
                val fraction = (neededDist / remainingDist).coerceIn(0.0, 1.0)
                val usedDuration = remainingDuration * fraction
                val completedDuration = splitDurationSec + usedDuration
                val completedDist = splitDist + remainingDist * fraction
                val splitPace = completedDuration / (completedDist / METERS_PER_KM)
                if (splitPace.isFinite() && splitPace > 0.0) {
                    splits.add(
                        PaceSplit(
                            splitNumber = splitNumber++,
                            distanceMeters = FULL_KM_SPLIT_METERS,
                            paceSecondsPerKm = splitPace,
                            isPartial = false
                        )
                    )
                }
                remainingDist = (remainingDist - neededDist).coerceAtLeast(0.0)
                remainingDuration = (remainingDuration - usedDuration).coerceAtLeast(0.0)
                splitDist = 0.0
                splitDurationSec = 0.0
                if (remainingDist <= SPLIT_EPSILON_METERS) break
            }
            splitDist += remainingDist
            splitDurationSec += remainingDuration
        }

        if (splitDist >= MIN_PARTIAL_SPLIT_METERS && splitDurationSec > 0.0) {
            val partialPace = splitDurationSec / (splitDist / METERS_PER_KM)
            if (partialPace.isFinite() && partialPace > 0.0) {
                splits.add(
                    PaceSplit(
                        splitNumber = splitNumber,
                        distanceMeters = splitDist,
                        paceSecondsPerKm = partialPace,
                        isPartial = true
                    )
                )
            }
        }

        return splits
    }

    /** Active time as a piecewise linear function of distance, excluding pause gaps. */
    fun recordTimes(points: List<TrackPoint>): Map<PrCategory, Double> {
        if (points.size < 2) return emptyMap()
        val meters = DoubleArray(points.size)
        val seconds = DoubleArray(points.size)
        var last = 0
        for (i in 1 until points.size) {
            val a = points[i - 1]
            val b = points[i]
            if (a.segmentIndex != b.segmentIndex || b.timestamp <= a.timestamp) continue
            val step = DistanceCalculator.haversineMeters(a.latitude, a.longitude, b.latitude, b.longitude)
            if (!step.isFinite() || step <= 0) continue
            meters[last + 1] = meters[last] + step
            seconds[last + 1] = seconds[last] + (b.timestamp - a.timestamp) / MILLIS_PER_SECOND
            last++
        }
        return buildMap {
            for ((category, km) in RECORD_DISTANCES) {
                val distance = km * METERS_PER_KM
                if (last == 0 || meters[last] + SPLIT_EPSILON_METERS < distance) continue
                var best = Double.POSITIVE_INFINITY
                // An optimum has either its start or its end on a GPS sample.
                for (direction in listOf(1, -1)) {
                    var right = 1
                    for (i in 0..last) {
                        val target = meters[i] + direction * distance
                        if (target < -SPLIT_EPSILON_METERS || target > meters[last] + SPLIT_EPSILON_METERS) continue
                        while (right < last && meters[right] < target) right++
                        val left = right - 1
                        val fraction = ((target - meters[left]) / (meters[right] - meters[left])).coerceIn(0.0, 1.0)
                        val time = seconds[left] + fraction * (seconds[right] - seconds[left])
                        best = minOf(best, kotlin.math.abs(time - seconds[i]))
                    }
                }
                if (best.isFinite() && best > 0) put(category, best)
            }
        }
    }

    private fun computeBestRollingWindowPace(
        validPoints: List<TrackPoint>,
        windowMeters: Double
    ): Double? {
        var bestPace: Double? = null
        val segments = validPoints.groupBy { it.segmentIndex }.values

        for (segmentPoints in segments) {
            if (segmentPoints.size < 2) continue
            val cumDist = DoubleArray(segmentPoints.size)
            for (i in 1 until segmentPoints.size) {
                val prev = segmentPoints[i - 1]
                val curr = segmentPoints[i]
                cumDist[i] = cumDist[i - 1] + DistanceCalculator.haversineMeters(
                    prev.latitude,
                    prev.longitude,
                    curr.latitude,
                    curr.longitude
                )
            }
            var left = 0
            for (right in 1 until segmentPoints.size) {
                while (left < right - 1 && cumDist[right] - cumDist[left + 1] >= windowMeters) {
                    left++
                }
                val dist = cumDist[right] - cumDist[left]
                if (dist >= windowMeters) {
                    val durSec = (segmentPoints[right].timestamp - segmentPoints[left].timestamp) / MILLIS_PER_SECOND
                    if (durSec > 0.0) {
                        val pace = durSec / (dist / METERS_PER_KM)
                        if (pace.isFinite() && pace > 0.0) {
                            bestPace = if (bestPace == null || pace < bestPace) pace else bestPace
                        }
                    }
                }
            }
        }
        return bestPace
    }

    companion object {
        private val RECORD_DISTANCES = mapOf(
            PrCategory.FASTEST_1K to 1, PrCategory.FASTEST_5K to 5, PrCategory.FASTEST_10K to 10
        )
        private const val METERS_PER_KM = 1000.0
        private const val MILLIS_PER_SECOND = 1000.0
        const val TARGET_ROLLING_WINDOW_MS = 12_000L
        const val MAX_ROLLING_WINDOW_MS = 20_000L
        const val STALE_WINDOW_MS = 15_000L
        const val MIN_ROLLING_DISTANCE_METERS = 30.0
        private const val MIN_VALID_PACE_DISTANCE_METERS = 10.0
        private const val FULL_KM_SPLIT_METERS = 1000.0
        private const val SHORT_RUN_WINDOW_METERS = 200.0
        private const val MIN_PARTIAL_SPLIT_METERS = 100.0
        private const val SPLIT_EPSILON_METERS = 1e-3
    }
}
