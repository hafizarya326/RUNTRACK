package com.runtrack.app.feature.map

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MapStyleOptions
import com.runtrack.app.BuildConfig
import com.runtrack.app.R
import com.runtrack.app.core.util.GeoPoint
import com.runtrack.app.core.util.PolylineSimplifier
import com.runtrack.app.domain.model.TrackPoint

enum class MapAvailabilityState {
    AVAILABLE,
    MISSING_API_KEY,
    OFFLINE,
    PLAY_SERVICES_UNAVAILABLE
}

/**
 * Helper isolasi Google Maps (ATURAN.md Bagian 11 & 14.1):
 * Memastikan peta tidak pernah memicu crash saat offline, API key kosong, atau Play Services bermasalah.
 */
object MapAvailability {

    fun isApiKeyConfigured(): Boolean = BuildConfig.HAS_MAPS_API_KEY

    fun check(context: Context): MapAvailabilityState {
        if (!BuildConfig.HAS_MAPS_API_KEY) {
            return MapAvailabilityState.MISSING_API_KEY
        }
        val gmsStatus = runCatching {
            GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context)
        }.getOrDefault(ConnectionResult.SERVICE_MISSING)
        if (gmsStatus != ConnectionResult.SUCCESS) {
            return MapAvailabilityState.PLAY_SERVICES_UNAVAILABLE
        }
        if (!isNetworkConnected(context)) {
            return MapAvailabilityState.OFFLINE
        }
        return MapAvailabilityState.AVAILABLE
    }

    fun isNetworkConnected(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun loadDarkMapStyle(context: Context): MapStyleOptions? =
        runCatching {
            MapStyleOptions.loadRawResourceStyle(context, R.raw.map_style_dark)
        }.getOrNull()

    fun groupAndSimplifySegments(
        points: List<TrackPoint>,
        toleranceMeters: Double = PolylineSimplifier.DEFAULT_RENDER_TOLERANCE_METERS
    ): List<List<LatLng>> {
        if (points.isEmpty()) return emptyList()
        return points
            .groupBy { it.segmentIndex }
            .toSortedMap()
            .values
            .map { segment -> simplifyTrackSegment(segment, toleranceMeters) }
            .filter { it.isNotEmpty() }
    }

    fun simplifyTrackSegment(
        segmentPoints: List<TrackPoint>,
        toleranceMeters: Double = PolylineSimplifier.DEFAULT_RENDER_TOLERANCE_METERS
    ): List<LatLng> {
        if (segmentPoints.isEmpty()) return emptyList()
        val geoPoints = segmentPoints.map { GeoPoint(it.latitude, it.longitude) }
        val renderPoints = if (geoPoints.size > PolylineSimplifier.MAX_POINTS_BEFORE_SIMPLIFY) {
            PolylineSimplifier.simplify(geoPoints, toleranceMeters)
        } else {
            geoPoints
        }
        return renderPoints.map { LatLng(it.latitude, it.longitude) }
    }
}
