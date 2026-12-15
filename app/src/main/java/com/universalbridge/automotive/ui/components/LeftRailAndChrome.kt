package com.universalbridge.automotive.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universalbridge.automotive.core.bridge.BridgeRuntimeState
import com.universalbridge.automotive.core.fixtures.SampleDevices
import com.universalbridge.automotive.core.model.ConnectedDeviceDescriptor
import com.universalbridge.automotive.core.model.DisplayTheme
import com.universalbridge.automotive.core.model.PanelId
import com.universalbridge.automotive.core.model.PlatformType
import com.universalbridge.automotive.core.model.UnifiedSessionState
import com.universalbridge.automotive.core.model.WidgetId
import com.universalbridge.automotive.ui.theme.LocalAutomotivePalette
import com.universalbridge.automotive.ui.theme.PlatformStyle
import com.universalbridge.automotive.ui.theme.widgetBadgeColor
import com.universalbridge.automotive.ui.theme.widgetIcon
import com.universalbridge.automotive.viewmodel.HeadUnitUiState
import com.universalbridge.automotive.viewmodel.WorkspaceMode
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
fun LeftSideRail(
    bridgeState: BridgeRuntimeState,
    sessionState: UnifiedSessionState,
    uiState: HeadUnitUiState,
    platformStyle: PlatformStyle,
    onToggleApps: () -> Unit,
    onFocusNav: () -> Unit,
    onFocusMedia: () -> Unit,
    onOpenVoice: () -> Unit,
    onToggleDevDrawer: () -> Unit,
    onToggleSettings: () -> Unit,
) {
    val palette = LocalAutomotivePalette.current
    val isIos = platformStyle.platform == PlatformType.IOS
    val isLocked = sessionState.isMotionLocked

    var clockText by remember { mutableStateOf(formatNowClock()) }
    LaunchedEffect(Unit) {
        while (true) {
            clockText = formatNowClock()
            delay(15_000L)
        }
    }

    Row(modifier = Modifier.fillMaxHeight()) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxHeight()
                .background(palette.dock),
        ) {
            // Compact sizing on landscape phones (< 430dp height) so ALL 6 buttons fit cleanly without clipping
            val compact = maxHeight < 430.dp
            val railWidth = if (compact) 64.dp else 76.dp
            val primaryBtnSize = if (compact) 34 else 44
            val quickBtnSize = if (compact) 32 else 40
            val iconSize = if (compact) 17 else 20
            val gap = if (compact) 5.dp else 10.dp

            Column(
                modifier = Modifier
                    .width(railWidth)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = if (compact) 6.dp else 12.dp, horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // Top Live Status Cluster (Real Clock, Network, Battery)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(if (compact) 1.dp else 3.dp),
                ) {
                    Text(
                        text = clockText,
                        color = palette.text,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Icon(
                            Icons.Rounded.SignalCellularAlt,
                            contentDescription = null,
                            tint = if (uiState.deviceTelemetry.signalBars > 0) palette.muted else Color(0xFFF59E0B),
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = uiState.deviceTelemetry.networkLabel,
                            color = palette.muted,
                            fontSize = 11.sp,
                            maxLines = 1,
                        )
                    }
                    Text(
                        text = "${uiState.deviceTelemetry.batteryPercent}%",
                        color = palette.muted,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                }

                // Center App Access & Quick Focus Shortcuts
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(gap),
                    modifier = Modifier.padding(vertical = if (compact) 4.dp else 8.dp),
                ) {
                    RailButton(
                        icon = Icons.Rounded.Apps,
                        contentDescription = "Apps Drawer",
                        bg = when {
                            isLocked -> palette.surfaceAlt.copy(alpha = 0.45f)
                            uiState.mode == WorkspaceMode.APPS -> platformStyle.accent
                            else -> palette.surfaceAlt
                        },
                        tint = if (!isLocked && uiState.mode == WorkspaceMode.APPS) Color.White else palette.text,
                        cornerDp = platformStyle.iconCornerDp,
                        sizeDp = primaryBtnSize,
                        iconSizeDp = iconSize,
                        onClick = onToggleApps,
                    )
                    RailButton(
                        icon = Icons.Rounded.Navigation,
                        contentDescription = "Focus Maps",
                        bg = if (isIos) Color(0xFF30D158) else Color(0xFF1E8E3E),
                        tint = Color.White,
                        cornerDp = platformStyle.iconCornerDp,
                        sizeDp = quickBtnSize,
                        iconSizeDp = iconSize,
                        onClick = onFocusNav,
                    )
                    RailButton(
                        icon = Icons.Rounded.MusicNote,
                        contentDescription = "Focus Media",
                        bg = if (isIos) Color(0xFFFF375F) else Color(0xFFD93025),
                        tint = Color.White,
                        cornerDp = platformStyle.iconCornerDp,
                        sizeDp = quickBtnSize,
                        iconSizeDp = iconSize,
                        onClick = onFocusMedia,
                    )
                    RailButton(
                        icon = Icons.Rounded.Mic,
                        contentDescription = "Voice Assistant",
                        bg = if (isIos) Color(0xFF0A84FF) else Color(0xFF1A73E8),
                        tint = Color.White,
                        cornerDp = platformStyle.iconCornerDp,
                        sizeDp = quickBtnSize,
                        iconSizeDp = iconSize,
                        onClick = onOpenVoice,
                    )
                }

                // Bottom Bridge Dev Inspector & Settings (always visible!)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(gap),
                ) {
                    RailButton(
                        icon = Icons.Rounded.DeveloperBoard,
                        contentDescription = "Bridge Dev Drawer",
                        bg = if (uiState.devDrawerVisible) platformStyle.accent else palette.surfaceAlt,
                        tint = if (uiState.devDrawerVisible) Color.White else palette.text,
                        cornerDp = platformStyle.iconCornerDp,
                        sizeDp = quickBtnSize,
                        iconSizeDp = iconSize,
                        onClick = onToggleDevDrawer,
                    )
                    RailButton(
                        icon = Icons.Rounded.Settings,
                        contentDescription = "Settings",
                        bg = if (uiState.mode == WorkspaceMode.SETTINGS) platformStyle.secondary else palette.surfaceAlt,
                        tint = if (uiState.mode == WorkspaceMode.SETTINGS) Color.White else palette.text,
                        cornerDp = platformStyle.iconCornerDp,
                        sizeDp = primaryBtnSize,
                        iconSizeDp = iconSize,
                        onClick = onToggleSettings,
                    )
                }
            }
        }
        VerticalDivider(color = palette.border)
    }
}

