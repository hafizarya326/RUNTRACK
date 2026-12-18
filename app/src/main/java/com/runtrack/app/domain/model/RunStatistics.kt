package com.runtrack.app.domain.model

data class DailyDistance(
    val dayIndex: Int, // 0 = Senin .. 6 = Minggu
    val distanceKm: Double
)

data class MonthlyDistance(
    val year: Int,
    val monthNumber: Int, // 1 = Jan .. 12 = Des
    val distanceKm: Double,
    val runCount: Int
)

data class PaceSplit(
    val splitNumber: Int,
    val distanceMeters: Double,
    val paceSecondsPerKm: Double,
    val isPartial: Boolean
)

data class PersonalRecord(
    val category: PrCategory,
    val valueText: String,
    val runId: Long,
    val achievedAtMillis: Long
)

enum class PrCategory {
    FASTEST_1K,
    FASTEST_5K,
    FASTEST_10K,
    LONGEST_RUN
}

data class RunStatistics(
    val weeklyDistanceKm: Double,
    val monthlyDistanceKm: Double,
    val totalDistanceKm: Double,
    val weeklyRuns: Int,
    val monthlyRuns: Int = 0,
    val totalRuns: Int,
    val averagePaceSecondsPerKm: Double,
    val weeklyAveragePaceSecondsPerKm: Double,
    val monthlyAveragePaceSecondsPerKm: Double = 0.0,
    val longestRunKm: Double,
    val weeklyDailyDistances: List<DailyDistance>,
    val monthlyDistances: List<MonthlyDistance> = emptyList(),
    val personalRecords: List<PersonalRecord>,
    val today: java.time.LocalDate = java.time.LocalDate.now(),
    val activityKm: Map<java.time.LocalDate, Double> = emptyMap()
) {
    val hasFirst5K get() = longestRunKm >= 5.0
    val has100Km get() = totalDistanceKm >= 100.0
}
