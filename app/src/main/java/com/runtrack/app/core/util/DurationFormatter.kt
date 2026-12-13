package com.runtrack.app.core.util

import java.util.Locale

/**
 * Formatter durasi ringkas berbahasa Indonesia untuk Share Card (ATURAN.md Bagian 18.3 & 18.7).
 * Contoh: < 1 jam -> "17m 51d", >= 1 jam -> "1j 05m 12d", >= 10 jam -> "10j 05m 12d".
 */
object DurationFormatter {
    private const val SECONDS_PER_MINUTE = 60L
    private const val SECONDS_PER_HOUR = 3600L

    fun formatCompact(durationSeconds: Long): String {
        val safeSeconds = durationSeconds.coerceAtLeast(0L)
        val hours = safeSeconds / SECONDS_PER_HOUR
        val minutes = (safeSeconds % SECONDS_PER_HOUR) / SECONDS_PER_MINUTE
        val seconds = safeSeconds % SECONDS_PER_MINUTE
        return if (hours > 0L) {
            String.format(Locale.US, "%dj %02dm %02dd", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%dm %02dd", minutes, seconds)
        }
    }
}
