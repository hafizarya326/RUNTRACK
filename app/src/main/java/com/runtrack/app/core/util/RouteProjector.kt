package com.runtrack.app.core.util

import kotlin.math.cos
import kotlin.math.min

data class RouteInputPoint(
    val latitude: Double,
    val longitude: Double,
    val segmentIndex: Int
)

data class ProjectedPoint(
    val x: Float,
    val y: Float
)

data class ProjectedRoute(
    val segments: List<List<ProjectedPoint>>,
    val hasDrawableRoute: Boolean
)

/**
 * Proyektor rute murni untuk Share Card (ATURAN.md Bagian 18.7):
 * - Equirectangular dengan koreksi cos(meanLat)
 * - Rasio aspek terjaga + padding di dalam kotak target
 * - Tiap segmentIndex dipisah (tidak pernah menggambar garis menyeberangi jeda pause)
 * - Douglas-Peucker hanya untuk menggambar, tanpa menyentuh data GPS tersimpan
 * - Aman terhadap kasus tepi: 0 titik, 1 titik, bounding box nol, rute sangat panjang
 */
object RouteProjector {
    private const val MIN_COS_LAT = 1e-4
    private const val ZERO_SPAN_EPSILON = 1e-9
    private const val LARGE_ROUTE_THRESHOLD = 2_000
    private const val LARGE_ROUTE_TOLERANCE_METERS = 12.0
    private const val HUGE_ROUTE_THRESHOLD = 10_000
    private const val HUGE_ROUTE_TOLERANCE_METERS = 25.0

    fun hasDrawableRoute(points: List<RouteInputPoint>): Boolean {
        val valid = points.filter { it.latitude.isFinite() && it.longitude.isFinite() }
        if (valid.size < 2) return false
        return valid.groupBy { it.segmentIndex }.values.any { it.size >= 2 }
    }

    fun project(
        points: List<RouteInputPoint>,
        boxWidth: Float,
        boxHeight: Float,
        padding: Float = 0f,
        simplifyToleranceMeters: Double = PolylineSimplifier.DEFAULT_RENDER_TOLERANCE_METERS
    ): ProjectedRoute {
        if (!boxWidth.isFinite() || !boxHeight.isFinite() || boxWidth <= 0f || boxHeight <= 0f) {
            return ProjectedRoute(segments = emptyList(), hasDrawableRoute = false)
        }
        val validPoints = points.filter { it.latitude.isFinite() && it.longitude.isFinite() }
        if (validPoints.size < 2) {
            return ProjectedRoute(segments = emptyList(), hasDrawableRoute = false)
        }

        val adaptiveTolerance = when {
            validPoints.size >= HUGE_ROUTE_THRESHOLD -> maxOf(simplifyToleranceMeters, HUGE_ROUTE_TOLERANCE_METERS)
            validPoints.size >= LARGE_ROUTE_THRESHOLD -> maxOf(simplifyToleranceMeters, LARGE_ROUTE_TOLERANCE_METERS)
            else -> simplifyToleranceMeters
        }

        val groupedSegments = validPoints
            .groupBy { it.segmentIndex }
            .toSortedMap()
            .values
            .mapNotNull { segPoints ->
                if (segPoints.size < 2) {
                    null
                } else {
                    val geoPoints = segPoints.map { GeoPoint(it.latitude, it.longitude) }
                    if (geoPoints.size > PolylineSimplifier.MAX_POINTS_BEFORE_SIMPLIFY) {
                        PolylineSimplifier.simplify(geoPoints, adaptiveTolerance)
                    } else {
                        geoPoints
                    }
                }
            }
            .filter { it.size >= 2 }

        if (groupedSegments.isEmpty()) {
            return ProjectedRoute(segments = emptyList(), hasDrawableRoute = false)
        }

        val allGeoPoints = groupedSegments.flatten()
        val meanLatRad = Math.toRadians(allGeoPoints.sumOf { it.latitude } / allGeoPoints.size)
        val cosLat = cos(meanLatRad).coerceAtLeast(MIN_COS_LAT)

        val rawSegments = groupedSegments.map { seg ->
            seg.map { pt -> (pt.longitude * cosLat) to (-pt.latitude) }
        }
        val allRaw = rawSegments.flatten()
        val minX = allRaw.minOf { it.first }
        val maxX = allRaw.maxOf { it.first }
        val minY = allRaw.minOf { it.second }
        val maxY = allRaw.maxOf { it.second }

        val spanX = maxX - minX
        val spanY = maxY - minY
        val safePadding = padding.coerceIn(0f, min(boxWidth, boxHeight) * 0.45f)
        val innerW = (boxWidth - safePadding * 2f).coerceAtLeast(1f)
        val innerH = (boxHeight - safePadding * 2f).coerceAtLeast(1f)

        val isZeroX = spanX <= ZERO_SPAN_EPSILON
        val isZeroY = spanY <= ZERO_SPAN_EPSILON

        if (isZeroX && isZeroY) {
            // Semua titik pada koordinat sama -> kembalikan segmen minimal di pusat tanpa NaN/Infinity
            val cx = boxWidth * 0.5f
            val cy = boxHeight * 0.5f
            val projected = rawSegments.map { seg -> seg.map { ProjectedPoint(cx, cy) } }
            return ProjectedRoute(segments = projected, hasDrawableRoute = true)
        }

        val scale: Double = when {
            isZeroX -> innerH / spanY
            isZeroY -> innerW / spanX
            else -> min(innerW / spanX, innerH / spanY)
        }

        val drawnW = if (isZeroX) 0.0 else spanX * scale
        val drawnH = if (isZeroY) 0.0 else spanY * scale
        val offsetX = safePadding + ((innerW - drawnW) * 0.5)
        val offsetY = safePadding + ((innerH - drawnH) * 0.5)

        val projectedSegments = rawSegments.map { seg ->
            seg.map { (rx, ry) ->
                val px = (offsetX + (rx - minX) * scale).toFloat()
                val py = (offsetY + (ry - minY) * scale).toFloat()
                ProjectedPoint(x = px, y = py)
            }
        }

        return ProjectedRoute(
            segments = projectedSegments,
            hasDrawableRoute = projectedSegments.any { it.size >= 2 }
        )
    }
}
