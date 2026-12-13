package com.runtrack.app.feature.map

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import com.runtrack.app.R
import com.runtrack.app.core.theme.RunTrackTheme
import com.runtrack.app.core.util.PolylineSimplifier
import com.runtrack.app.domain.model.RunRouteSummary
import com.runtrack.app.domain.model.TrackPoint

private const val LIVE_CAMERA_ZOOM = 16.5f
private const val SINGLE_POINT_ZOOM = 16f
private const val DEFAULT_FALLBACK_ZOOM = 12f
private const val BOUNDS_PADDING_PX = 80
private const val POLYLINE_WIDTH_PRIMARY = 11f
private const val POLYLINE_WIDTH_SECONDARY = 6f
private val DefaultIndonesiaCenter = LatLng(-6.2088, 106.8456)

/**
 * Peta rute lari untuk Activity Detail & Run Summary (terisolasi penuh di feature/map).
 * Menggambar polyline terpisah per segmentIndex dan otomatis fallback aman saat offline/tanpa API key.
 */
@Composable
fun RunRouteMap(
    routePoints: List<TrackPoint>,
    modifier: Modifier = Modifier,
    height: Dp = 220.dp
) {
    val context = LocalContext.current
    val availability = remember(context) { MapAvailability.check(context) }

    if (routePoints.isEmpty()) {
        EmptyRouteMapCard(height = height, modifier = modifier)
        return
    }

    if (availability != MapAvailabilityState.AVAILABLE) {
        val segments = remember(routePoints) {
            routePoints.groupBy { it.segmentIndex }.toSortedMap().values.toList()
        }
        OfflineRouteCanvasCard(
            segments = segments,
            availability = availability,
            height = height,
            modifier = modifier
        )
        return
    }

    val segments = remember(routePoints) {
        MapAvailability.groupAndSimplifySegments(routePoints)
    }
    val allLatLngs = remember(segments) { segments.flatten() }
    val darkStyle = remember(context) { MapAvailability.loadDarkMapStyle(context) }
    val accentColor = MaterialTheme.colorScheme.primary
    val startTitle = stringResource(id = R.string.map_marker_start)
    val finishTitle = stringResource(id = R.string.map_marker_finish)

    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(
            allLatLngs.firstOrNull() ?: DefaultIndonesiaCenter,
            SINGLE_POINT_ZOOM
        )
    }

    LaunchedEffect(allLatLngs) {
        fitCameraToPoints(cameraPositionState, allLatLngs)
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        GoogleMap(
            modifier = Modifier.fillMaxSize(),
            cameraPositionState = cameraPositionState,
            properties = MapProperties(mapStyleOptions = darkStyle),
            uiSettings = MapUiSettings(
                zoomControlsEnabled = false,
                mapToolbarEnabled = false,
                myLocationButtonEnabled = false,
                compassEnabled = false
            )
        ) {
            segments.forEach { segmentLatLngs ->
                if (segmentLatLngs.size >= 2) {
                    Polyline(
                        points = segmentLatLngs,
                        color = accentColor,
                        width = POLYLINE_WIDTH_PRIMARY
                    )
                }
            }
            allLatLngs.firstOrNull()?.let { start ->
                Marker(
                    state = MarkerState(position = start),
                    title = startTitle,
                    icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_GREEN)
                )
            }
            if (allLatLngs.size >= 2) {
                allLatLngs.lastOrNull()?.let { end ->
                    Marker(
                        state = MarkerState(position = end),
                        title = finishTitle,
                        icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_ORANGE)
                    )
                }
            }
        }
    }
}

/**
 * Peta realtime untuk layar Live Running (RunScreen).
 * Kegagalan peta/internet tidak pernah memengaruhi TrackingService (ATURAN.md Bagian 14.1).
 */
