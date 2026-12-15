package com.runtrack.app.core.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.runtrack.app.BuildConfig
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AppUpdateInfo(
    val latestVersionCode: Int,
    val latestVersionName: String,
    val downloadPageUrl: String,
    val releaseNotes: String
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val info: AppUpdateInfo) : UpdateCheckResult
    data class UpToDate(val currentVersionName: String) : UpdateCheckResult
    data object Unavailable : UpdateCheckResult
}

/**
 * Pengecek pembaruan ringan read-only ke file statis version.json via HTTPS (tanpa backend/library/izin baru).
 * Tidak pernah meminta REQUEST_INSTALL_PACKAGES; tombol unduh hanya membuka halaman web di browser sistem.
 * Saat offline atau gagal, kembali secara senyap tanpa mengganggu fitur inti.
 */
class AppUpdateChecker(
    private val manifestUrl: String = DEFAULT_MANIFEST_URL
) {

    suspend fun checkForUpdate(
        currentVersionCode: Int = BuildConfig.VERSION_CODE,
        currentVersionName: String = BuildConfig.VERSION_NAME
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        if (!manifestUrl.startsWith(HTTPS_PREFIX, ignoreCase = true)) {
            return@withContext UpdateCheckResult.Unavailable
        }
        val body = fetchHttpsText(manifestUrl) ?: return@withContext UpdateCheckResult.Unavailable
        parseAndCompare(
            json = body,
            currentVersionCode = currentVersionCode,
            currentVersionName = currentVersionName
        )
    }

    private fun fetchHttpsText(urlString: String): String? {
        var connection: HttpsURLConnection? = null
        return try {
            val url = URL(urlString)
            connection = (url.openConnection() as? HttpsURLConnection) ?: return null
            connection.requestMethod = "GET"
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.useCaches = false
            connection.setRequestProperty(
                "User-Agent",
                "${BuildConfig.APPLICATION_ID}/${BuildConfig.VERSION_NAME}"
            )
            if (connection.responseCode != HttpsURLConnection.HTTP_OK) {
                return null
            }
            BufferedInputStream(connection.inputStream).use { input ->
                val buffer = ByteArray(BUFFER_BYTES)
                val out = ByteArrayOutputStream()
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_RESPONSE_BYTES) return null
                    out.write(buffer, 0, read)
                }
                out.toString(Charsets.UTF_8.name())
            }
        } catch (_: Throwable) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    companion object {
        const val DEFAULT_MANIFEST_URL =
            "https://raw.githubusercontent.com/hafizarya326/RUNTRACK/main/landing/version.json"
        private const val HTTPS_PREFIX = "https://"
        private const val TIMEOUT_MS = 5_000
        private const val BUFFER_BYTES = 2_048
        private const val MAX_RESPONSE_BYTES = 8 * 1024

        fun parseAndCompare(
            json: String,
            currentVersionCode: Int,
            currentVersionName: String
        ): UpdateCheckResult {
            val latestCode = extractJsonInt(json, "latestVersionCode")
                ?: return UpdateCheckResult.Unavailable
            val latestName = extractJsonString(json, "latestVersionName")?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: return UpdateCheckResult.Unavailable
            val downloadUrl = extractJsonString(json, "downloadPageUrl")?.trim()
                ?.takeIf { it.startsWith(HTTPS_PREFIX, ignoreCase = true) }
                ?: return UpdateCheckResult.Unavailable
            val notes = extractJsonString(json, "notes")?.trim().orEmpty()

            return if (latestCode > currentVersionCode) {
                UpdateCheckResult.UpdateAvailable(
                    AppUpdateInfo(
                        latestVersionCode = latestCode,
                        latestVersionName = latestName,
                        downloadPageUrl = downloadUrl,
                        releaseNotes = notes
                    )
                )
            } else {
                UpdateCheckResult.UpToDate(currentVersionName = currentVersionName)
            }
        }

        fun openDownloadPage(context: Context, url: String) {
            if (!url.startsWith(HTTPS_PREFIX, ignoreCase = true)) return
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }

        private fun extractJsonInt(json: String, key: String): Int? {
            val regex = Regex("\"$key\"\\s*:\\s*(\\d+)")
            return regex.find(json)?.groupValues?.get(1)?.toIntOrNull()
        }

        private fun extractJsonString(json: String, key: String): String? {
            val regex = Regex("\"$key\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
            val raw = regex.find(json)?.groupValues?.get(1) ?: return null
            return unescapeJson(raw)
        }

        private fun unescapeJson(raw: String): String {
            val out = StringBuilder(raw.length)
            var i = 0
            while (i < raw.length) {
                val ch = raw[i]
                if (ch == '\\' && i + 1 < raw.length) {
                    when (val next = raw[i + 1]) {
                        '\\' -> out.append('\\')
                        '"' -> out.append('"')
                        'n' -> out.append('\n')
                        'r' -> out.append('\r')
                        't' -> out.append('\t')
                        '/' -> out.append('/')
                        else -> out.append(next)
                    }
                    i += 2
                } else {
                    out.append(ch)
                    i++
                }
            }
            return out.toString()
        }
    }
}
