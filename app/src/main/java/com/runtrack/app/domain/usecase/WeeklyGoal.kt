package com.runtrack.app.domain.usecase

object WeeklyGoal {
    private val input = Regex("""[0-9]{1,3}([.,][0-9]{1,2})?""")

    fun parse(text: String): Double? =
        text.trim().takeIf(input::matches)?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it > 0 }

    fun progress(distanceKm: Double, goalKm: Double): Float =
        if (distanceKm.isFinite() && goalKm > 0) (distanceKm / goalKm).coerceIn(0.0, 1.0).toFloat()
        else 0f
}
