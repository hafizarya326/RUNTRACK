package com.runtrack.app.core.util

import org.junit.Assert.assertEquals
import org.junit.Test

class KilometerCueFormatterTest {

    @Test
    fun completedKilometers_returnsFloorIntegerMilestones() {
        assertEquals(0, KilometerCueFormatter.completedKilometers(-5.0))
        assertEquals(0, KilometerCueFormatter.completedKilometers(0.0))
        assertEquals(0, KilometerCueFormatter.completedKilometers(999.9))
        assertEquals(1, KilometerCueFormatter.completedKilometers(1_000.0))
        assertEquals(1, KilometerCueFormatter.completedKilometers(1_999.0))
        assertEquals(2, KilometerCueFormatter.completedKilometers(2_045.5))
        assertEquals(0, KilometerCueFormatter.completedKilometers(Double.NaN))
    }

    @Test
    fun formatDurationSpeech_formatsIndonesianUnitsCleanly() {
        assertEquals("0 detik", KilometerCueFormatter.formatDurationSpeech(0L))
        assertEquals("45 detik", KilometerCueFormatter.formatDurationSpeech(45L))
        assertEquals("5 menit", KilometerCueFormatter.formatDurationSpeech(300L))
        assertEquals("5 menit 14 detik", KilometerCueFormatter.formatDurationSpeech(314L))
        assertEquals("1 jam", KilometerCueFormatter.formatDurationSpeech(3_600L))
        assertEquals("1 jam 5 menit 12 detik", KilometerCueFormatter.formatDurationSpeech(3_912L))
    }

    @Test
    fun formatSplitAnnouncement_buildsNaturalIndonesianCueWithAndWithoutSplitPace() {
        val text = KilometerCueFormatter.formatSplitAnnouncement(
            completedKm = 2,
            totalDurationSeconds = 632L,
            splitPaceSeconds = 314L
        )
        assertEquals(
            "Kilometer 2 selesai. Total waktu 10 menit 32 detik. Pace kilometer ini 5 menit 14 detik per kilometer.",
            text
        )

        val noSplit = KilometerCueFormatter.formatSplitAnnouncement(
            completedKm = 1,
            totalDurationSeconds = 300L,
            splitPaceSeconds = 0L
        )
        assertEquals("Kilometer 1 selesai. Total waktu 5 menit.", noSplit)
        assertEquals("", KilometerCueFormatter.formatSplitAnnouncement(0, 100L, 100L))
    }

    @Test
    fun computeSplitPaceSeconds_dividesMultiKmJumpAccurately() {
        assertEquals(
            310L,
            KilometerCueFormatter.computeSplitPaceSeconds(
                currentDurationSeconds = 920L,
                durationAtLastKmSeconds = 300L,
                crossedKilometers = 2
            )
        )
    }

    @Test
    fun formatSplitAnnouncement_appendsPacerDeltaAndTargetReachedCleanly() {
        val faster = KilometerCueFormatter.formatSplitAnnouncement(
            completedKm = 2,
            totalDurationSeconds = 644L,
            splitPaceSeconds = 322L,
            paceDeltaSeconds = -8
        )
        assertEquals(
            "Kilometer 2 selesai. Total waktu 10 menit 44 detik. Pace kilometer ini 5 menit 22 detik per kilometer. Lebih cepat 8 detik dari target.",
            faster
        )

        val slower = KilometerCueFormatter.formatSplitAnnouncement(
            completedKm = 3,
            totalDurationSeconds = 1_000L,
            splitPaceSeconds = 345L,
            paceDeltaSeconds = 15
        )
        assertEquals(
            "Kilometer 3 selesai. Total waktu 16 menit 40 detik. Pace kilometer ini 5 menit 45 detik per kilometer. Lebih lambat 15 detik dari target.",
            slower
        )

        val mergedDistanceTarget = KilometerCueFormatter.formatSplitAnnouncement(
            completedKm = 5,
            totalDurationSeconds = 1_500L,
            splitPaceSeconds = 300L,
            distanceTargetReachedMeters = 5_000.0
        )
        assertEquals(
            "Target jarak 5 kilometer tercapai. Total waktu 25 menit. Pace kilometer ini 5 menit per kilometer.",
            mergedDistanceTarget
        )
    }

    @Test
    fun formatTargetReachedAnnouncements_handleDecimalKilometersAndMinutes() {
        assertEquals(
            "Target jarak 21 koma 1 kilometer tercapai. Total waktu 1 jam 55 menit.",
            KilometerCueFormatter.formatDistanceTargetReachedAnnouncement(21_100.0, 6_900L)
        )
        assertEquals(
            "Target waktu 30 menit tercapai. Jarak tempuh 5 koma 4 kilometer.",
            KilometerCueFormatter.formatDurationTargetReachedAnnouncement(1_800L, 5_420.0)
        )
    }
}
