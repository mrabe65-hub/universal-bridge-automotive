package com.universalbridge.automotive.ui.widgets

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.universalbridge.automotive.core.model.DestinationStop
import com.universalbridge.automotive.core.model.GeoPointData
import com.universalbridge.automotive.core.model.PlatformType
import com.universalbridge.automotive.core.model.TurnDirection
import com.universalbridge.automotive.core.model.UnifiedSessionState
import com.universalbridge.automotive.core.navigation.TurnByTurnEngine
import com.universalbridge.automotive.ui.theme.LocalAutomotivePalette
import com.universalbridge.automotive.ui.theme.PlatformStyle
import com.universalbridge.automotive.viewmodel.HeadUnitUiState
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.TilesOverlay
import kotlin.math.abs

/**
 * Holds persistent osmdroid overlays so [NavMapWidget] updates them incrementally
 * instead of clearing and reallocating every overlay on each Compose recomposition.
 */
private class MapOverlayHolder(view: MapView, isIos: Boolean) {
    val routePolyline = Polyline().apply {
        outlinePaint.strokeWidth = 11f
    }
    val stopMarkers = mutableListOf<Marker>()
    val vehicleDotDrawable = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setSize(34, 34)
        setStroke(6, AndroidColor.WHITE)
    }
    val vehicleMarker = Marker(view).apply {
        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
        icon = vehicleDotDrawable
    }

    var lastIsNight: Boolean? = null
    var lastIsIos: Boolean? = null
    var lastRoutePoints: List<GeoPointData>? = null
    var lastStops: List<DestinationStop>? = null
    var lastLat: Double = Double.NaN
    var lastLon: Double = Double.NaN
    var lastRecenterTrigger: Int = -1
    var lastOrientation: Float = Float.NaN

    init {
        applyPlatformColor(isIos)
        view.overlays.add(routePolyline)
        view.overlays.add(vehicleMarker)
    }

    fun applyPlatformColor(isIos: Boolean) {
        if (lastIsIos == isIos) return
        lastIsIos = isIos
        routePolyline.outlinePaint.color = if (isIos) {
            AndroidColor.parseColor("#0A84FF")
        } else {
            AndroidColor.parseColor("#4285F4")
        }
        vehicleDotDrawable.setColor(
            if (isIos) AndroidColor.parseColor("#0A84FF") else AndroidColor.parseColor("#1A73E8"),
        )
    }
}