@Composable
fun LiveRunMap(
    routePoints: List<TrackPoint>,
    latestPoint: TrackPoint?,
    segmentIndex: Int,
    modifier: Modifier = Modifier,
    height: Dp = 190.dp
) {
    val context = LocalContext.current
    val availability = remember(context) { MapAvailability.check(context) }

    if (availability != MapAvailabilityState.AVAILABLE) {
        val segments = remember(routePoints) {
            routePoints.groupBy { it.segmentIndex }.toSortedMap().values.toList()
        }
        val coordsText = if (latestPoint != null) {
            stringResource(id = R.string.tracking_live_coords_format, latestPoint.latitude, latestPoint.longitude)
        } else {
            stringResource(id = R.string.tracking_live_coords_waiting)
        }
        OfflineRouteCanvasCard(
            segments = segments,
            availability = availability,
            height = height,
            subtitleOverride = coordsText,
            trailingBadge = stringResource(id = R.string.tracking_metric_segment_value, segmentIndex + 1),
            modifier = modifier
        )
        return
    }

    val segments = remember(routePoints) {
        MapAvailability.groupAndSimplifySegments(routePoints)
    }
    val darkStyle = remember(context) { MapAvailability.loadDarkMapStyle(context) }
    val accentColor = MaterialTheme.colorScheme.primary
    val currentTitle = stringResource(id = R.string.map_marker_current)
    val startTitle = stringResource(id = R.string.map_marker_start)

    val latestLatLng = latestPoint?.let { LatLng(it.latitude, it.longitude) }
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(
            latestLatLng ?: DefaultIndonesiaCenter,
            LIVE_CAMERA_ZOOM
        )
    }

    LaunchedEffect(latestLatLng) {
        if (latestLatLng != null) {
            runCatching {
                cameraPositionState.animate(
                    CameraUpdateFactory.newLatLngZoom(latestLatLng, LIVE_CAMERA_ZOOM)
                )
            }
        }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            GoogleMap(
                modifier = Modifier.fillMaxSize(),
                cameraPositionState = cameraPositionState,
                properties = MapProperties(mapStyleOptions = darkStyle),
                uiSettings = MapUiSettings(
                    zoomControlsEnabled = false,
                    mapToolbarEnabled = false,
                    myLocationButtonEnabled = false,
                    compassEnabled = false
                )
            ) {
                segments.forEach { segmentLatLngs ->
                    if (segmentLatLngs.size >= 2) {
                        Polyline(
                            points = segmentLatLngs,
                            color = accentColor,
                            width = POLYLINE_WIDTH_PRIMARY
                        )
                    }
                }
                segments.firstOrNull()?.firstOrNull()?.let { start ->
                    Marker(
                        state = MarkerState(position = start),
                        title = startTitle,
                        icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_GREEN)
                    )
                }
                if (latestLatLng != null) {
                    Marker(
                        state = MarkerState(position = latestLatLng),
                        title = currentTitle,
                        icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_ORANGE)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.background)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = stringResource(id = R.string.tracking_metric_segment_value, segmentIndex + 1),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

/**
 * Peta Explore pribadi (maks 50 rute terbaru, penanda awal & akhir, tap rute/penanda -> pilih/detail).
 */
@Composable
fun ExplorePersonalMap(
    routes: List<RunRouteSummary>,
    selectedRunId: Long?,
    availability: MapAvailabilityState,
    onSelectRun: (Long) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 280.dp
) {
    val context = LocalContext.current
    val focusedRoute = remember(routes, selectedRunId) {
        routes.firstOrNull { it.run.id == selectedRunId }
    }

    if (availability != MapAvailabilityState.AVAILABLE) {
        val previewSegments = remember(focusedRoute, routes) {
            focusedRoute?.segments ?: routes.firstOrNull()?.segments.orEmpty()
        }
        OfflineRouteCanvasCard(
            segments = previewSegments,
            availability = availability,
            height = height,
            modifier = modifier
        )
        return
    }

    val darkStyle = remember(context) { MapAvailability.loadDarkMapStyle(context) }
    val primaryColor = MaterialTheme.colorScheme.primary
    val mutedRouteColor = MaterialTheme.colorScheme.onSurfaceVariant
    val startTitle = stringResource(id = R.string.map_marker_start)
    val finishTitle = stringResource(id = R.string.map_marker_finish)

    val simplifiedRoutes = remember(routes) {
        routes.map { route ->
            val latLngSegments = route.segments.map { seg ->
                MapAvailability.simplifyTrackSegment(
                    seg,
                    PolylineSimplifier.EXPLORE_RENDER_TOLERANCE_METERS
                )
            }.filter { it.isNotEmpty() }
            route to latLngSegments
        }
    }

    val targetPoints = remember(simplifiedRoutes, selectedRunId) {
        val chosen = simplifiedRoutes.firstOrNull { it.first.run.id == selectedRunId }
        if (chosen != null) {
            chosen.second.flatten()
        } else {
            simplifiedRoutes.flatMap { it.second.flatten() }
        }
    }

    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(
            targetPoints.firstOrNull() ?: DefaultIndonesiaCenter,
            DEFAULT_FALLBACK_ZOOM
        )
    }

    LaunchedEffect(targetPoints) {
        fitCameraToPoints(cameraPositionState, targetPoints)
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        GoogleMap(
            modifier = Modifier.fillMaxSize(),
            cameraPositionState = cameraPositionState,
            properties = MapProperties(mapStyleOptions = darkStyle),
            uiSettings = MapUiSettings(
                zoomControlsEnabled = true,
                mapToolbarEnabled = false,
                myLocationButtonEnabled = false
            )
        ) {
            simplifiedRoutes.forEach { (route, latLngSegments) ->
                val isSelected = selectedRunId == null || route.run.id == selectedRunId
                val lineColor = if (isSelected) primaryColor else mutedRouteColor
                val lineWidth = if (selectedRunId == route.run.id) POLYLINE_WIDTH_PRIMARY else POLYLINE_WIDTH_SECONDARY

                latLngSegments.forEach { segmentLatLngs ->
                    if (segmentLatLngs.size >= 2) {
                        Polyline(
                            points = segmentLatLngs,
                            color = lineColor,
                            width = lineWidth,
                            clickable = true,
                            zIndex = if (selectedRunId == route.run.id) 2f else 1f,
                            onClick = { onSelectRun(route.run.id) }
                        )
                    }
                }

                // Penanda lokasi awal & akhir tiap aktivitas (ATURAN.md Bagian 14.4)
                route.startPoint?.let { start ->
                    Marker(
                        state = MarkerState(position = LatLng(start.latitude, start.longitude)),
                        title = "${route.run.name} · $startTitle",
                        icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_GREEN),
                        onClick = {
                            onSelectRun(route.run.id)
                            false
                        }
                    )
                }
                route.endPoint?.let { end ->
                    val sameAsStart = route.startPoint != null &&
                        route.startPoint.latitude == end.latitude &&
                        route.startPoint.longitude == end.longitude
                    if (!sameAsStart) {
                        Marker(
                            state = MarkerState(position = LatLng(end.latitude, end.longitude)),
                            title = "${route.run.name} · $finishTitle",
                            icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_ORANGE),
                            onClick = {
                                onSelectRun(route.run.id)
                                false
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OfflineRouteCanvasCard(
    segments: List<List<TrackPoint>>,
    availability: MapAvailabilityState,
    height: Dp,
    modifier: Modifier = Modifier,
    subtitleOverride: String? = null,
    trailingBadge: String? = null
) {
    val badgeRes = when (availability) {
        MapAvailabilityState.OFFLINE -> R.string.map_unavailable_offline_badge
        MapAvailabilityState.MISSING_API_KEY -> R.string.map_unavailable_apikey_badge
        MapAvailabilityState.PLAY_SERVICES_UNAVAILABLE -> R.string.map_unavailable_gms_badge
        MapAvailabilityState.AVAILABLE -> R.string.map_unavailable_offline_badge
    }
    val descRes = when (availability) {
        MapAvailabilityState.OFFLINE -> R.string.map_unavailable_offline_desc
        MapAvailabilityState.MISSING_API_KEY -> R.string.map_unavailable_apikey_desc
        MapAvailabilityState.PLAY_SERVICES_UNAVAILABLE -> R.string.map_unavailable_gms_desc
        MapAvailabilityState.AVAILABLE -> R.string.map_unavailable_offline_desc
    }
    val gridColor = MaterialTheme.colorScheme.outline
    val accentColor = MaterialTheme.colorScheme.primary
    val successColor = RunTrackTheme.extendedColors.success

    Card(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val cols = 6
                val rows = 4
                for (i in 1 until cols) {
                    val x = w * i / cols
                    drawLine(gridColor, Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
                }
                for (j in 1 until rows) {
                    val y = h * j / rows
                    drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                }

                val allPoints = segments.flatten()
                if (allPoints.isNotEmpty()) {
                    val minLat = allPoints.minOf { it.latitude }
                    val maxLat = allPoints.maxOf { it.latitude }
                    val minLon = allPoints.minOf { it.longitude }
                    val maxLon = allPoints.maxOf { it.longitude }
                    val latSpan = (maxLat - minLat).coerceAtLeast(1e-5)
                    val lonSpan = (maxLon - minLon).coerceAtLeast(1e-5)
                    val padX = w * 0.14f
                    val padTop = h * 0.26f
                    val padBottom = h * 0.34f
                    val drawW = (w - padX * 2f).coerceAtLeast(1f)
                    val drawH = (h - padTop - padBottom).coerceAtLeast(1f)

                    fun toOffset(pt: TrackPoint): Offset {
                        val nx = ((pt.longitude - minLon) / lonSpan).toFloat().coerceIn(0f, 1f)
                        val ny = ((maxLat - pt.latitude) / latSpan).toFloat().coerceIn(0f, 1f)
                        return Offset(padX + nx * drawW, padTop + ny * drawH)
                    }

                    segments.forEach { seg ->
                        if (seg.size >= 2) {
                            val path = Path().apply {
                                val first = toOffset(seg.first())
                                moveTo(first.x, first.y)
                                for (idx in 1 until seg.size) {
                                    val p = toOffset(seg[idx])
                                    lineTo(p.x, p.y)
                                }
                            }
                            drawPath(
                                path = path,
                                color = accentColor,
                                style = Stroke(width = 7f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                    }
                    val startOffset = toOffset(allPoints.first())
                    val endOffset = toOffset(allPoints.last())
                    drawCircle(color = successColor, radius = 9f, center = startOffset)
                    drawCircle(color = accentColor, radius = 9f, center = endOffset)
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.background)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = stringResource(id = badgeRes),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (trailingBadge != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.background)
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = trailingBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(
                    text = subtitleOverride ?: stringResource(id = descRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun EmptyRouteMapCard(
    height: Dp,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(id = R.string.map_no_route_points),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private suspend fun fitCameraToPoints(
    cameraPositionState: com.google.maps.android.compose.CameraPositionState,
    points: List<LatLng>
) {
    if (points.isEmpty()) return
    if (points.size == 1) {
        runCatching {
            cameraPositionState.animate(
                CameraUpdateFactory.newLatLngZoom(points.first(), SINGLE_POINT_ZOOM)
            )
        }
        return
    }
    val boundsBuilder = LatLngBounds.builder()
    points.forEach { boundsBuilder.include(it) }
    val bounds = boundsBuilder.build()
    runCatching {
        cameraPositionState.animate(
            CameraUpdateFactory.newLatLngBounds(bounds, BOUNDS_PADDING_PX)
        )
    }
}
