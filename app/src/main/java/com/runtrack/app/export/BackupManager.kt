package com.runtrack.app.export

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.runtrack.app.BuildConfig
import com.runtrack.app.data.local.RunDatabase
import com.runtrack.app.data.local.RunDatabaseProvider
import com.runtrack.app.data.local.SettingsDataStore
import com.runtrack.app.domain.model.UserSettings
import com.runtrack.app.service.TrackingStateHolder
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class BackupManifest(
    val appVersion: String,
    val dbSchemaVersion: Int,
    val backupTimestampIso: String,
    val backupTimestampMillis: Long,
    val activityCount: Int,
    val trackPointCount: Int
)

data class StagedBackup(
    val stagingDir: File,
    val manifest: BackupManifest,
    val settings: UserSettings
)

sealed class BackupException(message: String) : Exception(message) {
    class ActiveRunInProgress : BackupException("Selesaikan atau hentikan lari aktif sebelum backup/restore.")
    class InvalidArchive(reason: String) : BackupException(reason)
    class NewerSchemaVersion(
        val backupVersion: Int,
        val supportedVersion: Int
    ) : BackupException(
        "Versi skema backup (v$backupVersion) lebih baru dari aplikasi ini (v$supportedVersion). Perbarui RUNTRACK terlebih dahulu."
    )
    class RestoreRolledBack(cause: Throwable) : BackupException(
        "Pemulihan gagal dan data sebelumnya berhasil dikembalikan: ${cause.message ?: "kesalahan tidak diketahui"}"
    )
}

/**
 * Mengelola Backup & Restore ZIP lokal lewat Storage Access Framework (ATURAN.md Bagian 14.7 & 15.17).
 * - Backup: WAL checkpoint -> snapshot runtrack.db + manifest.json + settings.json (tanpa API key).
 * - Restore: validasi ZIP + integritas SQLite + versi skema -> konfirmasi user -> salinan pengaman
 *   + rollback otomatis bila gagal -> reload database & UI.
 */
