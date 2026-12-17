package com.universalbridge.automotive.ui.widgets

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Merge
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RoundaboutRight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Straight
import androidx.compose.material.icons.rounded.TurnLeft
import androidx.compose.material.icons.rounded.TurnRight
import androidx.compose.material.icons.rounded.TurnSharpLeft
import androidx.compose.material.icons.rounded.TurnSharpRight
import androidx.compose.material.icons.rounded.TurnSlightLeft
import androidx.compose.material.icons.rounded.TurnSlightRight
import androidx.compose.material.icons.rounded.UTurnLeft
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.universalbridge.automotive.core.model.CalendarAgendaItem
import com.universalbridge.automotive.core.model.DriveMode
import com.universalbridge.automotive.core.model.PlatformType
import com.universalbridge.automotive.core.model.TurnDirection
import com.universalbridge.automotive.core.model.UnifiedSessionState
import com.universalbridge.automotive.core.model.WidgetId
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

val PRESET_QUICK_REPLIES = listOf(
    "On my way!",
    "Be there in 5 min",
    "Be there in 15 min",
    "Driving, call you soon",
    "Running a little late",
    "Sounds good",
    "Yes",
    "No, sorry",
    "Just arrived",
    "Can you call me?",
)

data class WidgetActionCallbacks(
    val onSelectRoute: (String, Boolean) -> Unit,
    val onRouteAgendaItem: (CalendarAgendaItem) -> Unit,
    val onOpenRoutePlanner: () -> Unit,
    val onFindGasStation: () -> Unit,
    val onToggleTurnList: () -> Unit,
    val onToggleVoiceGuidance: () -> Unit,
    val onClearLiveRoute: () -> Unit,
    val onOpenExternalNavigation: (String) -> Unit,
    val onTogglePlay: () -> Unit,
    val onPrevTrack: () -> Unit,
    val onNextTrack: () -> Unit,
    val onSelectTrack: (Int) -> Unit,
    val onCallContact: (String) -> Unit,
    val onOpenDialer: () -> Unit,
    val onEndCall: () -> Unit,
    val onSendQuickReply: (String, String?, String?) -> Unit,
    val onOpenCustomReply: (String?) -> Unit,
    val onSetDriveMode: (DriveMode) -> Unit,
    val onAdjustDriverTemp: (Int) -> Unit,
    val onAdjustPassengerTemp: (Int) -> Unit,
    val onSetFanLevel: (Int) -> Unit,
    val onCycleSeatHeat: () -> Unit,
    val onToggleDefrost: () -> Unit,
    val onRefreshWeather: () -> Unit,
    val onRefreshCalendar: () -> Unit,
    val onRequestLocationPermission: () -> Unit,
    val onRequestCalendarPermission: () -> Unit,
    val onOpenNotificationAccess: () -> Unit,
    val onLaunchMediaApp: (String?) -> Unit,
)

fun turnIconFor(direction: TurnDirection): ImageVector = when (direction) {
    TurnDirection.SLIGHT_LEFT -> Icons.Rounded.TurnSlightLeft
    TurnDirection.LEFT -> Icons.Rounded.TurnLeft
    TurnDirection.SHARP_LEFT -> Icons.Rounded.TurnSharpLeft
    TurnDirection.SLIGHT_RIGHT -> Icons.Rounded.TurnSlightRight
    TurnDirection.RIGHT -> Icons.Rounded.TurnRight
    TurnDirection.SHARP_RIGHT -> Icons.Rounded.TurnSharpRight
    TurnDirection.UTURN -> Icons.Rounded.UTurnLeft
    TurnDirection.ROUNDABOUT -> Icons.Rounded.RoundaboutRight
    TurnDirection.MERGE -> Icons.Rounded.Merge
    TurnDirection.ARRIVE -> Icons.Rounded.Flag
    TurnDirection.DEPART, TurnDirection.STRAIGHT -> Icons.Rounded.Straight
}

