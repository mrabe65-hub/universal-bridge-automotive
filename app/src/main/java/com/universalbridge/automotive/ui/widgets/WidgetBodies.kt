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

// NavMapWidget moved to NavMapWidget.kt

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

// GasVehicleWidget and ClimateWidget moved to VehicleAndClimateWidgets.kt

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
internal fun LiveStatusPill(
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
internal fun MetricTile(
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
