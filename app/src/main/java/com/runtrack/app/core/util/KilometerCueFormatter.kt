package com.runtrack.app.core.util

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Formatter ucapan suara (TTS) offline berbahasa Indonesia untuk milestone tiap 1 km,
 * pacer target pace, dan pencapaian target jarak/waktu.
 * Murni Kotlin agar dapat diuji langsung lewat JVM unit test tanpa dependensi Android.
 */
object KilometerCueFormatter {

    private const val METERS_PER_KM = 1_000.0
    private const val SECONDS_PER_MINUTE = 60L
    private const val SECONDS_PER_HOUR = 3_600L
    private const val PACE_TOLERANCE_SECONDS = 2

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

    fun formatKilometersSpeech(distanceMeters: Double): String {
        if (!distanceMeters.isFinite() || distanceMeters <= 0.0) return "0 kilometer"
        val tenths = ((distanceMeters / METERS_PER_KM) * 10.0).roundToInt()
        val whole = tenths / 10
        val decimal = tenths % 10
        return if (decimal == 0) {
            "$whole kilometer"
        } else {
            "$whole koma $decimal kilometer"
        }
    }

    fun formatPaceDeltaSpeech(deltaSeconds: Int?): String {
        if (deltaSeconds == null) return ""
        val absDelta = abs(deltaSeconds)
        return when {
            absDelta <= PACE_TOLERANCE_SECONDS -> "Sesuai target pace."
            deltaSeconds < 0 -> "Lebih cepat ${formatDurationSpeech(absDelta.toLong())} dari target."
            else -> "Lebih lambat ${formatDurationSpeech(absDelta.toLong())} dari target."
        }
    }

    fun formatSplitAnnouncement(
        completedKm: Int,
        totalDurationSeconds: Long,
        splitPaceSeconds: Long,
        paceDeltaSeconds: Int? = null,
        distanceTargetReachedMeters: Double? = null
    ): String {
        if (completedKm < 1) return ""
        val header = if (distanceTargetReachedMeters != null && distanceTargetReachedMeters > 0.0) {
            "Target jarak ${formatKilometersSpeech(distanceTargetReachedMeters)} tercapai."
        } else {
            "Kilometer $completedKm selesai."
        }
        val totalTimeSpeech = "Total waktu ${formatDurationSpeech(totalDurationSeconds)}."
        val parts = mutableListOf(header, totalTimeSpeech)
        if (splitPaceSeconds > 0L) {
            parts.add("Pace kilometer ini ${formatDurationSpeech(splitPaceSeconds)} per kilometer.")
        }
        val pacerFeedback = formatPaceDeltaSpeech(paceDeltaSeconds)
        if (pacerFeedback.isNotEmpty()) {
            parts.add(pacerFeedback)
        }
        return parts.joinToString(" ")
    }

    fun formatDistanceTargetReachedAnnouncement(
        targetDistanceMeters: Double,
        totalDurationSeconds: Long
    ): String {
        if (!targetDistanceMeters.isFinite() || targetDistanceMeters <= 0.0) return ""
        val distSpeech = formatKilometersSpeech(targetDistanceMeters)
        val timeSpeech = formatDurationSpeech(totalDurationSeconds)
        return "Target jarak $distSpeech tercapai. Total waktu $timeSpeech."
    }

    fun formatDurationTargetReachedAnnouncement(
        targetDurationSeconds: Long,
        currentDistanceMeters: Double
    ): String {
        if (targetDurationSeconds <= 0L) return ""
        val timeSpeech = formatDurationSpeech(targetDurationSeconds)
        val distSpeech = formatKilometersSpeech(currentDistanceMeters)
        return "Target waktu $timeSpeech tercapai. Jarak tempuh $distSpeech."
    }
}
