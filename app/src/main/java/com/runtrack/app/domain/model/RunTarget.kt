package com.runtrack.app.domain.model

/**
 * Jenis target opsional sebelum memulai sesi lari (disimpan lokal berdasarkan waktu mulai sesi,
 * tanpa mengubah skema database Room v1).
 */
enum class RunTargetType {
    NONE,
    DISTANCE_KM,
    DURATION_MINUTES,
    PACE_SECONDS_PER_KM
}

/**
 * Konfigurasi target lari opsional: target jarak, target waktu, atau target pace (pacer suara).
 */
data class RunTarget(
    val type: RunTargetType = RunTargetType.NONE,
    val distanceMeters: Double = 0.0,
    val durationSeconds: Long = 0L,
    val paceSecondsPerKm: Int = 0
) {
    val isActive: Boolean
        get() = when (type) {
            RunTargetType.NONE -> false
            RunTargetType.DISTANCE_KM -> distanceMeters.isFinite() && distanceMeters >= MIN_DISTANCE_METERS
            RunTargetType.DURATION_MINUTES -> durationSeconds >= MIN_DURATION_SECONDS
            RunTargetType.PACE_SECONDS_PER_KM -> paceSecondsPerKm in MIN_PACE_SECONDS_PER_KM..MAX_PACE_SECONDS_PER_KM
        }

    companion object {
        const val MIN_DISTANCE_METERS = 500.0
        const val MAX_DISTANCE_METERS = 100_000.0
        const val DISTANCE_STEP_METERS = 500.0
        const val DEFAULT_DISTANCE_METERS = 5_000.0

        const val MIN_DURATION_SECONDS = 5L * 60L
        const val MAX_DURATION_SECONDS = 360L * 60L
        const val DURATION_STEP_SECONDS = 5L * 60L
        const val DEFAULT_DURATION_SECONDS = 30L * 60L

        const val MIN_PACE_SECONDS_PER_KM = 180 // 3:00 /km
        const val MAX_PACE_SECONDS_PER_KM = 900 // 15:00 /km
        const val PACE_STEP_SECONDS = 5
        const val DEFAULT_PACE_SECONDS_PER_KM = 330 // 5:30 /km

        val PRESET_DISTANCES_METERS: List<Double> = listOf(3_000.0, 5_000.0, 10_000.0, 21_100.0)
        val PRESET_DURATIONS_SECONDS: List<Long> = listOf(15L * 60L, 30L * 60L, 45L * 60L, 60L * 60L)
        val PRESET_PACES_SECONDS_PER_KM: List<Int> = listOf(270, 300, 330, 360, 420)

        fun none(): RunTarget = RunTarget()

        fun distanceKm(km: Double): RunTarget {
            val meters = (km * 1_000.0).coerceIn(MIN_DISTANCE_METERS, MAX_DISTANCE_METERS)
            return RunTarget(type = RunTargetType.DISTANCE_KM, distanceMeters = meters)
        }

        fun durationMinutes(minutes: Int): RunTarget {
            val seconds = (minutes.toLong() * 60L).coerceIn(MIN_DURATION_SECONDS, MAX_DURATION_SECONDS)
            return RunTarget(type = RunTargetType.DURATION_MINUTES, durationSeconds = seconds)
        }

        fun pace(secondsPerKm: Int): RunTarget {
            val clamped = secondsPerKm.coerceIn(MIN_PACE_SECONDS_PER_KM, MAX_PACE_SECONDS_PER_KM)
            return RunTarget(type = RunTargetType.PACE_SECONDS_PER_KM, paceSecondsPerKm = clamped)
        }

        fun fromRaw(
            typeName: String?,
            distanceMeters: Double,
            durationSeconds: Long,
            paceSecondsPerKm: Int
        ): RunTarget {
            val parsedType = RunTargetType.entries.firstOrNull { it.name == typeName } ?: RunTargetType.NONE
            val candidate = RunTarget(
                type = parsedType,
                distanceMeters = distanceMeters,
                durationSeconds = durationSeconds,
                paceSecondsPerKm = paceSecondsPerKm
            )
            return if (candidate.isActive) candidate else none()
        }
    }
}
