package com.universalbridge.automotive.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.universalbridge.automotive.core.fixtures.SampleDevices
import com.universalbridge.automotive.core.model.PanelId
import com.universalbridge.automotive.core.model.PlatformType
import com.universalbridge.automotive.core.model.WidgetId
import com.universalbridge.automotive.ui.components.AppsDrawerScreen
import com.universalbridge.automotive.ui.components.BottomVehicleBar
import com.universalbridge.automotive.ui.components.BridgeDevDrawer
import com.universalbridge.automotive.ui.components.DualStackPanel
import com.universalbridge.automotive.ui.components.LeftSideRail
import com.universalbridge.automotive.ui.components.RoutePlannerOverlay
import com.universalbridge.automotive.ui.components.SettingsScreen
import com.universalbridge.automotive.ui.components.TurnListOverlay
import com.universalbridge.automotive.ui.components.VoiceAssistantOverlay
import com.universalbridge.automotive.ui.theme.LocalAutomotivePalette
import com.universalbridge.automotive.ui.theme.UniversalBridgeTheme
import com.universalbridge.automotive.ui.theme.platformStyleFor
import com.universalbridge.automotive.ui.widgets.WidgetActionCallbacks
import com.universalbridge.automotive.viewmodel.HeadUnitViewModel
import com.universalbridge.automotive.viewmodel.WorkspaceMode

