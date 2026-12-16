package com.runtrack.app.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.runtrack.app.R
import com.runtrack.app.RunTrackApplication
import com.runtrack.app.core.location.LocationClient
import com.runtrack.app.core.location.LocationClientException
import com.runtrack.app.core.location.LocationUtils
import com.runtrack.app.core.util.KilometerCueFormatter
import com.runtrack.app.domain.model.RunStatus
import com.runtrack.app.domain.model.RunTarget
import com.runtrack.app.domain.model.RunTargetType
import com.runtrack.app.domain.model.TrackPoint
import com.runtrack.app.domain.model.UserSettings
import com.runtrack.app.domain.repository.RunRepository
import com.runtrack.app.domain.usecase.AutoPauseDecision
import com.runtrack.app.domain.usecase.AutoPauseDetector
import com.runtrack.app.domain.usecase.RunTargetEvaluator
import com.runtrack.app.domain.usecase.SaveRun
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Sumber kebenaran tunggal untuk pelacakan lari di background (ATURAN.md Bagian 3.3, 7.5, 8.2, 8.3).
 * Menyimpan baris `runs` (status RUNNING) sejak awal, menulis `track_points` secara batch
 * (maks 5 titik atau 5 detik), dan mendukung pemulihan sesi pasca proses terhenti.
 */
class TrackingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val sessionMachine = TrackingSessionMachine()
    private val autoPauseDetector = AutoPauseDetector()
    private val flushMutex = Mutex()
    private val pendingPointsBuffer = mutableListOf<TrackPoint>()

    private lateinit var locationClient: LocationClient
    private lateinit var runRepository: RunRepository
    private lateinit var saveRun: SaveRun
    private lateinit var stateHolder: TrackingStateHolder

    private var timerJob: Job? = null
    private var locationJob: Job? = null
    private var settingsObserverJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var audioCueAnnouncer: AudioCueAnnouncer? = null
    private var isForegroundStarted: Boolean = false
    private var lastFlushElapsedMs: Long = 0L
    private var audioCueEnabled: Boolean = UserSettings.DEFAULT_AUDIO_CUE_ENABLED
    private var autoPauseEnabled: Boolean = UserSettings.DEFAULT_AUTO_PAUSE_ENABLED
    private var lastAnnouncedKm: Int = 0
    private var durationAtLastKmSeconds: Long = 0L
    private var targetReachedAnnounced: Boolean = false

    override fun onCreate() {
        super.onCreate()
        val container = (application as RunTrackApplication).container
        locationClient = container.locationClient
        runRepository = container.runRepository
        saveRun = container.saveRun
        stateHolder = container.trackingStateHolder
        TrackingNotification.ensureChannel(this)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> handleStart(extractTargetFromIntent(intent))
            ACTION_RESUME_RECOVERED -> {
                val runId = intent.getLongExtra(EXTRA_RUN_ID, INVALID_RUN_ID)
                if (runId > 0L) handleResumeRecovered(runId) else stopTrackingService()
            }
            ACTION_PAUSE -> handlePause()
            ACTION_RESUME -> handleResume()
            ACTION_FINISH -> handleFinish()
            ACTION_DISCARD -> handleDiscard()
            else -> {
                if (!sessionMachine.state.isActiveSession) {
                    stopTrackingService()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun handleStart(target: RunTarget = RunTarget.none()) {
        if (sessionMachine.state.isActiveSession) return
        if (!verifyLocationPrerequisites()) return

        val initialState = sessionMachine.start(
            gpsIntervalSeconds = UserSettings.DEFAULT_GPS_INTERVAL_SECONDS,
            target = target
        )
        publishState(initialState)
        if (!startForegroundSafely(initialState)) {
            publishState(sessionMachine.reset().copy(error = TrackingError.FOREGROUND_START_FAILED))
            stopTrackingService()
            return
        }

        serviceScope.launch {
            val userSettings = runCatching {
                withContext(Dispatchers.IO) { runRepository.observeUserSettings().first() }
            }.getOrDefault(UserSettings())

            if (sessionMachine.state.status != TrackingSessionStatus.RUNNING) return@launch

            val runIdResult = runCatching {
                withContext(Dispatchers.IO) {
                    saveRun.startNewRun(sessionMachine.state.startTimeEpochMs)
                }
            }
            val createdRunId = runIdResult.getOrNull()
            if (createdRunId == null) {
                publishState(sessionMachine.reset().copy(error = TrackingError.DATABASE_FAILURE))
                stopTrackingService()
                return@launch
            }

            if (sessionMachine.state.status != TrackingSessionStatus.RUNNING) return@launch

            sessionMachine.attachRunId(createdRunId)
            val updatedState = sessionMachine.applyUserConfig(
                gpsIntervalSeconds = userSettings.gpsIntervalSeconds,
                weightKg = userSettings.weightKg
            )
            applyTrackingAssistSettings(userSettings)
            lastAnnouncedKm = 0
            durationAtLastKmSeconds = 0L
            targetReachedAnnounced = false
            autoPauseDetector.reset()
            if (audioCueEnabled) {
                audioCueAnnouncer?.speak(getString(R.string.audio_cue_run_started))
            }

            publishState(updatedState)
            TrackingNotification.notifySafely(this@TrackingService, updatedState)

            lastFlushElapsedMs = SystemClock.elapsedRealtime()
            pendingPointsBuffer.clear()
            observeLiveAssistSettings()
            acquireWakeLock()
            startTimerLoop()
            startLocationCollection(userSettings.gpsIntervalSeconds * MILLIS_PER_SECOND)
        }
    }

    private fun handleResumeRecovered(runId: Long) {
        if (sessionMachine.state.isActiveSession) return
        if (!verifyLocationPrerequisites()) return

        val placeholderState = sessionMachine.start(UserSettings.DEFAULT_GPS_INTERVAL_SECONDS, runId = runId)
        if (!startForegroundSafely(placeholderState)) {
            publishState(sessionMachine.reset().copy(error = TrackingError.FOREGROUND_START_FAILED))
            stopTrackingService()
            return
        }

        serviceScope.launch {
            val loaded = runCatching {
                withContext(Dispatchers.IO) {
                    val run = runRepository.getRunById(runId)
                    val points = runRepository.getTrackPoints(runId)
                    val settings = runRepository.observeUserSettings().first()
                    Triple(run, points, settings)
                }
            }.getOrNull()

            val savedRun = loaded?.first
            if (savedRun == null || savedRun.status == RunStatus.FINISHED) {
                publishState(sessionMachine.reset())
                stopTrackingService()
                return@launch
            }

            val savedPoints = loaded.second
            val settings = loaded.third

            val restoredState = sessionMachine.restoreAndResume(
                runId = savedRun.id,
                startTimeEpochMs = savedRun.startTime,
                savedDurationSeconds = savedRun.durationSeconds,
                savedPoints = savedPoints,
                gpsIntervalSeconds = settings.gpsIntervalSeconds,
                weightKg = settings.weightKg
            )
            applyTrackingAssistSettings(settings)
            lastAnnouncedKm = KilometerCueFormatter.completedKilometers(restoredState.distanceMeters)
            durationAtLastKmSeconds = restoredState.durationSeconds
            targetReachedAnnounced = false
            autoPauseDetector.reset()

            publishState(restoredState)
            TrackingNotification.notifySafely(this@TrackingService, restoredState)

            runCatching {
                withContext(Dispatchers.IO) {
                    runRepository.updateActiveRunProgress(
                        runId = savedRun.id,
                        distanceMeters = restoredState.distanceMeters,
                        durationSeconds = restoredState.durationSeconds,
                        averagePace = restoredState.averagePaceSecondsPerKm ?: 0.0,
                        averageSpeed = restoredState.averageSpeedKmh,
                        calories = restoredState.estimatedCalories,
                        status = RunStatus.RUNNING
                    )
                }
            }

            lastFlushElapsedMs = SystemClock.elapsedRealtime()
            pendingPointsBuffer.clear()
            observeLiveAssistSettings()
            acquireWakeLock()
            startTimerLoop()
            startLocationCollection(settings.gpsIntervalSeconds * MILLIS_PER_SECOND)
        }
    }

    private fun handlePause() {
        val current = sessionMachine.state
        if (current.status != TrackingSessionStatus.RUNNING &&
            !(current.status == TrackingSessionStatus.PAUSED && current.isAutoPaused)
        ) return
        autoPauseDetector.reset()
        stopActiveJobs()
        releaseWakeLock()
        val pausedState = sessionMachine.pause(autoPaused = false)
        publishState(pausedState)
        TrackingNotification.notifySafely(this, pausedState)
        serviceScope.launch {
            flushPendingToDatabase(force = true, persistStatus = RunStatus.PAUSED)
        }
    }

    private fun handleAutoPause() {
        if (sessionMachine.state.status != TrackingSessionStatus.RUNNING) return
        // Jeda otomatis: hentikan timer tetapi pertahankan locationJob & WakeLock agar bisa otomatis lanjut
        timerJob?.cancel()
        timerJob = null
        val pausedState = sessionMachine.pause(autoPaused = true)
        publishState(pausedState)
        TrackingNotification.notifySafely(this, pausedState)
        if (audioCueEnabled) {
            audioCueAnnouncer?.speak(getString(R.string.audio_cue_auto_paused))
        }
        serviceScope.launch {
            flushPendingToDatabase(force = true, persistStatus = RunStatus.PAUSED)
        }
    }

    private fun handleAutoResume() {
        val current = sessionMachine.state
        if (current.status != TrackingSessionStatus.PAUSED || !current.isAutoPaused) return
        val resumedState = sessionMachine.resume()
        publishState(resumedState)
        TrackingNotification.notifySafely(this, resumedState)
        lastFlushElapsedMs = SystemClock.elapsedRealtime()
        if (audioCueEnabled) {
            audioCueAnnouncer?.speak(getString(R.string.audio_cue_auto_resumed))
        }
        serviceScope.launch {
            flushPendingToDatabase(force = true, persistStatus = RunStatus.RUNNING)
        }
        startTimerLoop()
    }

    private fun handleResume() {
        if (sessionMachine.state.status != TrackingSessionStatus.PAUSED) return
        if (!LocationUtils.hasFineLocationPermission(this)) {
            publishState(sessionMachine.onError(TrackingError.MISSING_PERMISSION))
            return
        }
        if (!LocationUtils.isLocationEnabled(this)) {
            publishState(sessionMachine.onError(TrackingError.GPS_DISABLED))
            return
        }

        autoPauseDetector.onManualResume(SystemClock.elapsedRealtime())
        val resumedState = sessionMachine.resume()
        publishState(resumedState)
        TrackingNotification.notifySafely(this, resumedState)
        lastFlushElapsedMs = SystemClock.elapsedRealtime()
        serviceScope.launch {
            flushPendingToDatabase(force = true, persistStatus = RunStatus.RUNNING)
        }
        acquireWakeLock()
        startTimerLoop()
        if (locationJob?.isActive != true) {
            startLocationCollection(resumedState.gpsIntervalSeconds * MILLIS_PER_SECOND)
        }
    }

    private fun handleFinish() {
        if (!sessionMachine.state.isActiveSession) {
            stopTrackingService()
            return
        }
        stopActiveJobs()
        releaseWakeLock()

        val activeRunId = sessionMachine.state.activeRunId
        val weightAtFinish = sessionMachine.currentWeightKg
        val pointsSnapshot = sessionMachine.snapshotPoints()
        val finishedState = sessionMachine.finish()

        serviceScope.launch {
            if (activeRunId != null) {
                flushPendingToDatabase(force = true, overrideRunId = activeRunId, persistStatus = null)
                val saveResult = runCatching {
                    withContext(Dispatchers.IO) {
                        saveRun.finishActiveRun(
                            runId = activeRunId,
                            startTimeMillis = finishedState.startTimeEpochMs,
                            endTimeMillis = finishedState.endTimeEpochMs,
                            activeDurationSeconds = finishedState.durationSeconds,
                            validPoints = pointsSnapshot,
                            weightKg = weightAtFinish
                        )
                    }
                }
                if (saveResult.isFailure) {
                    publishState(finishedState.copy(error = TrackingError.DATABASE_FAILURE))
                } else {
                    publishState(finishedState)
                }
            } else {
                publishState(finishedState)
            }
            stopTrackingService()
        }
    }

    private fun handleDiscard() {
        val activeRunId = sessionMachine.state.activeRunId
        stopActiveJobs()
        releaseWakeLock()
        pendingPointsBuffer.clear()
        publishState(sessionMachine.reset())
        serviceScope.launch {
            if (activeRunId != null) {
                runCatching {
                    withContext(Dispatchers.IO) { saveRun.discardUnfinishedRun(activeRunId) }
                }
            }
            stopTrackingService()
        }
    }

    private fun verifyLocationPrerequisites(): Boolean {
        if (!LocationUtils.hasFineLocationPermission(this)) {
            publishState(sessionMachine.onError(TrackingError.MISSING_PERMISSION))
            stopTrackingService()
            return false
        }
        if (!LocationUtils.isLocationEnabled(this)) {
            publishState(sessionMachine.onError(TrackingError.GPS_DISABLED))
            stopTrackingService()
            return false
        }
        return true
    }

    private fun startTimerLoop() {
        timerJob?.cancel()
        timerJob = serviceScope.launch {
            while (isActive && sessionMachine.state.status == TrackingSessionStatus.RUNNING) {
                delay(TIMER_TICK_MS)
                val ticked = sessionMachine.tick()
                publishState(ticked)
                TrackingNotification.notifySafely(this@TrackingService, ticked)
                maybeAnnounceDurationTargetReached(ticked)

                val elapsedSinceFlush = SystemClock.elapsedRealtime() - lastFlushElapsedMs
                if (elapsedSinceFlush >= BATCH_MAX_INTERVAL_MS) {
                    flushPendingToDatabase(force = false, persistStatus = RunStatus.RUNNING)
                }

                if (autoPauseEnabled &&
                    sessionMachine.state.status == TrackingSessionStatus.RUNNING
                ) {
                    val decision = autoPauseDetector.onTimerTick(
                        nowElapsedMs = SystemClock.elapsedRealtime(),
                        totalDistanceMeters = ticked.distanceMeters,
                        isAutoPaused = false
                    )
                    if (decision == AutoPauseDecision.AUTO_PAUSE) {
                        handleAutoPause()
                    }
                }
            }
        }
    }

    private fun startLocationCollection(intervalMillis: Long) {
        locationJob?.cancel()
        locationJob = serviceScope.launch {
            locationClient.locationUpdates(intervalMillis)
                .catch { throwable ->
                    val mappedError = when (throwable) {
                        is LocationClientException.MissingPermission -> TrackingError.MISSING_PERMISSION
                        is LocationClientException.GpsDisabled -> TrackingError.GPS_DISABLED
                        else -> TrackingError.PROVIDER_FAILURE
                    }
                    autoPauseDetector.reset()
                    stopActiveJobs()
                    releaseWakeLock()
                    sessionMachine.pause(autoPaused = false)
                    val pausedWithError = sessionMachine.onError(mappedError)
                    publishState(pausedWithError)
                    TrackingNotification.notifySafely(this@TrackingService, pausedWithError)
                    flushPendingToDatabase(force = true, persistStatus = RunStatus.PAUSED)
                }
                .collect { sample ->
                    val nowElapsedMs = SystemClock.elapsedRealtime()
                    val currentState = sessionMachine.state

                    if (currentState.status == TrackingSessionStatus.PAUSED && currentState.isAutoPaused) {
                        if (autoPauseEnabled) {
                            val decision = autoPauseDetector.onSample(
                                latitude = sample.latitude,
                                longitude = sample.longitude,
                                accuracyMeters = sample.accuracy,
                                speedMps = sample.speed,
                                hasSpeed = sample.hasSpeed,
                                nowElapsedMs = nowElapsedMs,
                                totalDistanceMeters = currentState.distanceMeters,
                                isAutoPaused = true
                            )
                            if (decision == AutoPauseDecision.AUTO_RESUME) {
                                handleAutoResume()
                            }
                        }
                        return@collect
                    }

                    val outcome = sessionMachine.processLocationSample(sample)
                    publishState(outcome.state)
                    val accepted = outcome.acceptedPoint
                    if (accepted != null) {
                        pendingPointsBuffer.add(accepted)
                        maybeAnnounceKilometerAndDistanceTarget(outcome.state)
                        val elapsedSinceFlush = nowElapsedMs - lastFlushElapsedMs
                        if (pendingPointsBuffer.size >= BATCH_MAX_POINTS ||
                            elapsedSinceFlush >= BATCH_MAX_INTERVAL_MS
                        ) {
                            flushPendingToDatabase(force = false, persistStatus = RunStatus.RUNNING)
                        }
                    }

                    if (autoPauseEnabled &&
                        outcome.state.status == TrackingSessionStatus.RUNNING
                    ) {
                        val decision = autoPauseDetector.onSample(
                            latitude = sample.latitude,
                            longitude = sample.longitude,
                            accuracyMeters = sample.accuracy,
                            speedMps = sample.speed,
                            hasSpeed = sample.hasSpeed,
                            nowElapsedMs = nowElapsedMs,
                            totalDistanceMeters = outcome.state.distanceMeters,
                            isAutoPaused = false
                        )
                        if (decision == AutoPauseDecision.AUTO_PAUSE) {
                            handleAutoPause()
                        }
                    }
                }
        }
    }

    private fun observeLiveAssistSettings() {
        settingsObserverJob?.cancel()
        settingsObserverJob = serviceScope.launch {
            runRepository.observeUserSettings()
                .catch { /* Abaikan error pembacaan pengaturan sekunder agar tracking tidak terganggu */ }
                .collect { settings ->
                    applyTrackingAssistSettings(settings)
                }
        }
    }

    private fun applyTrackingAssistSettings(settings: UserSettings) {
        audioCueEnabled = settings.audioCueEnabled
        autoPauseEnabled = settings.autoPauseEnabled
        if (audioCueEnabled) {
            val announcer = audioCueAnnouncer ?: AudioCueAnnouncer(this).also { audioCueAnnouncer = it }
            announcer.ensureInitialized()
        }
        if (!autoPauseEnabled) {
            autoPauseDetector.reset()
            val current = sessionMachine.state
            if (current.status == TrackingSessionStatus.PAUSED && current.isAutoPaused) {
                handlePause()
            }
        }
    }

    private fun maybeAnnounceKilometerAndDistanceTarget(state: TrackingState) {
        val completedKm = KilometerCueFormatter.completedKilometers(state.distanceMeters)
        val crossedKm = completedKm > lastAnnouncedKm
        val target = state.activeTarget
        val distanceTargetReachedNow = target.type == RunTargetType.DISTANCE_KM &&
            target.isActive &&
            !targetReachedAnnounced &&
            state.distanceMeters >= target.distanceMeters

        if (distanceTargetReachedNow) {
            targetReachedAnnounced = true
            val marked = sessionMachine.markTargetReached()
            publishState(marked)
        }

        if (crossedKm) {
            val crossed = completedKm - lastAnnouncedKm
            val splitPaceSeconds = KilometerCueFormatter.computeSplitPaceSeconds(
                currentDurationSeconds = state.durationSeconds,
                durationAtLastKmSeconds = durationAtLastKmSeconds,
                crossedKilometers = crossed
            )
            lastAnnouncedKm = completedKm
            durationAtLastKmSeconds = state.durationSeconds

            if (!audioCueEnabled) return
            val paceDelta = if (target.type == RunTargetType.PACE_SECONDS_PER_KM && target.isActive) {
                RunTargetEvaluator.computePaceDeltaSeconds(splitPaceSeconds, target.paceSecondsPerKm)
            } else {
                null
            }
            val message = KilometerCueFormatter.formatSplitAnnouncement(
                completedKm = completedKm,
                totalDurationSeconds = state.durationSeconds,
                splitPaceSeconds = splitPaceSeconds,
                paceDeltaSeconds = paceDelta,
                distanceTargetReachedMeters = if (distanceTargetReachedNow) target.distanceMeters else null
            )
            audioCueAnnouncer?.speak(message)
        } else if (distanceTargetReachedNow && audioCueEnabled) {
            val message = KilometerCueFormatter.formatDistanceTargetReachedAnnouncement(
                targetDistanceMeters = target.distanceMeters,
                totalDurationSeconds = state.durationSeconds
            )
            audioCueAnnouncer?.speak(message)
        }
    }

    private fun maybeAnnounceDurationTargetReached(state: TrackingState) {
        val target = state.activeTarget
        if (target.type != RunTargetType.DURATION_MINUTES || !target.isActive || targetReachedAnnounced) return
        if (state.durationSeconds < target.durationSeconds) return

        targetReachedAnnounced = true
        val marked = sessionMachine.markTargetReached()
        publishState(marked)
        if (!audioCueEnabled) return
        val message = KilometerCueFormatter.formatDurationTargetReachedAnnouncement(
            targetDurationSeconds = target.durationSeconds,
            currentDistanceMeters = state.distanceMeters
        )
        audioCueAnnouncer?.speak(message)
    }

    private fun extractTargetFromIntent(intent: Intent?): RunTarget {
        if (intent == null) return RunTarget.none()
        return RunTarget.fromRaw(
            typeName = intent.getStringExtra(EXTRA_TARGET_TYPE),
            distanceMeters = intent.getDoubleExtra(EXTRA_TARGET_DISTANCE_METERS, 0.0),
            durationSeconds = intent.getLongExtra(EXTRA_TARGET_DURATION_SECONDS, 0L),
            paceSecondsPerKm = intent.getIntExtra(EXTRA_TARGET_PACE_SECONDS_PER_KM, 0)
        )
    }

    private suspend fun flushPendingToDatabase(
        force: Boolean,
        persistStatus: RunStatus?,
        overrideRunId: Long? = null
    ) {
        flushMutex.withLock {
            val runId = overrideRunId ?: sessionMachine.state.activeRunId ?: return
            val batch = if (pendingPointsBuffer.isNotEmpty()) {
                val copy = pendingPointsBuffer.toList()
                pendingPointsBuffer.clear()
                copy
            } else {
                emptyList()
            }

            if (batch.isEmpty() && !force && persistStatus == null) return

            val stateSnapshot = sessionMachine.state
            val writeResult = runCatching {
                withContext(Dispatchers.IO) {
                    if (batch.isNotEmpty()) {
                        runRepository.insertTrackPointsBatch(runId, batch)
                    }
                    if (persistStatus != null) {
                        runRepository.updateActiveRunProgress(
                            runId = runId,
                            distanceMeters = stateSnapshot.distanceMeters,
                            durationSeconds = stateSnapshot.durationSeconds,
                            averagePace = stateSnapshot.averagePaceSecondsPerKm ?: 0.0,
                            averageSpeed = stateSnapshot.averageSpeedKmh,
                            calories = stateSnapshot.estimatedCalories,
                            status = persistStatus
                        )
                    }
                }
            }

            if (writeResult.isSuccess) {
                lastFlushElapsedMs = SystemClock.elapsedRealtime()
            } else {
                // Kembalikan batch agar tidak ada titik GPS yang hilang saat kegagalan tulis sementara
                if (batch.isNotEmpty()) {
                    pendingPointsBuffer.addAll(0, batch)
                }
                publishState(sessionMachine.onError(TrackingError.DATABASE_FAILURE))
            }
        }
    }

    private fun startForegroundSafely(state: TrackingState): Boolean {
        return try {
            val notification = TrackingNotification.build(this, state)
            ServiceCompat.startForeground(
                this,
                TrackingNotification.NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
            isForegroundStarted = true
            true
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalStateException) {
            false
        }
    }

    private fun acquireWakeLock() {
        val existing = wakeLock
        if (existing != null && existing.isHeld) return
        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        val lock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKELOCK_TAG).apply {
            setReferenceCounted(false)
            acquire(MAX_WAKELOCK_TIMEOUT_MS)
        }
        wakeLock = lock
    }

    private fun releaseWakeLock() {
        val lock = wakeLock
        if (lock != null && lock.isHeld) {
            runCatching { lock.release() }
        }
        wakeLock = null
    }

    private fun stopActiveJobs() {
        timerJob?.cancel()
        timerJob = null
        locationJob?.cancel()
        locationJob = null
    }

    private fun stopTrackingService() {
        settingsObserverJob?.cancel()
        settingsObserverJob = null
        stopActiveJobs()
        releaseWakeLock()
        releaseAudioCueAnnouncer()
        autoPauseDetector.reset()
        targetReachedAnnounced = false
        if (isForegroundStarted) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            isForegroundStarted = false
        }
        stopSelf()
    }

    private fun releaseAudioCueAnnouncer() {
        audioCueAnnouncer?.shutdown()
        audioCueAnnouncer = null
    }

    private fun publishState(state: TrackingState) {
        stateHolder.update(state)
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        if (sessionMachine.state.isActiveSession) {
            serviceScope.launch {
                val status = if (sessionMachine.state.status == TrackingSessionStatus.PAUSED) {
                    RunStatus.PAUSED
                } else {
                    RunStatus.RUNNING
                }
                flushPendingToDatabase(force = true, persistStatus = status)
            }
        } else {
            stopTrackingService()
        }
    }

    override fun onDestroy() {
        settingsObserverJob?.cancel()
        settingsObserverJob = null
        stopActiveJobs()
        releaseWakeLock()
        releaseAudioCueAnnouncer()
        // Flush sinkron terakhir jika service dihentikan OS saat masih ada titik di buffer
        val runId = sessionMachine.state.activeRunId
        if (runId != null && pendingPointsBuffer.isNotEmpty()) {
            val remaining = pendingPointsBuffer.toList()
            pendingPointsBuffer.clear()
            runCatching {
                runBlocking(Dispatchers.IO) {
                    runRepository.insertTrackPointsBatch(runId, remaining)
                }
            }
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.runtrack.app.action.TRACKING_START"
        const val ACTION_RESUME_RECOVERED = "com.runtrack.app.action.TRACKING_RESUME_RECOVERED"
        const val ACTION_PAUSE = "com.runtrack.app.action.TRACKING_PAUSE"
        const val ACTION_RESUME = "com.runtrack.app.action.TRACKING_RESUME"
        const val ACTION_FINISH = "com.runtrack.app.action.TRACKING_FINISH"
        const val ACTION_DISCARD = "com.runtrack.app.action.TRACKING_DISCARD"
        const val EXTRA_RUN_ID = "extra_run_id"
        const val EXTRA_TARGET_TYPE = "extra_target_type"
        const val EXTRA_TARGET_DISTANCE_METERS = "extra_target_distance_meters"
        const val EXTRA_TARGET_DURATION_SECONDS = "extra_target_duration_seconds"
        const val EXTRA_TARGET_PACE_SECONDS_PER_KM = "extra_target_pace_seconds_per_km"

        private const val INVALID_RUN_ID = -1L
        private const val TIMER_TICK_MS = 1_000L
        private const val MILLIS_PER_SECOND = 1_000L
        private const val BATCH_MAX_POINTS = 5
        private const val BATCH_MAX_INTERVAL_MS = 5_000L
        private const val MAX_WAKELOCK_TIMEOUT_MS = 6L * 60L * 60L * 1_000L
        private const val WAKELOCK_TAG = "RUNTRACK:TrackingServiceWakeLock"

        fun startTracking(context: Context, target: RunTarget = RunTarget.none()) {
            val intent = Intent(context, TrackingService::class.java).apply {
                action = ACTION_START
                if (target.isActive) {
                    putExtra(EXTRA_TARGET_TYPE, target.type.name)
                    putExtra(EXTRA_TARGET_DISTANCE_METERS, target.distanceMeters)
                    putExtra(EXTRA_TARGET_DURATION_SECONDS, target.durationSeconds)
                    putExtra(EXTRA_TARGET_PACE_SECONDS_PER_KM, target.paceSecondsPerKm)
                }
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun resumeRecoveredTracking(context: Context, runId: Long) {
            val intent = Intent(context, TrackingService::class.java).apply {
                action = ACTION_RESUME_RECOVERED
                putExtra(EXTRA_RUN_ID, runId)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun pauseTracking(context: Context) {
            sendCommand(context, ACTION_PAUSE)
        }

        fun resumeTracking(context: Context) {
            sendCommand(context, ACTION_RESUME)
        }

        fun finishTracking(context: Context) {
            sendCommand(context, ACTION_FINISH)
        }

        fun discardTracking(context: Context) {
            sendCommand(context, ACTION_DISCARD)
        }

        private fun sendCommand(context: Context, action: String) {
            val intent = Intent(context, TrackingService::class.java).apply {
                this.action = action
            }
            runCatching { context.startService(intent) }
        }
    }
}
