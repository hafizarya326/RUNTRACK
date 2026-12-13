package com.runtrack.app.core.util

import java.util.Locale
import kotlin.math.roundToLong

object PaceFormatter {
    private const val PLACEHOLDER_PACE = "--:--"
    private const val PLACEHOLDER_DASH = "--"
    private const val METERS_PER_KM = 1000.0
    private const val SECONDS_PER_MINUTE = 60L
    private const val SECONDS_PER_HOUR = 3600L
    private val LOCALE_ID: Locale = Locale.forLanguageTag("id-ID")

    fun formatPace(secondsPerKm: Double?): String {
        if (secondsPerKm == null || !secondsPerKm.isFinite() || secondsPerKm <= 0.0) {
            return PLACEHOLDER_PACE
        }
        val totalSeconds = secondsPerKm.roundToLong()
        if (totalSeconds <= 0L) return PLACEHOLDER_PACE
        val minutes = totalSeconds / SECONDS_PER_MINUTE
        val seconds = totalSeconds % SECONDS_PER_MINUTE
        return String.format(Locale.US, "%d:%02d /km", minutes, seconds)
    }

    fun formatPaceShort(secondsPerKm: Double?): String {
        if (secondsPerKm == null || !secondsPerKm.isFinite() || secondsPerKm <= 0.0) {
            return PLACEHOLDER_PACE
        }
        val totalSeconds = secondsPerKm.roundToLong()
        if (totalSeconds <= 0L) return PLACEHOLDER_PACE
        val minutes = totalSeconds / SECONDS_PER_MINUTE
        val seconds = totalSeconds % SECONDS_PER_MINUTE
        return String.format(Locale.US, "%d:%02d", minutes, seconds)
    }

    fun formatDuration(durationSeconds: Long): String {
        if (durationSeconds <= 0L) return "00:00"
        val hours = durationSeconds / SECONDS_PER_HOUR
        val minutes = (durationSeconds % SECONDS_PER_HOUR) / SECONDS_PER_MINUTE
        val seconds = durationSeconds % SECONDS_PER_MINUTE
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatDistanceKm(distanceMeters: Double): String {
        if (!distanceMeters.isFinite() || distanceMeters <= 0.0) {
            return "0.00"
        }
        return String.format(Locale.US, "%.2f", distanceMeters / METERS_PER_KM)
    }

    fun formatKmValue(km: Double): String {
        if (!km.isFinite() || km <= 0.0) {
            return "0.0"
        }
        return String.format(Locale.US, "%.1f", km)
    }

    fun formatSpeedKmh(speedKmh: Double): String {
        if (!speedKmh.isFinite() || speedKmh <= 0.0) {
            return PLACEHOLDER_DASH
        }
        return String.format(Locale.US, "%.1f", speedKmh)
    }

    fun formatElevationMeters(elevationMeters: Double?): String {
        if (elevationMeters == null || !elevationMeters.isFinite()) {
            return PLACEHOLDER_DASH
        }
        return "+${elevationMeters.roundToLong()} m"
    }

    fun formatCalories(calories: Int?): String {
        if (calories == null || calories < 0) {
            return PLACEHOLDER_DASH
        }
        return "$calories"
    }

    /** Format jarak lokal Indonesia untuk Share Card: mis. "2,08 km" (ATURAN.md Bagian 18.3). */
    fun formatDistanceKmIndonesian(distanceMeters: Double): String {
        val safeKm = if (!distanceMeters.isFinite() || distanceMeters <= 0.0) {
            0.0
        } else {
            distanceMeters / METERS_PER_KM
        }
        return "${String.format(LOCALE_ID, "%.2f", safeKm)} km"
    }

    /** Format kecepatan lokal Indonesia untuk Share Card: mis. "10,5 km/jam". */
    fun formatSpeedKmhIndonesian(speedKmh: Double): String {
        if (!speedKmh.isFinite() || speedKmh <= 0.0) {
            return PLACEHOLDER_DASH
        }
        return "${String.format(LOCALE_ID, "%.1f", speedKmh)} km/jam"
    }
}
