package com.runtrack.app.core.util

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure Kotlin Haversine distance calculator (ATURAN.md Bagian 9: radius bumi 6.371.000 m).
 */
object DistanceCalculator {
    const val EARTH_RADIUS_METERS = 6_371_000.0
    private const val MIN_LATITUDE = -90.0
    private const val MAX_LATITUDE = 90.0
    private const val MIN_LONGITUDE = -180.0
    private const val MAX_LONGITUDE = 180.0

    fun isValidCoordinate(latitude: Double, longitude: Double): Boolean =
        latitude.isFinite() &&
            longitude.isFinite() &&
            latitude in MIN_LATITUDE..MAX_LATITUDE &&
            longitude in MIN_LONGITUDE..MAX_LONGITUDE

    fun haversineMeters(
        startLat: Double,
        startLon: Double,
        endLat: Double,
        endLon: Double
    ): Double {
        if (!isValidCoordinate(startLat, startLon) || !isValidCoordinate(endLat, endLon)) {
            return 0.0
        }
        if (startLat == endLat && startLon == endLon) {
            return 0.0
        }

        val lat1Rad = Math.toRadians(startLat)
        val lat2Rad = Math.toRadians(endLat)
        val deltaLat = Math.toRadians(endLat - startLat)
        val deltaLon = Math.toRadians(endLon - startLon)

        val sinHalfLat = sin(deltaLat / 2.0)
        val sinHalfLon = sin(deltaLon / 2.0)

        val a = (sinHalfLat * sinHalfLat + cos(lat1Rad) * cos(lat2Rad) * sinHalfLon * sinHalfLon)
            .coerceIn(0.0, 1.0)
        val c = 2.0 * asin(sqrt(a))
        val meters = EARTH_RADIUS_METERS * c
        return if (meters.isFinite() && meters >= 0.0) meters else 0.0
    }
}