@Composable
fun WidgetBodyContent(
    widgetId: WidgetId,
    state: UnifiedSessionState,
    uiState: HeadUnitUiState,
    liveAlbumArt: Bitmap?,
    platformStyle: PlatformStyle,
    callbacks: WidgetActionCallbacks,
) {
    when (widgetId) {
        WidgetId.NAV_MAP -> NavMapWidget(
            state = state,
            uiState = uiState,
            platformStyle = platformStyle,
            onOpenRoutePlanner = callbacks.onOpenRoutePlanner,
            onToggleTurnList = callbacks.onToggleTurnList,
            onToggleVoiceGuidance = callbacks.onToggleVoiceGuidance,
            onClearLiveRoute = callbacks.onClearLiveRoute,
            onOpenExternalNavigation = callbacks.onOpenExternalNavigation,
            onRequestLocationPermission = callbacks.onRequestLocationPermission,
        )

        WidgetId.MEDIA_PLAYER -> MediaPlayerWidget(
            state = state,
            uiState = uiState,
            liveAlbumArt = liveAlbumArt,
            platformStyle = platformStyle,
            onTogglePlay = callbacks.onTogglePlay,
            onPrevTrack = callbacks.onPrevTrack,
            onNextTrack = callbacks.onNextTrack,
            onSelectTrack = callbacks.onSelectTrack,
            onOpenNotificationAccess = callbacks.onOpenNotificationAccess,
            onLaunchMediaApp = callbacks.onLaunchMediaApp,
        )

        WidgetId.COMMS_HUB -> CommsHubWidget(
            state = state,
            uiState = uiState,
            platformStyle = platformStyle,
            onOpenDialer = callbacks.onOpenDialer,
            onEndCall = callbacks.onEndCall,
            onSendQuickReply = callbacks.onSendQuickReply,
            onOpenCustomReply = callbacks.onOpenCustomReply,
            onOpenNotificationAccess = callbacks.onOpenNotificationAccess,
        )

        WidgetId.VEHICLE_INFO -> GasVehicleWidget(
            state = state,
            platformStyle = platformStyle,
            onSetDriveMode = callbacks.onSetDriveMode,
            onFindGasStation = callbacks.onFindGasStation,
        )

        WidgetId.CLIMATE_WIDGET -> ClimateWidget(
            state = state,
            platformStyle = platformStyle,
            onAdjustDriverTemp = callbacks.onAdjustDriverTemp,
            onAdjustPassengerTemp = callbacks.onAdjustPassengerTemp,
            onSetFanLevel = callbacks.onSetFanLevel,
            onCycleSeatHeat = callbacks.onCycleSeatHeat,
            onToggleDefrost = callbacks.onToggleDefrost,
        )

        WidgetId.WEATHER_ROAD -> WeatherRoadWidget(
            state = state,
            uiState = uiState,
            onRefreshWeather = callbacks.onRefreshWeather,
            onRequestLocationPermission = callbacks.onRequestLocationPermission,
        )

        WidgetId.CALENDAR_AGENDA -> CalendarAgendaWidget(
            state = state,
            uiState = uiState,
            platformStyle = platformStyle,
            onRouteAgendaItem = callbacks.onRouteAgendaItem,
            onRefreshCalendar = callbacks.onRefreshCalendar,
            onRequestCalendarPermission = callbacks.onRequestCalendarPermission,
        )
    }
}

