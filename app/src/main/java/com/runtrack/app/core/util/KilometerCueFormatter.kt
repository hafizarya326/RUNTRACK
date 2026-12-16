package com.runtrack.app.core.util

import kotlin.math.floor
import kotlin.math.roundToLong

/**
 * Formatter ucapan suara (TTS) offline berbahasa Indonesia untuk milestone tiap 1 km.
 * Murni Kotlin agar dapat diuji langsung lewat JVM unit test tanpa dependensi Android.
 */
object KilometerCueFormatter {

    private const val METERS_PER_KM = 1_000.0
    private const val SECONDS_PER_MINUTE = 60L
    private const val SECONDS_PER_HOUR = 3_600L

    fun completedKilometers(distanceMeters: Double): Int {
        if (!distanceMeters.isFinite() || distanceMeters < METERS_PER_KM) return 0
        return floor(distanceMeters / METERS_PER_KM).toInt().coerceAtLeast(0)
    }

    /**
     * Menghitung pace split per kilometer jika satu atau lebih milestone km terlewati sejak pengumuman terakhir.
     */
    fun computeSplitPaceSeconds(
        currentDurationSeconds: Long,
        durationAtLastKmSeconds: Long,
        crossedKilometers: Int
    ): Long {
        if (crossedKilometers <= 0) return 0L
        val elapsedSplit = (currentDurationSeconds - durationAtLastKmSeconds).coerceAtLeast(0L)
        if (elapsedSplit == 0L) return 0L
        return (elapsedSplit.toDouble() / crossedKilometers.toDouble()).roundToLong()
    }

    fun formatDurationSpeech(totalSeconds: Long): String {
        val safeSeconds = totalSeconds.coerceAtLeast(0L)
        val hours = safeSeconds / SECONDS_PER_HOUR
        val minutes = (safeSeconds % SECONDS_PER_HOUR) / SECONDS_PER_MINUTE
        val seconds = safeSeconds % SECONDS_PER_MINUTE

        val parts = mutableListOf<String>()
        if (hours > 0L) parts.add("$hours jam")
        if (minutes > 0L) parts.add("$minutes menit")
        if (seconds > 0L || parts.isEmpty()) parts.add("$seconds detik")
        return parts.joinToString(" ")
    }

    fun formatSplitAnnouncement(
        completedKm: Int,
        totalDurationSeconds: Long,
        splitPaceSeconds: Long
    ): String {
        if (completedKm < 1) return ""
        val totalTimeSpeech = formatDurationSpeech(totalDurationSeconds)
        return if (splitPaceSeconds > 0L) {
            val splitSpeech = formatDurationSpeech(splitPaceSeconds)
            "Kilometer $completedKm selesai. Total waktu $totalTimeSpeech. Pace kilometer ini $splitSpeech per kilometer."
        } else {
            "Kilometer $completedKm selesai. Total waktu $totalTimeSpeech."
        }
    }
}
