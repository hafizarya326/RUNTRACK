package com.runtrack.app.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateCheckerTest {

    @Test
    fun `parseAndCompare returns UpdateAvailable when remote versionCode is newer`() {
        val json = """
            {
              "latestVersionCode": 4,
              "latestVersionName": "1.2.0",
              "downloadPageUrl": "https://runtrack.example.com",
              "notes": "Tambah Audio Cue 1 km & Auto-Pause."
            }
        """.trimIndent()

        val result = AppUpdateChecker.parseAndCompare(json, currentVersionCode = 3, currentVersionName = "1.1.1")

        assertTrue(result is UpdateCheckResult.UpdateAvailable)
        val info = (result as UpdateCheckResult.UpdateAvailable).info
        assertEquals(4, info.latestVersionCode)
        assertEquals("1.2.0", info.latestVersionName)
        assertEquals("https://runtrack.example.com", info.downloadPageUrl)
        assertEquals("Tambah Audio Cue 1 km & Auto-Pause.", info.releaseNotes)
    }

    @Test
    fun `parseAndCompare returns UpToDate when remote versionCode equals or is lower`() {
        val json = """
            {
              "latestVersionCode": 3,
              "latestVersionName": "1.1.1",
              "downloadPageUrl": "https://runtrack.example.com",
              "notes": "Rilis saat ini"
            }
        """.trimIndent()

        val result = AppUpdateChecker.parseAndCompare(json, currentVersionCode = 3, currentVersionName = "1.1.1")

        assertEquals(UpdateCheckResult.UpToDate("1.1.1"), result)
    }

    @Test
    fun `parseAndCompare rejects non-HTTPS download URLs and malformed JSON`() {
        val insecure = """
            {
              "latestVersionCode": 9,
              "latestVersionName": "2.0.0",
              "downloadPageUrl": "http://insecure.example.com/app.apk",
              "notes": "Insecure"
            }
        """.trimIndent()

        assertEquals(
            UpdateCheckResult.Unavailable,
            AppUpdateChecker.parseAndCompare(insecure, currentVersionCode = 3, currentVersionName = "1.1.1")
        )
        assertEquals(
            UpdateCheckResult.Unavailable,
            AppUpdateChecker.parseAndCompare("{broken", currentVersionCode = 3, currentVersionName = "1.1.1")
        )
    }
}
