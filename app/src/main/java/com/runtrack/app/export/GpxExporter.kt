package com.runtrack.app.export

import android.content.Context
import android.net.Uri
import com.runtrack.app.BuildConfig
import com.runtrack.app.domain.model.RunSession
import com.runtrack.app.domain.model.TrackPoint
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Mengekspor satu aktivitas lari ke format GPX 1.1 standar (ATURAN.md Bagian 14.3 & 14.7).
 * Setiap segmentIndex ditulis sebagai <trkseg> terpisah agar tidak ada garis lurus menyeberangi jeda.
 */
class GpxExporter {

    fun suggestedFileName(
        run: RunSession,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val stamp = FILE_DATE_FORMATTER.format(Instant.ofEpochMilli(run.startTime).atZone(zoneId))
        val safeTitle = run.name
            .trim()
            .replace(Regex("[^A-Za-z0-9]+"), "_")
            .trim('_')
            .take(MAX_FILENAME_TITLE_LENGTH)
            .ifEmpty { "Run" }
        return "RUNTRACK_${stamp}_${safeTitle}.gpx"
    }

    fun buildGpxXml(
        run: RunSession,
        points: List<TrackPoint>,
        creatorName: String = "RUNTRACK ${BuildConfig.VERSION_NAME}"
    ): String {
        val sb = StringBuilder(INITIAL_BUFFER_CAPACITY)
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append("<gpx version=\"1.1\" creator=\"").append(escapeXml(creatorName)).append("\"\n")
        sb.append("    xmlns=\"http://www.topografix.com/GPX/1/1\"\n")
        sb.append("    xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\"\n")
        sb.append("    xsi:schemaLocation=\"http://www.topografix.com/GPX/1/1 http://www.topografix.com/GPX/1/1/gpx.xsd\">\n")

        sb.append("  <metadata>\n")
        sb.append("    <name>").append(escapeXml(run.name)).append("</name>\n")
        if (!run.notes.isNullOrBlank()) {
            sb.append("    <desc>").append(escapeXml(run.notes)).append("</desc>\n")
        }
        sb.append("    <time>").append(formatIsoUtc(run.startTime)).append("</time>\n")
        sb.append("  </metadata>\n")

        sb.append("  <trk>\n")
        sb.append("    <name>").append(escapeXml(run.name)).append("</name>\n")
        sb.append("    <type>running</type>\n")

        val segments = points
            .groupBy { it.segmentIndex }
            .toSortedMap()

        for (segmentPoints in segments.values) {
            val ordered = segmentPoints.sortedBy { it.timestamp }
            if (ordered.isEmpty()) continue
            sb.append("    <trkseg>\n")
            for (pt in ordered) {
                val latStr = String.format(Locale.US, "%.6f", pt.latitude)
                val lonStr = String.format(Locale.US, "%.6f", pt.longitude)
                sb.append("      <trkpt lat=\"").append(latStr).append("\" lon=\"").append(lonStr).append("\">\n")
                if (pt.hasAltitude && pt.altitude.isFinite()) {
                    val eleStr = String.format(Locale.US, "%.1f", pt.altitude)
                    sb.append("        <ele>").append(eleStr).append("</ele>\n")
                }
                sb.append("        <time>").append(formatIsoUtc(pt.timestamp)).append("</time>\n")
                sb.append("      </trkpt>\n")
            }
            sb.append("    </trkseg>\n")
        }

        sb.append("  </trk>\n")
        sb.append("</gpx>\n")
        return sb.toString()
    }

    suspend fun exportToUri(
        context: Context,
        outputUri: Uri,
        run: RunSession,
        points: List<TrackPoint>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val xml = buildGpxXml(run = run, points = points)
            val stream = context.contentResolver.openOutputStream(outputUri, "wt")
                ?: throw IOException("Tidak dapat membuka tujuan penyimpanan GPX.")
            stream.use { output ->
                output.write(xml.toByteArray(Charsets.UTF_8))
                output.flush()
            }
        }
    }

    companion object {
        private const val INITIAL_BUFFER_CAPACITY = 2048
        private const val MAX_FILENAME_TITLE_LENGTH = 28
        private val FILE_DATE_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyyMMdd_HHmm", Locale.US)

        fun formatIsoUtc(epochMillis: Long): String =
            DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(epochMillis))

        fun escapeXml(raw: String): String {
            val out = StringBuilder(raw.length)
            for (ch in raw) {
                when (ch) {
                    '&' -> out.append("&amp;")
                    '<' -> out.append("&lt;")
                    '>' -> out.append("&gt;")
                    '"' -> out.append("&quot;")
                    '\'' -> out.append("&apos;")
                    else -> out.append(ch)
                }
            }
            return out.toString()
        }
    }
}