class BackupManager(
    private val context: Context,
    private val databaseProvider: RunDatabaseProvider,
    private val settingsDataStore: SettingsDataStore,
    private val trackingStateHolder: TrackingStateHolder
) {
    private val ioMutex = Mutex()

    fun suggestedBackupFileName(
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val stamp = FILE_DATE_FORMATTER.format(Instant.ofEpochMilli(nowMillis).atZone(zoneId))
        return "RUNTRACK_backup_$stamp.zip"
    }

    suspend fun createBackupZip(outputUri: Uri): Result<BackupManifest> = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            val tempDir = File(context.cacheDir, "backup_tmp_${System.currentTimeMillis()}")
            runCatching {
                val snapshotDbFile = File(tempDir, ENTRY_DATABASE)
                val (manifest, settings) = databaseProvider.writeMutex.withLock {
                    ensureNoActiveRun()

                    val db = databaseProvider.current
                    val dao = db.runDao()
                    val activityCount = dao.countFinishedRuns()
                    val trackPointCount = dao.countAllTrackPoints()
                    val settings = settingsDataStore.readForRestore()

                    // Flush penuh seluruh WAL ke file database utama sebelum disalin (ATURAN.md 14.7)
                    db.checkpointWal()

                    val liveDbFile = context.getDatabasePath(RunDatabase.DATABASE_NAME)
                    if (!liveDbFile.exists() || liveDbFile.length() == 0L) {
                        throw IOException("File database lokal belum tersedia untuk dicadangkan.")
                    }

                    tempDir.mkdirs()
                    liveDbFile.copyTo(snapshotDbFile, overwrite = true)

                    val nowMillis = System.currentTimeMillis()
                    val manifest = BackupManifest(
                        appVersion = BuildConfig.VERSION_NAME,
                        dbSchemaVersion = RunDatabase.SCHEMA_VERSION,
                        backupTimestampIso = DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(nowMillis)),
                        backupTimestampMillis = nowMillis,
                        activityCount = activityCount,
                        trackPointCount = trackPointCount
                    )

                    verifySqliteIntegrity(snapshotDbFile, manifest)
                    manifest to settings
                }

                val outStream = context.contentResolver.openOutputStream(outputUri, "wt")
                    ?: throw IOException("Tidak dapat membuka file tujuan backup ZIP.")

                ZipOutputStream(BufferedOutputStream(outStream)).use { zip ->
                    writeTextEntry(zip, ENTRY_MANIFEST, serializeManifestJson(manifest))
                    writeTextEntry(zip, ENTRY_SETTINGS, serializeSettingsJson(settings))
                    writeFileEntry(zip, ENTRY_DATABASE, snapshotDbFile)
                }

                manifest
            }.also {
                tempDir.deleteRecursively()
            }
        }
    }

    /**
     * Tahap 1 Restore: ekstrak ke direktori staging privat, validasi Zip Slip, manifest.json,
     * versi skema <= versi skema app, serta integritas SQLite sebelum meminta konfirmasi user.
     */
    suspend fun inspectBackupZip(inputUri: Uri): Result<StagedBackup> = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            val stagingDir = File(context.cacheDir, "restore_staging_${System.currentTimeMillis()}")
            try {
                ensureNoActiveRun()
                stagingDir.mkdirs()

                val inStream = context.contentResolver.openInputStream(inputUri)
                    ?: throw BackupException.InvalidArchive("Tidak dapat membaca file ZIP yang dipilih.")

                var totalExtractedBytes = 0L
                ZipInputStream(BufferedInputStream(inStream)).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val entryName = entry.name
                            if (!isAllowedZipEntryName(entryName)) {
                                throw BackupException.InvalidArchive("File ZIP mengandung entri tidak valid: $entryName")
                            }
                            val targetFile = File(stagingDir, entryName)
                            totalExtractedBytes = extractEntrySafely(zis, targetFile, totalExtractedBytes)
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }

                val manifestFile = File(stagingDir, ENTRY_MANIFEST)
                if (!manifestFile.exists()) {
                    throw BackupException.InvalidArchive("File manifest.json tidak ditemukan di dalam backup ZIP.")
                }
                val manifest = parseManifestJson(manifestFile.readText(Charsets.UTF_8))
                    ?: throw BackupException.InvalidArchive("Format manifest.json rusak atau tidak valid.")

                if (manifest.dbSchemaVersion < 1) {
                    throw BackupException.InvalidArchive("Versi skema backup tidak valid.")
                }
                if (manifest.dbSchemaVersion > RunDatabase.SCHEMA_VERSION) {
                    throw BackupException.NewerSchemaVersion(
                        backupVersion = manifest.dbSchemaVersion,
                        supportedVersion = RunDatabase.SCHEMA_VERSION
                    )
                }

                val stagedDbFile = File(stagingDir, ENTRY_DATABASE)
                if (!stagedDbFile.exists() || stagedDbFile.length() == 0L) {
                    throw BackupException.InvalidArchive("Snapshot database runtrack.db tidak ditemukan di backup ZIP.")
                }

                verifySqliteIntegrity(stagedDbFile, manifest)

                val settingsFile = File(stagingDir, ENTRY_SETTINGS)
                val settings = if (settingsFile.exists()) {
                    parseSettingsJson(settingsFile.readText(Charsets.UTF_8)) ?: UserSettings()
                } else {
                    UserSettings()
                }

                Result.success(
                    StagedBackup(
                        stagingDir = stagingDir,
                        manifest = manifest,
                        settings = settings
                    )
                )
            } catch (error: Throwable) {
                stagingDir.deleteRecursively()
                Result.failure(error)
            }
        }
    }

    /**
     * Tahap 2 Restore (setelah dialog konfirmasi user): buat salinan pengaman data saat ini,
     * timpa database & pengaturan, verifikasi Room bisa dibuka, dan rollback otomatis bila gagal.
     */
    suspend fun applyStagedRestore(staged: StagedBackup): Result<BackupManifest> = withContext(Dispatchers.IO) {
        databaseProvider.writeMutex.withLock {
            withContext(NonCancellable) {
                val live = context.getDatabasePath(RunDatabase.DATABASE_NAME)
                val safetyDir = File(live.parentFile, "restore_safety_${System.nanoTime()}")
                val safe = File(safetyDir, ENTRY_DATABASE)
                val incoming = File(safetyDir, "incoming.db")
                var replaced = false
                var retainSafety = false
                var closed = false
                try {
                    ensureNoActiveRun()
                    val previous = settingsDataStore.readForRestore()
                    check(safetyDir.mkdir()) { "Gagal membuat direktori pengaman." }
                    File(staged.stagingDir, ENTRY_DATABASE).copyTo(incoming)
                    verifySqliteIntegrity(incoming, staged.manifest)

                    val db = databaseProvider.current
                    val original = staged.manifest.copy(
                        dbSchemaVersion = RunDatabase.SCHEMA_VERSION,
                        activityCount = db.runDao().countFinishedRuns(),
                        trackPointCount = db.runDao().countAllTrackPoints()
                    )
                    db.checkpointWal()
                    live.copyTo(safe)
                    verifySqliteIntegrity(safe, original)
                    File(safetyDir, ENTRY_SETTINGS).writeText(serializeSettingsJson(previous))
                    ensureNoActiveRun()
                    databaseProvider.closeCurrent()
                    closed = true
                    replaceDatabase(incoming, live)
                    replaced = true
                    val dao = databaseProvider.reopen().runDao()
                    verifyCounts(staged.manifest, dao.countFinishedRuns(), dao.countAllTrackPoints())
                    settingsDataStore.updateUserSettings(staged.settings)
                    Result.success(staged.manifest)
                } catch (error: Throwable) {
                    if (!replaced) {
                        if (closed) databaseProvider.reopen()
                        Result.failure(error)
                    } else {
                        try {
                            databaseProvider.closeCurrent()
                            // Keep the verified copy until Room has reopened successfully.
                            val rollbackFile = File(safetyDir, "rollback.db")
                            val source = runCatching {
                                Files.createLink(rollbackFile.toPath(), safe.toPath())
                                rollbackFile
                            }.getOrDefault(safe)
                            replaceDatabase(source, live)
                            databaseProvider.reopen().runDao().countFinishedRuns()
                            // DataStore commits atomically and is the last fallible operation.
                            Result.failure(BackupException.RestoreRolledBack(error))
                        } catch (rollback: Throwable) {
                            retainSafety = true
                            rollback.addSuppressed(error)
                            Result.failure(IOException(
                                "Pemulihan gagal. Periksa data sebelum mencoba lagi. Berkas pengaman dipertahankan di ${safetyDir.name}.",
                                rollback
                            ))
                        }
                    }
                } finally {
                    if (!retainSafety) safetyDir.deleteRecursively()
                    staged.stagingDir.deleteRecursively()
                }
            }
        }
    }

    fun discardStagedRestore(staged: StagedBackup) {
        staged.stagingDir.deleteRecursively()
    }

    private suspend fun ensureNoActiveRun() {
        if (trackingStateHolder.state.value.isActiveSession) {
            throw BackupException.ActiveRunInProgress()
        }
        val unfinishedCount = databaseProvider.current.runDao().countUnfinishedRuns()
        if (unfinishedCount > 0) {
            throw BackupException.ActiveRunInProgress()
        }
    }

    private fun verifySqliteIntegrity(dbFile: File, manifest: BackupManifest) {
        val sqlite = try {
            SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        } catch (error: Exception) {
            throw BackupException.InvalidArchive("File database di dalam backup rusak: ${error.message}")
        }
        sqlite.use { db ->
            val integrityOk = db.rawQuery("PRAGMA integrity_check", null).use { cursor ->
                cursor.moveToFirst() && cursor.getString(0).equals("ok", ignoreCase = true)
            }
            if (!integrityOk) {
                throw BackupException.InvalidArchive("Pemeriksaan integritas SQLite gagal.")
            }

            val userVersion = db.rawQuery("PRAGMA user_version", null).use { cursor ->
                if (cursor.moveToFirst()) cursor.getInt(0) else 0
            }
            if (userVersion != manifest.dbSchemaVersion || userVersion > RunDatabase.SCHEMA_VERSION) {
                throw BackupException.InvalidArchive(
                    "Versi database internal (v$userVersion) tidak cocok dengan manifest (v${manifest.dbSchemaVersion})."
                )
            }

            val tables = mutableSetOf<String>()
            db.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { cursor ->
                while (cursor.moveToNext()) {
                    tables.add(cursor.getString(0))
                }
            }
            if ("runs" !in tables || "track_points" !in tables) {
                throw BackupException.InvalidArchive("Tabel inti runs atau track_points tidak ditemukan di backup.")
            }
            fun count(sql: String) = db.rawQuery(sql, null).use {
                check(it.moveToFirst())
                it.getInt(0)
            }
            verifyCounts(manifest, count("SELECT COUNT(*) FROM runs WHERE status = 'FINISHED'"),
                count("SELECT COUNT(*) FROM track_points"))
            if (count("SELECT COUNT(*) FROM runs") != manifest.activityCount) {
                throw BackupException.InvalidArchive("Backup berisi sesi yang belum selesai.")
            }
        }
    }

    private fun writeTextEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun writeFileEntry(zip: ZipOutputStream, name: String, file: File) {
        zip.putNextEntry(ZipEntry(name))
        FileInputStream(file).use { input ->
            input.copyTo(zip, BUFFER_SIZE_BYTES)
        }
        zip.closeEntry()
    }

    private fun extractEntrySafely(
        zis: ZipInputStream,
        targetFile: File,
        currentTotalBytes: Long
    ): Long {
        var total = currentTotalBytes
        val buffer = ByteArray(BUFFER_SIZE_BYTES)
        FileOutputStream(targetFile).use { output ->
            while (true) {
                val read = zis.read(buffer)
                if (read <= 0) break
                total += read
                if (total > MAX_BACKUP_UNCOMPRESSED_BYTES) {
                    throw BackupException.InvalidArchive("Ukuran file backup melebihi batas aman.")
                }
                output.write(buffer, 0, read)
            }
        }
        return total
    }

    companion object {
        const val ENTRY_MANIFEST = "manifest.json"
        const val ENTRY_SETTINGS = "settings.json"
        const val ENTRY_DATABASE = "runtrack.db"

        private val ALLOWED_ENTRIES = setOf(ENTRY_MANIFEST, ENTRY_SETTINGS, ENTRY_DATABASE)
        private const val BUFFER_SIZE_BYTES = 8 * 1024
        private const val MAX_BACKUP_UNCOMPRESSED_BYTES = 200L * 1024L * 1024L
        private val FILE_DATE_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyyMMdd_HHmm", Locale.US)

        internal fun replaceDatabase(source: File, live: File) {
            for (suffix in listOf("-wal", "-shm", "-journal")) {
                Files.deleteIfExists(File(live.path + suffix).toPath())
            }
            Files.move(source.toPath(), live.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        }

        internal fun verifyCounts(manifest: BackupManifest, runs: Int, points: Int) {
            if (runs != manifest.activityCount || points != manifest.trackPointCount) {
                throw BackupException.InvalidArchive("Jumlah aktivitas atau titik GPS tidak sesuai dengan manifest.")
            }
        }

        fun isAllowedZipEntryName(entryName: String): Boolean =
            entryName in ALLOWED_ENTRIES && !entryName.contains("..") && !entryName.contains("/") && !entryName.contains("\\")

        fun serializeManifestJson(manifest: BackupManifest): String = buildString {
            append("{\n")
            append("  \"appVersion\": \"").append(escapeJson(manifest.appVersion)).append("\",\n")
            append("  \"dbSchemaVersion\": ").append(manifest.dbSchemaVersion).append(",\n")
            append("  \"backupTimestampIso\": \"").append(escapeJson(manifest.backupTimestampIso)).append("\",\n")
            append("  \"backupTimestampMillis\": ").append(manifest.backupTimestampMillis).append(",\n")
            append("  \"activityCount\": ").append(manifest.activityCount).append(",\n")
            append("  \"trackPointCount\": ").append(manifest.trackPointCount).append("\n")
            append("}\n")
        }

        fun parseManifestJson(json: String): BackupManifest? {
            val appVersion = extractJsonString(json, "appVersion") ?: return null
            val schemaVersion = extractJsonLong(json, "dbSchemaVersion")?.toInt() ?: return null
            val tsIso = extractJsonString(json, "backupTimestampIso") ?: return null
            val tsMillis = extractJsonLong(json, "backupTimestampMillis") ?: 0L
            val activityCount = extractJsonLong(json, "activityCount")?.toInt() ?: return null
            val pointCount = extractJsonLong(json, "trackPointCount")?.toInt() ?: 0
            return BackupManifest(
                appVersion = appVersion,
                dbSchemaVersion = schemaVersion,
                backupTimestampIso = tsIso,
                backupTimestampMillis = tsMillis,
                activityCount = activityCount,
                trackPointCount = pointCount
            )
        }

        fun serializeSettingsJson(settings: UserSettings): String = buildString {
            // Hanya menyimpan pengaturan lokal — TIDAK ada API key (ATURAN.md 14.7)
            val weightToken = settings.weightKg?.takeIf {
                it.isFinite() && it in UserSettings.MIN_WEIGHT_KG..UserSettings.MAX_WEIGHT_KG
            }?.let { String.format(Locale.US, "%.2f", it) } ?: "null"

            append("{\n")
            append("  \"userName\": \"").append(escapeJson(settings.userName)).append("\",\n")
            append("  \"weightKg\": ").append(weightToken).append(",\n")
            append("  \"gpsIntervalSeconds\": ").append(settings.gpsIntervalSeconds).append(",\n")
            append("  \"audioCueEnabled\": ").append(settings.audioCueEnabled).append(",\n")
            append("  \"autoPauseEnabled\": ").append(settings.autoPauseEnabled).append(",\n")
            append("  \"weeklyGoalKm\": ").append(settings.weeklyGoalKm).append(",\n")
            append("  \"countdownEnabled\": ").append(settings.countdownEnabled).append("\n")
            append("}\n")
        }

        fun parseSettingsJson(json: String): UserSettings? {
            val userName = extractJsonString(json, "userName") ?: return null
            val rawWeight = extractJsonDoubleOrNull(json, "weightKg")
            val validWeight = rawWeight?.takeIf {
                it.isFinite() && it in UserSettings.MIN_WEIGHT_KG..UserSettings.MAX_WEIGHT_KG
            }
            val rawInterval = extractJsonLong(json, "gpsIntervalSeconds")?.toInt()
                ?: UserSettings.DEFAULT_GPS_INTERVAL_SECONDS
            val validInterval = if (rawInterval in UserSettings.ALLOWED_GPS_INTERVALS_SECONDS) {
                rawInterval
            } else {
                UserSettings.DEFAULT_GPS_INTERVAL_SECONDS
            }
            val audioCueEnabled = extractJsonBoolean(json, "audioCueEnabled")
                ?: UserSettings.DEFAULT_AUDIO_CUE_ENABLED
            val autoPauseEnabled = extractJsonBoolean(json, "autoPauseEnabled")
                ?: UserSettings.DEFAULT_AUTO_PAUSE_ENABLED
            val countdownEnabled = extractJsonBoolean(json, "countdownEnabled")
                ?: UserSettings.DEFAULT_COUNTDOWN_ENABLED
            return UserSettings(
                userName = userName.trim().take(UserSettings.MAX_USER_NAME_LENGTH),
                weightKg = validWeight,
                gpsIntervalSeconds = validInterval,
                audioCueEnabled = audioCueEnabled,
                autoPauseEnabled = autoPauseEnabled,
                weeklyGoalKm = extractJsonDoubleOrNull(json, "weeklyGoalKm")?.takeIf { it in 0.01..999.99 },
                countdownEnabled = countdownEnabled
            )
        }

        private fun escapeJson(value: String): String = buildString(value.length) {
            for (ch in value) {
                when (ch) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> append(ch)
                }
            }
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

        private fun extractJsonString(json: String, key: String): String? {
            val regex = Regex("\"$key\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
            val match = regex.find(json) ?: return null
            return unescapeJson(match.groupValues[1])
        }

        private fun extractJsonLong(json: String, key: String): Long? {
            val regex = Regex("\"$key\"\\s*:\\s*(-?\\d+)")
            return regex.find(json)?.groupValues?.get(1)?.toLongOrNull()
        }

        private fun extractJsonDoubleOrNull(json: String, key: String): Double? {
            val nullRegex = Regex("\"$key\"\\s*:\\s*null\\b")
            if (nullRegex.containsMatchIn(json)) return null
            val numRegex = Regex("\"$key\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?)")
            return numRegex.find(json)?.groupValues?.get(1)?.toDoubleOrNull()
        }

        private fun extractJsonBoolean(json: String, key: String): Boolean? {
            val regex = Regex("\"$key\"\\s*:\\s*(true|false)\\b")
            return when (regex.find(json)?.groupValues?.get(1)) {
                "true" -> true
                "false" -> false
                else -> null
            }
        }
    }
}
