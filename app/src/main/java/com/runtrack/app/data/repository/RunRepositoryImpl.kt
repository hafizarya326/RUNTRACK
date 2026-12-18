package com.runtrack.app.data.repository

import com.runtrack.app.core.util.PaceFormatter
import com.runtrack.app.data.local.RunDao
import com.runtrack.app.data.local.RunDatabaseProvider
import com.runtrack.app.data.local.SettingsDataStore
import com.runtrack.app.data.model.RunEntity
import com.runtrack.app.data.model.TrackPointEntity
import com.runtrack.app.domain.model.DailyDistance
import com.runtrack.app.domain.model.MonthlyDistance
import com.runtrack.app.domain.model.PersonalRecord
import com.runtrack.app.domain.model.PrCategory
import com.runtrack.app.domain.model.RunRouteSummary
import com.runtrack.app.domain.model.RunSession
import com.runtrack.app.domain.model.RunStatistics
import com.runtrack.app.domain.model.RunStatus
import com.runtrack.app.domain.model.TrackPoint
import com.runtrack.app.domain.model.UserSettings
import com.runtrack.app.domain.repository.RunRepository
import com.runtrack.app.domain.usecase.CalculateDistance
import com.runtrack.app.domain.usecase.CalculatePace
import com.runtrack.app.domain.usecase.SaveRun
import java.time.DayOfWeek
import androidx.room.withTransaction
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.delay

