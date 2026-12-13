package com.runtrack.app.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.runtrack.app.domain.model.RunStatus

/**
 * Skema tabel `runs` v1 terkunci (ATURAN.md Bagian 7).
 * Dilarang menambah/mengubah kolom tanpa izin user + Migration + test migrasi.
 */
@Entity(tableName = "runs")
data class RunEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val startTime: Long,
    val endTime: Long,
    val distanceMeters: Double,
    val durationSeconds: Long,
    val averagePace: Double,
    val averageSpeed: Double,
    val calories: Int?,
    val status: RunStatus,
    val name: String,
    val notes: String?
)
