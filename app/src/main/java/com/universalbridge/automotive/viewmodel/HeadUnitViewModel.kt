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
import com.universalbridge.automotive.core.model.DestinationStop
import com.universalbridge.automotive.core.model.DeviceCapabilities
import com.universalbridge.automotive.core.model.DisplayTheme
import com.universalbridge.automotive.core.model.DriveMode
import com.universalbridge.automotive.core.model.GeoPointData
import com.universalbridge.automotive.core.model.LifecycleStage
import com.universalbridge.automotive.core.model.PanelId
import com.universalbridge.automotive.core.model.PlaceSearchResult
import com.universalbridge.automotive.core.model.UnifiedSessionState
import com.universalbridge.automotive.core.model.WidgetId
import com.universalbridge.automotive.core.navigation.TurnByTurnEngine
import com.universalbridge.automotive.data.PreferencesRepository
import com.universalbridge.automotive.hardware.HardwareDeviceBridge
import com.universalbridge.automotive.live.LiveCalendarRepository
import com.universalbridge.automotive.live.LiveDeviceStatusProvider
import com.universalbridge.automotive.live.LiveDeviceTelemetry
import com.universalbridge.automotive.live.LiveLocationProvider
import com.universalbridge.automotive.live.LiveMediaCommsHub
import com.universalbridge.automotive.live.LiveWeatherAndRoutingRepository
import com.universalbridge.automotive.live.NavigationForegroundService
import com.universalbridge.automotive.live.Obd2TelemetryProvider
import com.universalbridge.automotive.live.VoiceGuidanceSpeaker
import kotlinx.coroutines.Job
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
    val keepScreenOn: Boolean = true,
    val leftPanelRatio: Float = 0.5f,
    val autoGpsSpeedLockout: Boolean = true,
    val activeMediaPackageName: String? = null,
    val voiceOverlayVisible: Boolean = false,
    val voiceStatusMessage: String = "Listening — choose a quick voice command",
    val devDrawerVisible: Boolean = false,
    val routePlannerVisible: Boolean = false,
    val turnListVisible: Boolean = false,
    val searchQuery: String = "",
    val searchResults: List<PlaceSearchResult> = emptyList(),
    val isSearchingPlaces: Boolean = false,
    val isCalculatingRoute: Boolean = false,
    val searchMessage: String? = null,
    val discoveredHardware: List<ConnectedDeviceDescriptor> = emptyList(),
    val hasLocationPermission: Boolean = false,
    val hasCalendarPermission: Boolean = false,
    val hasBluetoothPermission: Boolean = false,
    val hasNotificationAccess: Boolean = false,
    val systemMusicActive: Boolean = false,
    val isNavVoiceDucking: Boolean = false,
    val customReplyVisible: Boolean = false,
    val customReplyDraft: String = "",
    val customReplyTargetMessageId: String? = null,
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
    private val voiceSpeaker = VoiceGuidanceSpeaker(application)
    private val obd2Provider = Obd2TelemetryProvider(application)

    val bridgeManager = BridgeManager()
    val session = bridgeManager.session

    val sessionState: StateFlow<UnifiedSessionState> = session.state
    val bridgeState: StateFlow<BridgeRuntimeState> = bridgeManager.runtimeState

    private val _uiState = MutableStateFlow(HeadUnitUiState())
    val uiState: StateFlow<HeadUnitUiState> = _uiState.asStateFlow()

    private val _liveAlbumArt = MutableStateFlow<Bitmap?>(null)
    val liveAlbumArt: StateFlow<Bitmap?> = _liveAlbumArt.asStateFlow()

    private var usbReceiver: BroadcastReceiver? = null
    private var searchJob: Job? = null
    private var lastWeatherFetchMs = 0L
    private var lastWeatherLat: Double? = null
    private var lastWeatherLon: Double? = null
    private var lastGeocodeLat: Double? = null
    private var lastGeocodeLon: Double? = null
    private var resolvedAreaLabel: String? = null
    private var lastAnnouncedCueKey: String? = null
    private var lastRerouteMs = 0L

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
                    keepScreenOn = saved.keepScreenOn,
                    leftPanelRatio = saved.leftPanelRatio.coerceIn(0.25f, 0.75f),
                )
            }

            refreshPermissionsAndLiveFeeds()

            val physical = hardwareBridge.scanAttachedHardware()
            _uiState.update { it.copy(discoveredHardware = physical) }
            val initialDevice = physical.firstOrNull() ?: SampleDevices.pixel9Pro
            connectDevice(initialDevice)
        }

        // Reflect active 20% music ducking while navigation voice guidance is speaking
        viewModelScope.launch {
            voiceSpeaker.isDuckingMusic.collect { ducking ->
                _uiState.update { it.copy(isNavVoiceDucking = ducking) }
            }
        }

        // Observe live Now Playing media sessions (YouTube Music, Spotify, Apple Music, etc.)
        viewModelScope.launch {
            LiveMediaCommsHub.liveMedia.collect { snapshot ->
                _liveAlbumArt.value = snapshot?.albumArt
                _uiState.update { it.copy(activeMediaPackageName = snapshot?.packageName) }
                if (snapshot != null) {
                    session.updateLiveMediaSession(
                        isLive = true,
                        appName = snapshot.appName,
                        title = snapshot.title,
                        artist = snapshot.artist,
                        album = snapshot.album,
                        durationSec = snapshot.durationSec,
                        elapsedSec = snapshot.currentElapsedSec(),
                        isPlaying = snapshot.isPlaying,
                    )
                } else {
                    session.updateLiveMediaSession(isLive = false)
                }
            }
        }

        // Observe live OBD-II ELM327 telemetry when a paired Bluetooth adapter is connected
        viewModelScope.launch {
            obd2Provider.telemetry.collect { obd ->
                session.applyObd2Telemetry(
                    connected = obd.connected,
                    adapterName = obd.adapterName,
                    rpm = obd.rpm,
                    speedMph = obd.speedMph,
                    coolantTempF = obd.coolantTempF,
                    fuelPercent = obd.fuelPercent,
                    batteryVolts = obd.batteryVolts,
                )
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

        viewModelScope.launch {
            var ticks = 0
            while (isActive) {
                delay(1_000L)
                val liveSnap = LiveMediaCommsHub.liveMedia.value
                if (liveSnap != null) {
                    if (liveSnap.isPlaying) {
                        session.updateLiveMediaSession(
                            isLive = true,
                            appName = liveSnap.appName,
                            title = liveSnap.title,
                            artist = liveSnap.artist,
                            album = liveSnap.album,
                            durationSec = liveSnap.durationSec,
                            elapsedSec = liveSnap.currentElapsedSec(),
                            isPlaying = true,
                        )
                    }
                } else if (session.current.media.isPlaying) {
                    session.advanceMediaSecond()
                }
                if (session.current.communications.activeCallContact != null) {
                    session.advanceCallSecond()
                }
                if (ticks % 3 == 0) {
                    val sysMusic = LiveMediaCommsHub.isSystemMusicActive(appContext)
                    if (_uiState.value.systemMusicActive != sysMusic) {
                        _uiState.update { it.copy(systemMusicActive = sysMusic) }
                    }
                }
                if (ticks % 15 == 0) {
                    val nextTelemetry = deviceStatusProvider.readTelemetry()
                    if (_uiState.value.deviceTelemetry != nextTelemetry) {
                        _uiState.update { it.copy(deviceTelemetry = nextTelemetry) }
                    }
                }
                ticks += 1
            }
        }
    }

    override fun onCleared() {
        locationProvider.stopUpdates()
        obd2Provider.stopPolling()
        NavigationForegroundService.stop(appContext)
        voiceSpeaker.shutdown()
        usbReceiver?.let { receiver ->
            runCatching { appContext.unregisterReceiver(receiver) }
        }
        usbReceiver = null
        super.onCleared()
    }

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
        val sysMusic = LiveMediaCommsHub.isSystemMusicActive(appContext)

        _uiState.update {
            it.copy(
                hasLocationPermission = hasLoc,
                hasCalendarPermission = hasCal,
                hasBluetoothPermission = hasBt,
                hasNotificationAccess = hasNotif,
                systemMusicActive = sysMusic,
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
            obd2Provider.startPolling()
        } else {
            obd2Provider.stopPolling()
        }

        if (hasNotif) {
            LiveMediaCommsHub.requestRefresh(appContext)
            val msgs = LiveMediaCommsHub.liveMessages.value
            session.updateLiveMessages(msgs, isLive = true)
        } else if (sysMusic && !session.current.media.isLiveSession && !session.current.media.isPlaying) {
            // Sync fallback play/pause icon if YouTube Music or another player is already playing audio
            session.togglePlayback()
        }
    }

    private var consecutiveOffRouteCount = 0
    private var firstOffRouteTimestampMs = 0L

    private fun startLiveLocationTracking() {
        locationProvider.startUpdates { fix ->
            val applySpeed = _uiState.value.autoGpsSpeedLockout
            val wasLocked = session.current.isMotionLocked
            var displayLat = fix.latitude
            var displayLon = fix.longitude

            // Advance active Turn-by-Turn route on stabilized GPS fixes
            val activeNav = session.current.navigation.activeTurnByTurn
            if (activeNav != null && !activeNav.arrived) {
                val progress = TurnByTurnEngine.updateWithLocation(
                    route = activeNav,
                    currentPos = GeoPointData(fix.latitude, fix.longitude),
                    lastAnnouncedKey = lastAnnouncedCueKey,
                    accuracyMeters = fix.accuracyMeters,
                    speedMph = fix.speedMph,
                )
                session.setActiveTurnByTurnRoute(progress.route)

                // Snap the vehicle dot smoothly onto the road centerline when within 35 m of the route
                progress.snappedPosition?.let { snapped ->
                    displayLat = snapped.latitude
                    displayLon = snapped.longitude
                }

                if (progress.spokenAnnouncement != null) {
                    lastAnnouncedCueKey = progress.announcementKey
                    if (session.current.navigation.voiceGuidanceEnabled) {
                        voiceSpeaker.speak(progress.spokenAnnouncement)
                    }
                }

                if (progress.needsReroute) {
                    val now = System.currentTimeMillis()
                    if (consecutiveOffRouteCount == 0) {
                        firstOffRouteTimestampMs = now
                    }
                    consecutiveOffRouteCount += 1

                    val sustainedOffRoute = consecutiveOffRouteCount >= 3 && (now - firstOffRouteTimestampMs) >= 4_000L
                    if (sustainedOffRoute && now - lastRerouteMs >= 20_000L && !_uiState.value.isCalculatingRoute) {
                        lastRerouteMs = now
                        consecutiveOffRouteCount = 0
                        firstOffRouteTimestampMs = 0L
                        val remainingStops = activeNav.stops.drop(activeNav.completedStopCount)
                        if (remainingStops.isNotEmpty()) {
                            bridgeManager.logCustomEvent(
                                LifecycleStage.STACK,
                                "Confirmed off route (${progress.distanceFromRouteMeters.toInt()}m) — recalculating",
                            )
                            if (session.current.navigation.voiceGuidanceEnabled) {
                                voiceSpeaker.speak("Rerouting.")
                            }
                            calculateAndStartMultiStopRoute(remainingStops, closePlanner = false, speakSummary = false)
                        }
                    }
                } else {
                    consecutiveOffRouteCount = 0
                    firstOffRouteTimestampMs = 0L
                }
            } else {
                consecutiveOffRouteCount = 0
                firstOffRouteTimestampMs = 0L
            }

            session.updateLiveGps(
                latitude = displayLat,
                longitude = displayLon,
                speedMph = fix.speedMph,
                bearingDeg = fix.bearingDeg,
                locationLabel = resolvedAreaLabel,
                applySpeedToMotionLock = applySpeed,
            )

            if (applySpeed && !wasLocked && session.current.isMotionLocked) {
                _uiState.update {
                    it.copy(
                        managingPanel = null,
                        customReplyVisible = false,
                        mode = if (it.mode == WorkspaceMode.APPS) WorkspaceMode.SPLIT else it.mode,
                    )
                }
                bridgeManager.logCustomEvent(
                    LifecycleStage.SAFETY,
                    "GPS detected movement (${fix.speedMph} mph) — NHTSA stack & keyboard lockout active",
                )
            }

            maybeRefreshAreaAndWeather(fix.latitude, fix.longitude, force = false)
        }
    }

    // =========================================================================
    // Multi-Destination Route Planner & Turn-by-Turn Actions
    // =========================================================================
    fun openRoutePlanner() {
        _uiState.update {
            it.copy(
                routePlannerVisible = true,
                turnListVisible = false,
                searchMessage = null,
            )
        }
    }

    fun closeRoutePlanner() {
        _uiState.update { it.copy(routePlannerVisible = false) }
    }

    fun toggleTurnList() {
        _uiState.update { it.copy(turnListVisible = !it.turnListVisible) }
    }

    fun closeTurnList() {
        _uiState.update { it.copy(turnListVisible = false) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun searchDestinations(rawQuery: String = _uiState.value.searchQuery) {
        val query = rawQuery.trim()
        if (query.isEmpty()) {
            _uiState.update { it.copy(searchResults = emptyList(), searchMessage = "Enter a place, address, or POI") }
            return
        }
        _uiState.update {
            it.copy(
                searchQuery = query,
                isSearchingPlaces = true,
                searchMessage = null,
            )
        }

        val nearLat = session.current.navigation.latitude
        val nearLon = session.current.navigation.longitude

        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            var results = LiveWeatherAndRoutingRepository.searchPlaces(
                query = query,
                nearLat = nearLat,
                nearLon = nearLon,
                limit = 5,
            )

            // Fallback to Android Geocoder if Nominatim returned nothing
            if (results.isEmpty()) {
                val fallback = locationProvider.geocodeAddress(query)
                if (fallback != null) {
                    results = listOf(
                        PlaceSearchResult(
                            id = "geo-${System.currentTimeMillis()}",
                            name = query,
                            subtitle = String.format("%.4f, %.4f", fallback.first, fallback.second),
                            latitude = fallback.first,
                            longitude = fallback.second,
                        ),
                    )
                }
            }

            _uiState.update {
                it.copy(
                    isSearchingPlaces = false,
                    searchResults = results,
                    searchMessage = if (results.isEmpty()) "No matching places found for \"$query\"" else null,
                )
            }
        }
    }

    fun addDestinationStop(result: PlaceSearchResult, startImmediately: Boolean = false) {
        val stop = DestinationStop(
            id = "stop-${System.currentTimeMillis()}-${result.id}",
            name = result.name,
            address = result.subtitle,
            latitude = result.latitude,
            longitude = result.longitude,
        )
        session.addDestinationStop(stop)
        _uiState.update {
            it.copy(
                searchQuery = "",
                searchResults = emptyList(),
                searchMessage = "Added stop: ${stop.name}",
            )
        }
        bridgeManager.logCustomEvent(LifecycleStage.STACK, "Added destination stop -> ${stop.name}")

        if (startImmediately || session.current.navigation.activeTurnByTurn != null) {
            calculateAndStartMultiStopRoute(
                stops = session.current.navigation.plannedStops,
                closePlanner = startImmediately,
                speakSummary = true,
            )
        }
    }

    fun removeDestinationStop(stopId: String) {
        val wasActive = session.current.navigation.activeTurnByTurn != null
        session.removeDestinationStop(stopId)
        val remaining = session.current.navigation.plannedStops
        if (wasActive && remaining.isNotEmpty()) {
            calculateAndStartMultiStopRoute(remaining, closePlanner = false, speakSummary = false)
        }
    }

    fun reorderDestinationStop(stopId: String, delta: Int) {
        if (!session.reorderDestinationStop(stopId, delta)) return
        if (session.current.navigation.activeTurnByTurn != null) {
            calculateAndStartMultiStopRoute(
                stops = session.current.navigation.plannedStops,
                closePlanner = false,
                speakSummary = false,
            )
        }
    }

    fun startPlannedRoute() {
        val stops = session.current.navigation.plannedStops
        if (stops.isEmpty()) {
            _uiState.update { it.copy(searchMessage = "Search and add at least one destination first") }
            return
        }
        calculateAndStartMultiStopRoute(stops, closePlanner = true, speakSummary = true)
    }

    private fun calculateAndStartMultiStopRoute(
        stops: List<DestinationStop>,
        closePlanner: Boolean,
        speakSummary: Boolean,
    ) {
        if (stops.isEmpty()) return
        val originLat = session.current.navigation.latitude
        val originLon = session.current.navigation.longitude
        if (originLat == null || originLon == null) {
            _uiState.update {
                it.copy(searchMessage = "Enable GPS first so we know your starting location")
            }
            return
        }

        _uiState.update { it.copy(isCalculatingRoute = true, searchMessage = "Calculating turn-by-turn route...") }
        session.setRouteStatusMessage("Calculating route...")

        viewModelScope.launch {
            val route = LiveWeatherAndRoutingRepository.fetchMultiStopTurnByTurnRoute(
                originLat = originLat,
                originLon = originLon,
                stops = stops,
            )
            _uiState.update { it.copy(isCalculatingRoute = false) }

            if (route == null) {
                _uiState.update { it.copy(searchMessage = "Could not calculate driving route — check internet connection") }
                session.setRouteStatusMessage(null)
                return@launch
            }

            lastAnnouncedCueKey = null
            session.setPlannedStops(stops)
            session.setActiveTurnByTurnRoute(route)
            if (closePlanner) {
                _uiState.update { it.copy(routePlannerVisible = false, searchMessage = null) }
            } else {
                _uiState.update { it.copy(searchMessage = null) }
            }
            focusWidget(WidgetId.NAV_MAP, PanelId.LEFT)

            val distStr = TurnByTurnEngine.formatDistanceImperial(route.totalDistanceMeters)
            val etaStr = TurnByTurnEngine.formatDurationMinutes(route.totalDurationSec)
            val destName = route.finalDestination?.name ?: "Destination"
            val firstStep = route.currentStep?.instruction ?: "Proceed to the route"
            NavigationForegroundService.startOrUpdate(
                context = appContext,
                title = "Navigating to $destName ($etaStr)",
                subtitle = "$distStr · $firstStep",
            )
            bridgeManager.logCustomEvent(
                LifecycleStage.STACK,
                "Turn-by-turn started (${stops.size} stop${if (stops.size > 1) "s" else ""}: $distStr, $etaStr)",
            )

            if (speakSummary && session.current.navigation.voiceGuidanceEnabled) {
                voiceSpeaker.speak("Starting navigation to $destName, $etaStr. $firstStep.")
            }
        }
    }

    fun clearTurnByTurnNavigation() {
        voiceSpeaker.stop()
        NavigationForegroundService.stop(appContext)
        lastAnnouncedCueKey = null
        consecutiveOffRouteCount = 0
        firstOffRouteTimestampMs = 0L
        session.clearTurnByTurnNavigation()
        _uiState.update { it.copy(turnListVisible = false, searchMessage = null) }
        bridgeManager.logCustomEvent(LifecycleStage.STACK, "Ended turn-by-turn navigation")
    }

    fun toggleVoiceGuidance() {
        val enabled = session.toggleVoiceGuidance()
        if (!enabled) voiceSpeaker.stop()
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
        if (item.routeId != null && !session.current.navigation.gpsActive) {
            selectRoute(item.routeId, focusNav = true)
            return
        }

        val query = item.location.takeIf {
            it.isNotBlank() && !it.equals("No location set", ignoreCase = true)
        } ?: item.title

        focusWidget(WidgetId.NAV_MAP, PanelId.LEFT)
        val nearLat = session.current.navigation.latitude
        val nearLon = session.current.navigation.longitude

        viewModelScope.launch {
            session.setRouteStatusMessage("Finding $query...")
            val results = LiveWeatherAndRoutingRepository.searchPlaces(query, nearLat, nearLon, limit = 1)
            val match = results.firstOrNull() ?: locationProvider.geocodeAddress(query)?.let { (lat, lon) ->
                PlaceSearchResult("agenda-${item.id}", item.title, query, lat, lon)
            }
            if (match == null) {
                session.setRouteStatusMessage(null)
                return@launch
            }
            val stop = DestinationStop(
                id = "agenda-${item.id}-${System.currentTimeMillis()}",
                name = item.title,
                address = match.subtitle,
                latitude = match.latitude,
                longitude = match.longitude,
            )
            val updatedStops = session.current.navigation.plannedStops + stop
            calculateAndStartMultiStopRoute(updatedStops, closePlanner = true, speakSummary = true)
        }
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
        _uiState.update { it.copy(autoGpsSpeedLockout = false) }
        val nextSpeed = if (session.current.isMotionLocked) 0 else 42
        session.setSpeedMph(nextSpeed)
        if (nextSpeed > 0) {
            _uiState.update {
                it.copy(
                    managingPanel = null,
                    customReplyVisible = false,
                    mode = if (it.mode == WorkspaceMode.APPS) WorkspaceMode.SPLIT else it.mode,
                )
            }
            bridgeManager.logCustomEvent(
                LifecycleStage.SAFETY,
                "Shifted to Drive (42 mph) — NHTSA stack & keyboard lockout active",
            )
        } else {
            bridgeManager.logCustomEvent(
                LifecycleStage.SAFETY,
                "Shifted to Park (0 mph) — stack editing & custom replies unlocked",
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

    fun toggleKeepScreenOn() {
        val next = !_uiState.value.keepScreenOn
        _uiState.update { it.copy(keepScreenOn = next) }
        viewModelScope.launch { preferences.saveKeepScreenOn(next) }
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

    fun findNearestGasStation() {
        openRoutePlanner()
        searchDestinations("Gas Station")
    }

    fun executeVoiceCommand(command: String) {
        val assistant = bridgeState.value.lastSnapshot?.assistantName ?: "Vehicle Voice"
        session.triggerVoiceCommand(command, assistant)
        val status = when {
            command.contains("gas", ignoreCase = true) || command.contains("fuel", ignoreCase = true) -> {
                if (session.current.navigation.gpsActive) {
                    findNearestGasStation()
                    "$assistant: Searching nearby gas stations..."
                } else {
                    session.selectRoute("fuel-stop")
                    focusWidget(WidgetId.NAV_MAP, PanelId.LEFT)
                    "$assistant: Rerouted to Shell Gas & Convenience."
                }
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
        session.clearTurnByTurnNavigation()
        session.selectRoute(routeId)
        if (focusNav) focusWidget(WidgetId.NAV_MAP, PanelId.LEFT)
    }

    fun updateLeftPanelRatio(ratio: Float) {
        _uiState.update { it.copy(leftPanelRatio = ratio.coerceIn(0.25f, 0.75f)) }
    }

    fun persistLeftPanelRatio() {
        val ratio = _uiState.value.leftPanelRatio
        viewModelScope.launch { preferences.saveLeftPanelRatio(ratio) }
    }

    fun resetSplitRatio() {
        updateLeftPanelRatio(0.5f)
        persistLeftPanelRatio()
    }

    fun togglePlayback() {
        // Dispatch to active YouTube Music / MediaSession, or system AudioManager media keys
        LiveMediaCommsHub.togglePlayPause(appContext)
        if (!session.current.media.isLiveSession) {
            session.togglePlayback()
        }
    }

    fun nextTrack() {
        LiveMediaCommsHub.skipNext(appContext)
        if (!session.current.media.isLiveSession) {
            session.nextTrack()
        }
    }

    fun previousTrack() {
        LiveMediaCommsHub.skipPrevious(appContext)
        if (!session.current.media.isLiveSession) {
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

    fun openCustomReply(messageId: String? = null) {
        if (session.current.isMotionLocked) {
            bridgeManager.logCustomEvent(
                LifecycleStage.SAFETY,
                "Custom keyboard reply locked while driving — shift to Park (P)",
            )
            return
        }
        val messages = session.current.communications.messages
        val resolvedTarget = messageId
            ?: _uiState.value.customReplyTargetMessageId?.takeIf { id -> messages.any { it.id == id } }
            ?: messages.firstOrNull { it.canReply }?.id
            ?: messages.firstOrNull()?.id
        _uiState.update {
            it.copy(
                customReplyVisible = true,
                customReplyTargetMessageId = resolvedTarget,
            )
        }
    }

    fun closeCustomReply() {
        _uiState.update { it.copy(customReplyVisible = false) }
    }

    fun updateCustomReplyDraft(draft: String) {
        _uiState.update { it.copy(customReplyDraft = draft) }
    }

    fun selectCustomReplyTarget(messageId: String) {
        _uiState.update { it.copy(customReplyTargetMessageId = messageId) }
    }

    fun submitCustomReply() {
        if (session.current.isMotionLocked) {
            closeCustomReply()
            return
        }
        val text = _uiState.value.customReplyDraft.trim()
        if (text.isBlank()) return
        val messages = session.current.communications.messages
        val target = messages.firstOrNull { it.id == _uiState.value.customReplyTargetMessageId }
            ?: messages.firstOrNull { it.canReply }
            ?: messages.firstOrNull()
        sendQuickReply(text, target?.notificationKey, target?.sender)
        _uiState.update { it.copy(customReplyDraft = "", customReplyVisible = false) }
    }

    fun sendQuickReply(reply: String, notificationKey: String? = null, recipientName: String? = null) {
        val cleaned = reply.trim()
        if (cleaned.isBlank()) return
        val toLabel = recipientName?.takeIf { it.isNotBlank() }?.let { " to $it" }.orEmpty()
        if (notificationKey != null && LiveMediaCommsHub.sendQuickReply(appContext, notificationKey, cleaned)) {
            bridgeManager.logCustomEvent(LifecycleStage.STACK, "Sent live reply$toLabel via Android notification action")
            session.sendQuickReply("Sent$toLabel: \"$cleaned\"")
        } else {
            session.sendQuickReply("Replied$toLabel: \"$cleaned\"")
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
