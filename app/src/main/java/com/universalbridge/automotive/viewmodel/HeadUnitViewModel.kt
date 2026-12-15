package com.universalbridge.automotive.viewmodel

import android.Manifest
import android.app.Application
import android.content.BroadcastReceiver
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.universalbridge.automotive.core.bridge.BridgeManager
import com.universalbridge.automotive.core.bridge.BridgeRuntimeState
import com.universalbridge.automotive.core.fixtures.SampleDevices
import com.universalbridge.automotive.core.model.CalendarAgendaItem
import com.universalbridge.automotive.core.model.ConnectedDeviceDescriptor
import com.universalbridge.automotive.core.model.ConnectionTransport
import com.universalbridge.automotive.core.model.DeviceCapabilities
import com.universalbridge.automotive.core.model.DisplayTheme
import com.universalbridge.automotive.core.model.DriveMode
import com.universalbridge.automotive.core.model.LifecycleStage
import com.universalbridge.automotive.core.model.PanelId
import com.universalbridge.automotive.core.model.UnifiedSessionState
import com.universalbridge.automotive.core.model.WidgetId
import com.universalbridge.automotive.data.PreferencesRepository
import com.universalbridge.automotive.hardware.HardwareDeviceBridge
import com.universalbridge.automotive.live.LiveCalendarRepository
import com.universalbridge.automotive.live.LiveDeviceStatusProvider
import com.universalbridge.automotive.live.LiveDeviceTelemetry
import com.universalbridge.automotive.live.LiveLocationProvider
import com.universalbridge.automotive.live.LiveMediaCommsHub
import com.universalbridge.automotive.live.LiveWeatherAndRoutingRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

enum class WorkspaceMode {
    SPLIT,
    APPS,
    SETTINGS,
}

data class HeadUnitUiState(
    val mode: WorkspaceMode = WorkspaceMode.SPLIT,
    val managingPanel: PanelId? = null,
    val wrapStackNavigation: Boolean = true,
    val showSwipeHints: Boolean = true,
    val autoGpsSpeedLockout: Boolean = true,
    val voiceOverlayVisible: Boolean = false,
    val voiceStatusMessage: String = "Listening — choose a quick voice command",
    val devDrawerVisible: Boolean = false,
    val discoveredHardware: List<ConnectedDeviceDescriptor> = emptyList(),
    val hasLocationPermission: Boolean = false,
    val hasCalendarPermission: Boolean = false,
    val hasBluetoothPermission: Boolean = false,
    val hasNotificationAccess: Boolean = false,
    val weatherRefreshing: Boolean = false,
    val deviceTelemetry: LiveDeviceTelemetry = LiveDeviceTelemetry(85, "Wi-Fi", 4),
)

class HeadUnitViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val preferences = PreferencesRepository(application)
    private val hardwareBridge = HardwareDeviceBridge(application)
    private val locationProvider = LiveLocationProvider(application)
    private val calendarRepository = LiveCalendarRepository(application)
    private val deviceStatusProvider = LiveDeviceStatusProvider(application)

    val bridgeManager = BridgeManager()
    val session = bridgeManager.session

    val sessionState: StateFlow<UnifiedSessionState> = session.state
    val bridgeState: StateFlow<BridgeRuntimeState> = bridgeManager.runtimeState

    private val _uiState = MutableStateFlow(HeadUnitUiState())
    val uiState: StateFlow<HeadUnitUiState> = _uiState.asStateFlow()

    private val _liveAlbumArt = MutableStateFlow<Bitmap?>(null)
    val liveAlbumArt: StateFlow<Bitmap?> = _liveAlbumArt.asStateFlow()

    private var usbReceiver: BroadcastReceiver? = null
    private var lastWeatherFetchMs = 0L
    private var lastWeatherLat: Double? = null
    private var lastWeatherLon: Double? = null
    private var lastGeocodeLat: Double? = null
    private var lastGeocodeLon: Double? = null
    private var resolvedAreaLabel: String? = null

    init {
        viewModelScope.launch {
            val saved = preferences.settingsFlow.first()
            session.restorePersistedPreferences(
                leftWidgets = saved.leftWidgets,
                leftActiveIndex = saved.leftActiveIndex,
                rightWidgets = saved.rightWidgets,
                rightActiveIndex = saved.rightActiveIndex,
                displayTheme = saved.displayTheme,
            )
            _uiState.update {
                it.copy(
                    wrapStackNavigation = saved.wrapStackNavigation,
                    showSwipeHints = saved.showSwipeHints,
                )
            }

            refreshPermissionsAndLiveFeeds()

            val physical = hardwareBridge.scanAttachedHardware()
            _uiState.update { it.copy(discoveredHardware = physical) }
            val initialDevice = physical.firstOrNull() ?: SampleDevices.pixel9Pro
            connectDevice(initialDevice)
        }

        // Observe live Now Playing media sessions from BridgeNotificationListenerService
        viewModelScope.launch {
            LiveMediaCommsHub.liveMedia.collect { snapshot ->
                _liveAlbumArt.value = snapshot?.albumArt
                if (snapshot != null) {
                    session.updateLiveMediaSession(
                        isLive = true,
                        appName = snapshot.appName,
                        title = snapshot.title,
                        artist = snapshot.artist,
                        album = snapshot.album,
                        durationSec = snapshot.durationSec,
                        elapsedSec = snapshot.elapsedSec,
                        isPlaying = snapshot.isPlaying,
                    )
                } else {
                    session.updateLiveMediaSession(isLive = false)
                }
            }
        }

        // Observe live incoming message notifications from BridgeNotificationListenerService
        viewModelScope.launch {
            LiveMediaCommsHub.liveMessages.collect { messages ->
                val enabled = LiveMediaCommsHub.isNotificationAccessEnabled(appContext)
                if (enabled) {
                    session.updateLiveMessages(messages, isLive = true)
                } else {
                    session.updateLiveMessages(emptyList(), isLive = false)
                }
            }
        }

        // Listen for real USB attach/detach events on Android tablets and AAOS head units
        runCatching {
            usbReceiver = hardwareBridge.registerUsbListener(
                onAttached = { descriptor ->
                    refreshHardwareDevices()
                    connectDevice(descriptor)
                },
                onDetached = {
                    refreshHardwareDevices()
                },
            )
        }

        // 1-second media & call duration ticker + 15-second device battery/network refresh
        viewModelScope.launch {
            var ticks = 0
            while (isActive) {
                delay(1_000L)
                if (!session.current.media.isLiveSession) {
                    session.advanceMediaSecond()
                }
                session.advanceCallSecond()
                if (ticks % 15 == 0) {
                    _uiState.update { it.copy(deviceTelemetry = deviceStatusProvider.readTelemetry()) }
                }
                ticks += 1
            }
        }
    }

    override fun onCleared() {
        locationProvider.stopUpdates()
        usbReceiver?.let { receiver ->
            runCatching { appContext.unregisterReceiver(receiver) }
        }
        usbReceiver = null
        super.onCleared()
    }

    /**
     * Re-checks Android runtime permissions and Notification Access (called on
     * startup, after permission dialogs, and in Activity.onResume) and activates
     * all granted live feeds automatically.
     */
    fun refreshPermissionsAndLiveFeeds() {
        val hasLoc = locationProvider.hasLocationPermission()
        val hasCal = calendarRepository.hasCalendarPermission()
        val hasBt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH_CONNECT,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val hasNotif = LiveMediaCommsHub.isNotificationAccessEnabled(appContext)

        _uiState.update {
            it.copy(
                hasLocationPermission = hasLoc,
                hasCalendarPermission = hasCal,
                hasBluetoothPermission = hasBt,
                hasNotificationAccess = hasNotif,
                deviceTelemetry = deviceStatusProvider.readTelemetry(),
            )
        }

        if (hasLoc) {
            startLiveLocationTracking()
        } else {
            locationProvider.stopUpdates()
        }

        if (hasCal) {
            refreshLiveCalendar()
        }

        if (hasBt) {
            refreshHardwareDevices()
        }

        if (hasNotif) {
            val msgs = LiveMediaCommsHub.liveMessages.value
            session.updateLiveMessages(msgs, isLive = true)
        }
    }

    private fun startLiveLocationTracking() {
        locationProvider.startUpdates { fix ->
            val applySpeed = _uiState.value.autoGpsSpeedLockout
            val wasLocked = session.current.isMotionLocked
            session.updateLiveGps(
                latitude = fix.latitude,
                longitude = fix.longitude,
                speedMph = fix.speedMph,
                bearingDeg = fix.bearingDeg,
                locationLabel = resolvedAreaLabel,
                applySpeedToMotionLock = applySpeed,
            )

            // Automatically close edit overlays when real GPS speed enters Drive
            if (applySpeed && !wasLocked && session.current.isMotionLocked) {
                _uiState.update {
                    it.copy(
                        managingPanel = null,
                        mode = if (it.mode == WorkspaceMode.APPS) WorkspaceMode.SPLIT else it.mode,
                    )
                }
                bridgeManager.logCustomEvent(
                    LifecycleStage.SAFETY,
                    "GPS detected movement (${fix.speedMph} mph) — NHTSA stack-edit lockout active",
                )
            }

            maybeRefreshAreaAndWeather(fix.latitude, fix.longitude, force = false)
        }
    }

    fun refreshLiveWeatherNow() {
        val lat = session.current.navigation.latitude
        val lon = session.current.navigation.longitude
        if (lat != null && lon != null) {
            maybeRefreshAreaAndWeather(lat, lon, force = true)
        }
    }

    private fun maybeRefreshAreaAndWeather(lat: Double, lon: Double, force: Boolean) {
        val now = System.currentTimeMillis()
        val movedFar = lastWeatherLat == null || lastWeatherLon == null ||
            abs(lat - lastWeatherLat!!) > 0.015 || abs(lon - lastWeatherLon!!) > 0.015
        val stale = now - lastWeatherFetchMs > 10 * 60 * 1_000L

        if (!force && !movedFar && !stale) return

        lastWeatherFetchMs = now
        lastWeatherLat = lat
        lastWeatherLon = lon

        viewModelScope.launch {
            _uiState.update { it.copy(weatherRefreshing = true) }
            try {
                val needGeocode = resolvedAreaLabel == null || lastGeocodeLat == null ||
                    abs(lat - (lastGeocodeLat ?: 0.0)) > 0.03 || abs(lon - (lastGeocodeLon ?: 0.0)) > 0.03
                if (needGeocode) {
                    val label = locationProvider.reverseGeocodeArea(lat, lon)
                    if (label != null) {
                        resolvedAreaLabel = label
                        lastGeocodeLat = lat
                        lastGeocodeLon = lon
                        session.updateLiveGps(
                            latitude = lat,
                            longitude = lon,
                            speedMph = session.current.navigation.speedMph,
                            bearingDeg = session.current.navigation.bearingDeg,
                            locationLabel = label,
                            applySpeedToMotionLock = false,
                        )
                    }
                }

                val areaName = resolvedAreaLabel ?: String.format("%.3f, %.3f", lat, lon)
                val weather = LiveWeatherAndRoutingRepository.fetchLiveWeather(lat, lon, areaName)
                if (weather != null) {
                    session.updateLiveWeather(weather)
                    bridgeManager.logCustomEvent(
                        LifecycleStage.STACK,
                        "Live weather updated (${weather.temperatureF}°F · ${weather.locationName})",
                    )
                }
            } finally {
                _uiState.update { it.copy(weatherRefreshing = false) }
            }
        }
    }

    fun refreshLiveCalendar() {
        viewModelScope.launch {
            val events = calendarRepository.loadUpcomingEvents()
            if (events != null) {
                session.updateCalendarEvents(events, isLive = true)
            }
        }
    }

    fun routeToAgendaItem(item: CalendarAgendaItem) {
        if (item.routeId != null) {
            selectRoute(item.routeId, focusNav = true)
            return
        }

        val query = item.location.takeIf {
            it.isNotBlank() && !it.equals("No location set", ignoreCase = true)
        } ?: item.title

        focusWidget(WidgetId.NAV_MAP, PanelId.LEFT)
        val originLat = session.current.navigation.latitude
        val originLon = session.current.navigation.longitude

        if (originLat == null || originLon == null) {
            session.updateLiveRoute(
                destinationName = item.title,
                summary = query,
                points = emptyList(),
            )
            return
        }

        viewModelScope.launch {
            session.updateLiveRoute(item.title, "Calculating route to $query...", emptyList())
            val dest = locationProvider.geocodeAddress(query)
            if (dest == null) {
                session.updateLiveRoute(item.title, query, emptyList())
                return@launch
            }
            val route = LiveWeatherAndRoutingRepository.fetchDrivingRoute(
                originLat = originLat,
                originLon = originLon,
                destLat = dest.first,
                destLon = dest.second,
            )
            if (route != null) {
                session.updateLiveRoute(
                    destinationName = item.title,
                    summary = "${route.etaMinutes} min · ${route.distanceMiles} mi · $query",
                    points = route.polylinePoints,
                )
                bridgeManager.logCustomEvent(
                    LifecycleStage.STACK,
                    "Live route plotted -> ${item.title} (${route.distanceMiles} mi, ${route.etaMinutes} min)",
                )
            } else {
                session.updateLiveRoute(item.title, query, emptyList())
            }
        }
    }

    fun clearLiveRoute() {
        session.updateLiveRoute(null, null, emptyList())
    }

    fun connectDevice(device: ConnectedDeviceDescriptor) {
        viewModelScope.launch {
            runCatching {
                bridgeManager.connectDevice(device)
            }.onSuccess {
                _uiState.update {
                    it.copy(
                        mode = WorkspaceMode.SPLIT,
                        managingPanel = null,
                        voiceOverlayVisible = false,
                    )
                }
            }
        }
    }

    fun connectCustomDevice(name: String, vendorId: String, protocol: String) {
        val osHint = when (protocol) {
            "carplay-airplay", "iap2" -> "iOS"
            "androidauto-projection", "aoa-2.0" -> "Android"
            else -> "Unknown"
        }
        val descriptor = ConnectedDeviceDescriptor(
            id = "custom-${System.currentTimeMillis()}",
            name = name.ifBlank { "Custom Device" },
            model = "Custom Injected Descriptor",
            vendorId = vendorId,
            productId = "0x1000",
            protocolHints = listOf(protocol),
            osHint = osHint,
            osVersion = if (osHint == "Unknown") "Custom Firmware" else "$osHint Custom",
            transport = if (protocol == "bt-hfp") {
                ConnectionTransport.BLUETOOTH_HANDOFF
            } else {
                ConnectionTransport.USB_C
            },
            batteryLevel = _uiState.value.deviceTelemetry.batteryPercent,
            signalStrength = _uiState.value.deviceTelemetry.signalBars,
            capabilities = DeviceCapabilities(
                wirelessProjection = protocol != "bt-hfp",
                voiceAssistant = protocol != "bt-hfp",
                wideScreenSplit = true,
                hapticFeedback = true,
            ),
        )
        connectDevice(descriptor)
    }

    fun disconnectDevice() {
        bridgeManager.disconnectDevice()
        _uiState.update {
            it.copy(
                mode = WorkspaceMode.SPLIT,
                managingPanel = null,
                voiceOverlayVisible = false,
            )
        }
    }

    fun refreshHardwareDevices() {
        val found = hardwareBridge.scanAttachedHardware()
        _uiState.update { it.copy(discoveredHardware = found) }
    }

    fun toggleDevDrawer() {
        _uiState.update { it.copy(devDrawerVisible = !it.devDrawerVisible) }
    }

    fun closeDevDrawer() {
        _uiState.update { it.copy(devDrawerVisible = false) }
    }

    fun toggleAutoGpsSpeedLockout() {
        _uiState.update { it.copy(autoGpsSpeedLockout = !it.autoGpsSpeedLockout) }
    }

    fun toggleMotionState() {
        // Manual gear toggle temporarily pauses auto GPS speed override so Park/Drive can be tested indoors
        _uiState.update { it.copy(autoGpsSpeedLockout = false) }
        val nextSpeed = if (session.current.isMotionLocked) 0 else 42
        session.setSpeedMph(nextSpeed)
        if (nextSpeed > 0) {
            _uiState.update {
                it.copy(
                    managingPanel = null,
                    mode = if (it.mode == WorkspaceMode.APPS) WorkspaceMode.SPLIT else it.mode,
                )
            }
            bridgeManager.logCustomEvent(
                LifecycleStage.SAFETY,
                "Shifted to Drive (42 mph) — NHTSA stack-edit lockout active",
            )
        } else {
            bridgeManager.logCustomEvent(
                LifecycleStage.SAFETY,
                "Shifted to Park (0 mph) — stack customization unlocked",
            )
        }
    }

    fun setWorkspaceMode(target: WorkspaceMode) {
        if (target == WorkspaceMode.APPS && session.current.isMotionLocked) {
            bridgeManager.logCustomEvent(
                LifecycleStage.SAFETY,
                "App configuration drawer locked while driving — shift to Park (P)",
            )
            return
        }
        _uiState.update {
            it.copy(
                mode = if (it.mode == target && target != WorkspaceMode.SPLIT) WorkspaceMode.SPLIT else target,
                managingPanel = null,
            )
        }
    }

    fun toggleManagePanel(panelId: PanelId) {
        if (session.current.isMotionLocked) {
            bridgeManager.logCustomEvent(
                LifecycleStage.SAFETY,
                "Stack manager locked while driving — shift to Park (P)",
            )
            return
        }
        _uiState.update {
            it.copy(managingPanel = if (it.managingPanel == panelId) null else panelId)
        }
    }

    fun swipePanel(panelId: PanelId, directionUp: Boolean) {
        val nextWidget = session.swipePanelStack(panelId, directionUp, _uiState.value.wrapStackNavigation)
        bridgeManager.logCustomEvent(
            LifecycleStage.STACK,
            "${panelId.name} panel swiped ${if (directionUp) "up" else "down"} -> ${nextWidget.title}",
        )
        persistStacks()
    }

    fun jumpPanelToIndex(panelId: PanelId, index: Int) {
        if (session.jumpToStackIndex(panelId, index)) {
            persistStacks()
        }
    }

    fun addWidgetToPanel(panelId: PanelId, widgetId: WidgetId) {
        val changed = session.addWidgetToStack(panelId, widgetId)
        if (changed) {
            bridgeManager.logCustomEvent(
                LifecycleStage.STACK,
                "Placed ${widgetId.title} on ${panelId.name} panel",
            )
            persistStacks()
        }
        _uiState.update { it.copy(managingPanel = null, mode = WorkspaceMode.SPLIT) }
    }

    fun removeWidgetFromPanel(panelId: PanelId, widgetId: WidgetId) {
        if (session.removeWidgetFromStack(panelId, widgetId)) {
            bridgeManager.logCustomEvent(
                LifecycleStage.STACK,
                "Removed ${widgetId.title} from ${panelId.name} panel",
            )
            persistStacks()
        }
    }

    fun reorderWidgetInPanel(panelId: PanelId, widgetId: WidgetId, delta: Int) {
        if (session.reorderWidgetInStack(panelId, widgetId, delta)) {
            persistStacks()
        }
    }

    fun focusWidget(widgetId: WidgetId, preferredPanel: PanelId = PanelId.LEFT) {
        val panel = session.focusWidget(widgetId, preferredPanel)
        if (panel != null) {
            persistStacks()
        }
        _uiState.update { it.copy(mode = WorkspaceMode.SPLIT, managingPanel = null) }
    }

    fun resetDefaultStacks() {
        if (session.resetPanelStacks()) {
            bridgeManager.logCustomEvent(LifecycleStage.STACK, "Reset left & right panel stacks to defaults")
            persistStacks()
            _uiState.update { it.copy(mode = WorkspaceMode.SPLIT, managingPanel = null) }
        }
    }

    fun toggleTheme() {
        val next = if (session.current.vehicle.displayTheme == DisplayTheme.NIGHT) {
            DisplayTheme.DAY
        } else {
            DisplayTheme.NIGHT
        }
        session.setDisplayTheme(next)
        viewModelScope.launch { preferences.saveDisplayTheme(next) }
    }

    fun toggleWrapStackNavigation() {
        _uiState.update { it.copy(wrapStackNavigation = !it.wrapStackNavigation) }
        persistUiSettings()
    }

    fun toggleShowSwipeHints() {
        _uiState.update { it.copy(showSwipeHints = !it.showSwipeHints) }
        persistUiSettings()
    }

    fun openVoiceOverlay() {
        _uiState.update {
            it.copy(
                voiceOverlayVisible = true,
                voiceStatusMessage = "Listening — choose a quick voice command",
            )
        }
    }

    fun closeVoiceOverlay() {
        _uiState.update { it.copy(voiceOverlayVisible = false) }
    }

    fun executeVoiceCommand(command: String) {
        val assistant = bridgeState.value.lastSnapshot?.assistantName ?: "Vehicle Voice"
        session.triggerVoiceCommand(command, assistant)
        val status = when {
            command.contains("EV Fast Charge", ignoreCase = true) -> {
                session.selectRoute("supercharger")
                focusWidget(WidgetId.NAV_MAP, PanelId.LEFT)
                "$assistant: Rerouted to Harbor EV Fast Charge Hub."
            }

            command.contains("next track", ignoreCase = true) -> {
                nextTrack()
                val title = session.current.media.liveTitle ?: session.current.media.currentTrack.title
                "$assistant: Skipped to \"$title\"."
            }

            command.contains("68", ignoreCase = true) -> {
                session.adjustDriverTemp(68 - session.current.vehicle.driverTempF)
                "$assistant: Driver climate set to 68°F."
            }

            command.contains("Maya", ignoreCase = true) -> {
                if (session.current.communications.activeCallContact != "Maya Chen") {
                    session.startOrToggleCall("Maya Chen")
                }
                focusWidget(WidgetId.COMMS_HUB, PanelId.RIGHT)
                "$assistant: Calling Maya Chen hands-free..."
            }

            else -> "$assistant: Executed \"$command\"."
        }

        _uiState.update { it.copy(voiceStatusMessage = status) }
        viewModelScope.launch {
            delay(1_150L)
            closeVoiceOverlay()
        }
    }

    fun selectRoute(routeId: String, focusNav: Boolean = false) {
        session.updateLiveRoute(null, null, emptyList())
        session.selectRoute(routeId)
        if (focusNav) focusWidget(WidgetId.NAV_MAP, PanelId.LEFT)
    }

    fun togglePlayback() {
        if (!session.current.media.isLiveSession || !LiveMediaCommsHub.togglePlayPause()) {
            session.togglePlayback()
        }
    }

    fun nextTrack() {
        if (!session.current.media.isLiveSession || !LiveMediaCommsHub.skipNext()) {
            session.nextTrack()
        }
    }

    fun previousTrack() {
        if (!session.current.media.isLiveSession || !LiveMediaCommsHub.skipPrevious()) {
            session.previousTrack()
        }
    }

    fun selectTrack(index: Int) = session.selectTrack(index)
    fun adjustDriverTemp(delta: Int) = session.adjustDriverTemp(delta)
    fun adjustPassengerTemp(delta: Int) = session.adjustPassengerTemp(delta)
    fun setFanLevel(level: Int) = session.setFanLevel(level)
    fun cycleFanLevel() = session.setFanLevel((session.current.vehicle.fanLevel % 5) + 1)
    fun cycleSeatHeat() = session.cycleSeatHeat()
    fun toggleDefrost() = session.toggleDefrost()
    fun setDriveMode(mode: DriveMode) = session.setDriveMode(mode)
    fun startOrToggleCall(contact: String) = session.startOrToggleCall(contact)
    fun endCall() = session.endCall()

    fun sendQuickReply(reply: String, notificationKey: String? = null) {
        if (notificationKey != null && LiveMediaCommsHub.sendQuickReply(appContext, notificationKey, reply)) {
            bridgeManager.logCustomEvent(LifecycleStage.STACK, "Sent live quick reply via Android notification action")
            session.sendQuickReply("Sent: \"$reply\"")
        } else {
            session.sendQuickReply("Sent quick reply: \"$reply\"")
        }
    }

    fun clearLogs() = bridgeManager.clearEventLog()

    private fun persistStacks() {
        val current = session.current
        viewModelScope.launch {
            preferences.saveStacks(current.leftStack, current.rightStack)
        }
    }

    private fun persistUiSettings() {
        val ui = _uiState.value
        viewModelScope.launch {
            preferences.saveUiSettings(ui.wrapStackNavigation, ui.showSwipeHints)
        }
    }
}
