package com.runtrack.app.feature.map

import android.annotation.SuppressLint
import android.graphics.Paint
import android.view.MotionEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.runtrack.app.R
import com.runtrack.app.core.theme.RunTrackTheme
import com.runtrack.app.core.util.PolylineSimplifier
import com.runtrack.app.domain.model.RunRouteSummary
import com.runtrack.app.domain.model.TrackPoint
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint as OsmGeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

private const val LIVE_CAMERA_ZOOM = 16.5
private const val SINGLE_POINT_ZOOM = 16.0
private const val DEFAULT_FALLBACK_ZOOM = 12.0
private const val MIN_MAP_ZOOM = 4.0
private const val MAX_MAP_ZOOM = 19.5
private const val BOUNDS_PADDING_PX = 72
private const val MIN_BOUNDS_SPAN_DEG = 0.0004
private const val POLYLINE_WIDTH_PRIMARY = 11f
private const val POLYLINE_WIDTH_SECONDARY = 6f
private val DefaultIndonesiaCenter = OsmGeoPoint(-6.2088, 106.8456)

/**
 * Peta rute lari OpenStreetMap untuk Activity Detail & Run Summary (terisolasi penuh di feature/map).
 * Menggambar polyline terpisah per segmentIndex dan otomatis fallback aman saat offline.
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

    val segments = remember(routePoints) { MapAvailability.groupAndSimplifySegments(routePoints) }
    val allPoints = remember(segments) { segments.flatten() }
    val primaryArgb = MaterialTheme.colorScheme.primary.toArgb()
    val successArgb = RunTrackTheme.extendedColors.success.toArgb()
    val bgArgb = MaterialTheme.colorScheme.background.toArgb()
    val onBgArgb = MaterialTheme.colorScheme.onBackground.toArgb()
    val startTitle = stringResource(id = R.string.map_marker_start)
    val finishTitle = stringResource(id = R.string.map_marker_finish)

    val startIcon = remember(context, successArgb, bgArgb) {
        MapAvailability.createCircleMarkerDrawable(context, successArgb, bgArgb, radiusDp = 6.5f)
    }
    val finishIcon = remember(context, primaryArgb, onBgArgb) {
        MapAvailability.createCircleMarkerDrawable(context, primaryArgb, onBgArgb, radiusDp = 6.5f)
    }

    OsmMapCard(
        height = height,
        cornerRadius = 20.dp,
        showZoomControls = false,
        modifier = modifier,
        onUpdate = { mapView ->
            mapView.overlays.clear()
            segments.forEach { seg ->
                if (seg.size >= 2) {
                    mapView.overlays.add(createRoutePolyline(seg, primaryArgb, POLYLINE_WIDTH_PRIMARY))
                }
            }
            allPoints.firstOrNull()?.let { start ->
                mapView.overlays.add(createPointMarker(mapView, start, startTitle, startIcon))
            }
            if (allPoints.size >= 2) {
                allPoints.lastOrNull()?.let { end ->
                    mapView.overlays.add(createPointMarker(mapView, end, finishTitle, finishIcon))
                }
            }
            fitOsmCameraToPoints(mapView, allPoints)
            mapView.invalidate()
        }
    )
}

/**
 * Peta realtime OpenStreetMap untuk layar Live Running (RunScreen).
 * Gratis tanpa API key; kegagalan internet tidak pernah memengaruhi TrackingService.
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

    val segments = remember(routePoints) { MapAvailability.groupAndSimplifySegments(routePoints) }
    val latestOsmPoint = latestPoint?.let { OsmGeoPoint(it.latitude, it.longitude) }
    val primaryArgb = MaterialTheme.colorScheme.primary.toArgb()
    val successArgb = RunTrackTheme.extendedColors.success.toArgb()
    val bgArgb = MaterialTheme.colorScheme.background.toArgb()
    val onBgArgb = MaterialTheme.colorScheme.onBackground.toArgb()
    val startTitle = stringResource(id = R.string.map_marker_start)
    val currentTitle = stringResource(id = R.string.map_marker_current)

    val startIcon = remember(context, successArgb, bgArgb) {
        MapAvailability.createCircleMarkerDrawable(context, successArgb, bgArgb, radiusDp = 6f)
    }
    val currentIcon = remember(context, primaryArgb, onBgArgb) {
        MapAvailability.createCircleMarkerDrawable(context, primaryArgb, onBgArgb, radiusDp = 7.5f)
    }
    var hasLockedLiveZoom by remember { mutableStateOf(false) }

    OsmMapCard(
        height = height,
        cornerRadius = 18.dp,
        showZoomControls = false,
        topEndBadge = stringResource(id = R.string.tracking_metric_segment_value, segmentIndex + 1),
        modifier = modifier,
        onUpdate = { mapView ->
            mapView.overlays.clear()
            segments.forEach { seg ->
                if (seg.size >= 2) {
                    mapView.overlays.add(createRoutePolyline(seg, primaryArgb, POLYLINE_WIDTH_PRIMARY))
                }
            }
            segments.firstOrNull()?.firstOrNull()?.let { start ->
                mapView.overlays.add(createPointMarker(mapView, start, startTitle, startIcon))
            }
            if (latestOsmPoint != null) {
                mapView.overlays.add(createPointMarker(mapView, latestOsmPoint, currentTitle, currentIcon))
                if (!hasLockedLiveZoom) {
                    hasLockedLiveZoom = true
                    mapView.controller.setZoom(LIVE_CAMERA_ZOOM)
                    mapView.controller.setCenter(latestOsmPoint)
                } else {
                    mapView.controller.animateTo(latestOsmPoint)
                }
            } else if (!hasLockedLiveZoom) {
                mapView.controller.setZoom(DEFAULT_FALLBACK_ZOOM)
                mapView.controller.setCenter(DefaultIndonesiaCenter)
            }
            mapView.invalidate()
        }
    )
}

/**
 * Peta Explore pribadi OpenStreetMap (maks 50 rute terbaru, penanda awal & akhir, tap rute/penanda -> pilih/detail).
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

    val primaryArgb = MaterialTheme.colorScheme.primary.toArgb()
    val mutedArgb = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val successArgb = RunTrackTheme.extendedColors.success.toArgb()
    val bgArgb = MaterialTheme.colorScheme.background.toArgb()
    val onBgArgb = MaterialTheme.colorScheme.onBackground.toArgb()
    val startTitle = stringResource(id = R.string.map_marker_start)
    val finishTitle = stringResource(id = R.string.map_marker_finish)

    val startIcon = remember(context, successArgb, bgArgb) {
        MapAvailability.createCircleMarkerDrawable(context, successArgb, bgArgb, radiusDp = 6f)
    }
    val finishIcon = remember(context, primaryArgb, onBgArgb) {
        MapAvailability.createCircleMarkerDrawable(context, primaryArgb, onBgArgb, radiusDp = 6f)
    }

    val simplifiedRoutes = remember(routes) {
        routes.map { route ->
            val osmSegments = route.segments.map { seg ->
                MapAvailability.simplifyTrackSegment(
                    seg,
                    PolylineSimplifier.EXPLORE_RENDER_TOLERANCE_METERS
                )
            }.filter { it.isNotEmpty() }
            route to osmSegments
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
    var lastFittedKey by remember { mutableStateOf<Pair<Long?, Int>?>(null) }

    OsmMapCard(
        height = height,
        cornerRadius = 20.dp,
        showZoomControls = true,
        modifier = modifier,
        onUpdate = { mapView ->
            mapView.overlays.clear()

            // Gambar rute yang tidak dipilih lebih dulu agar rute terpilih selalu tampil di atas
            val orderedRoutes = simplifiedRoutes.sortedBy { (route, _) -> route.run.id == selectedRunId }
            orderedRoutes.forEach { (route, osmSegments) ->
                val isHighlighted = selectedRunId == null || route.run.id == selectedRunId
                val lineColor = if (isHighlighted) primaryArgb else mutedArgb
                val lineWidth = if (selectedRunId == route.run.id) POLYLINE_WIDTH_PRIMARY else POLYLINE_WIDTH_SECONDARY

                osmSegments.forEach { segmentPoints ->
                    if (segmentPoints.size >= 2) {
                        val poly = createRoutePolyline(segmentPoints, lineColor, lineWidth).apply {
                            setOnClickListener { _, _, _ ->
                                onSelectRun(route.run.id)
                                true
                            }
                        }
                        mapView.overlays.add(poly)
                    }
                }

                route.startPoint?.let { start ->
                    val marker = createPointMarker(
                        mapView = mapView,
                        point = OsmGeoPoint(start.latitude, start.longitude),
                        title = "${route.run.name} · $startTitle",
                        icon = startIcon
                    ).apply {
                        setOnMarkerClickListener { _, _ ->
                            onSelectRun(route.run.id)
                            true
                        }
                    }
                    mapView.overlays.add(marker)
                }

                route.endPoint?.let { end ->
                    val sameAsStart = route.startPoint != null &&
                        route.startPoint.latitude == end.latitude &&
                        route.startPoint.longitude == end.longitude
                    if (!sameAsStart) {
                        val marker = createPointMarker(
                            mapView = mapView,
                            point = OsmGeoPoint(end.latitude, end.longitude),
                            title = "${route.run.name} · $finishTitle",
                            icon = finishIcon
                        ).apply {
                            setOnMarkerClickListener { _, _ ->
                                onSelectRun(route.run.id)
                                true
                            }
                        }
                        mapView.overlays.add(marker)
                    }
                }
            }

            val fitKey = selectedRunId to targetPoints.size
            if (lastFittedKey != fitKey) {
                lastFittedKey = fitKey
                fitOsmCameraToPoints(mapView, targetPoints)
            }
            mapView.invalidate()
        }
    )
}

@SuppressLint("ClickableViewAccessibility")
@Composable
private fun OsmMapCard(
    height: Dp,
    cornerRadius: Dp,
    showZoomControls: Boolean,
    onUpdate: (MapView) -> Unit,
    modifier: Modifier = Modifier,
    topEndBadge: String? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val surfaceArgb = MaterialTheme.colorScheme.surface.toArgb()
    val outlineArgb = MaterialTheme.colorScheme.outline.toArgb()
    var mapViewRef by remember { mutableStateOf<MapView?>(null) }

    val mapView = remember(context) {
        MapAvailability.ensureOsmInitialized(context)
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            isTilesScaledToDpi = true
            minZoomLevel = MIN_MAP_ZOOM
            maxZoomLevel = MAX_MAP_ZOOM
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            overlayManager.tilesOverlay.loadingBackgroundColor = surfaceArgb
            overlayManager.tilesOverlay.loadingLineColor = outlineArgb
            overlayManager.tilesOverlay.setColorFilter(MapAvailability.createDarkMapColorFilter())
            controller.setZoom(DEFAULT_FALLBACK_ZOOM)
            controller.setCenter(DefaultIndonesiaCenter)
            setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE ->
                        view.parent?.requestDisallowInterceptTouchEvent(true)
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                        view.parent?.requestDisallowInterceptTouchEvent(false)
                }
                false
            }
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        mapViewRef = mapView
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        mapView.onResume()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onDetach()
            mapViewRef = null
        }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
        shape = RoundedCornerShape(cornerRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AndroidView(
                factory = { mapView },
                update = { view -> onUpdate(view) },
                modifier = Modifier.fillMaxSize()
            )

            if (topEndBadge != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.background)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = topEndBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (showZoomControls) {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MapZoomButton(
                        icon = Icons.Rounded.Add,
                        contentDescription = stringResource(id = R.string.map_zoom_in),
                        onClick = { mapViewRef?.controller?.zoomIn() }
                    )
                    MapZoomButton(
                        icon = Icons.Rounded.Remove,
                        contentDescription = stringResource(id = R.string.map_zoom_out),
                        onClick = { mapViewRef?.controller?.zoomOut() }
                    )
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.background.copy(alpha = 0.82f))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = stringResource(id = R.string.map_osm_attribution),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MapZoomButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.88f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.size(18.dp)
        )
    }
}

private fun createRoutePolyline(
    points: List<OsmGeoPoint>,
    colorArgb: Int,
    widthPx: Float
): Polyline = Polyline().apply {
    setPoints(points)
    outlinePaint.color = colorArgb
    outlinePaint.strokeWidth = widthPx
    outlinePaint.strokeCap = Paint.Cap.ROUND
    outlinePaint.strokeJoin = Paint.Join.ROUND
    outlinePaint.isAntiAlias = true
}

private fun createPointMarker(
    mapView: MapView,
    point: OsmGeoPoint,
    title: String,
    icon: android.graphics.drawable.Drawable
): Marker = Marker(mapView).apply {
    position = point
    this.title = title
    this.icon = icon
    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
}

private fun fitOsmCameraToPoints(
    mapView: MapView,
    points: List<OsmGeoPoint>
) {
    if (points.isEmpty()) {
        mapView.controller.setZoom(DEFAULT_FALLBACK_ZOOM)
        mapView.controller.setCenter(DefaultIndonesiaCenter)
        return
    }
    if (points.size == 1) {
        mapView.controller.setZoom(SINGLE_POINT_ZOOM)
        mapView.controller.setCenter(points.first())
        return
    }
    val minLat = points.minOf { it.latitude }
    val maxLat = points.maxOf { it.latitude }
    val minLon = points.minOf { it.longitude }
    val maxLon = points.maxOf { it.longitude }

    if (maxLat - minLat < MIN_BOUNDS_SPAN_DEG && maxLon - minLon < MIN_BOUNDS_SPAN_DEG) {
        mapView.controller.setZoom(SINGLE_POINT_ZOOM)
        mapView.controller.setCenter(OsmGeoPoint((minLat + maxLat) / 2.0, (minLon + maxLon) / 2.0))
        return
    }

    val box = BoundingBox(maxLat, maxLon, minLat, minLon)
    mapView.post {
        runCatching {
            mapView.zoomToBoundingBox(box, false, BOUNDS_PADDING_PX)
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
        MapAvailabilityState.OFFLINE,
        MapAvailabilityState.AVAILABLE -> R.string.map_unavailable_offline_badge
    }
    val descRes = when (availability) {
        MapAvailabilityState.OFFLINE,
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
