package com.runtrack.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.runtrack.app.data.model.RunEntity
import com.runtrack.app.data.model.TrackPointEntity
import com.runtrack.app.domain.model.RunStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface RunDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertRun(run: RunEntity): Long

    @Update
    suspend fun updateRun(run: RunEntity): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTrackPoints(points: List<TrackPointEntity>)

    @Query("SELECT * FROM runs WHERE status = 'FINISHED' ORDER BY startTime DESC")
    fun observeFinishedRuns(): Flow<List<RunEntity>>

    @Query("SELECT * FROM runs WHERE status = 'FINISHED' ORDER BY startTime DESC LIMIT :limit")
    fun observeRecentFinishedRuns(limit: Int): Flow<List<RunEntity>>

    @Query("SELECT * FROM track_points WHERE runId IN (:runIds) ORDER BY runId ASC, segmentIndex ASC, timestamp ASC")
    suspend fun getTrackPointsForRuns(runIds: List<Long>): List<TrackPointEntity>

    // Query efisien untuk mengambil hanya titik awal dan akhir tiap run (ATURAN.md Bagian 14.4)
    @Query(
        """
        SELECT tp.* FROM track_points tp
        INNER JOIN (
            SELECT runId, MIN(id) AS firstId, MAX(id) AS lastId
            FROM track_points
            WHERE runId IN (:runIds)
            GROUP BY runId
        ) bounds
        ON tp.runId = bounds.runId AND (tp.id = bounds.firstId OR tp.id = bounds.lastId)
        ORDER BY tp.runId ASC, tp.id ASC
        """
    )
    suspend fun getEndpointTrackPointsForRuns(runIds: List<Long>): List<TrackPointEntity>

    @Query("SELECT * FROM runs WHERE id = :runId LIMIT 1")
    fun observeRunById(runId: Long): Flow<RunEntity?>

    @Query("SELECT * FROM runs WHERE id = :runId LIMIT 1")
    suspend fun getRunById(runId: Long): RunEntity?

    @Query("SELECT * FROM runs WHERE status IN ('RUNNING', 'PAUSED') ORDER BY startTime DESC LIMIT 1")
    fun observeUnfinishedRun(): Flow<RunEntity?>

    @Query("SELECT * FROM runs WHERE status IN ('RUNNING', 'PAUSED') ORDER BY startTime DESC LIMIT 1")
    suspend fun getLatestUnfinishedRun(): RunEntity?

    @Query("SELECT * FROM track_points WHERE runId = :runId ORDER BY segmentIndex ASC, timestamp ASC")
    fun observeTrackPoints(runId: Long): Flow<List<TrackPointEntity>>

    @Query("SELECT * FROM track_points WHERE runId = :runId ORDER BY segmentIndex ASC, timestamp ASC")
    suspend fun getTrackPoints(runId: Long): List<TrackPointEntity>

    @Query("SELECT COUNT(*) FROM track_points WHERE runId = :runId")
    suspend fun countTrackPoints(runId: Long): Int

    @Query("SELECT COUNT(*) FROM runs WHERE status = 'FINISHED'")
    suspend fun countFinishedRuns(): Int

    @Query("SELECT COUNT(*) FROM track_points")
    suspend fun countAllTrackPoints(): Int

    @Query("SELECT COUNT(*) FROM runs WHERE status IN ('RUNNING', 'PAUSED')")
    suspend fun countUnfinishedRuns(): Int

    @Query(
        """
        UPDATE runs
        SET distanceMeters = :distanceMeters,
            durationSeconds = :durationSeconds,
            averagePace = :averagePace,
            averageSpeed = :averageSpeed,
            calories = :calories,
            status = :status
        WHERE id = :runId AND status != 'FINISHED'
        """
    )
    suspend fun updateActiveRunProgress(
        runId: Long,
        distanceMeters: Double,
        durationSeconds: Long,
        averagePace: Double,
        averageSpeed: Double,
        calories: Int?,
        status: RunStatus
    ): Int

    @Query("UPDATE runs SET name = :name, notes = :notes WHERE id = :runId")
    suspend fun updateRunMetadata(runId: Long, name: String, notes: String?)

    // ATURAN.md Bagian 7.6: Hanya run berstatus FINISHED yang boleh dihapus oleh fitur hapus aktivitas
    @Query("DELETE FROM runs WHERE id = :runId AND status = 'FINISHED'")
    suspend fun deleteFinishedRun(runId: Long): Int

    // Pembuangan sesi aktif / pemulihan yang belum selesai (CASCADE hapus track_points)
    @Query("DELETE FROM runs WHERE id = :runId AND status IN ('RUNNING', 'PAUSED')")
    suspend fun deleteUnfinishedRun(runId: Long): Int
}
