package com.universalbridge.automotive.ui.widgets

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.drawable.GradientDrawable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Merge
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.TurnLeft
import androidx.compose.material.icons.rounded.TurnRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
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

data class WidgetActionCallbacks(
    val onSelectRoute: (String, Boolean) -> Unit,
    val onRouteAgendaItem: (CalendarAgendaItem) -> Unit,
    val onClearLiveRoute: () -> Unit,
    val onOpenExternalNavigation: (String) -> Unit,
    val onTogglePlay: () -> Unit,
    val onPrevTrack: () -> Unit,
    val onNextTrack: () -> Unit,
    val onSelectTrack: (Int) -> Unit,
    val onCallContact: (String) -> Unit,
    val onOpenDialer: () -> Unit,
    val onEndCall: () -> Unit,
    val onSendQuickReply: (String, String?) -> Unit,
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
)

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
            onSelectRoute = { id -> callbacks.onSelectRoute(id, false) },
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
        )

        WidgetId.COMMS_HUB -> CommsHubWidget(
            state = state,
            uiState = uiState,
            platformStyle = platformStyle,
            onCallContact = callbacks.onCallContact,
            onOpenDialer = callbacks.onOpenDialer,
            onEndCall = callbacks.onEndCall,
            onSendQuickReply = callbacks.onSendQuickReply,
            onOpenNotificationAccess = callbacks.onOpenNotificationAccess,
        )

        WidgetId.EV_TELEMETRY -> EvTelemetryWidget(
            state = state,
            platformStyle = platformStyle,
            onSetDriveMode = callbacks.onSetDriveMode,
            onRouteCharger = { callbacks.onSelectRoute("supercharger", true) },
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
    onSelectRoute: (String) -> Unit,
    onClearLiveRoute: () -> Unit,
    onOpenExternalNavigation: (String) -> Unit,
    onRequestLocationPermission: () -> Unit,
) {
    val palette = LocalAutomotivePalette.current
    val context = LocalContext.current
    val route = state.activeRoute()
    val isIos = platformStyle.platform == PlatformType.IOS
    val nav = state.navigation
    val lat = nav.latitude ?: 37.8199
    val lon = nav.longitude ?: -122.4783
    var recenterTrigger by remember { mutableIntStateOf(0) }

    val mapView = remember(context) {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            controller.setZoom(15.0)
            controller.setCenter(GeoPoint(lat, lon))
        }
    }

    DisposableEffect(mapView) {
        mapView.onResume()
        onDispose {
            mapView.onPause()
            mapView.onDetach()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, palette.border, RoundedCornerShape(16.dp)),
    ) {
        // Real Live OpenStreetMap View (no API key required)
        AndroidView(
            factory = { mapView },
            update = { view ->
                val point = GeoPoint(lat, lon)
                view.overlayManager.tilesOverlay.setColorFilter(
                    if (palette.isNight) TilesOverlay.INVERT_COLORS else null,
                )

                view.overlays.clear()

                // Draw live OSRM driving route polyline when navigating to a real geocoded stop
                if (nav.liveRoutePoints.size >= 2) {
                    val polyline = Polyline().apply {
                        setPoints(nav.liveRoutePoints.map { GeoPoint(it.latitude, it.longitude) })
                        outlinePaint.color = if (isIos) AndroidColor.parseColor("#0A84FF") else AndroidColor.parseColor("#4285F4")
                        outlinePaint.strokeWidth = 12f
                    }
                    view.overlays.add(polyline)
                }

                // Current vehicle / GPS marker
                val dotDrawable = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setSize(36, 36)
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

                // Re-center on GPS updates or explicit recenter tap
                if (nav.gpsActive || recenterTrigger > 0) {
                    view.controller.animateTo(point)
                }
                view.invalidate()
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Top Overlay: Live Navigation Status + Speedometer Pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
                .align(Alignment.TopStart),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            val bannerBg = when {
                isIos -> palette.surface.copy(alpha = 0.92f)
                platformStyle.platform == PlatformType.ANDROID -> Color(0xFF1E8E3E)
                else -> Color(0xFFB45309)
            }
            val bannerFg = if (isIos) palette.text else Color.White

            Surface(
                color = bannerBg,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier.weight(1f, fill = false),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val turnIcon = when (route.turnDirection) {
                        TurnDirection.LEFT -> Icons.Rounded.TurnLeft
                        TurnDirection.MERGE -> Icons.Rounded.Merge
                        else -> Icons.Rounded.TurnRight
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isIos) platformStyle.accent else Color.White.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(turnIcon, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                    }
                    Column {
                        Text(
                            text = nav.liveDestinationName ?: if (nav.gpsActive) nav.locationLabel else route.distanceToTurn,
                            color = bannerFg,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = nav.liveDestinationSummary
                                ?: if (nav.gpsActive) "OpenStreetMap · Live GPS Lock" else route.nextTurn,
                            color = if (isIos) palette.muted else Color.White.copy(alpha = 0.92f),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Spacer(Modifier.width(6.dp))

            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    color = palette.surface.copy(alpha = 0.93f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, palette.border),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        if (nav.gpsActive) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF34D399)),
                            )
                        }
                        Text(
                            text = if (nav.speedMph == 0) "0 mph · P" else "${nav.speedMph} mph",
                            color = palette.text,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                // Recenter Map Button
                Surface(
                    color = palette.surface.copy(alpha = 0.92f),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier
                        .size(34.dp)
                        .clickable {
                            recenterTrigger += 1
                            mapView.controller.animateTo(GeoPoint(lat, lon))
                        },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.MyLocation,
                            contentDescription = "Recenter map",
                            tint = platformStyle.accent,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        // Bottom Overlay: GPS Permission Chip OR Live Destination / Quick Route Chips
        Surface(
            color = palette.surface.copy(alpha = 0.93f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
                .align(Alignment.BottomCenter),
        ) {
            Column(
                modifier = Modifier.padding(9.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = nav.liveDestinationName ?: route.destination,
                            color = palette.text,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = nav.liveDestinationSummary
                                ?: "${route.etaMinutes} min · ${route.remainingDistance} · OSM",
                            color = palette.muted,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (!uiState.hasLocationPermission) {
                        Surface(
                            color = platformStyle.accent,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.clickable(onClick = onRequestLocationPermission),
                        ) {
                            Text(
                                text = "Enable GPS",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    } else if (nav.liveDestinationName != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                color = platformStyle.accent,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.clickable {
                                    onOpenExternalNavigation(nav.liveDestinationName)
                                },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                                    Text("Maps App", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            Surface(
                                color = palette.surfaceAlt,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.clickable(onClick = onClearLiveRoute),
                            ) {
                                Text("Clear", color = palette.text, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                            }
                        }
                    } else {
                        LiveStatusPill(isLive = nav.gpsActive, liveLabel = "LIVE GPS", sampleLabel = platformStyle.mapsLabel)
                    }
                }

                if (nav.liveDestinationName == null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        nav.routes.forEach { candidate ->
                            val active = candidate.id == route.id
                            Surface(
                                color = if (active) platformStyle.accent else palette.surfaceAlt,
                                shape = RoundedCornerShape(9.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onSelectRoute(candidate.id) },
                            ) {
                                Text(
                                    text = candidate.shortName,
                                    color = if (active) Color.White else palette.muted,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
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
) {
    val palette = LocalAutomotivePalette.current
    val media = state.media
    val track = media.currentTrack

    val isLive = media.isLiveSession && !media.liveTitle.isNullOrBlank()
    val displayTitle = if (isLive) media.liveTitle!! else track.title
    val displayArtist = if (isLive) {
        listOfNotNull(media.liveArtist, media.liveAlbum?.takeIf { it.isNotBlank() }).joinToString(" · ")
    } else {
        "${track.artist} · ${track.album}"
    }
    val displaySource = if (isLive) (media.liveAppName ?: "Live Media") else platformStyle.mediaLabel
    val isPlaying = if (isLive) media.liveIsPlaying else media.isPlaying
    val durationSec = if (isLive) media.liveDurationSec else track.durationSec
    val elapsedSec = if (isLive) media.liveElapsedSec else media.elapsedSec
    val progress = if (durationSec > 0) (elapsedSec.toFloat() / durationSec).coerceIn(0f, 1f) else 0f

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (isLive && liveAlbumArt != null) {
                Image(
                    bitmap = liveAlbumArt.asImageBitmap(),
                    contentDescription = "Album art",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(68.dp)
                        .clip(RoundedCornerShape(14.dp)),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(track.primaryColorHex), Color(track.secondaryColorHex)),
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .border(2.dp, Color.White.copy(alpha = 0.7f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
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
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (isLive) {
                        LiveStatusPill(isLive = true, liveLabel = "LIVE", sampleLabel = "")
                    }
                }
                Text(
                    text = displayTitle,
                    color = palette.text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = displayArtist,
                    color = palette.muted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.border),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .height(8.dp)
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
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                )
                Text(
                    text = if (durationSec > 0) formatDuration(durationSec) else "--:--",
                    color = palette.muted,
                    fontSize = 12.sp,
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
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(palette.surfaceAlt),
            ) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous track", tint = palette.text)
            }
            Spacer(Modifier.width(18.dp))
            IconButton(
                onClick = onTogglePlay,
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(platformStyle.mediaAccent),
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Play or pause",
                    tint = Color.White,
                    modifier = Modifier.size(28.dp),
                )
            }
            Spacer(Modifier.width(18.dp))
            IconButton(
                onClick = onNextTrack,
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(palette.surfaceAlt),
            ) {
                Icon(Icons.Rounded.SkipNext, contentDescription = "Next track", tint = palette.text)
            }
        }

        if (!uiState.hasNotificationAccess) {
            Surface(
                color = palette.surfaceAlt,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenNotificationAccess),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Connect Spotify / YouTube Music / Apple Music",
                        color = palette.muted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Enable", color = platformStyle.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        } else if (isLive) {
            Text(
                text = "Controlling live media session from $displaySource.",
                color = palette.muted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                media.tracks.forEachIndexed { idx, candidate ->
                    val selected = idx == media.currentTrackIndex
                    Surface(
                        color = if (selected) platformStyle.mediaAccent else palette.surfaceAlt,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onSelectTrack(idx) },
                    ) {
                        Text(
                            text = candidate.title,
                            color = if (selected) Color.White else palette.muted,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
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
    onCallContact: (String) -> Unit,
    onOpenDialer: () -> Unit,
    onEndCall: () -> Unit,
    onSendQuickReply: (String, String?) -> Unit,
    onOpenNotificationAccess: () -> Unit,
) {
    val palette = LocalAutomotivePalette.current
    val comms = state.communications
    val activeCall = comms.activeCallContact
    val firstReplyableKey = comms.messages.firstOrNull { it.canReply }?.notificationKey

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        if (activeCall != null) {
            Surface(
                color = palette.surfaceAlt,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Hands-Free Call Connected",
                            color = Color(0xFF34D399),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = activeCall,
                            color = palette.text,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = formatDuration(comms.callDurationSec),
                            color = palette.muted,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                    Button(
                        onClick = onEndCall,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Icon(Icons.Rounded.CallEnd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("End", fontSize = 12.sp)
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LiveStatusPill(
                        isLive = comms.messagesAreLive,
                        liveLabel = "LIVE MESSAGES",
                        sampleLabel = "SAMPLE MESSAGES",
                    )
                    if (!uiState.hasNotificationAccess) {
                        Text(
                            text = "Enable Live Access",
                            color = platformStyle.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable(onClick = onOpenNotificationAccess),
                        )
                    }
                }

                if (comms.messagesAreLive && comms.messages.isEmpty()) {
                    Surface(
                        color = palette.surfaceAlt,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "All caught up — new SMS, WhatsApp, or chat notifications will appear here automatically.",
                            color = palette.muted,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                } else {
                    comms.messages.take(2).forEachIndexed { idx, msg ->
                        Surface(
                            color = palette.surfaceAlt,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = if (msg.appLabel != null) "${msg.sender} · ${msg.appLabel}" else msg.sender,
                                        color = palette.text,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(msg.timestamp, color = palette.muted, fontSize = 12.sp)
                                }
                                Text(
                                    text = if (idx == 0 && !comms.messagesAreLive && comms.lastMessageReply != null) {
                                        comms.lastMessageReply
                                    } else {
                                        msg.preview
                                    },
                                    color = palette.muted,
                                    fontSize = 12.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                color = palette.surfaceAlt,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1.2f)
                    .clickable { onSendQuickReply("On my way!", firstReplyableKey) },
            ) {
                Text(
                    text = if (firstReplyableKey != null) "Send Live \"On my way!\"" else "Reply \"On my way\"",
                    color = palette.text,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                )
            }
            Surface(
                color = platformStyle.secondary,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(0.9f)
                    .clickable(onClick = onOpenDialer),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(Icons.Rounded.Call, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Phone", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun EvTelemetryWidget(
    state: UnifiedSessionState,
    platformStyle: PlatformStyle,
    onSetDriveMode: (DriveMode) -> Unit,
    onRouteCharger: () -> Unit,
) {
    val palette = LocalAutomotivePalette.current
    val v = state.vehicle

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Column {
                Text("ESTIMATED EV RANGE (DEMO)", color = palette.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("${v.rangeMiles}", color = palette.text, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(4.dp))
                    Text("mi", color = palette.muted, fontSize = 14.sp, modifier = Modifier.padding(bottom = 4.dp))
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("${v.chargePercent}% Charge", color = Color(0xFF34D399), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("${v.efficiencyMiPerKwh} mi/kWh avg", color = palette.muted, fontSize = 12.sp)
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.border),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(v.chargePercent / 100f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFF10B981), Color(0xFF34D399)))),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricTile("Tire Pressure", "42 PSI · Normal", Modifier.weight(1f))
                MetricTile(
                    "Regen Braking",
                    if (v.driveMode == DriveMode.ECO) "High (One-Pedal)" else "Standard",
                    Modifier.weight(1f),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.surfaceAlt)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                DriveMode.entries.forEach { mode ->
                    val selected = v.driveMode == mode
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (selected) platformStyle.secondary else Color.Transparent)
                            .clickable { onSetDriveMode(mode) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = mode.label,
                            color = if (selected) Color.White else palette.muted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            Surface(
                color = Color(0xFFF59E0B),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.clickable(onClick = onRouteCharger),
            ) {
                Text(
                    text = "Route Charger",
                    color = Color.Black,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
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

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ZoneTempCard("Driver Zone", v.driverTempF, onAdjustDriverTemp, Modifier.weight(1f))
            ZoneTempCard("Passenger Zone", v.passengerTempF, onAdjustPassengerTemp, Modifier.weight(1f))
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Cabin Fan Speed", color = palette.muted, fontSize = 12.sp)
                Text("Level ${v.fanLevel} / 5", color = palette.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (1..5).forEach { lvl ->
                    val active = lvl <= v.fanLevel
                    Surface(
                        color = if (active) platformStyle.accent else palette.surfaceAlt,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clickable { onSetFanLevel(lvl) },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "$lvl",
                                color = if (active) Color.White else palette.muted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                color = if (v.driverSeatHeat > 0) Color(0xFFEA580C) else palette.surfaceAlt,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onCycleSeatHeat),
            ) {
                Text(
                    text = "Seat Heat: ${heatLabels[v.driverSeatHeat.coerceIn(0, 3)]}",
                    color = if (v.driverSeatHeat > 0) Color.White else palette.text,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                )
            }
            Surface(
                color = if (v.defrostOn) Color(0xFF0284C7) else palette.surfaceAlt,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onToggleDefrost),
            ) {
                Text(
                    text = "Defrost: ${if (v.defrostOn) "ON" else "Off"}",
                    color = if (v.defrostOn) Color.White else palette.text,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                )
            }
        }
    }
}

@Composable
private fun ZoneTempCard(
    label: String,
    tempF: Int,
    onAdjust: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAutomotivePalette.current
    Surface(
        color = palette.surfaceAlt,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(label, color = palette.muted, fontSize = 12.sp)
            Text("${tempF}°F", color = palette.text, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SmallStepButton("−") { onAdjust(-1) }
                SmallStepButton("+") { onAdjust(1) }
            }
        }
    }
}

@Composable
private fun SmallStepButton(symbol: String, onClick: () -> Unit) {
    val palette = LocalAutomotivePalette.current
    Surface(
        color = palette.surface,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier
            .size(34.dp)
            .clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(symbol, color = palette.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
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

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = w.locationName,
                        color = palette.muted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    LiveStatusPill(isLive = w.isLive, liveLabel = "LIVE · ${w.updatedAtLabel}", sampleLabel = "SAMPLE")
                }
                Text("${w.temperatureF}°F", color = palette.text, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Text(w.conditionLabel, color = palette.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            if (!uiState.hasLocationPermission) {
                Surface(
                    color = Color(0xFF0A84FF),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.clickable(onClick = onRequestLocationPermission),
                ) {
                    Text(
                        text = "Enable GPS",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    )
                }
            } else {
                Surface(
                    color = Color(0x2838BDF8),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .size(46.dp)
                        .clickable(onClick = onRefreshWeather),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (uiState.weatherRefreshing) Icons.Rounded.Refresh else Icons.Rounded.Cloud,
                            contentDescription = "Refresh live weather",
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricTile("Wind", "${w.windMph} mph ${w.windDirection}", Modifier.weight(1f))
            MetricTile("Visibility", "${w.visibilityMiles} mi", Modifier.weight(1f))
            MetricTile("Feels Like", "${w.feelsLikeF}°F", Modifier.weight(1f))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            w.hourlySlots.take(3).forEach { slot ->
                MetricTile(slot.timeLabel, "${slot.tempF}°F", Modifier.weight(1f))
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
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LiveStatusPill(
                isLive = state.calendarIsLive,
                liveLabel = "LIVE CALENDAR",
                sampleLabel = "SAMPLE AGENDA",
            )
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

        Spacer(Modifier.height(6.dp))

        if (state.calendarIsLive && state.calendarEvents.isEmpty()) {
            Surface(
                color = palette.surfaceAlt,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "No upcoming calendar events in the next 48 hours.",
                        color = palette.muted,
                        fontSize = 12.sp,
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.calendarEvents.take(4).forEach { ev ->
                    Surface(
                        color = palette.surfaceAlt,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ev.title, color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "${ev.timeLabel} · ${ev.location}",
                                    color = palette.muted,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                color = platformStyle.secondary,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.clickable { onRouteAgendaItem(ev) },
                            ) {
                                Text(
                                    text = "Go",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        Text(
            text = "Tap \"Go\" to plot a driving route into the live map.",
            color = palette.muted,
            fontSize = 12.sp,
        )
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
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun MetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    val palette = LocalAutomotivePalette.current
    Surface(
        color = palette.surfaceAlt,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, color = palette.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, color = palette.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

fun formatDuration(sec: Int): String {
    val s = sec.coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}
