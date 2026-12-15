package com.universalbridge.automotive.ui.widgets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Merge
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universalbridge.automotive.core.model.DriveMode
import com.universalbridge.automotive.core.model.PlatformType
import com.universalbridge.automotive.core.model.TurnDirection
import com.universalbridge.automotive.core.model.UnifiedSessionState
import com.universalbridge.automotive.core.model.WidgetId
import com.universalbridge.automotive.ui.theme.LocalAutomotivePalette
import com.universalbridge.automotive.ui.theme.PlatformStyle
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.pow

@Composable
fun WidgetBodyContent(
    widgetId: WidgetId,
    state: UnifiedSessionState,
    platformStyle: PlatformStyle,
    onSelectRoute: (String, Boolean) -> Unit,
    onTogglePlay: () -> Unit,
    onPrevTrack: () -> Unit,
    onNextTrack: () -> Unit,
    onSelectTrack: (Int) -> Unit,
    onCallContact: (String) -> Unit,
    onEndCall: () -> Unit,
    onSendQuickReply: (String) -> Unit,
    onSetDriveMode: (DriveMode) -> Unit,
    onAdjustDriverTemp: (Int) -> Unit,
    onAdjustPassengerTemp: (Int) -> Unit,
    onSetFanLevel: (Int) -> Unit,
    onCycleSeatHeat: () -> Unit,
    onToggleDefrost: () -> Unit,
) {
    when (widgetId) {
        WidgetId.NAV_MAP -> NavMapWidget(state, platformStyle) { id -> onSelectRoute(id, false) }
        WidgetId.MEDIA_PLAYER -> MediaPlayerWidget(
            state = state,
            platformStyle = platformStyle,
            onTogglePlay = onTogglePlay,
            onPrevTrack = onPrevTrack,
            onNextTrack = onNextTrack,
            onSelectTrack = onSelectTrack,
        )

        WidgetId.COMMS_HUB -> CommsHubWidget(
            state = state,
            platformStyle = platformStyle,
            onCallContact = onCallContact,
            onEndCall = onEndCall,
            onSendQuickReply = onSendQuickReply,
        )

        WidgetId.EV_TELEMETRY -> EvTelemetryWidget(
            state = state,
            platformStyle = platformStyle,
            onSetDriveMode = onSetDriveMode,
            onRouteCharger = { onSelectRoute("supercharger", true) },
        )

        WidgetId.CLIMATE_WIDGET -> ClimateWidget(
            state = state,
            platformStyle = platformStyle,
            onAdjustDriverTemp = onAdjustDriverTemp,
            onAdjustPassengerTemp = onAdjustPassengerTemp,
            onSetFanLevel = onSetFanLevel,
            onCycleSeatHeat = onCycleSeatHeat,
            onToggleDefrost = onToggleDefrost,
        )

        WidgetId.WEATHER_ROAD -> WeatherRoadWidget()
        WidgetId.CALENDAR_AGENDA -> CalendarAgendaWidget(platformStyle) { id ->
            onSelectRoute(id, true)
        }
    }
}

