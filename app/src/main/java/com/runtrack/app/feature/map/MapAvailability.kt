package com.runtrack.app.feature.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.ConnectivityManager
import android.net.Network
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import android.net.NetworkCapabilities
import com.runtrack.app.BuildConfig
import com.runtrack.app.core.util.GeoPoint
import com.runtrack.app.core.util.PolylineSimplifier
import com.runtrack.app.domain.model.TrackPoint
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import org.osmdroid.config.Configuration
import org.osmdroid.util.GeoPoint as OsmGeoPoint

enum class MapAvailabilityState {
    AVAILABLE,
    OFFLINE
}

/**
 * Helper isolasi peta OpenStreetMap / osmdroid (ATURAN.md Bagian 11 & 14.1):
 * - Gratis tanpa API key & tanpa izin storage luas (cache tile disimpan di cacheDir privat aplikasi).
 * - Kegagalan jaringan atau mode offline tidak pernah memicu crash maupun mengganggu TrackingService.
 */
object MapAvailability {

    private val osmInitialized = AtomicBoolean(false)

    // Konversi luminance (Rec. 601) terbalik ke palet gelap dingin agar jalan & label terbaca jelas
    // tanpa artefak warna magenta/sian dari invert RGB mentah.
    private const val LUMA_R = 0.299f
    private const val LUMA_G = 0.587f
    private const val LUMA_B = 0.114f
    private const val DARK_SCALE = -0.85f
    private const val DARK_OFFSET_R = 226f
    private const val DARK_OFFSET_G = 230f
    private const val DARK_OFFSET_B = 238f

    fun ensureOsmInitialized(context: Context) {
        if (!osmInitialized.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        val config = Configuration.getInstance()
        config.userAgentValue = "${BuildConfig.APPLICATION_ID}/${BuildConfig.VERSION_NAME}"
        val basePath = File(appContext.cacheDir, "osmdroid").apply { mkdirs() }
        val tileCache = File(basePath, "tiles").apply { mkdirs() }
        config.osmdroidBasePath = basePath
        config.osmdroidTileCache = tileCache
    }

    fun check(context: Context): MapAvailabilityState =
        if (isNetworkConnected(context)) {
            MapAvailabilityState.AVAILABLE
        } else {
            MapAvailabilityState.OFFLINE
        }

    fun isNetworkConnected(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun createDarkMapColorFilter(): ColorMatrixColorFilter {
        val r = DARK_SCALE * LUMA_R
        val g = DARK_SCALE * LUMA_G
        val b = DARK_SCALE * LUMA_B
        val matrix = ColorMatrix(
            floatArrayOf(
                r, g, b, 0f, DARK_OFFSET_R,
                r, g, b, 0f, DARK_OFFSET_G,
                r, g, b, 0f, DARK_OFFSET_B,
                0f, 0f, 0f, 1f, 0f
            )
        )
        return ColorMatrixColorFilter(matrix)
    }

    fun createCircleMarkerDrawable(
        context: Context,
        fillColorArgb: Int,
        ringColorArgb: Int,
        radiusDp: Float = 7f
    ): Drawable {
        val density = context.resources.displayMetrics.density
        val radiusPx = (radiusDp * density).coerceAtLeast(6f)
        val strokePx = (2.2f * density).coerceAtLeast(2f)
        val sizePx = ((radiusPx + strokePx) * 2f).toInt().coerceAtLeast(16)
        val center = sizePx / 2f

        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ringColorArgb
            style = Paint.Style.FILL
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fillColorArgb
            style = Paint.Style.FILL
        }
        canvas.drawCircle(center, center, radiusPx + strokePx * 0.65f, ringPaint)
        canvas.drawCircle(center, center, radiusPx, fillPaint)
        return BitmapDrawable(context.resources, bitmap)
    }

    fun groupAndSimplifySegments(
        points: List<TrackPoint>,
        toleranceMeters: Double = PolylineSimplifier.DEFAULT_RENDER_TOLERANCE_METERS
    ): List<List<OsmGeoPoint>> {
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
    ): List<OsmGeoPoint> {
        if (segmentPoints.isEmpty()) return emptyList()
        val geoPoints = segmentPoints.map { GeoPoint(it.latitude, it.longitude) }
        val renderPoints = if (geoPoints.size > PolylineSimplifier.MAX_POINTS_BEFORE_SIMPLIFY) {
            PolylineSimplifier.simplify(geoPoints, toleranceMeters)
        } else {
            geoPoints
        }
        return renderPoints.map { OsmGeoPoint(it.latitude, it.longitude) }
    }
}


@Composable
internal fun rememberMapAvailability(): MapAvailabilityState {
    val context = LocalContext.current
    val availability = remember(context) {
        callbackFlow<MapAvailabilityState> {
            val manager = context.getSystemService(ConnectivityManager::class.java)
            fun refresh() { trySend(MapAvailability.check(context)) }
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = refresh()
                override fun onLost(network: Network) = refresh()
            }
            val registered = runCatching { manager?.registerDefaultNetworkCallback(callback) }.isSuccess
            refresh()
            awaitClose {
                if (registered) runCatching { manager?.unregisterNetworkCallback(callback) }
            }
        }
    }
    return availability.collectAsStateWithLifecycle(initialValue = remember(context) {
        MapAvailability.check(context)
    }).value
}
