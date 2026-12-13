package com.runtrack.app.core.util

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot

data class GeoPoint(
    val latitude: Double,
    val longitude: Double
)

/**
 * Penyederhanaan polyline (Douglas-Peucker) KHUSUS untuk menggambar di peta (ATURAN.md Bagian 11.5).
 * Data GPS mentah di Room tidak pernah diubah atau disederhanakan.
 */
object PolylineSimplifier {
    const val DEFAULT_RENDER_TOLERANCE_METERS = 4.0
    const val EXPLORE_RENDER_TOLERANCE_METERS = 10.0
    const val MAX_POINTS_BEFORE_SIMPLIFY = 80
    private const val METERS_PER_LAT_DEGREE = 111_194.93

    fun simplify(
        points: List<GeoPoint>,
        toleranceMeters: Double = DEFAULT_RENDER_TOLERANCE_METERS
    ): List<GeoPoint> {
        if (points.size <= 2 || !toleranceMeters.isFinite() || toleranceMeters <= 0.0) {
            return points
        }
        val keep = BooleanArray(points.size)
        keep[0] = true
        keep[points.lastIndex] = true

        // Iteratif (stack) agar aman terhadap rute sangat panjang tanpa risiko StackOverflowError
        val stack = ArrayDeque<Pair<Int, Int>>()
        stack.addLast(0 to points.lastIndex)

        while (stack.isNotEmpty()) {
            val (startIdx, endIdx) = stack.removeLast()
            var maxDist = -1.0
            var maxIdx = -1
            val start = points[startIdx]
            val end = points[endIdx]

            for (i in (startIdx + 1) until endIdx) {
                val dist = perpendicularDistanceMeters(points[i], start, end)
                if (dist > maxDist) {
                    maxDist = dist
                    maxIdx = i
                }
            }

            if (maxDist > toleranceMeters && maxIdx != -1) {
                keep[maxIdx] = true
                stack.addLast(startIdx to maxIdx)
                stack.addLast(maxIdx to endIdx)
            }
        }

        return points.filterIndexed { index, _ -> keep[index] }
    }

    private fun perpendicularDistanceMeters(
        point: GeoPoint,
        lineStart: GeoPoint,
        lineEnd: GeoPoint
    ): Double {
        val refLatRad = Math.toRadians((lineStart.latitude + lineEnd.latitude) * 0.5)
        val lonScale = METERS_PER_LAT_DEGREE * cos(refLatRad).coerceAtLeast(1e-6)

        val px = (point.longitude - lineStart.longitude) * lonScale
        val py = (point.latitude - lineStart.latitude) * METERS_PER_LAT_DEGREE
        val dx = (lineEnd.longitude - lineStart.longitude) * lonScale
        val dy = (lineEnd.latitude - lineStart.latitude) * METERS_PER_LAT_DEGREE

        val segLenSq = dx * dx + dy * dy
        if (segLenSq <= 1e-9) {
            return hypot(px, py)
        }
        val t = ((px * dx + py * dy) / segLenSq).coerceIn(0.0, 1.0)
        val projX = t * dx
        val projY = t * dy
        return hypot(abs(px - projX), abs(py - projY))
    }
}