@Composable
private fun RailButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    bg: Color,
    tint: Color,
    cornerDp: Int,
    sizeDp: Int,
    iconSizeDp: Int,
    onClick: () -> Unit,
) {
    Surface(
        color = bg,
        shape = RoundedCornerShape(cornerDp.dp),
        modifier = Modifier
            .size(sizeDp.dp)
            .clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(iconSizeDp.dp))
        }
    }
}

@Composable
fun BottomVehicleBar(
    state: UnifiedSessionState,
    activeModuleId: String?,
    onAdjustDriverTemp: (Int) -> Unit,
    onAdjustPassengerTemp: (Int) -> Unit,
    onToggleMotion: () -> Unit,
    onCycleFan: () -> Unit,
    onToggleTheme: () -> Unit,
    onOpenDevDrawer: () -> Unit,
) {
    val palette = LocalAutomotivePalette.current
    val v = state.vehicle
    val isMoving = state.isMotionLocked

    Column {
        HorizontalDivider(color = palette.border)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.dock)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Driver Temp (pinned left)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("Driver", color = palette.muted, fontSize = 12.sp)
                BarStepButton("−") { onAdjustDriverTemp(-1) }
                Text(
                    text = "${v.driverTempF}°F",
                    color = palette.text,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                )
                BarStepButton("+") { onAdjustDriverTemp(1) }
            }

            // Center Controls in horizontalScroll so chips NEVER collide with Pass on phone screens
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    color = palette.surfaceAlt,
                    shape = RoundedCornerShape(9.dp),
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier.clickable(onClick = onToggleMotion),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (isMoving) Color(0xFFF59E0B) else Color(0xFF34D399)),
                        )
                        Text(
                            text = if (isMoving) "D · ${state.navigation.speedMph} mph" else "P · Parked",
                            color = palette.text,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }

                BarChip("Fan ${v.fanLevel}", onClick = onCycleFan)

                Surface(
                    color = palette.surfaceAlt,
                    shape = RoundedCornerShape(9.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Rounded.Bolt, contentDescription = null, tint = Color(0xFF34D399), modifier = Modifier.size(13.dp))
                        Text("${v.rangeMiles} mi · ${v.chargePercent}%", color = palette.text, fontSize = 12.sp, maxLines = 1)
                    }
                }

                BarChip(
                    label = if (v.displayTheme == DisplayTheme.NIGHT) "Night" else "Day",
                    onClick = onToggleTheme,
                )

                BarChip(
                    label = activeModuleId ?: "Standby",
                    monospace = true,
                    onClick = onOpenDevDrawer,
                )
            }

            // Passenger Temp (pinned right, cleanly separated)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("Pass", color = palette.muted, fontSize = 12.sp)
                BarStepButton("−") { onAdjustPassengerTemp(-1) }
                Text(
                    text = "${v.passengerTempF}°F",
                    color = palette.text,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                )
                BarStepButton("+") { onAdjustPassengerTemp(1) }
            }
        }
    }
}