@Composable
private fun NavMapWidget(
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
        // Real Live OpenStreetMap View (unobstructed center, supports multi-stop polylines + numbered stop pins)
        AndroidView(
            factory = { mapView },
            update = { view ->
                val point = GeoPoint(lat, lon)
                view.overlayManager.tilesOverlay.setColorFilter(
                    if (palette.isNight) TilesOverlay.INVERT_COLORS else null,
                )
                view.overlays.clear()

                // 1. Multi-stop OSRM driving route polyline
                val routePts = activeTbt?.polylinePoints ?: nav.liveRoutePoints
                if (routePts.size >= 2) {
                    val polyline = Polyline().apply {
                        setPoints(routePts.map { GeoPoint(it.latitude, it.longitude) })
                        outlinePaint.color = if (isIos) AndroidColor.parseColor("#0A84FF") else AndroidColor.parseColor("#4285F4")
                        outlinePaint.strokeWidth = 11f
                    }
                    view.overlays.add(polyline)
                }

                // 2. Numbered destination / stop pins
                val stopsToDraw = activeTbt?.stops ?: nav.plannedStops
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
                    view.overlays.add(pinMarker)
                }

                // 3. Current vehicle / live GPS blue marker
                val dotDrawable = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setSize(34, 34)
                    setColor(if (isIos) AndroidColor.parseColor("#0A84FF") else AndroidColor.parseColor("#1A73E8"))
                    setStroke(6, AndroidColor.WHITE)
                }
                val marker = Marker(view).apply {
                    position = point
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    icon = dotDrawable
                    title = if (nav.gpsActive) "Live GPS Position" else nav.locationLabel
                }
                view.overlays.add(marker)

                // 4. Higher default zoom + smooth automatic speed-responsive zoom out
                val shouldAdjustZoom = autoZoomEnabled && abs(dynamicZoom - lastAppliedAutoZoom) >= 0.15
                if (nav.gpsActive || recenterTrigger > 0) {
                    if (autoZoomEnabled) {
                        lastAppliedAutoZoom = dynamicZoom
                        view.controller.animateTo(point, dynamicZoom, 650L)
                    } else {
                        view.controller.animateTo(point)
                    }
                } else if (shouldAdjustZoom) {
                    lastAppliedAutoZoom = dynamicZoom
                    view.controller.zoomTo(dynamicZoom, 650L)
                }
                view.invalidate()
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
                                .size(26.dp)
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
                        .size(32.dp)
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
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                // Compact Speed Pill (hide in extra-narrow active turn mode to keep instructions legible)
                if (!narrowMap) {
                    SpeedPill(speedMph = nav.speedMph, gpsActive = nav.gpsActive)
                }
            }
        } else {
            // Free-Drive Map Mode (NO San Francisco demo card covering the live map!)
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
                        .clickable(onClick = onOpenRoutePlanner),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = platformStyle.accent, modifier = Modifier.size(15.dp))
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
                        modifier = Modifier.clickable(onClick = onRequestLocationPermission),
                    ) {
                        Text(
                            text = "GPS",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        )
                    }
                } else {
                    SpeedPill(speedMph = nav.speedMph, gpsActive = nav.gpsActive)
                }
            }
        }

        // =====================================================================
        // BOTTOM OVERLAY: Slim Active Trip Strip OR Tiny Floating Recenter + Stops Pill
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
                                    .size(26.dp)
                                    .clickable { onOpenExternalNavigation(dest.name) },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = "Open in Maps app",
                                        tint = palette.text,
                                        modifier = Modifier.size(14.dp),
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
                    modifier = Modifier.clickable(onClick = onOpenRoutePlanner),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Rounded.AddLocationAlt, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                        Text(
                            text = if (narrowMap) "Navigate" else "Navigate / Stops",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                Surface(
                    color = if (!autoZoomEnabled) platformStyle.accent else palette.surface.copy(alpha = 0.92f),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier
                        .size(32.dp)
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
                            modifier = Modifier.size(17.dp),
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
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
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

@Composable
private fun MediaPlayerWidget(
    state: UnifiedSessionState,
    uiState: HeadUnitUiState,
    liveAlbumArt: Bitmap?,
    platformStyle: PlatformStyle,
    onTogglePlay: () -> Unit,
    onPrevTrack: () -> Unit,
    onNextTrack: () -> Unit,
    onSelectTrack: (Int) -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onLaunchMediaApp: (String?) -> Unit,
) {
    val palette = LocalAutomotivePalette.current
    val media = state.media
    val track = media.currentTrack

    val isLive = media.isLiveSession && !media.liveTitle.isNullOrBlank()
    val displayTitle = when {
        isLive -> media.liveTitle!!
        uiState.systemMusicActive -> "Playing on Device"
        else -> track.title
    }
    val displayArtist = when {
        isLive -> listOfNotNull(media.liveArtist, media.liveAlbum?.takeIf { it.isNotBlank() }).joinToString(" · ")
        uiState.systemMusicActive -> "Media keys active · Grant access for track info"
        else -> "${track.artist} · ${track.album}"
    }
    val displaySource = when {
        isLive -> media.liveAppName ?: "Live Media"
        uiState.systemMusicActive -> "Device Audio"
        else -> platformStyle.mediaLabel
    }
    val isPlaying = when {
        isLive -> media.liveIsPlaying
        uiState.systemMusicActive -> true
        else -> media.isPlaying
    }
    val durationSec = if (isLive) media.liveDurationSec else track.durationSec
    val elapsedSec = if (isLive) media.liveElapsedSec else media.elapsedSec
    val progress = if (durationSec > 0) (elapsedSec.toFloat() / durationSec).coerceIn(0f, 1f) else 0f

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // Dynamically scale to maximize space on wide/tall panels while staying crisp when narrow/compact
        val compact = maxHeight < 225.dp
        val narrow = maxWidth < 245.dp
        val spacious = maxHeight >= 275.dp && maxWidth >= 285.dp
        val artSize = when {
            narrow -> 42.dp
            compact -> 48.dp
            spacious -> 82.dp
            else -> 66.dp
        }
        val skipSize = when {
            compact || narrow -> 38.dp
            spacious -> 52.dp
            else -> 46.dp
        }
        val playSize = when {
            compact || narrow -> 46.dp
            spacious -> 64.dp
            else -> 56.dp
        }
        val btnGap = when {
            narrow -> 10.dp
            spacious -> 22.dp
            else -> 16.dp
        }
        val progressHeight = if (spacious) 8.dp else 6.dp

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (narrow) 8.dp else 12.dp),
            ) {
                if (isLive && liveAlbumArt != null) {
                    Image(
                        bitmap = liveAlbumArt.asImageBitmap(),
                        contentDescription = "Album art",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(artSize)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(artSize)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(track.primaryColorHex), Color(track.secondaryColorHex)),
                                ),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (spacious) 24.dp else 18.dp)
                                .border(2.dp, Color.White.copy(alpha = 0.7f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(if (spacious) 7.dp else 5.dp)
                                    .clip(CircleShape)
                                    .background(Color.White),
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = displaySource,
                            color = platformStyle.mediaAccent,
                            fontSize = if (spacious) 13.sp else 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (uiState.isNavVoiceDucking) {
                            Surface(
                                color = Color(0x33F59E0B),
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, Color(0x99F59E0B)),
                            ) {
                                Text(
                                    text = "20% NAV",
                                    color = Color(0xFFF59E0B),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        } else if (isLive || uiState.systemMusicActive) {
                            LiveStatusPill(isLive = true, liveLabel = "LIVE", sampleLabel = "")
                        }
                    }
                    Text(
                        text = displayTitle,
                        color = palette.text,
                        fontSize = when {
                            compact || narrow -> 14.sp
                            spacious -> 19.sp
                            else -> 16.sp
                        },
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = displayArtist,
                        color = palette.muted,
                        fontSize = when {
                            narrow -> 11.sp
                            spacious -> 14.sp
                            else -> 12.sp
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(progressHeight)
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.border),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .height(progressHeight)
                            .clip(RoundedCornerShape(999.dp))
                            .background(platformStyle.mediaAccent),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = formatDuration(elapsedSec),
                        color = palette.muted,
                        fontSize = if (spacious) 12.sp else 11.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                    Text(
                        text = if (durationSec > 0) formatDuration(durationSec) else "--:--",
                        color = palette.muted,
                        fontSize = if (spacious) 12.sp else 11.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onPrevTrack,
                    modifier = Modifier
                        .size(skipSize)
                        .clip(CircleShape)
                        .background(palette.surfaceAlt),
                ) {
                    Icon(
                        Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous track",
                        tint = palette.text,
                        modifier = Modifier.size(if (spacious) 24.dp else 20.dp),
                    )
                }
                Spacer(Modifier.width(btnGap))
                IconButton(
                    onClick = onTogglePlay,
                    modifier = Modifier
                        .size(playSize)
                        .clip(CircleShape)
                        .background(platformStyle.mediaAccent),
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Play or pause",
                        tint = Color.White,
                        modifier = Modifier.size(if (spacious) 30.dp else 24.dp),
                    )
                }
                Spacer(Modifier.width(btnGap))
                IconButton(
                    onClick = onNextTrack,
                    modifier = Modifier
                        .size(skipSize)
                        .clip(CircleShape)
                        .background(palette.surfaceAlt),
                ) {
                    Icon(
                        Icons.Rounded.SkipNext,
                        contentDescription = "Next track",
                        tint = palette.text,
                        modifier = Modifier.size(if (spacious) 24.dp else 20.dp),
                    )
                }
            }

            if (!uiState.hasNotificationAccess) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        color = palette.surfaceAlt,
                        shape = RoundedCornerShape(9.dp),
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onOpenNotificationAccess),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (narrow) "Live Titles" else "Enable Live Track Info",
                                color = palette.muted,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Enable", color = platformStyle.accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    Surface(
                        color = Color(0xFFD93025),
                        shape = RoundedCornerShape(9.dp),
                        modifier = Modifier.clickable { onLaunchMediaApp(null) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "YT Music",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Icon(
                                Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = "Open YouTube Music",
                                tint = Color.White,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                }
            } else if (isLive) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (narrow) displaySource else "Live control · $displaySource",
                        color = palette.muted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        color = palette.surfaceAlt,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.clickable { onLaunchMediaApp(uiState.activeMediaPackageName) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = if (uiState.activeMediaPackageName == "com.google.android.apps.youtube.music") {
                                    "YT Music"
                                } else {
                                    "Open App"
                                },
                                color = palette.text,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Icon(
                                Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = "Open active media app",
                                tint = palette.muted,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        color = Color(0xFFD93025),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.clickable { onLaunchMediaApp(null) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text("YT Music", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Icon(
                                Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = "Launch YouTube Music",
                                tint = Color.White,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }

                    if (!narrow) {
                        media.tracks.take(2).forEachIndexed { idx, candidate ->
                            val selected = idx == media.currentTrackIndex
                            Surface(
                                color = if (selected) platformStyle.mediaAccent else palette.surfaceAlt,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onSelectTrack(idx) },
                            ) {
                                Text(
                                    text = candidate.title,
                                    color = if (selected) Color.White else palette.muted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "Tap ▶ to resume",
                            color = palette.muted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CommsHubWidget(
    state: UnifiedSessionState,
    uiState: HeadUnitUiState,
    platformStyle: PlatformStyle,
    onOpenDialer: () -> Unit,
    onEndCall: () -> Unit,
    onSendQuickReply: (String, String?, String?) -> Unit,
    onOpenCustomReply: (String?) -> Unit,
    onOpenNotificationAccess: () -> Unit,
) {
    val palette = LocalAutomotivePalette.current
    val comms = state.communications
    val activeCall = comms.activeCallContact
    val isLocked = state.isMotionLocked

    var selectedMessageId by remember { mutableStateOf<String?>(null) }
    val selectedMessage = comms.messages.firstOrNull { it.id == selectedMessageId }
        ?: comms.messages.firstOrNull { it.canReply }
        ?: comms.messages.firstOrNull()

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (activeCall != null) {
            Surface(
                color = palette.surfaceAlt,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Hands-Free Call Connected", color = Color(0xFF34D399), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text(activeCall, color = palette.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(formatDuration(comms.callDurationSec), color = palette.muted, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    }
                    Button(
                        onClick = onEndCall,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Icon(Icons.Rounded.CallEnd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("End", fontSize = 12.sp)
                    }
                }
            }
        } else {
            // Header: Live status + count + Enable Live Access link
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val countSuffix = if (comms.messages.isNotEmpty()) " (${comms.messages.size})" else ""
                LiveStatusPill(
                    isLive = comms.messagesAreLive,
                    liveLabel = "LIVE TEXTS$countSuffix",
                    sampleLabel = "TEXTS$countSuffix",
                )
                if (!uiState.hasNotificationAccess) {
                    Text(
                        text = "Enable Live Access",
                        color = platformStyle.accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable(onClick = onOpenNotificationAccess),
                    )
                } else if (comms.messages.size > 2) {
                    Text(
                        text = "Scroll for older",
                        color = palette.muted,
                        fontSize = 11.sp,
                    )
                }
            }

            if (comms.lastMessageReply != null) {
                Surface(
                    color = Color(0x2210B981),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, Color(0x5510B981)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = comms.lastMessageReply,
                        color = Color(0xFF34D399),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            // Scrollable message history (shows ALL newer & older text messages)
            if (comms.messagesAreLive && comms.messages.isEmpty()) {
                Surface(
                    color = palette.surfaceAlt,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "All caught up — new SMS, WhatsApp, or chat notifications will appear here.",
                            color = palette.muted,
                            fontSize = 12.sp,
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    items(comms.messages, key = { it.id }) { msg ->
                        val isSelected = msg.id == selectedMessage?.id
                        Surface(
                            color = palette.surfaceAlt,
                            shape = RoundedCornerShape(11.dp),
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) platformStyle.accent else palette.border,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedMessageId = msg.id },
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = if (msg.appLabel != null) "${msg.sender} · ${msg.appLabel}" else msg.sender,
                                        color = if (isSelected) platformStyle.accent else palette.text,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(msg.timestamp, color = palette.muted, fontSize = 10.sp)
                                }
                                Text(
                                    text = msg.preview,
                                    color = palette.text.copy(alpha = 0.85f),
                                    fontSize = 12.sp,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Expanded horizontally scrollable 1-tap preset quick responses
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PRESET_QUICK_REPLIES.forEach { preset ->
                Surface(
                    color = palette.surfaceAlt,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier.clickable {
                        onSendQuickReply(preset, selectedMessage?.notificationKey, selectedMessage?.sender)
                    },
                ) {
                    Text(
                        text = preset,
                        color = palette.text,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    )
                }
            }
        }

        // Bottom actions: Parked-only Custom Reply + Phone dialer
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(
                color = if (isLocked) palette.surfaceAlt.copy(alpha = 0.55f) else platformStyle.accent,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1.25f)
                    .clickable(enabled = !isLocked) { onOpenCustomReply(selectedMessage?.id) },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.Edit,
                        contentDescription = null,
                        tint = if (isLocked) palette.muted else Color.White,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = when {
                            isLocked -> "Park to Type Reply"
                            selectedMessage != null -> "Reply to ${selectedMessage.sender.substringBefore(' ')}"
                            else -> "Custom Reply"
                        },
                        color = if (isLocked) palette.muted else Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Surface(
                color = platformStyle.secondary,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(0.75f)
                    .clickable(onClick = onOpenDialer),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(Icons.Rounded.Call, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Phone", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun GasVehicleWidget(
    state: UnifiedSessionState,
    platformStyle: PlatformStyle,
    onSetDriveMode: (DriveMode) -> Unit,
    onFindGasStation: () -> Unit,
) {
    val palette = LocalAutomotivePalette.current
    val v = state.vehicle
    val speedMph = state.navigation.speedMph
    val gallonsRemaining = (v.tankCapacityGallons * (v.fuelPercent / 100.0))
    val fuelAccent = when {
        v.fuelPercent <= 15 -> Color(0xFFEF4444)
        v.fuelPercent <= 30 -> Color(0xFFF59E0B)
        else -> Color(0xFF34D399)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val narrow = maxWidth < 250.dp
        val compact = maxHeight < 225.dp
        val spacious = maxHeight >= 270.dp && maxWidth >= 280.dp

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 8.dp),
        ) {
            // Top Row: Fuel Range to Empty + Fuel Tank % & MPG
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column {
                    Text(
                        text = "FUEL RANGE",
                        color = palette.muted,
                        fontSize = if (spacious) 12.sp else 11.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "${v.rangeMiles}",
                            color = palette.text,
                            fontSize = when {
                                narrow -> 22.sp
                                spacious -> 32.sp
                                else -> 26.sp
                            },
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "mi to empty",
                            color = palette.muted,
                            fontSize = if (narrow) 11.sp else 13.sp,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${v.fuelPercent}% Fuel",
                        color = fuelAccent,
                        fontSize = if (spacious) 16.sp else 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = if (speedMph > 1) {
                            "${"%.1f".format(v.instantMpg)} inst · ${"%.1f".format(v.avgMpg)} avg"
                        } else {
                            "${"%.1f".format(v.avgMpg)} avg MPG · ${"%.1f".format(gallonsRemaining)} gal"
                        },
                        color = palette.muted,
                        fontSize = if (spacious) 12.sp else 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Fuel Tank Gauge Bar (E / 1/2 / F)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val barHeight = if (spacious) 11.dp else 8.dp
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(barHeight)
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.border),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth((v.fuelPercent / 100f).coerceIn(0f, 1f))
                            .height(barHeight)
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                Brush.horizontalGradient(
                                    if (v.fuelPercent <= 20) {
                                        listOf(Color(0xFFDC2626), Color(0xFFF59E0B))
                                    } else {
                                        listOf(Color(0xFFF59E0B), Color(0xFF10B981))
                                    },
                                ),
                            ),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("E", color = palette.muted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    Text("½", color = palette.muted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    Text("F (${"%.1f".format(v.tankCapacityGallons)} gal)", color = palette.muted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
            }

            // Engine & Chassis Telemetry Grid (stretches to fill all remaining middle height)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MetricTile("Oil Life", "${v.oilLifePercent}% · OK", Modifier.weight(1f).fillMaxHeight(), spacious)
                    MetricTile("Coolant", "${v.coolantTempF}°F", Modifier.weight(1f).fillMaxHeight(), spacious)
                    MetricTile("Tires", "${v.tirePressurePsi} PSI", Modifier.weight(1f).fillMaxHeight(), spacious)
                }

                if (!compact) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MetricTile("Engine", "${v.engineRpm} RPM", Modifier.weight(1f).fillMaxHeight(), spacious)
                        MetricTile("12V Batt", "${"%.1f".format(v.batteryVolts)}V", Modifier.weight(1f).fillMaxHeight(), spacious)
                        MetricTile("Avg MPG", "${"%.1f".format(v.avgMpg)} mpg", Modifier.weight(1f).fillMaxHeight(), spacious)
                    }
                }
            }

            // Bottom Row: Drive Mode Selector + 1-Tap Nearby Gas Station Search
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.surfaceAlt)
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    DriveMode.entries.forEach { mode ->
                        val selected = v.driveMode == mode
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) platformStyle.secondary else Color.Transparent)
                                .clickable { onSetDriveMode(mode) }
                                .padding(horizontal = if (narrow) 6.dp else 10.dp, vertical = if (spacious) 7.dp else 5.dp),
                        ) {
                            Text(
                                text = mode.label,
                                color = if (selected) Color.White else palette.muted,
                                fontSize = if (spacious) 12.sp else 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                Surface(
                    color = Color(0xFFF59E0B),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.clickable(onClick = onFindGasStation),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = if (narrow) 8.dp else 11.dp, vertical = if (spacious) 8.dp else 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            Icons.Rounded.LocalGasStation,
                            contentDescription = null,
                            tint = Color.Black,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = if (narrow) "Gas" else "Find Gas",
                            color = Color.Black,
                            fontSize = if (spacious) 12.sp else 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ClimateWidget(
    state: UnifiedSessionState,
    platformStyle: PlatformStyle,
    onAdjustDriverTemp: (Int) -> Unit,
    onAdjustPassengerTemp: (Int) -> Unit,
    onSetFanLevel: (Int) -> Unit,
    onCycleSeatHeat: () -> Unit,
    onToggleDefrost: () -> Unit,
) {
    val palette = LocalAutomotivePalette.current
    val v = state.vehicle
    val heatLabels = listOf("Off", "Low", "Med", "High")

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val spacious = maxHeight >= 265.dp && maxWidth >= 270.dp
        val fanHeight = if (spacious) 38.dp else 30.dp

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(if (spacious) 10.dp else 6.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ZoneTempCard("Driver", v.driverTempF, onAdjustDriverTemp, spacious, Modifier.weight(1f).fillMaxHeight())
                ZoneTempCard("Passenger", v.passengerTempF, onAdjustPassengerTemp, spacious, Modifier.weight(1f).fillMaxHeight())
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Cabin Fan", color = palette.muted, fontSize = if (spacious) 12.sp else 11.sp)
                    Text("Level ${v.fanLevel}/5", color = palette.text, fontSize = if (spacious) 12.sp else 11.sp, fontWeight = FontWeight.SemiBold)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..5).forEach { lvl ->
                        val active = lvl <= v.fanLevel
                        Surface(
                            color = if (active) platformStyle.accent else palette.surfaceAlt,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(fanHeight)
                                .clickable { onSetFanLevel(lvl) },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("$lvl", color = if (active) Color.White else palette.muted, fontSize = if (spacious) 14.sp else 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    color = if (v.driverSeatHeat > 0) Color(0xFFEA580C) else palette.surfaceAlt,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onCycleSeatHeat),
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = if (spacious) 10.dp else 8.dp)) {
                        Text(
                            text = "Seat: ${heatLabels[v.driverSeatHeat.coerceIn(0, 3)]}",
                            color = if (v.driverSeatHeat > 0) Color.White else palette.text,
                            fontSize = if (spacious) 13.sp else 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Surface(
                    color = if (v.defrostOn) Color(0xFF0284C7) else palette.surfaceAlt,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onToggleDefrost),
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = if (spacious) 10.dp else 8.dp)) {
                        Text(
                            text = "Defrost: ${if (v.defrostOn) "ON" else "Off"}",
                            color = if (v.defrostOn) Color.White else palette.text,
                            fontSize = if (spacious) 13.sp else 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoneTempCard(
    label: String,
    tempF: Int,
    onAdjust: (Int) -> Unit,
    spacious: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAutomotivePalette.current
    Surface(color = palette.surfaceAlt, shape = RoundedCornerShape(12.dp), modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            Text(label, color = palette.muted, fontSize = if (spacious) 12.sp else 11.sp, fontWeight = FontWeight.Medium)
            Text(
                text = "${tempF}°F",
                color = palette.text,
                fontSize = if (spacious) 28.sp else 21.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SmallStepButton("−", spacious) { onAdjust(-1) }
                SmallStepButton("+", spacious) { onAdjust(1) }
            }
        }
    }
}

@Composable
private fun SmallStepButton(symbol: String, spacious: Boolean = false, onClick: () -> Unit) {
    val palette = LocalAutomotivePalette.current
    Surface(
        color = palette.surface,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier
            .size(if (spacious) 38.dp else 30.dp)
            .clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(symbol, color = palette.text, fontSize = if (spacious) 18.sp else 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun WeatherRoadWidget(
    state: UnifiedSessionState,
    uiState: HeadUnitUiState,
    onRefreshWeather: () -> Unit,
    onRequestLocationPermission: () -> Unit,
) {
    val palette = LocalAutomotivePalette.current
    val w = state.weather

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val spacious = maxHeight >= 265.dp && maxWidth >= 270.dp

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(if (spacious) 8.dp else 6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = w.locationName,
                            color = palette.muted,
                            fontSize = if (spacious) 13.sp else 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        LiveStatusPill(isLive = w.isLive, liveLabel = "LIVE", sampleLabel = "SAMPLE")
                    }
                    Text(
                        text = "${w.temperatureF}°F",
                        color = palette.text,
                        fontSize = if (spacious) 36.sp else 26.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = w.conditionLabel,
                        color = palette.muted,
                        fontSize = if (spacious) 13.sp else 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (!uiState.hasLocationPermission) {
                    Surface(
                        color = Color(0xFF0A84FF),
                        shape = RoundedCornerShape(9.dp),
                        modifier = Modifier.clickable(onClick = onRequestLocationPermission),
                    ) {
                        Text("GPS", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp))
                    }
                } else {
                    Surface(
                        color = Color(0x2838BDF8),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .size(if (spacious) 48.dp else 40.dp)
                            .clickable(onClick = onRefreshWeather),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (uiState.weatherRefreshing) Icons.Rounded.Refresh else Icons.Rounded.Cloud,
                                contentDescription = "Refresh live weather",
                                tint = Color(0xFF38BDF8),
                                modifier = Modifier.size(if (spacious) 26.dp else 22.dp),
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MetricTile("Wind", "${w.windMph} mph ${w.windDirection}", Modifier.weight(1f).fillMaxHeight(), spacious)
                MetricTile("Visibility", "${w.visibilityMiles} mi", Modifier.weight(1f).fillMaxHeight(), spacious)
                MetricTile("Feels Like", "${w.feelsLikeF}°F", Modifier.weight(1f).fillMaxHeight(), spacious)
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                w.hourlySlots.take(3).forEach { slot ->
                    MetricTile(slot.timeLabel, "${slot.tempF}°F", Modifier.weight(1f).fillMaxHeight(), spacious)
                }
            }
        }
    }
}

@Composable
private fun CalendarAgendaWidget(
    state: UnifiedSessionState,
    uiState: HeadUnitUiState,
    platformStyle: PlatformStyle,
    onRouteAgendaItem: (CalendarAgendaItem) -> Unit,
    onRefreshCalendar: () -> Unit,
    onRequestCalendarPermission: () -> Unit,
) {
    val palette = LocalAutomotivePalette.current

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LiveStatusPill(isLive = state.calendarIsLive, liveLabel = "LIVE CALENDAR", sampleLabel = "SAMPLE AGENDA")
            if (!uiState.hasCalendarPermission) {
                Text(
                    text = "Grant Calendar",
                    color = platformStyle.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable(onClick = onRequestCalendarPermission),
                )
            } else {
                Text(
                    text = "Refresh",
                    color = platformStyle.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable(onClick = onRefreshCalendar),
                )
            }
        }

        if (state.calendarIsLive && state.calendarEvents.isEmpty()) {
            Surface(
                color = palette.surfaceAlt,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(12.dp)) {
                    Text("No upcoming events in the next 48 hours.", color = palette.muted, fontSize = 12.sp)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(state.calendarEvents, key = { it.id }) { ev ->
                    Surface(color = palette.surfaceAlt, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ev.title, color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${ev.timeLabel} · ${ev.location}", color = palette.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Spacer(Modifier.width(6.dp))
                            Surface(
                                color = platformStyle.secondary,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.clickable { onRouteAgendaItem(ev) },
                            ) {
                                Text("Go", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveStatusPill(
    isLive: Boolean,
    liveLabel: String,
    sampleLabel: String,
) {
    val bg = if (isLive) Color(0x2434D399) else Color(0x2098A2B3)
    val fg = if (isLive) Color(0xFF34D399) else LocalAutomotivePalette.current.muted
    val text = if (isLive) liveLabel else sampleLabel
    if (text.isBlank()) return
    Surface(color = bg, shape = RoundedCornerShape(999.dp)) {
        Text(
            text = text,
            color = fg,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    spacious: Boolean = false,
) {
    val palette = LocalAutomotivePalette.current
    Surface(color = palette.surfaceAlt, shape = RoundedCornerShape(10.dp), modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(label, color = palette.muted, fontSize = if (spacious) 11.sp else 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, color = palette.text, fontSize = if (spacious) 15.sp else 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

fun formatDuration(sec: Int): String {
    val s = sec.coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}
