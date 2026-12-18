package com.runtrack.app.export

import com.runtrack.app.domain.model.UserSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupManagerTest {

    @Test
    fun `manifest json round-trip preserves all metadata fields`() {
        val original = BackupManifest(
            appVersion = "1.0.0",
            dbSchemaVersion = 1,
            backupTimestampIso = "2026-12-13T08:00:00Z",
            backupTimestampMillis = 1_797_148_800_000L,
            activityCount = 14,
            trackPointCount = 9_420
        )

        val serialized = BackupManager.serializeManifestJson(original)
        val parsed = BackupManager.parseManifestJson(serialized)

        assertNotNull(parsed)
        assertEquals(original, parsed)
    }

    @Test
    fun `settings json round-trip supports filled weight and excludes API key`() {
        val original = UserSettings(
            userName = "Budi \"Pelari\" Santoso",
            weightKg = 68.5,
            gpsIntervalSeconds = 2,
            audioCueEnabled = false,
            autoPauseEnabled = true,
            countdownEnabled = false,
            weeklyGoalKm = 12.75
        )

        val serialized = BackupManager.serializeSettingsJson(original)
        assertFalse(serialized.contains("MAPS_API_KEY", ignoreCase = true))
        assertFalse(serialized.contains("apiKey", ignoreCase = true))

        val parsed = BackupManager.parseSettingsJson(serialized)
        assertEquals(original, parsed)
    }

    @Test
    fun `settings json stays backward compatible with legacy v1 backup without audioCue or autoPause`() {
        val legacyJson = """
            {
              "userName": "Pelari Lama",
              "weightKg": 64.0,
              "gpsIntervalSeconds": 1
            }
        """.trimIndent()

        val parsed = BackupManager.parseSettingsJson(legacyJson)
        assertNotNull(parsed)
        assertEquals("Pelari Lama", parsed?.userName)
        assertEquals(64.0, parsed?.weightKg)
        assertEquals(UserSettings.DEFAULT_AUDIO_CUE_ENABLED, parsed?.audioCueEnabled)
        assertEquals(UserSettings.DEFAULT_AUTO_PAUSE_ENABLED, parsed?.autoPauseEnabled)
        assertEquals(UserSettings.DEFAULT_COUNTDOWN_ENABLED, parsed?.countdownEnabled)
        assertEquals(null, parsed?.weeklyGoalKm)
    }

    @Test
    fun `settings json preserves null weight without inventing default`() {
        val original = UserSettings(
            userName = "Pelari",
            weightKg = null,
            gpsIntervalSeconds = 1
        )

        val serialized = BackupManager.serializeSettingsJson(original)
        assertTrue(serialized.contains("\"weightKg\": null"))

        val parsed = BackupManager.parseSettingsJson(serialized)
        assertNotNull(parsed)
        assertNull(parsed?.weightKg)
        assertEquals(1, parsed?.gpsIntervalSeconds)
    }

    @Test
    fun `settings json sanitizes out-of-range weight and unsupported gps interval`() {
        val malformedJson = """
            {
              "userName": "Runner",
              "weightKg": 999.0,
              "gpsIntervalSeconds": 99
            }
        """.trimIndent()

        val parsed = BackupManager.parseSettingsJson(malformedJson)
        assertNotNull(parsed)
        assertNull(parsed?.weightKg)
        assertEquals(UserSettings.DEFAULT_GPS_INTERVAL_SECONDS, parsed?.gpsIntervalSeconds)
    }

    @Test
    fun `isAllowedZipEntryName allows exact backup files and blocks Zip Slip paths`() {
        assertTrue(BackupManager.isAllowedZipEntryName(BackupManager.ENTRY_MANIFEST))
        assertTrue(BackupManager.isAllowedZipEntryName(BackupManager.ENTRY_SETTINGS))
        assertTrue(BackupManager.isAllowedZipEntryName(BackupManager.ENTRY_DATABASE))

        assertFalse(BackupManager.isAllowedZipEntryName("../runtrack.db"))
        assertFalse(BackupManager.isAllowedZipEntryName("sub/manifest.json"))
        assertFalse(BackupManager.isAllowedZipEntryName("..\\settings.json"))
        assertFalse(BackupManager.isAllowedZipEntryName("local.properties"))
        assertFalse(BackupManager.isAllowedZipEntryName("evil.sh"))
    }
}