@Composable
private fun BarStepButton(label: String, onClick: () -> Unit) {
    val palette = LocalAutomotivePalette.current
    Surface(
        color = palette.surfaceAlt,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
            .size(30.dp)
            .clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun BarChip(label: String, monospace: Boolean = false, onClick: () -> Unit) {
    val palette = LocalAutomotivePalette.current
    Surface(
        color = palette.surfaceAlt,
        shape = RoundedCornerShape(9.dp),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            color = palette.text,
            fontSize = 12.sp,
            maxLines = 1,
            fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
        )
    }
}

@Composable
fun AppsDrawerScreen(
    state: UnifiedSessionState,
    platformStyle: PlatformStyle,
    onAddWidget: (PanelId, WidgetId) -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalAutomotivePalette.current
    val isIos = platformStyle.platform == PlatformType.IOS

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = when (platformStyle.platform) {
                        PlatformType.IOS -> "CarPlay App & Widget Access"
                        PlatformType.ANDROID -> "Android Auto App & Widget Access"
                        PlatformType.UNKNOWN -> "Universal Vehicle Apps"
                    },
                    color = palette.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Assign any widget to the Left or Right panel (unique across panels).",
                    color = palette.muted,
                    fontSize = 12.sp,
                )
            }
            BarChip("Back to Dual Panels", onClick = onClose)
        }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 210.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
        ) {
            items(WidgetId.entries) { wid ->
                val inLeft = wid in state.leftStack.widgets
                val inRight = wid in state.rightStack.widgets
                val soleLeft = inLeft && state.leftStack.widgets.size <= 1
                val soleRight = inRight && state.rightStack.widgets.size <= 1

                Surface(
                    color = palette.surface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, palette.border),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(platformStyle.iconCornerDp.dp))
                                    .background(widgetBadgeColor(wid, isIos)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(widgetIcon(wid), contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(wid.title, color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text(wid.description, color = palette.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                color = palette.surfaceAlt.copy(alpha = if (soleRight) 0.4f else 1f),
                                shape = RoundedCornerShape(9.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable(enabled = !soleRight) { onAddWidget(PanelId.LEFT, wid) },
                            ) {
                                Text(
                                    text = if (inLeft) "Focus Left" else if (inRight) "Move Left" else "+ Left",
                                    color = palette.text,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(vertical = 7.dp, horizontal = 8.dp),
                                )
                            }
                            Surface(
                                color = palette.surfaceAlt.copy(alpha = if (soleLeft) 0.4f else 1f),
                                shape = RoundedCornerShape(9.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable(enabled = !soleLeft) { onAddWidget(PanelId.RIGHT, wid) },
                            ) {
                                Text(
                                    text = if (inRight) "Focus Right" else if (inLeft) "Move Right" else "+ Right",
                                    color = palette.text,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(vertical = 7.dp, horizontal = 8.dp),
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
fun SettingsScreen(
    state: UnifiedSessionState,
    bridgeState: BridgeRuntimeState,
    uiState: HeadUnitUiState,
    platformStyle: PlatformStyle,
    onToggleTheme: () -> Unit,
    onToggleWrap: () -> Unit,
    onToggleSwipeHints: () -> Unit,
    onToggleAutoGpsLockout: () -> Unit,
    onToggleMotion: () -> Unit,
    onResetStacks: () -> Unit,
    onQuickConnect: (ConnectedDeviceDescriptor) -> Unit,
    onRequestLocationPermission: () -> Unit,
    onRequestCalendarPermission: () -> Unit,
    onRequestBluetoothPermission: () -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalAutomotivePalette.current
    val isLocked = state.isMotionLocked

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("Universal Bridge Settings", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text("Live data permissions, display theme, swipe behavior & NHTSA motion safety.", color = palette.muted, fontSize = 12.sp)
            }
            BarChip("Back to Dual Panels", onClick = onClose)
        }

        // Live Data Permissions Card
        Surface(
            color = palette.surface,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("LIVE REAL-DATA PERMISSIONS", color = palette.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingRow(
                            label = "GPS Location & Weather",
                            value = if (uiState.hasLocationPermission) "Live ON" else "Grant GPS",
                            active = uiState.hasLocationPermission,
                            accent = Color(0xFF1E8E3E),
                            onClick = onRequestLocationPermission,
                        )
                        SettingRow(
                            label = "Device Calendar Agenda",
                            value = if (uiState.hasCalendarPermission) "Live ON" else "Grant Calendar",
                            active = uiState.hasCalendarPermission,
                            accent = Color(0xFF1E8E3E),
                            onClick = onRequestCalendarPermission,
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingRow(
                            label = "Now Playing & Messages",
                            value = if (uiState.hasNotificationAccess) "Live ON" else "Enable Access",
                            active = uiState.hasNotificationAccess,
                            accent = Color(0xFF1E8E3E),
                            onClick = onOpenNotificationAccess,
                        )
                        SettingRow(
                            label = "Bluetooth Discovery",
                            value = if (uiState.hasBluetoothPermission) "Live ON" else "Grant BT",
                            active = uiState.hasBluetoothPermission,
                            accent = Color(0xFF1E8E3E),
                            onClick = onRequestBluetoothPermission,
                        )
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(
                color = palette.surface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier.weight(1f),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("DISPLAY & SWIPE CONTROLS", color = palette.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    SettingRow(
                        label = "Head-Unit Theme",
                        value = if (state.vehicle.displayTheme == DisplayTheme.NIGHT) "Night Mode" else "Day Mode",
                        active = false,
                        accent = platformStyle.accent,
                        onClick = onToggleTheme,
                    )
                    SettingRow(
                        label = "Loop Stack on Edge",
                        value = if (uiState.wrapStackNavigation) "Wrap ON" else "Stop at Edge",
                        active = uiState.wrapStackNavigation,
                        accent = platformStyle.secondary,
                        onClick = onToggleWrap,
                    )
                    SettingRow(
                        label = "Show Swipe Hints",
                        value = if (uiState.showSwipeHints) "Visible" else "Hidden",
                        active = uiState.showSwipeHints,
                        accent = platformStyle.secondary,
                        onClick = onToggleSwipeHints,
                    )
                    SettingRow(
                        label = "Auto GPS Lockout",
                        value = if (uiState.autoGpsSpeedLockout) "GPS Auto" else "Manual P/D",
                        active = uiState.autoGpsSpeedLockout,
                        accent = platformStyle.accent,
                        onClick = onToggleAutoGpsLockout,
                    )
                }
            }

            Surface(
                color = palette.surface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier.weight(1f),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("BRIDGE, SAFETY & STACKS", color = palette.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "Active Module: ${bridgeState.activeModuleId ?: "Standby"}",
                        color = palette.text,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                    Text(
                        text = "Left (${state.leftStack.widgets.size}): ${state.leftStack.widgets.joinToString(" · ") { it.shortTitle }}",
                        color = palette.muted,
                        fontSize = 12.sp,
                    )
                    Text(
                        text = "Right (${state.rightStack.widgets.size}): ${state.rightStack.widgets.joinToString(" · ") { it.shortTitle }}",
                        color = palette.muted,
                        fontSize = 12.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        BarChip(if (isLocked) "Shift to Park" else "Shift to Drive", onClick = onToggleMotion)
                        BarChip("Android", onClick = { onQuickConnect(SampleDevices.pixel9Pro) })
                        BarChip("iOS", onClick = { onQuickConnect(SampleDevices.iphone16Pro) })
                    }
                    Surface(
                        color = Color(0xFFD97706).copy(alpha = if (isLocked) 0.4f else 1f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.clickable(enabled = !isLocked, onClick = onResetStacks),
                    ) {
                        Text(
                            text = if (isLocked) "Reset Stacks (Parked Only)" else "Reset Default Stacks",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingRow(
    label: String,
    value: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    val palette = LocalAutomotivePalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = palette.text, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Surface(
            color = if (active) accent else palette.surfaceAlt,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.clickable(onClick = onClick),
        ) {
            Text(
                text = value,
                color = if (active) Color.White else palette.text,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
    }
}

@Composable
fun VoiceAssistantOverlay(
    assistantName: String,
    statusMessage: String,
    platform: PlatformType?,
    onExecuteCommand: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAutomotivePalette.current
    val orbBrush = when (platform) {
        PlatformType.IOS -> Brush.linearGradient(listOf(Color(0xFF0A84FF), Color(0xFF30D158)))
        PlatformType.ANDROID -> Brush.linearGradient(listOf(Color(0xFF4285F4), Color(0xFF34A853)))
        else -> Brush.linearGradient(listOf(Color(0xFFF59E0B), Color(0xFFD97706)))
    }

    Surface(
        color = palette.surface.copy(alpha = 0.96f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, palette.border),
        shadowElevation = 12.dp,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(orbBrush),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Mic, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    Column {
                        Text(assistantName.uppercase(), color = palette.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text(statusMessage, color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                BarChip("Close", onClick = onClose)
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(
                    "Navigate to EV Fast Charge",
                    "Play next track",
                    "Set cabin to 68 degrees",
                    "Call Maya Chen",
                ).forEach { cmd ->
                    Surface(
                        color = palette.surfaceAlt,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.clickable { onExecuteCommand(cmd) },
                    ) {
                        Text(
                            text = "\"$cmd\"",
                            color = palette.text,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun formatNowClock(): String =
    LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm"))
