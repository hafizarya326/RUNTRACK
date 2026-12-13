package com.runtrack.app.data.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Skema tabel `track_points` v1 terkunci (ATURAN.md Bagian 7).
 * FK ke runs.id dengan ON DELETE CASCADE + index runId & index gabungan (runId, segmentIndex, timestamp).
 */
@Entity(
    tableName = "track_points",
    foreignKeys = [
        ForeignKey(
            entity = RunEntity::class,
            parentColumns = ["id"],
            childColumns = ["runId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["runId"]),
        Index(value = ["runId", "segmentIndex", "timestamp"])
    ]
)
data class TrackPointEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val runId: Long,
    val latitude: Double,
    val longitude: Double,
    val altitude: Double,
    val timestamp: Long,
    val accuracy: Float,
    val speed: Float,
    val segmentIndex: Int
)
