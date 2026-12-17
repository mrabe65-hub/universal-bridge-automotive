package com.universalbridge.automotive.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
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
import com.universalbridge.automotive.ui.components.BridgeDevDrawer
import com.universalbridge.automotive.ui.components.CustomReplyOverlay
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
import kotlin.math.roundToInt

@Composable
fun HeadUnitApp(viewModel: HeadUnitViewModel = viewModel()) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val sessionState by viewModel.sessionState.collectAsStateWithLifecycle()
    val bridgeState by viewModel.bridgeState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val liveAlbumArt by viewModel.liveAlbumArt.collectAsStateWithLifecycle()

    DisposableEffect(uiState.keepScreenOn, view, context) {
        view.keepScreenOn = uiState.keepScreenOn
        val window = context.findActivity()?.window
        if (uiState.keepScreenOn) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            view.keepScreenOn = false
        }
    }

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

    val openAppInfo = {
        runCatching {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
        Unit
    }

    val launchMediaApp: (String?) -> Unit = { pkg ->
        val targetPkg = pkg?.takeIf { it.isNotBlank() } ?: "com.google.android.apps.youtube.music"
        val launched = runCatching {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(targetPkg)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (launchIntent != null) {
                context.startActivity(launchIntent)
                true
            } else {
                false
            }
        }.getOrDefault(false)

        if (!launched) {
            val musicLaunched = runCatching {
                val musicIntent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_APP_MUSIC)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(musicIntent)
                true
            }.getOrDefault(false)

            if (!musicLaunched) {
                runCatching {
                    val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com")).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(webIntent)
                }
            }
        }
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
            onFindGasStation = { viewModel.findNearestGasStation() },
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
            onSendQuickReply = { reply, key, sender -> viewModel.sendQuickReply(reply, key, sender) },
            onOpenCustomReply = { messageId -> viewModel.openCustomReply(messageId) },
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
            onLaunchMediaApp = launchMediaApp,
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
            // Full-height workspace (bottom rail removed so dual panels use 100% vertical height)
            Row(modifier = Modifier.fillMaxSize()) {
                LeftSideRail(
                    sessionState = sessionState,
                    uiState = uiState,
                    platformStyle = platformStyle,
                    onToggleMotion = { viewModel.toggleMotionState() },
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
                            onToggleKeepScreenOn = { viewModel.toggleKeepScreenOn() },
                            onToggleWrap = { viewModel.toggleWrapStackNavigation() },
                            onToggleSwipeHints = { viewModel.toggleShowSwipeHints() },
                            onToggleAutoGpsLockout = { viewModel.toggleAutoGpsSpeedLockout() },
                            onToggleMotion = { viewModel.toggleMotionState() },
                            onResetSplitRatio = { viewModel.resetSplitRatio() },
                            onResetStacks = { viewModel.resetDefaultStacks() },
                            onQuickConnect = { viewModel.connectDevice(it) },
                            onRequestLocationPermission = requestLocation,
                            onRequestCalendarPermission = requestCalendar,
                            onRequestBluetoothPermission = requestBluetooth,
                            onOpenNotificationAccess = openNotificationAccess,
                            onOpenAppInfo = openAppInfo,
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

                            // Proportionally resizable left & right widget stacks
                            BoxWithConstraints(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                            ) {
                                val density = LocalDensity.current
                                val dividerWidth = 18.dp
                                val availablePx = with(density) { (maxWidth - dividerWidth).toPx().coerceAtLeast(1f) }
                                var isDraggingSplit by remember { mutableStateOf(false) }
                                val latestRatio by rememberUpdatedState(uiState.leftPanelRatio)
                                val leftRatio = uiState.leftPanelRatio.coerceIn(0.28f, 0.72f)
                                val rightRatio = (1f - leftRatio).coerceAtLeast(0.28f)

                                Row(modifier = Modifier.fillMaxSize()) {
                                    DualStackPanel(
                                        panelId = PanelId.LEFT,
                                        state = sessionState,
                                        uiState = uiState,
                                        liveAlbumArt = liveAlbumArt,
                                        platformStyle = platformStyle,
                                        isManaging = uiState.managingPanel == PanelId.LEFT,
                                        showSwipeHints = uiState.showSwipeHints,
                                        onSwipeUp = { viewModel.swipePanel(PanelId.LEFT, directionUp = true) },
                                        onSwipeDown = { viewModel.swipePanel(PanelId.LEFT, directionUp = false) },
                                        onJumpIndex = { idx -> viewModel.jumpPanelToIndex(PanelId.LEFT, idx) },
                                        onToggleManage = { viewModel.toggleManagePanel(PanelId.LEFT) },
                                        onAddWidget = { wid -> viewModel.addWidgetToPanel(PanelId.LEFT, wid) },
                                        onRemoveWidget = { wid -> viewModel.removeWidgetFromPanel(PanelId.LEFT, wid) },
                                        onReorderWidget = { wid, delta -> viewModel.reorderWidgetInPanel(PanelId.LEFT, wid, delta) },
                                        widgetCallbacks = widgetCallbacks,
                                        modifier = Modifier
                                            .weight(leftRatio)
                                            .fillMaxSize(),
                                    )

                                    // Draggable proportional resize divider (double-tap resets to 50/50)
                                    Box(
                                        modifier = Modifier
                                            .width(dividerWidth)
                                            .fillMaxHeight()
                                            .pointerInput(availablePx) {
                                                detectHorizontalDragGestures(
                                                    onDragStart = { isDraggingSplit = true },
                                                    onDragEnd = {
                                                        isDraggingSplit = false
                                                        viewModel.persistLeftPanelRatio()
                                                    },
                                                    onDragCancel = {
                                                        isDraggingSplit = false
                                                        viewModel.persistLeftPanelRatio()
                                                    },
                                                ) { change, dragAmount ->
                                                    change.consume()
                                                    viewModel.updateLeftPanelRatio(latestRatio + dragAmount / availablePx)
                                                }
                                            }
                                            .pointerInput(Unit) {
                                                detectTapGestures(
                                                    onDoubleTap = { viewModel.resetSplitRatio() },
                                                )
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(if (isDraggingSplit) 5.dp else 4.dp)
                                                .height(if (isDraggingSplit) 76.dp else 52.dp)
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(
                                                    if (isDraggingSplit) platformStyle.accent else palette.muted.copy(alpha = 0.55f),
                                                ),
                                        )
                                    }

                                    DualStackPanel(
                                        panelId = PanelId.RIGHT,
                                        state = sessionState,
                                        uiState = uiState,
                                        liveAlbumArt = liveAlbumArt,
                                        platformStyle = platformStyle,
                                        isManaging = uiState.managingPanel == PanelId.RIGHT,
                                        showSwipeHints = uiState.showSwipeHints,
                                        onSwipeUp = { viewModel.swipePanel(PanelId.RIGHT, directionUp = true) },
                                        onSwipeDown = { viewModel.swipePanel(PanelId.RIGHT, directionUp = false) },
                                        onJumpIndex = { idx -> viewModel.jumpPanelToIndex(PanelId.RIGHT, idx) },
                                        onToggleManage = { viewModel.toggleManagePanel(PanelId.RIGHT) },
                                        onAddWidget = { wid -> viewModel.addWidgetToPanel(PanelId.RIGHT, wid) },
                                        onRemoveWidget = { wid -> viewModel.removeWidgetFromPanel(PanelId.RIGHT, wid) },
                                        onReorderWidget = { wid, delta -> viewModel.reorderWidgetInPanel(PanelId.RIGHT, wid, delta) },
                                        widgetCallbacks = widgetCallbacks,
                                        modifier = Modifier
                                            .weight(rightRatio)
                                            .fillMaxSize(),
                                    )
                                }

                                if (isDraggingSplit) {
                                    val leftPct = (leftRatio * 100f).roundToInt()
                                    val rightPct = 100 - leftPct
                                    Surface(
                                        color = palette.surface.copy(alpha = 0.96f),
                                        shape = RoundedCornerShape(999.dp),
                                        border = BorderStroke(1.dp, platformStyle.accent),
                                        modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .padding(top = 10.dp),
                                    ) {
                                        Text(
                                            text = "$leftPct%  |  $rightPct%  ·  Double-tap divider for 50/50",
                                            color = palette.text,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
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
                        .padding(start = 76.dp, end = 16.dp, bottom = 16.dp)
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

            if (uiState.customReplyVisible) {
                CustomReplyOverlay(
                    messages = sessionState.communications.messages,
                    selectedMessageId = uiState.customReplyTargetMessageId,
                    draft = uiState.customReplyDraft,
                    isMotionLocked = sessionState.isMotionLocked,
                    platformStyle = platformStyle,
                    onSelectTarget = { viewModel.selectCustomReplyTarget(it) },
                    onDraftChange = { viewModel.updateCustomReplyDraft(it) },
                    onSendCustom = { viewModel.submitCustomReply() },
                    onSendPreset = { reply, key, sender -> viewModel.sendQuickReply(reply, key, sender) },
                    onClose = { viewModel.closeCustomReply() },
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

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