@Composable
internal fun NavMapWidget(
    state: UnifiedSessionState,
    uiState: HeadUnitUiState,
    platformStyle: PlatformStyle,
    onOpenRoutePlanner: () -> Unit,
    onToggleTurnList: () -> Unit,
    onToggleVoiceGuidance: () -> Unit,
    onClearLiveRoute: () -> Unit,
    onOpenExternalNavigation: (String) -> Unit,
    onRequestLocationPermission: () -> Unit,
) {
    val palette = LocalAutomotivePalette.current
    val context = LocalContext.current
    val isIos = platformStyle.platform == PlatformType.IOS
    val nav = state.navigation
    val activeTbt = nav.activeTurnByTurn
    val lat = nav.latitude ?: 37.8199
    val lon = nav.longitude ?: -122.4783
    var recenterTrigger by remember { mutableIntStateOf(0) }
    var autoZoomEnabled by remember { mutableStateOf(true) }
    var headingUpEnabled by remember { mutableStateOf(true) }
    var lastAppliedAutoZoom by remember { mutableDoubleStateOf(TurnByTurnEngine.DEFAULT_MAP_ZOOM) }

    val dynamicZoom = TurnByTurnEngine.calculateDynamicMapZoom(
        speedMph = nav.speedMph,
        isNavigating = activeTbt != null,
        nextManeuverDistanceMeters = activeTbt?.nextManeuverDistanceMeters,
    )

    val mapView = remember(context) {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            controller.setZoom(TurnByTurnEngine.DEFAULT_MAP_ZOOM)
            controller.setCenter(GeoPoint(lat, lon))
            setOnTouchListener { _, event ->
                // Pause speed-based auto-zoom when user manually pinches; Recenter button re-enables it
                if (event.pointerCount >= 2) {
                    autoZoomEnabled = false
                }
                false
            }
        }
    }
    val overlayHolder = remember(mapView) { MapOverlayHolder(mapView, isIos) }

    DisposableEffect(mapView) {
        mapView.onResume()
        onDispose {
            mapView.onPause()
            mapView.onDetach()
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, palette.border, RoundedCornerShape(14.dp)),
    ) {
        val narrowMap = maxWidth < 275.dp

        // Real Live OpenStreetMap View with incremental overlay updates & heading-up rotation
        AndroidView(
            factory = { mapView },
            update = { view ->
                var needsInvalidate = false

                if (overlayHolder.lastIsNight != palette.isNight) {
                    overlayHolder.lastIsNight = palette.isNight
                    view.overlayManager.tilesOverlay.setColorFilter(
                        if (palette.isNight) TilesOverlay.INVERT_COLORS else null,
                    )
                    needsInvalidate = true
                }

                if (overlayHolder.lastIsIos != isIos) {
                    overlayHolder.applyPlatformColor(isIos)
                    needsInvalidate = true
                }

                // 1. Update route polyline only when route points actually change
                val routePts = activeTbt?.polylinePoints ?: nav.liveRoutePoints
                if (overlayHolder.lastRoutePoints != routePts) {
                    overlayHolder.lastRoutePoints = routePts
                    overlayHolder.routePolyline.setPoints(
                        if (routePts.size >= 2) {
                            routePts.map { GeoPoint(it.latitude, it.longitude) }
                        } else {
                            emptyList()
                        },
                    )
                    needsInvalidate = true
                }

                // 2. Update destination stop pins only when stops list changes
                val stopsToDraw = activeTbt?.stops ?: nav.plannedStops
                if (overlayHolder.lastStops != stopsToDraw) {
                    overlayHolder.lastStops = stopsToDraw
                    overlayHolder.stopMarkers.forEach { view.overlays.remove(it) }
                    overlayHolder.stopMarkers.clear()
                    val insertIdx = view.overlays.indexOf(overlayHolder.vehicleMarker).coerceAtLeast(1)
                    stopsToDraw.forEachIndexed { idx, stop ->
                        val isFinal = idx == stopsToDraw.lastIndex
                        val pinMarker = Marker(view).apply {
                            position = GeoPoint(stop.latitude, stop.longitude)
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                            title = "${idx + 1}. ${stop.name}"
                            icon = createStopPinDrawable(
                                context = context,
                                label = if (isFinal) "F" else "${idx + 1}",
                                bgColor = if (isFinal) AndroidColor.parseColor("#EF4444") else AndroidColor.parseColor("#0A84FF"),
                            )
                        }
                        overlayHolder.stopMarkers.add(pinMarker)
                        view.overlays.add(insertIdx.coerceAtMost(view.overlays.size), pinMarker)
                    }
                    needsInvalidate = true
                }

                // 3. Update vehicle marker & camera only when position, zoom, or recenter changes
                val posChanged = overlayHolder.lastLat != lat || overlayHolder.lastLon != lon
                val recenterChanged = overlayHolder.lastRecenterTrigger != recenterTrigger
                val shouldAdjustZoom = autoZoomEnabled && abs(dynamicZoom - lastAppliedAutoZoom) >= 0.15

                if (posChanged || recenterChanged) {
                    val point = GeoPoint(lat, lon)
                    overlayHolder.lastLat = lat
                    overlayHolder.lastLon = lon
                    overlayHolder.lastRecenterTrigger = recenterTrigger
                    overlayHolder.vehicleMarker.position = point
                    overlayHolder.vehicleMarker.title = if (nav.gpsActive) "Live GPS Position" else nav.locationLabel

                    if (nav.gpsActive || recenterTrigger > 0) {
                        if (autoZoomEnabled) {
                            lastAppliedAutoZoom = dynamicZoom
                            view.controller.animateTo(point, dynamicZoom, 650L)
                        } else {
                            view.controller.animateTo(point)
                        }
                    }
                    needsInvalidate = true
                } else if (shouldAdjustZoom) {
                    lastAppliedAutoZoom = dynamicZoom
                    view.controller.zoomTo(dynamicZoom, 650L)
                    needsInvalidate = true
                }

                // 4. Smooth heading-up orientation while moving (North-up when toggled off or parked)
                val targetOrientation = if (headingUpEnabled && nav.gpsActive && nav.speedMph >= 3) {
                    (-nav.bearingDeg + 360f) % 360f
                } else {
                    0f
                }
                if (overlayHolder.lastOrientation.isNaN() || abs(overlayHolder.lastOrientation - targetOrientation) >= 3f) {
                    overlayHolder.lastOrientation = targetOrientation
                    view.mapOrientation = targetOrientation
                    needsInvalidate = true
                }

                if (needsInvalidate) {
                    view.invalidate()
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        // =====================================================================
        // TOP OVERLAY: Compact Turn-by-Turn Maneuver Strip OR Clean GPS Bar
        // =====================================================================
        if (activeTbt != null) {
            val step = activeTbt.currentStep
            val maneuverDist = TurnByTurnEngine.formatDistanceImperial(activeTbt.nextManeuverDistanceMeters)
            val bannerBg = when {
                isIos -> palette.surface.copy(alpha = 0.94f)
                platformStyle.platform == PlatformType.ANDROID -> Color(0xFF1E8E3E)
                else -> Color(0xFFB45309)
            }
            val bannerFg = if (isIos) palette.text else Color.White

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(6.dp)
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = bannerBg,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onToggleTurnList),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (isIos) platformStyle.accent else Color.White.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = turnIconFor(step?.turnDirection ?: TurnDirection.STRAIGHT),
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (activeTbt.arrived) {
                                    "Arrived · ${activeTbt.finalDestination?.name ?: "Destination"}"
                                } else {
                                    "$maneuverDist · ${step?.instruction ?: "Follow route"}"
                                },
                                color = bannerFg,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val nextInstruction = activeTbt.nextStep?.instruction
                            if (!activeTbt.arrived && !nextInstruction.isNullOrBlank()) {
                                Text(
                                    text = "Then: $nextInstruction",
                                    color = if (isIos) palette.muted else Color.White.copy(alpha = 0.85f),
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                // Voice Guidance Mute/Unmute Toggle
                Surface(
                    color = palette.surface.copy(alpha = 0.93f),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier
                        .size(36.dp)
                        .clickable(onClick = onToggleVoiceGuidance),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (nav.voiceGuidanceEnabled) {
                                Icons.AutoMirrored.Rounded.VolumeUp
                            } else {
                                Icons.AutoMirrored.Rounded.VolumeOff
                            },
                            contentDescription = "Toggle voice guidance",
                            tint = if (nav.voiceGuidanceEnabled) platformStyle.accent else palette.muted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                // Compact Speed Pill (hide in extra-narrow active turn mode to keep instructions legible)
                if (!narrowMap) {
                    SpeedPill(speedMph = nav.speedMph, gpsActive = nav.gpsActive)
                }
            }
        } else {
            // Free-Drive Map Mode
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(6.dp)
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = palette.surface.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 34.dp)
                        .clickable(onClick = onOpenRoutePlanner),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = platformStyle.accent, modifier = Modifier.size(16.dp))
                        Text(
                            text = nav.routeStatusMessage
                                ?: if (nav.gpsActive) "${nav.locationLabel} · Where to?" else "Where to? Add stops",
                            color = palette.text,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                if (!uiState.hasLocationPermission) {
                    Surface(
                        color = platformStyle.accent,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .heightIn(min = 34.dp)
                            .clickable(onClick = onRequestLocationPermission),
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                            Text(
                                text = "GPS",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                } else {
                    SpeedPill(speedMph = nav.speedMph, gpsActive = nav.gpsActive)
                }
            }
        }

        // =====================================================================
        // BOTTOM OVERLAY: Slim Active Trip Strip OR Floating Heading + Recenter + Stops
        // =====================================================================
        if (activeTbt != null) {
            val etaStr = TurnByTurnEngine.formatDurationMinutes(activeTbt.remainingDurationSec)
            val distStr = TurnByTurnEngine.formatDistanceImperial(activeTbt.remainingDistanceMeters)
            val stopLabel = if (activeTbt.stops.size > 1) " · ${activeTbt.stops.size} stops" else ""

            Surface(
                color = palette.surface.copy(alpha = 0.94f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(6.dp)
                    .align(Alignment.BottomCenter),
            ) {
                if (narrowMap) {
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = if (activeTbt.arrived) "Trip complete" else "$etaStr · $distStr$stopLabel",
                            color = palette.text,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CompactMapChip("Turns", palette.surfaceAlt, palette.text, onClick = onToggleTurnList)
                            CompactMapChip("+ Stop", platformStyle.accent, Color.White, onClick = onOpenRoutePlanner)
                            CompactMapChip("End", Color(0xFFEF4444), Color.White, onClick = onClearLiveRoute)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = if (activeTbt.arrived) "Trip complete" else "$etaStr · $distStr$stopLabel",
                            color = palette.text,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        CompactMapChip("Turns", palette.surfaceAlt, palette.text, onClick = onToggleTurnList)
                        CompactMapChip("+ Stop", platformStyle.accent, Color.White, onClick = onOpenRoutePlanner)
                        activeTbt.finalDestination?.let { dest ->
                            Surface(
                                color = palette.surfaceAlt,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .size(32.dp)
                                    .clickable { onOpenExternalNavigation(dest.name) },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = "Open in Maps app",
                                        tint = palette.text,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                        CompactMapChip("End", Color(0xFFEF4444), Color.White, onClick = onClearLiveRoute)
                    }
                }
            }
        } else {
            // Minimal floating corner buttons in Free-Drive mode so ~88% of OpenStreetMap stays open!
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = platformStyle.secondary,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .clickable(onClick = onOpenRoutePlanner),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Rounded.AddLocationAlt, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                        Text(
                            text = if (narrowMap) "Navigate" else "Navigate / Stops",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                // Heading-up vs North-up map orientation toggle
                Surface(
                    color = if (headingUpEnabled) platformStyle.accent else palette.surface.copy(alpha = 0.92f),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier
                        .size(36.dp)
                        .clickable { headingUpEnabled = !headingUpEnabled },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (headingUpEnabled) Icons.Rounded.Navigation else Icons.Rounded.Explore,
                            contentDescription = if (headingUpEnabled) "Heading-up map mode" else "North-up map mode",
                            tint = if (headingUpEnabled) Color.White else palette.text,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                // Recenter & re-enable speed-based auto-zoom
                Surface(
                    color = if (!autoZoomEnabled) platformStyle.accent else palette.surface.copy(alpha = 0.92f),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier
                        .size(36.dp)
                        .clickable {
                            autoZoomEnabled = true
                            lastAppliedAutoZoom = dynamicZoom
                            recenterTrigger += 1
                            mapView.controller.animateTo(GeoPoint(lat, lon), dynamicZoom, 650L)
                        },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.MyLocation,
                            contentDescription = "Recenter map & auto-zoom",
                            tint = if (!autoZoomEnabled) Color.White else platformStyle.accent,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedPill(speedMph: Int, gpsActive: Boolean) {
    val palette = LocalAutomotivePalette.current
    Surface(
        color = palette.surface.copy(alpha = 0.93f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, palette.border),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (gpsActive) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF34D399)),
                )
            }
            Text(
                text = if (speedMph == 0) "0 mph" else "$speedMph mph",
                color = palette.text,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun CompactMapChip(
    label: String,
    bg: Color,
    fg: Color,
    onClick: () -> Unit,
) {
    Surface(
        color = bg,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
            .heightIn(min = 32.dp)
            .clickable(onClick = onClick),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
        ) {
            Text(
                text = label,
                color = fg,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

private fun createStopPinDrawable(
    context: android.content.Context,
    label: String,
    bgColor: Int,
): BitmapDrawable {
    val sizePx = 46
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        textSize = 20f
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    val radius = sizePx / 2f - 3f
    canvas.drawCircle(sizePx / 2f, sizePx / 2f, radius, bgPaint)
    canvas.drawCircle(sizePx / 2f, sizePx / 2f, radius, borderPaint)
    val yOffset = (sizePx / 2f) - ((textPaint.descent() + textPaint.ascent()) / 2f)
    canvas.drawText(label, sizePx / 2f, yOffset, textPaint)
    return BitmapDrawable(context.resources, bmp)
}
