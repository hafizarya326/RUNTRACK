package com.runtrack.app.core.location

import android.annotation.SuppressLint
import android.content.Context
import android.os.Looper
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.Granularity
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

data class LocationSample(
    val latitude: Double,
    val longitude: Double,
    val altitude: Double,
    val hasAltitude: Boolean,
    val timestamp: Long,
    val accuracy: Float,
    val speed: Float,
    val hasSpeed: Boolean
)

sealed class LocationClientException(message: String) : Exception(message) {
    class MissingPermission : LocationClientException("Izin lokasi akurat belum diberikan.")
    class GpsDisabled : LocationClientException("GPS perangkat sedang mati.")
    class ProviderFailure(cause: Throwable) : LocationClientException(cause.message ?: "Gagal memulai GPS.")
}

interface LocationClient {
    fun locationUpdates(intervalMillis: Long): Flow<LocationSample>
}

class FusedLocationClient(
    private val context: Context,
    private val fusedClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(context)
) : LocationClient {

    @SuppressLint("MissingPermission")
    override fun locationUpdates(intervalMillis: Long): Flow<LocationSample> = callbackFlow {
        if (!LocationUtils.hasFineLocationPermission(context)) {
            close(LocationClientException.MissingPermission())
            return@callbackFlow
        }
        if (!LocationUtils.isLocationEnabled(context)) {
            close(LocationClientException.GpsDisabled())
            return@callbackFlow
        }

        val safeIntervalMs = intervalMillis.coerceIn(MIN_INTERVAL_MS, MAX_INTERVAL_MS)
        val minUpdateIntervalMs = (safeIntervalMs / 2L).coerceAtLeast(MIN_FASTEST_INTERVAL_MS)

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, safeIntervalMs)
            .setMinUpdateIntervalMillis(minUpdateIntervalMs)
            .setGranularity(Granularity.GRANULARITY_FINE)
            .setWaitForAccurateLocation(false)
            .setMaxUpdateDelayMillis(0L)
            .build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                for (location in result.locations) {
                    trySend(
                        LocationSample(
                            latitude = location.latitude,
                            longitude = location.longitude,
                            altitude = if (location.hasAltitude()) location.altitude else 0.0,
                            hasAltitude = location.hasAltitude(),
                            timestamp = location.time.takeIf { it > 0L } ?: System.currentTimeMillis(),
                            accuracy = location.accuracy,
                            speed = if (location.hasSpeed()) location.speed else 0f,
                            hasSpeed = location.hasSpeed()
                        )
                    )
                }
            }
        }

        try {
            fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
                .addOnFailureListener { error ->
                    close(LocationClientException.ProviderFailure(error))
                }
        } catch (securityException: SecurityException) {
            close(LocationClientException.MissingPermission())
            return@callbackFlow
        }

        awaitClose {
            fusedClient.removeLocationUpdates(callback)
        }
    }

    companion object {
        private const val MIN_INTERVAL_MS = 1_000L
        private const val MAX_INTERVAL_MS = 10_000L
        private const val MIN_FASTEST_INTERVAL_MS = 500L
    }
}