@Composable
fun HeadUnitApp(viewModel: HeadUnitViewModel = viewModel()) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val sessionState by viewModel.sessionState.collectAsStateWithLifecycle()
    val bridgeState by viewModel.bridgeState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val liveAlbumArt by viewModel.liveAlbumArt.collectAsStateWithLifecycle()

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissionsAndLiveFeeds()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.refreshPermissionsAndLiveFeeds()
    }

    val requestLocation = {
        permissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            ),
        )
    }

    val requestCalendar = {
        permissionLauncher.launch(arrayOf(Manifest.permission.READ_CALENDAR))
    }

    val requestBluetooth = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permissionLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT))
        } else {
            viewModel.refreshPermissionsAndLiveFeeds()
        }
    }

    val openNotificationAccess = {
        runCatching {
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
        Unit
    }

    val openDialer = {
        runCatching {
            val intent = Intent(Intent.ACTION_DIAL).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
        Unit
    }

    val openExternalNavigation: (String) -> Unit = { destination ->
        runCatching {
            val uri = Uri.parse("geo:0,0?q=${Uri.encode(destination)}")
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    val widgetCallbacks = remember(viewModel) {
        WidgetActionCallbacks(
            onSelectRoute = { id, focus -> viewModel.selectRoute(id, focus) },
            onRouteAgendaItem = { item -> viewModel.routeToAgendaItem(item) },
            onOpenRoutePlanner = { viewModel.openRoutePlanner() },
            onToggleTurnList = { viewModel.toggleTurnList() },
            onToggleVoiceGuidance = { viewModel.toggleVoiceGuidance() },
            onClearLiveRoute = { viewModel.clearTurnByTurnNavigation() },
            onOpenExternalNavigation = openExternalNavigation,
            onTogglePlay = { viewModel.togglePlayback() },
            onPrevTrack = { viewModel.previousTrack() },
            onNextTrack = { viewModel.nextTrack() },
            onSelectTrack = { idx -> viewModel.selectTrack(idx) },
            onCallContact = { contact -> viewModel.startOrToggleCall(contact) },
            onOpenDialer = openDialer,
            onEndCall = { viewModel.endCall() },
            onSendQuickReply = { reply, key -> viewModel.sendQuickReply(reply, key) },
            onSetDriveMode = { mode -> viewModel.setDriveMode(mode) },
            onAdjustDriverTemp = { d -> viewModel.adjustDriverTemp(d) },
            onAdjustPassengerTemp = { d -> viewModel.adjustPassengerTemp(d) },
            onSetFanLevel = { lvl -> viewModel.setFanLevel(lvl) },
            onCycleSeatHeat = { viewModel.cycleSeatHeat() },
            onToggleDefrost = { viewModel.toggleDefrost() },
            onRefreshWeather = { viewModel.refreshLiveWeatherNow() },
            onRefreshCalendar = { viewModel.refreshLiveCalendar() },
            onRequestLocationPermission = requestLocation,
            onRequestCalendarPermission = requestCalendar,
            onOpenNotificationAccess = openNotificationAccess,
        )
    }

    UniversalBridgeTheme(displayTheme = sessionState.vehicle.displayTheme) {
        val palette = LocalAutomotivePalette.current
        val platformStyle = platformStyleFor(
            platform = bridgeState.activeDetection?.platform,
            isNight = palette.isNight,
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.bg)
                .safeDrawingPadding(),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    LeftSideRail(
                        bridgeState = bridgeState,
                        sessionState = sessionState,
                        uiState = uiState,
                        platformStyle = platformStyle,
                        onToggleApps = { viewModel.setWorkspaceMode(WorkspaceMode.APPS) },
                        onFocusNav = { viewModel.focusWidget(WidgetId.NAV_MAP, PanelId.LEFT) },
                        onFocusMedia = { viewModel.focusWidget(WidgetId.MEDIA_PLAYER, PanelId.RIGHT) },
                        onOpenVoice = { viewModel.openVoiceOverlay() },
                        onToggleDevDrawer = { viewModel.toggleDevDrawer() },
                        onToggleSettings = { viewModel.setWorkspaceMode(WorkspaceMode.SETTINGS) },
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize(),
                    ) {
                        when {
                            bridgeState.activeModuleId == null -> StandbyWorkspace(
                                onConnectPixel = { viewModel.connectDevice(SampleDevices.pixel9Pro) },
                                onConnectIphone = { viewModel.connectDevice(SampleDevices.iphone16Pro) },
                            )

                            uiState.mode == WorkspaceMode.APPS && !sessionState.isMotionLocked -> AppsDrawerScreen(
                                state = sessionState,
                                platformStyle = platformStyle,
                                onAddWidget = { panel, widget -> viewModel.addWidgetToPanel(panel, widget) },
                                onClose = { viewModel.setWorkspaceMode(WorkspaceMode.SPLIT) },
                            )

                            uiState.mode == WorkspaceMode.SETTINGS -> SettingsScreen(
                                state = sessionState,
                                bridgeState = bridgeState,
                                uiState = uiState,
                                platformStyle = platformStyle,
                                onToggleTheme = { viewModel.toggleTheme() },
                                onToggleWrap = { viewModel.toggleWrapStackNavigation() },
                                onToggleSwipeHints = { viewModel.toggleShowSwipeHints() },
                                onToggleAutoGpsLockout = { viewModel.toggleAutoGpsSpeedLockout() },
                                onToggleMotion = { viewModel.toggleMotionState() },
                                onResetStacks = { viewModel.resetDefaultStacks() },
                                onQuickConnect = { viewModel.connectDevice(it) },
                                onRequestLocationPermission = requestLocation,
                                onRequestCalendarPermission = requestCalendar,
                                onRequestBluetoothPermission = requestBluetooth,
                                onOpenNotificationAccess = openNotificationAccess,
                                onClose = { viewModel.setWorkspaceMode(WorkspaceMode.SPLIT) },
                            )

                            else -> Column(modifier = Modifier.fillMaxSize()) {
                                val detection = bridgeState.activeDetection
                                if (detection?.platform == PlatformType.UNKNOWN) {
                                    BannerStrip(
                                        accent = Color(0xFFF59E0B),
                                        text = if (detection.conflictDetected) {
                                            "FallbackUniversalView: Conflicting signals rejected — onboard stacks active."
                                        } else {
                                            "FallbackUniversalView: Unverified BT/USB link — onboard stacks active."
                                        },
                                        actionLabel = "Inspect",
                                        onAction = { viewModel.toggleDevDrawer() },
                                    )
                                }

                                if (sessionState.isMotionLocked) {
                                    BannerStrip(
                                        accent = Color(0xFF38BDF8),
                                        text = "Driving (${sessionState.navigation.speedMph} mph): Stack editing locked per NHTSA guidelines.",
                                        actionLabel = "Shift to P",
                                        onAction = { viewModel.toggleMotionState() },
                                    )
                                }

                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    listOf(PanelId.LEFT, PanelId.RIGHT).forEach { panelId ->
                                        DualStackPanel(
                                            panelId = panelId,
                                            state = sessionState,
                                            uiState = uiState,
                                            liveAlbumArt = liveAlbumArt,
                                            platformStyle = platformStyle,
                                            isManaging = uiState.managingPanel == panelId,
                                            showSwipeHints = uiState.showSwipeHints,
                                            onSwipeUp = { viewModel.swipePanel(panelId, directionUp = true) },
                                            onSwipeDown = { viewModel.swipePanel(panelId, directionUp = false) },
                                            onJumpIndex = { idx -> viewModel.jumpPanelToIndex(panelId, idx) },
                                            onToggleManage = { viewModel.toggleManagePanel(panelId) },
                                            onAddWidget = { wid -> viewModel.addWidgetToPanel(panelId, wid) },
                                            onRemoveWidget = { wid -> viewModel.removeWidgetFromPanel(panelId, wid) },
                                            onReorderWidget = { wid, delta -> viewModel.reorderWidgetInPanel(panelId, wid, delta) },
                                            widgetCallbacks = widgetCallbacks,
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxSize(),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                BottomVehicleBar(
                    state = sessionState,
                    activeModuleId = bridgeState.activeModuleId,
                    onAdjustDriverTemp = { viewModel.adjustDriverTemp(it) },
                    onAdjustPassengerTemp = { viewModel.adjustPassengerTemp(it) },
                    onToggleMotion = { viewModel.toggleMotionState() },
                    onCycleFan = { viewModel.cycleFanLevel() },
                    onToggleTheme = { viewModel.toggleTheme() },
                    onOpenDevDrawer = { viewModel.toggleDevDrawer() },
                )
            }

            if (uiState.voiceOverlayVisible) {
                VoiceAssistantOverlay(
                    assistantName = bridgeState.lastSnapshot?.assistantName ?: "Vehicle Voice",
                    statusMessage = uiState.voiceStatusMessage,
                    platform = bridgeState.activeDetection?.platform,
                    onExecuteCommand = { viewModel.executeVoiceCommand(it) },
                    onClose = { viewModel.closeVoiceOverlay() },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 76.dp, end = 16.dp, bottom = 54.dp)
                        .fillMaxWidth(),
                )
            }

            if (uiState.routePlannerVisible) {
                RoutePlannerOverlay(
                    navState = sessionState.navigation,
                    uiState = uiState,
                    platformStyle = platformStyle,
                    onQueryChange = { viewModel.updateSearchQuery(it) },
                    onSearch = { viewModel.searchDestinations(it) },
                    onAddStop = { result, goNow -> viewModel.addDestinationStop(result, goNow) },
                    onRemoveStop = { viewModel.removeDestinationStop(it) },
                    onReorderStop = { id, delta -> viewModel.reorderDestinationStop(id, delta) },
                    onStartRoute = { viewModel.startPlannedRoute() },
                    onClearRoute = { viewModel.clearTurnByTurnNavigation() },
                    onClose = { viewModel.closeRoutePlanner() },
                )
            }

            val activeTbt = sessionState.navigation.activeTurnByTurn
            if (uiState.turnListVisible && activeTbt != null) {
                TurnListOverlay(
                    route = activeTbt,
                    platformStyle = platformStyle,
                    onClose = { viewModel.closeTurnList() },
                )
            }

            if (uiState.devDrawerVisible) {
                BridgeDevDrawer(
                    bridgeState = bridgeState,
                    discoveredHardware = uiState.discoveredHardware,
                    onConnectDevice = { viewModel.connectDevice(it) },
                    onConnectCustom = { name, vid, proto -> viewModel.connectCustomDevice(name, vid, proto) },
                    onDisconnect = { viewModel.disconnectDevice() },
                    onRefreshHardware = { viewModel.refreshHardwareDevices() },
                    onClearLogs = { viewModel.clearLogs() },
                    onClose = { viewModel.closeDevDrawer() },
                )
            }
        }
    }
}

@Composable
private fun BannerStrip(
    accent: Color,
    text: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    val palette = LocalAutomotivePalette.current
    Surface(
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.38f)),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 8.dp, top = 6.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text, color = palette.text, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Surface(
                color = palette.surfaceAlt,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.clickable(onClick = onAction),
            ) {
                Text(
                    text = actionLabel,
                    color = palette.text,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                )
            }
        }
    }
}

@Composable
private fun StandbyWorkspace(
    onConnectPixel: () -> Unit,
    onConnectIphone: () -> Unit,
) {
    val palette = LocalAutomotivePalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Universal Bridge Standby", color = palette.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(
            text = "Attach a phone over USB or connect a simulated device to activate dual-panel widget stacks.",
            color = palette.muted,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 6.dp, bottom = 14.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onConnectPixel) { Text("Connect Pixel 9 Pro (Android)") }
            Button(onClick = onConnectIphone) { Text("Connect iPhone 16 Pro (iOS)") }
        }
    }
}
