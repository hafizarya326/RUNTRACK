package com.runtrack.app.domain.usecase

object WeeklyGoal {
    private val input = Regex("""[0-9]{1,3}([.,][0-9]{1,2})?""")

    fun parse(text: String): Double? =
        text.trim().takeIf(input::matches)?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it > 0 }

    fun percent(distanceKm: Double, goalKm: Double): Int {
        if (!distanceKm.isFinite() || !goalKm.isFinite() || goalKm <= 0 || distanceKm <= 0) return 0
        if (distanceKm >= goalKm) return 100
        return (distanceKm * 100 / goalKm + 1e-9).toInt().coerceAtMost(99)
    }

    fun progress(distanceKm: Double, goalKm: Double): Float =
        if (distanceKm.isFinite() && goalKm > 0) (distanceKm / goalKm).coerceIn(0.0, 1.0).toFloat()
        else 0f
}
