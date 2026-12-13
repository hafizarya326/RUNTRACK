package com.runtrack.app.domain.usecase

import com.runtrack.app.domain.model.UserSettings
import kotlin.math.roundToInt

/**
 * Menghitung kecepatan rata-rata, kecepatan saat ini (km/jam), serta estimasi kalori
 * berdasarkan rumus resmi di ATURAN.md Bagian 9 & 14.2.
 */
class CalculateSpeed {

    fun averageSpeedKmh(
        distanceMeters: Double,
        activeDurationSeconds: Long
    ): Double {
        if (!distanceMeters.isFinite() || distanceMeters <= 0.0 || activeDurationSeconds <= 0L) {
            return 0.0
        }
        val distanceKm = distanceMeters / METERS_PER_KM
        val durationHours = activeDurationSeconds.toDouble() / SECONDS_PER_HOUR
        val speed = distanceKm / durationHours
        return if (speed.isFinite() && speed > 0.0) speed else 0.0
    }

    fun currentSpeedKmh(currentPaceSecondsPerKm: Double?): Double? {
        if (currentPaceSecondsPerKm == null ||
            !currentPaceSecondsPerKm.isFinite() ||
            currentPaceSecondsPerKm <= 0.0
        ) {
            return null
        }
        val speed = SECONDS_PER_HOUR / currentPaceSecondsPerKm
        return speed.takeIf { it.isFinite() && it > 0.0 }
    }

    /**
     * Estimasi kalori: bobotKg × jarakKm × 1,036 dibulatkan ke Int.
     * Jika berat badan belum diisi (null) atau di luar rentang wajar: kembalikan null -> UI tampil "--".
     * Tidak ada nilai default berat badan (ATURAN.md Bagian 14.2 & 15.13).
     */
    fun estimateCalories(
        weightKg: Double?,
        distanceMeters: Double
    ): Int? {
        if (weightKg == null ||
            !weightKg.isFinite() ||
            weightKg !in UserSettings.MIN_WEIGHT_KG..UserSettings.MAX_WEIGHT_KG
        ) {
            return null
        }
        if (!distanceMeters.isFinite() || distanceMeters <= 0.0) {
            return 0
        }
        val distanceKm = distanceMeters / METERS_PER_KM
        val kcal = weightKg * distanceKm * CALORIES_FACTOR_PER_KG_PER_KM
        return if (kcal.isFinite() && kcal >= 0.0) kcal.roundToInt() else null
    }

    companion object {
        private const val METERS_PER_KM = 1000.0
        private const val SECONDS_PER_HOUR = 3600.0
        const val CALORIES_FACTOR_PER_KG_PER_KM = 1.036
    }
}