@Composable
private fun NavMapWidget(
    state: UnifiedSessionState,
    platformStyle: PlatformStyle,
    onSelectRoute: (String) -> Unit,
) {
    val palette = LocalAutomotivePalette.current
    val route = state.activeRoute()
    val isIos = platformStyle.platform == PlatformType.IOS
    val isMoving = state.navigation.speedMph > 0
    var progress by rememberSaveable { mutableFloatStateOf(0.24f) }

    // Demand-driven animation: ONLY runs frames while driving (speedMph > 0) and widget is composed
    LaunchedEffect(isMoving, route.id) {
        if (!isMoving) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val deltaSec = ((frameNanos - lastNanos) / 1_000_000_000f).coerceAtMost(0.1f)
                    progress += deltaSec * 0.032f
                    if (progress > 0.88f) progress = 0.14f
                }
                lastNanos = frameNanos
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, palette.border, RoundedCornerShape(16.dp)),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Map ground fill
            drawRect(
                color = when {
                    palette.isNight && isIos -> Color(0xFF131B27)
                    palette.isNight -> Color(0xFF171E26)
                    isIos -> Color(0xFFE4ECF4)
                    else -> Color(0xFFE8EFE7)
                },
            )

            // Coastal water strip
            val waterPath = Path().apply {
                moveTo(0f, 0f)
                lineTo(w * 0.23f, 0f)
                quadraticTo(w * 0.14f, h * 0.48f, w * 0.25f, h)
                lineTo(0f, h)
                close()
            }
            drawPath(
                path = waterPath,
                color = when {
                    palette.isNight && isIos -> Color(0xFF0C233A)
                    palette.isNight -> Color(0xFF10263A)
                    isIos -> Color(0xFFBFDCF5)
                    else -> Color(0xFFC3E0F7)
                },
            )

            // Park terrain
            drawOval(
                color = if (palette.isNight) Color(0x3D225E3E) else Color(0x6B86D69E),
                topLeft = Offset(w * 0.56f, h * 0.08f),
                size = Size(w * 0.44f, h * 0.40f),
            )

            // Secondary grid streets
            val roadColor = if (palette.isNight) Color(0x18FFFFFF) else Color(0x1F0F172A)
            listOf(
                Offset(w * 0.24f, h * 0.22f) to Offset(w * 0.94f, h * 0.26f),
                Offset(w * 0.22f, h * 0.54f) to Offset(w * 0.95f, h * 0.48f),
                Offset(w * 0.30f, h * 0.82f) to Offset(w * 0.90f, h * 0.76f),
                Offset(w * 0.68f, h * 0.06f) to Offset(w * 0.61f, h * 0.95f),
            ).forEach { (start, end) ->
                drawLine(roadColor, start, end, strokeWidth = 6f, cap = StrokeCap.Round)
            }

            // Active Bezier navigation route
            val cp1 = Offset(
                x = when (route.id) {
                    "ferry-building" -> w * 0.33f
                    "supercharger" -> w * 0.62f
                    else -> w * 0.44f
                },
                y = h * 0.62f,
            )
            val cp2 = Offset(
                x = when (route.id) {
                    "ferry-building" -> w * 0.70f
                    "supercharger" -> w * 0.42f
                    else -> w * 0.58f
                },
                y = h * 0.32f,
            )
            val startPt = Offset(w * 0.44f, h * 0.94f)
            val endPt = Offset(
                x = when (route.id) {
                    "ferry-building" -> w * 0.78f
                    "supercharger" -> w * 0.72f
                    else -> w * 0.56f
                },
                y = h * 0.18f,
            )

            val routePath = Path().apply {
                moveTo(startPt.x, startPt.y)
                cubicTo(cp1.x, cp1.y, cp2.x, cp2.y, endPt.x, endPt.y)
            }
            drawPath(
                path = routePath,
                color = if (palette.isNight) Color(0xD90F172A) else Color(0xE6FFFFFF),
                style = Stroke(width = 22f, cap = StrokeCap.Round),
            )
            drawPath(
                path = routePath,
                color = if (isIos) Color(0xFF0A84FF) else Color(0xFF4285F4),
                style = Stroke(width = 14f, cap = StrokeCap.Round),
            )

            // Destination pin
            drawCircle(
                color = if (isIos) Color(0xFFFF453A) else Color(0xFFEA4335),
                radius = 12f,
                center = endPt,
            )
            drawCircle(
                color = Color.White,
                radius = 12f,
                center = endPt,
                style = Stroke(width = 4f),
            )

            // Vehicle chevron marker along Bezier curve
            val t = progress
            val inv = 1f - t
            val vx = inv.pow(3) * startPt.x + 3 * inv.pow(2) * t * cp1.x +
                3 * inv * t.pow(2) * cp2.x + t.pow(3) * endPt.x
            val vy = inv.pow(3) * startPt.y + 3 * inv.pow(2) * t * cp1.y +
                3 * inv * t.pow(2) * cp2.y + t.pow(3) * endPt.y
            val tx = 3 * inv.pow(2) * (cp1.x - startPt.x) +
                6 * inv * t * (cp2.x - cp1.x) + 3 * t.pow(2) * (endPt.x - cp2.x)
            val ty = 3 * inv.pow(2) * (cp1.y - startPt.y) +
                6 * inv * t * (cp2.y - cp1.y) + 3 * t.pow(2) * (endPt.y - cp2.y)
            val angleDeg = (atan2(ty.toDouble(), tx.toDouble()) * 180.0 / PI).toFloat() + 90f

            val center = Offset(vx, vy)
            drawCircle(
                color = if (isIos) Color(0x3D0A84FF) else Color(0x3D4285F4),
                radius = 30f,
                center = center,
            )
            drawCircle(color = Color.White, radius = 17f, center = center)
            rotate(degrees = angleDeg, pivot = center) {
                val chevron = Path().apply {
                    moveTo(center.x, center.y - 11f)
                    lineTo(center.x + 8.5f, center.y + 8.5f)
                    lineTo(center.x, center.y + 4f)
                    lineTo(center.x - 8.5f, center.y + 8.5f)
                    close()
                }
                drawPath(
                    path = chevron,
                    color = if (isIos) Color(0xFF0A84FF) else Color(0xFF1A73E8),
                )
            }
        }

        // Top Turn-by-Turn Banner + Speed Pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
                .align(Alignment.TopStart),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            val bannerBg = when {
                isIos -> palette.surface.copy(alpha = 0.90f)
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
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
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
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isIos) platformStyle.accent else Color.White.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(turnIcon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    Column {
                        Text(
                            text = route.distanceToTurn,
                            color = bannerFg,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = route.nextTurn,
                            color = if (isIos) palette.muted else Color.White.copy(alpha = 0.92f),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Spacer(Modifier.width(8.dp))

            Surface(
                color = palette.surface.copy(alpha = 0.92f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, palette.border),
            ) {
                Text(
                    text = if (state.navigation.speedMph == 0) "0 mph · P" else "${state.navigation.speedMph} mph",
                    color = palette.text,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }

        // Bottom Destination & Route Chips Card
        Surface(
            color = palette.surface.copy(alpha = 0.92f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
                .align(Alignment.BottomCenter),
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = route.destination,
                            color = palette.text,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${route.etaMinutes} min · ${route.remainingDistance} · ETA ${route.arrivalTime}",
                            color = palette.muted,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Surface(
                        color = platformStyle.accent.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text(
                            text = platformStyle.mapsLabel,
                            color = platformStyle.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.navigation.routes.forEach { candidate ->
                        val active = candidate.id == route.id
                        Surface(
                            color = if (active) platformStyle.accent else palette.surfaceAlt,
                            shape = RoundedCornerShape(10.dp),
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
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            )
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
    platformStyle: PlatformStyle,
    onTogglePlay: () -> Unit,
    onPrevTrack: () -> Unit,
    onNextTrack: () -> Unit,
    onSelectTrack: (Int) -> Unit,
) {
    val palette = LocalAutomotivePalette.current
    val track = state.media.currentTrack
    val progress = (state.media.elapsedSec.toFloat() / track.durationSec.coerceAtLeast(1)).coerceIn(0f, 1f)

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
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
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = platformStyle.mediaLabel,
                    color = platformStyle.mediaAccent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = track.title,
                    color = palette.text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${track.artist} · ${track.album}",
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
                    text = formatDuration(state.media.elapsedSec),
                    color = palette.muted,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                )
                Text(
                    text = formatDuration(track.durationSec),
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
                    imageVector = if (state.media.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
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

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            state.media.tracks.forEachIndexed { idx, candidate ->
                val selected = idx == state.media.currentTrackIndex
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

@Composable
private fun CommsHubWidget(
    state: UnifiedSessionState,
    platformStyle: PlatformStyle,
    onCallContact: (String) -> Unit,
    onEndCall: () -> Unit,
    onSendQuickReply: (String) -> Unit,
) {
    val palette = LocalAutomotivePalette.current
    val activeCall = state.communications.activeCallContact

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
                            text = formatDuration(state.communications.callDurationSec),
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
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.communications.messages.forEachIndexed { idx, msg ->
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
                                Text(msg.sender, color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text(msg.timestamp, color = palette.muted, fontSize = 12.sp)
                            }
                            Text(
                                text = if (idx == 0 && state.communications.lastMessageReply != null) {
                                    state.communications.lastMessageReply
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

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                color = palette.surfaceAlt,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1.2f)
                    .clickable { onSendQuickReply("Sent quick reply: \"On my way — ETA 10 min!\"") },
            ) {
                Text(
                    text = "Reply \"On my way\"",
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
                    .weight(1f)
                    .clickable { onCallContact("Maya Chen") },
            ) {
                Text(
                    text = "Call Maya",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                )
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
                Text("ESTIMATED EV RANGE", color = palette.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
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
private fun WeatherRoadWidget() {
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
            Column {
                Text("Marin / San Francisco Bay", color = palette.muted, fontSize = 12.sp)
                Text("64°F", color = palette.text, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Text("Coastal Fog Clearing · Dry Roads", color = palette.muted, fontSize = 12.sp)
            }
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0x2838BDF8)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Cloud, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(28.dp))
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricTile("Wind", "11 mph NW", Modifier.weight(1f))
            MetricTile("Visibility", "10 mi", Modifier.weight(1f))
            MetricTile("Surface", "Dry · 62°F", Modifier.weight(1f))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricTile("9 AM", "65°F", Modifier.weight(1f))
            MetricTile("11 AM", "69°F", Modifier.weight(1f))
            MetricTile("1 PM", "72°F", Modifier.weight(1f))
        }
    }
}

@Composable
private fun CalendarAgendaWidget(
    platformStyle: PlatformStyle,
    onRouteStop: (String) -> Unit,
) {
    val palette = LocalAutomotivePalette.current
    val stops = listOf(
        Triple("9:00 AM · Ferry Building", "Design Review", "ferry-building"),
        Triple("11:30 AM · Harbor EV Hub", "Fast Charge Stop", "supercharger"),
        Triple("1:15 PM · Marin Headlands", "Coffee w/ Maya", "golden-gate"),
    )

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            stops.forEach { (meta, title, routeId) ->
                Surface(
                    color = palette.surfaceAlt,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(title, color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(meta, color = palette.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Surface(
                            color = platformStyle.secondary,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.clickable { onRouteStop(routeId) },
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
        Text(
            text = "Tap \"Go\" to push any stop into Navigation.",
            color = palette.muted,
            fontSize = 12.sp,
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
