package com.runtrack.app

import android.app.Application
import android.content.Context
import com.runtrack.app.core.location.FusedLocationClient
import com.runtrack.app.core.location.LocationClient
import com.runtrack.app.core.util.AppUpdateChecker
import com.runtrack.app.data.local.RunDatabaseProvider
import com.runtrack.app.data.local.SettingsDataStore
import com.runtrack.app.data.repository.RunRepositoryImpl
import com.runtrack.app.domain.repository.RunRepository
import com.runtrack.app.domain.usecase.CalculateDistance
import com.runtrack.app.domain.usecase.CalculatePace
import com.runtrack.app.domain.usecase.CalculateSpeed
import com.runtrack.app.domain.usecase.SaveRun
import com.runtrack.app.export.BackupManager
import com.runtrack.app.export.GpxExporter
import com.runtrack.app.export.ShareCardRenderer
import com.runtrack.app.service.TrackingStateHolder

/**
 * Manual dependency container (ATURAN.md Bagian 2: tanpa Hilt/Dagger/Koin).
 * Menghubungkan seluruh layer: Room DatabaseProvider, DataStore, Repository, Use Cases,
 * LocationClient, TrackingStateHolder, GpxExporter, dan BackupManager.
 */
class AppContainer(
    val applicationContext: Context
) {
    val databaseProvider: RunDatabaseProvider by lazy { RunDatabaseProvider(applicationContext) }
    val settingsDataStore: SettingsDataStore by lazy { SettingsDataStore(applicationContext) }
    val calculateDistance: CalculateDistance by lazy { CalculateDistance() }
    val calculatePace: CalculatePace by lazy { CalculatePace() }
    val calculateSpeed: CalculateSpeed by lazy { CalculateSpeed() }

    val runRepository: RunRepository by lazy {
        RunRepositoryImpl(
            databaseProvider = databaseProvider,
            settingsDataStore = settingsDataStore,
            calculateDistance = calculateDistance,
            calculatePace = calculatePace
        )
    }

    val saveRun: SaveRun by lazy {
        SaveRun(
            runRepository = runRepository,
            calculateDistance = calculateDistance,
            calculatePace = calculatePace,
            calculateSpeed = calculateSpeed
        )
    }

    val locationClient: LocationClient by lazy { FusedLocationClient(applicationContext) }
    val trackingStateHolder: TrackingStateHolder by lazy { TrackingStateHolder() }
    val gpxExporter: GpxExporter by lazy { GpxExporter() }
    val shareCardRenderer: ShareCardRenderer by lazy { ShareCardRenderer() }
    val appUpdateChecker: AppUpdateChecker by lazy { AppUpdateChecker() }
    val backupManager: BackupManager by lazy {
        BackupManager(
            context = applicationContext,
            databaseProvider = databaseProvider,
            settingsDataStore = settingsDataStore,
            trackingStateHolder = trackingStateHolder
        )
    }
}

class RunTrackApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(applicationContext)
    }
}
