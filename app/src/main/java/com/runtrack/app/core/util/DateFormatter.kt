package com.runtrack.app.core.util

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class TimeOfDayBucket {
    MORNING,
    AFTERNOON,
    EVENING,
    NIGHT
}

object DateFormatter {
    private val indonesianLocale: Locale = Locale.forLanguageTag("id-ID")
    private val fullDateFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEEE, d MMM yyyy", indonesianLocale)
    private val dateTimeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("d MMM yyyy · HH:mm", indonesianLocale)
    private val shortDateFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("d MMM yyyy", indonesianLocale)

    fun formatFullDate(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(epochMillis).atZone(zoneId).format(fullDateFormatter)

    fun formatRunDateTime(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(epochMillis).atZone(zoneId).format(dateTimeFormatter)

    fun formatShortDate(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(epochMillis).atZone(zoneId).format(shortDateFormatter)

    fun currentTimeOfDay(epochMillis: Long = System.currentTimeMillis(), zoneId: ZoneId = ZoneId.systemDefault()): TimeOfDayBucket {
        val hour = Instant.ofEpochMilli(epochMillis).atZone(zoneId).hour
        return when (hour) {
            in 4..10 -> TimeOfDayBucket.MORNING
            in 11..14 -> TimeOfDayBucket.AFTERNOON
            in 15..18 -> TimeOfDayBucket.EVENING
            else -> TimeOfDayBucket.NIGHT
        }
    }
}
