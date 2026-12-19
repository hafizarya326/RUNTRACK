package com.runtrack.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.runtrack.app.domain.model.RunTarget
import com.runtrack.app.domain.model.UserSettings
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.runTrackSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "runtrack_settings"
)

/**
 * Penyimpanan pengaturan pengguna lokal lewat DataStore Preferences (ATURAN.md Bagian 2 & 14.2).
 * Berat badan tidak pernah diberi nilai default: jika belum diisi, key tidak disimpan -> null.
 */
class SettingsDataStore(
    private val context: Context
) {
    val userSettingsFlow: Flow<UserSettings> = context.runTrackSettingsDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map(::decode)

    internal suspend fun readForRestore(): UserSettings =
        decode(context.runTrackSettingsDataStore.data.first())

    private fun decode(prefs: Preferences): UserSettings {
        val storedInterval = prefs[KEY_GPS_INTERVAL_SECONDS] ?: UserSettings.DEFAULT_GPS_INTERVAL_SECONDS
        val validInterval = if (storedInterval in UserSettings.ALLOWED_GPS_INTERVALS_SECONDS) {
            storedInterval
        } else {
            UserSettings.DEFAULT_GPS_INTERVAL_SECONDS
        }
        val storedWeight = prefs[KEY_WEIGHT_KG]?.takeIf {
            it.isFinite() && it in UserSettings.MIN_WEIGHT_KG..UserSettings.MAX_WEIGHT_KG
        }
        return UserSettings(
            userName = prefs[KEY_USER_NAME].orEmpty(),
            weightKg = storedWeight,
            weeklyGoalKm = prefs[KEY_WEEKLY_GOAL],
            gpsIntervalSeconds = validInterval,
            audioCueEnabled = prefs[KEY_AUDIO_CUE_ENABLED] ?: UserSettings.DEFAULT_AUDIO_CUE_ENABLED,
            autoPauseEnabled = prefs[KEY_AUTO_PAUSE_ENABLED] ?: UserSettings.DEFAULT_AUTO_PAUSE_ENABLED,
            countdownEnabled = prefs[KEY_COUNTDOWN_ENABLED] ?: UserSettings.DEFAULT_COUNTDOWN_ENABLED
        )
    }

    suspend fun updateWeeklyGoal(km: Double?) {
        context.runTrackSettingsDataStore.edit { prefs ->
            if (km == null) prefs.remove(KEY_WEEKLY_GOAL)
            else prefs[KEY_WEEKLY_GOAL] = km
        }
    }

    suspend fun saveTarget(start: Long, target: RunTarget) {
        context.runTrackSettingsDataStore.edit { prefs ->
            prefs[TARGET_START] = start
            prefs[TARGET_TYPE] = target.type.name
            prefs[TARGET_DISTANCE] = target.distanceMeters
            prefs[TARGET_DURATION] = target.durationSeconds
            prefs[TARGET_PACE] = target.paceSecondsPerKm
        }
    }

    suspend fun activeTarget(start: Long): RunTarget {
        val prefs = context.runTrackSettingsDataStore.data.first()
        if (prefs[TARGET_START] != start) return RunTarget.none()
        return RunTarget.fromRaw(prefs[TARGET_TYPE], prefs[TARGET_DISTANCE] ?: 0.0,
            prefs[TARGET_DURATION] ?: 0L, prefs[TARGET_PACE] ?: 0)
    }

    suspend fun updateUserSettings(settings: UserSettings) = editSettings { settings }

    suspend fun editSettings(transform: (UserSettings) -> UserSettings) {
        context.runTrackSettingsDataStore.edit { prefs ->
            val settings = transform(decode(prefs))
            val cleanName = settings.userName.trim().take(UserSettings.MAX_USER_NAME_LENGTH)
            val validWeight = settings.weightKg?.takeIf {
                it.isFinite() && it in UserSettings.MIN_WEIGHT_KG..UserSettings.MAX_WEIGHT_KG
            }
            val validInterval = if (settings.gpsIntervalSeconds in UserSettings.ALLOWED_GPS_INTERVALS_SECONDS) {
                settings.gpsIntervalSeconds
            } else {
                UserSettings.DEFAULT_GPS_INTERVAL_SECONDS
            }

            prefs[KEY_USER_NAME] = cleanName
            if (settings.weeklyGoalKm == null) prefs.remove(KEY_WEEKLY_GOAL)
            else prefs[KEY_WEEKLY_GOAL] = settings.weeklyGoalKm
            prefs[KEY_GPS_INTERVAL_SECONDS] = validInterval
            prefs[KEY_AUDIO_CUE_ENABLED] = settings.audioCueEnabled
            prefs[KEY_AUTO_PAUSE_ENABLED] = settings.autoPauseEnabled
            prefs[KEY_COUNTDOWN_ENABLED] = settings.countdownEnabled
            if (validWeight != null) {
                prefs[KEY_WEIGHT_KG] = validWeight
            } else {
                prefs.remove(KEY_WEIGHT_KG)
            }
        }
    }

    companion object {
        private val TARGET_START = longPreferencesKey("target_start")
        private val TARGET_TYPE = stringPreferencesKey("target_type")
        private val TARGET_DISTANCE = doublePreferencesKey("target_distance")
        private val TARGET_DURATION = longPreferencesKey("target_duration")
        private val TARGET_PACE = intPreferencesKey("target_pace")
        private val KEY_WEEKLY_GOAL = doublePreferencesKey("weekly_goal_km")
        private val KEY_USER_NAME = stringPreferencesKey("user_name")
        private val KEY_WEIGHT_KG = doublePreferencesKey("weight_kg")
        private val KEY_GPS_INTERVAL_SECONDS = intPreferencesKey("gps_interval_seconds")
        private val KEY_AUDIO_CUE_ENABLED = booleanPreferencesKey("audio_cue_enabled")
        private val KEY_AUTO_PAUSE_ENABLED = booleanPreferencesKey("auto_pause_enabled")
        private val KEY_COUNTDOWN_ENABLED = booleanPreferencesKey("countdown_enabled")
    }
}