/**
 * Implementasi produksi offline-first berbasis Room Database v1 & DataStore Preferences.
 * Menggunakan RunDatabaseProvider agar seluruh Flow UI otomatis reload setelah Restore ZIP.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RunRepositoryImpl(
    private val databaseProvider: RunDatabaseProvider,
    private val settingsDataStore: SettingsDataStore,
    private val calculateDistance: CalculateDistance = CalculateDistance(),
    private val calculatePace: CalculatePace = CalculatePace(),
    private val zoneId: ZoneId = ZoneId.systemDefault(),
    private val nowProvider: () -> Long = { System.currentTimeMillis() }
) : RunRepository {

    private fun currentDao(): RunDao = databaseProvider.current.runDao()

    override fun observeFinishedRuns(): Flow<List<RunSession>> =
        databaseProvider.databaseFlow.flatMapLatest { db ->
            db.runDao().observeFinishedRuns().map { entities ->
                entities.map { it.toDomain() }
            }
        }

    override fun observeRecentExploreRoutes(limit: Int): Flow<List<RunRouteSummary>> =
        databaseProvider.databaseFlow.flatMapLatest { db ->
            val dao = db.runDao()
            dao.observeRecentFinishedRuns(limit).map { entities ->
                if (entities.isEmpty()) return@map emptyList()
                val runIds = entities.map { it.id }
                val endpointsByRun = dao.getEndpointTrackPointsForRuns(runIds).groupBy { it.runId }
                val allPointsByRun = dao.getTrackPointsForRuns(runIds).groupBy { it.runId }
                entities.map { entity ->
                    val endpoints = endpointsByRun[entity.id].orEmpty().map { it.toDomain() }
                    val runPoints = allPointsByRun[entity.id].orEmpty().map { it.toDomain() }
                    val segments = runPoints
                        .groupBy { it.segmentIndex }
                        .toSortedMap()
                        .values
                        .toList()
                    RunRouteSummary(
                        run = entity.toDomain(),
                        startPoint = endpoints.firstOrNull(),
                        endPoint = endpoints.lastOrNull(),
                        segments = segments
                    )
                }
            }
        }

    override fun observeRunById(runId: Long): Flow<RunSession?> =
        databaseProvider.databaseFlow.flatMapLatest { db ->
            val dao = db.runDao()
            combine(
                dao.observeRunById(runId),
                dao.observeTrackPoints(runId)
            ) { entity, pointEntities ->
                entity?.let { run ->
                    val points = pointEntities.map { it.toDomain() }
                    run.toDomain(
                        bestPace = calculatePace.bestPaceSecondsPerKm(points),
                        elevationGainMeters = calculateDistance.calculateElevationGainMeters(points)
                    )
                }
            }
        }

    override suspend fun getRunById(runId: Long): RunSession? {
        val dao = currentDao()
        val entity = dao.getRunById(runId) ?: return null
        val points = dao.getTrackPoints(runId).map { it.toDomain() }
        return entity.toDomain(
            bestPace = calculatePace.bestPaceSecondsPerKm(points),
            elevationGainMeters = calculateDistance.calculateElevationGainMeters(points)
        )
    }

    override fun observeTrackPoints(runId: Long): Flow<List<TrackPoint>> =
        databaseProvider.databaseFlow.flatMapLatest { db ->
            db.runDao().observeTrackPoints(runId).map { entities ->
                entities.map { it.toDomain() }
            }
        }

    override suspend fun getTrackPoints(runId: Long): List<TrackPoint> =
        currentDao().getTrackPoints(runId).map { it.toDomain() }

    override fun observeUnfinishedRun(): Flow<RunSession?> =
        databaseProvider.databaseFlow.flatMapLatest { db ->
            db.runDao().observeUnfinishedRun().map { it?.toDomain() }
        }

    override suspend fun getLatestUnfinishedRun(): RunSession? =
        currentDao().getLatestUnfinishedRun()?.toDomain()

    override suspend fun countTrackPoints(runId: Long): Int =
        currentDao().countTrackPoints(runId)

    private fun localDates() = flow {
        while (true) {
            val now = nowProvider()
            val date = Instant.ofEpochMilli(now).atZone(zoneId).toLocalDate()
            emit(date)
            val midnight = date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
            delay((midnight - now).coerceAtLeast(1L))
        }
    }

    override fun observeStatistics(): Flow<RunStatistics> =
        databaseProvider.databaseFlow.flatMapLatest { db ->
            val dao = db.runDao()
            dao.observeFinishedRuns().map { entities ->
                val finishedRuns = entities.map { it.toDomain() }
                if (finishedRuns.isEmpty()) {
                    return@map emptyList<RunSession>()
                }
                val candidateIds = finishedRuns.filter { it.distanceMeters >= METERS_PER_KM }.map { it.id }
                val pointsByRun = if (candidateIds.isNotEmpty()) {
                    dao.getTrackPointsForRuns(candidateIds).groupBy { it.runId }
                } else {
                    emptyMap()
                }
                val enrichedRuns = finishedRuns.map { run ->
                    val pts = pointsByRun[run.id]?.map { it.toDomain() }.orEmpty()
                    val splitBest = if (pts.size >= 2) calculatePace.bestPaceSecondsPerKm(pts) else null
                    run.copy(bestPace = splitBest)
                }
                enrichedRuns
            }.combine(localDates()) { runs, date ->
                computeStatistics(runs, date.atStartOfDay(zoneId).toInstant().toEpochMilli(), zoneId)
            }
        }

    override fun observeUserSettings(): Flow<UserSettings> =
        settingsDataStore.userSettingsFlow

    override suspend fun createActiveRun(startTimeMillis: Long, defaultName: String): Long {
        val safeName = defaultName.trim()
            .take(UserSettings.MAX_ACTIVITY_NAME_LENGTH)
            .ifEmpty { SaveRun.defaultRunNameForStartTime(startTimeMillis, zoneId) }

        val entity = RunEntity(
            startTime = startTimeMillis,
            endTime = 0L,
            distanceMeters = 0.0,
            durationSeconds = 0L,
            averagePace = 0.0,
            averageSpeed = 0.0,
            calories = null,
            status = RunStatus.RUNNING,
            name = safeName,
            notes = null
        )
        return databaseProvider.writeMutex.withLock {
            check(currentDao().countUnfinishedRuns() == 0) { "Masih ada sesi aktif." }
            currentDao().insertRun(entity)
        }
    }

    override suspend fun insertTrackPointsBatch(runId: Long, points: List<TrackPoint>) {
        if (points.isEmpty()) return
        val entities = points.map { point ->
            TrackPointEntity(
                runId = runId,
                latitude = point.latitude,
                longitude = point.longitude,
                altitude = if (point.hasAltitude && point.altitude.isFinite()) point.altitude else 0.0,
                timestamp = point.timestamp,
                accuracy = point.accuracy,
                speed = point.speed,
                segmentIndex = point.segmentIndex
            )
        }
        currentDao().insertTrackPoints(entities)
    }

    override suspend fun updateActiveRunProgress(
        runId: Long,
        distanceMeters: Double,
        durationSeconds: Long,
        averagePace: Double,
        averageSpeed: Double,
        calories: Int?,
        status: RunStatus,
        points: List<TrackPoint>
    ) {
        val db = databaseProvider.current
        db.withTransaction {
            if (points.isNotEmpty()) insertTrackPointsBatch(runId, points)
            val changed = db.runDao().updateActiveRunProgress(
                runId, distanceMeters, durationSeconds, averagePace, averageSpeed, calories, status
            )
            check(changed == 1) { "Sesi aktif tidak ditemukan." }
        }
    }

    override suspend fun finalizeRun(run: RunSession) {
        val changed = currentDao().updateRun(
            RunEntity(
                id = run.id,
                startTime = run.startTime,
                endTime = run.endTime,
                distanceMeters = run.distanceMeters,
                durationSeconds = run.durationSeconds,
                averagePace = run.averagePace,
                averageSpeed = run.averageSpeed,
                calories = run.calories,
                status = RunStatus.FINISHED,
                name = run.name.trim().take(UserSettings.MAX_ACTIVITY_NAME_LENGTH)
                    .ifEmpty { SaveRun.defaultRunNameForStartTime(run.startTime, zoneId) },
                notes = run.notes?.trim()?.take(UserSettings.MAX_ACTIVITY_NOTES_LENGTH)?.ifEmpty { null }
            )
        )
        check(changed == 1) { "Aktivitas gagal disimpan." }
    }

    override suspend fun updateRunDetails(runId: Long, name: String, notes: String?) {
        val existing = currentDao().getRunById(runId) ?: return
        val trimmedName = name.trim().take(UserSettings.MAX_ACTIVITY_NAME_LENGTH)
        val safeName = trimmedName.ifEmpty { SaveRun.defaultRunNameForStartTime(existing.startTime, zoneId) }
        val safeNotes = notes?.trim()
            ?.take(UserSettings.MAX_ACTIVITY_NOTES_LENGTH)
            ?.ifEmpty { null }
        // Hanya memperbarui nama & catatan; track_points dan statistik tidak pernah disentuh (ATURAN.md 7.7 & 14.6)
        databaseProvider.writeMutex.withLock {
            currentDao().updateRunMetadata(runId = runId, name = safeName, notes = safeNotes)
        }
    }

    override suspend fun deleteFinishedRun(runId: Long): Boolean =
        databaseProvider.writeMutex.withLock { currentDao().deleteFinishedRun(runId) > 0 }

    override suspend fun discardUnfinishedRun(runId: Long): Boolean =
        currentDao().deleteUnfinishedRun(runId) > 0

    override suspend fun updateWeeklyGoal(km: Double?) = settingsDataStore.updateWeeklyGoal(km)

    override suspend fun updateUserSettings(settings: UserSettings) {
        settingsDataStore.updateUserSettings(settings)
    }

    companion object {
        private const val METERS_PER_KM = 1000.0
        private const val DAYS_IN_WEEK = 7
        private const val MONTHLY_CHART_MONTHS = 6

        private fun RunEntity.toDomain(
            bestPace: Double? = null,
            elevationGainMeters: Double? = null
        ): RunSession = RunSession(
            id = id,
            startTime = startTime,
            endTime = endTime,
            distanceMeters = distanceMeters,
            durationSeconds = durationSeconds,
            averagePace = averagePace,
            averageSpeed = averageSpeed,
            bestPace = bestPace,
            elevationGainMeters = elevationGainMeters,
            calories = calories,
            status = status,
            name = name,
            notes = notes
        )

        private fun TrackPointEntity.toDomain(): TrackPoint = TrackPoint(
            latitude = latitude,
            longitude = longitude,
            altitude = altitude,
            hasAltitude = altitude != 0.0 && altitude.isFinite(),
            timestamp = timestamp,
            accuracy = accuracy,
            speed = speed,
            segmentIndex = segmentIndex
        )

        fun computeStatistics(
            runs: List<RunSession>,
            nowMillis: Long,
            zoneId: ZoneId = ZoneId.systemDefault()
        ): RunStatistics {
            val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
            val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val monthStart = today.withDayOfMonth(1)

            val weeklyRunsList = runs.filter { run ->
                val runDate = Instant.ofEpochMilli(run.startTime).atZone(zoneId).toLocalDate()
                !runDate.isBefore(weekStart) && !runDate.isAfter(today)
            }
            val monthlyRunsList = runs.filter { run ->
                val runDate = Instant.ofEpochMilli(run.startTime).atZone(zoneId).toLocalDate()
                !runDate.isBefore(monthStart) && !runDate.isAfter(today)
            }

            val totalMeters = runs.sumOf { it.distanceMeters }
            val totalSeconds = runs.sumOf { it.durationSeconds }
            val weeklyMeters = weeklyRunsList.sumOf { it.distanceMeters }
            val weeklySeconds = weeklyRunsList.sumOf { it.durationSeconds }
            val monthlyMeters = monthlyRunsList.sumOf { it.distanceMeters }
            val monthlySeconds = monthlyRunsList.sumOf { it.durationSeconds }

            val avgPace = if (totalMeters > 0.0 && totalSeconds > 0L) {
                totalSeconds / (totalMeters / METERS_PER_KM)
            } else {
                0.0
            }
            val weeklyAvgPace = if (weeklyMeters > 0.0 && weeklySeconds > 0L) {
                weeklySeconds / (weeklyMeters / METERS_PER_KM)
            } else {
                0.0
            }
            val monthlyAvgPace = if (monthlyMeters > 0.0 && monthlySeconds > 0L) {
                monthlySeconds / (monthlyMeters / METERS_PER_KM)
            } else {
                0.0
            }

            val longestRun = runs.maxByOrNull { it.distanceMeters }

            val dailyMap = DoubleArray(DAYS_IN_WEEK)
            weeklyRunsList.forEach { run ->
                val dayIdx = Instant.ofEpochMilli(run.startTime).atZone(zoneId).dayOfWeek.value - 1
                if (dayIdx in 0 until DAYS_IN_WEEK) {
                    dailyMap[dayIdx] += run.distanceMeters / METERS_PER_KM
                }
            }
            val dailyList = (0 until DAYS_IN_WEEK).map { index ->
                DailyDistance(dayIndex = index, distanceKm = dailyMap[index])
            }

            val currentYearMonth = YearMonth.from(today)
            val runsByYearMonth = runs.groupBy { run ->
                YearMonth.from(Instant.ofEpochMilli(run.startTime).atZone(zoneId).toLocalDate())
            }
            val monthlyList = (MONTHLY_CHART_MONTHS - 1 downTo 0).map { offset ->
                val ym = currentYearMonth.minusMonths(offset.toLong())
                val bucketRuns = runsByYearMonth[ym].orEmpty()
                MonthlyDistance(
                    year = ym.year,
                    monthNumber = ym.monthValue,
                    distanceKm = bucketRuns.sumOf { it.distanceMeters } / METERS_PER_KM,
                    runCount = bucketRuns.size
                )
            }

            val personalRecords = buildList {
                runs.filter { it.distanceMeters >= 1000.0 && it.averagePace > 0.0 }
                    .minByOrNull { it.bestPace ?: it.averagePace }
                    ?.let { best ->
                        add(
                            PersonalRecord(
                                category = PrCategory.FASTEST_1K,
                                valueText = PaceFormatter.formatPace(best.bestPace ?: best.averagePace),
                                runId = best.id,
                                achievedAtMillis = best.startTime
                            )
                        )
                    }
                runs.filter { it.distanceMeters >= 5000.0 && it.averagePace > 0.0 }
                    .minByOrNull { it.averagePace }
                    ?.let { best5k ->
                        add(
                            PersonalRecord(
                                category = PrCategory.FASTEST_5K,
                                valueText = PaceFormatter.formatDuration((best5k.averagePace * 5.0).toLong()),
                                runId = best5k.id,
                                achievedAtMillis = best5k.startTime
                            )
                        )
                    }
                runs.filter { it.distanceMeters >= 10000.0 && it.averagePace > 0.0 }
                    .minByOrNull { it.averagePace }
                    ?.let { best10k ->
                        add(
                            PersonalRecord(
                                category = PrCategory.FASTEST_10K,
                                valueText = PaceFormatter.formatDuration((best10k.averagePace * 10.0).toLong()),
                                runId = best10k.id,
                                achievedAtMillis = best10k.startTime
                            )
                        )
                    }
                if (longestRun != null && longestRun.distanceMeters > 0.0) {
                    add(
                        PersonalRecord(
                            category = PrCategory.LONGEST_RUN,
                            valueText = "${PaceFormatter.formatDistanceKm(longestRun.distanceMeters)} km",
                            runId = longestRun.id,
                            achievedAtMillis = longestRun.startTime
                        )
                    )
                }
            }

            return RunStatistics(
                today = today,
                activityKm = monthlyRunsList.groupingBy {
                    Instant.ofEpochMilli(it.startTime).atZone(zoneId).toLocalDate()
                }.fold(0.0) { km, run -> km + run.distanceMeters / METERS_PER_KM },
                weeklyDistanceKm = weeklyMeters / METERS_PER_KM,
                monthlyDistanceKm = monthlyMeters / METERS_PER_KM,
                totalDistanceKm = totalMeters / METERS_PER_KM,
                weeklyRuns = weeklyRunsList.size,
                monthlyRuns = monthlyRunsList.size,
                totalRuns = runs.size,
                averagePaceSecondsPerKm = avgPace,
                weeklyAveragePaceSecondsPerKm = weeklyAvgPace,
                monthlyAveragePaceSecondsPerKm = monthlyAvgPace,
                longestRunKm = (longestRun?.distanceMeters ?: 0.0) / METERS_PER_KM,
                weeklyDailyDistances = dailyList,
                monthlyDistances = monthlyList,
                personalRecords = personalRecords
            )
        }
    }
}
