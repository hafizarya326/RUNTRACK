package com.runtrack.app.domain.model

enum class RunStatus {
    RUNNING,
    PAUSED,
    FINISHED
}

/**
 * Pure Kotlin domain model for a recorded GPS point (matches track_points schema v1 in ATURAN.md Bagian 7).
 */
data class TrackPoint(
    val latitude: Double,
    val longitude: Double,
    val altitude: Double,
    val hasAltitude: Boolean,
    val timestamp: Long,
    val accuracy: Float,
    val speed: Float,
    val segmentIndex: Int
)

/**
 * Data rute pribadi teroptimasi untuk layar Explore (ATURAN.md Bagian 14.4).
 */
data class RunRouteSummary(
    val run: RunSession,
    val startPoint: TrackPoint?,
    val endPoint: TrackPoint?,
    val segments: List<List<TrackPoint>>
)

/**
 * Pure Kotlin domain model for a running session (matches locked Room schema v1 in ATURAN.md Bagian 7).
 */
data class RunSession(
    val id: Long,
    val startTime: Long,
    val endTime: Long,
    val distanceMeters: Double,
    val durationSeconds: Long,
    val averagePace: Double,
    val averageSpeed: Double,
    val bestPace: Double? = null,
    val elevationGainMeters: Double? = null,
    val calories: Int?,
    val status: RunStatus,
    val name: String,
    val notes: String?,
    val recordSeconds: Map<PrCategory, Double> = emptyMap()
)

/**
 * Pengaturan lokal pengguna (DataStore pada Fase 5; in-memory dummy pada Fase 2).
 * Berat badan selalu opsional tanpa nilai default (ATURAN.md Bagian 14.2).
 */
data class UserSettings(
    val userName: String = "",
    val weightKg: Double? = null,
    val gpsIntervalSeconds: Int = DEFAULT_GPS_INTERVAL_SECONDS,
    val audioCueEnabled: Boolean = DEFAULT_AUDIO_CUE_ENABLED,
    val autoPauseEnabled: Boolean = DEFAULT_AUTO_PAUSE_ENABLED,
    val countdownEnabled: Boolean = DEFAULT_COUNTDOWN_ENABLED,
    val weeklyGoalKm: Double? = null
) {
    companion object {
        const val DEFAULT_GPS_INTERVAL_SECONDS = 1
        const val DEFAULT_AUDIO_CUE_ENABLED = true
        const val DEFAULT_AUTO_PAUSE_ENABLED = false
        const val DEFAULT_COUNTDOWN_ENABLED = true
        val ALLOWED_GPS_INTERVALS_SECONDS: List<Int> = listOf(1, 2, 3, 5)
        const val MIN_WEIGHT_KG = 20.0
        const val MAX_WEIGHT_KG = 300.0
        const val MAX_USER_NAME_LENGTH = 40
        const val MAX_ACTIVITY_NAME_LENGTH = 60
        const val MAX_ACTIVITY_NOTES_LENGTH = 500
    }
}
