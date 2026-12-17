package com.universalbridge.automotive.core.state

import com.universalbridge.automotive.core.model.ActiveTurnByTurnRoute
import com.universalbridge.automotive.core.model.CalendarAgendaItem
import com.universalbridge.automotive.core.model.CommunicationsState
import com.universalbridge.automotive.core.model.DestinationStop
import com.universalbridge.automotive.core.model.DisplayTheme
import com.universalbridge.automotive.core.model.DriveMode
import com.universalbridge.automotive.core.model.GeoPointData
import com.universalbridge.automotive.core.model.MediaState
import com.universalbridge.automotive.core.model.MediaTrack
import com.universalbridge.automotive.core.model.NavigationRoute
import com.universalbridge.automotive.core.model.NavigationState
import com.universalbridge.automotive.core.model.PanelId
import com.universalbridge.automotive.core.model.PanelStackState
import com.universalbridge.automotive.core.model.QuickMessage
import com.universalbridge.automotive.core.model.TurnDirection
import com.universalbridge.automotive.core.model.UnifiedSessionState
import com.universalbridge.automotive.core.model.WeatherState
import com.universalbridge.automotive.core.model.WidgetId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.min

/**
 * Reactive session store that holds navigation, media, communications, cabin
 * climate, and dual-panel widget stack state independently of the mounted
 * platform view so hot-swapping devices preserves driving state seamlessly.
 */
class UnifiedSessionStore(
    initialState: UnifiedSessionState = defaultState(),
) {
    private val _state = MutableStateFlow(initialState)
    val state: StateFlow<UnifiedSessionState> = _state.asStateFlow()

    val current: UnifiedSessionState
        get() = _state.value

    fun setSpeedMph(speedMph: Int): Int {
        val clamped = speedMph.coerceIn(0, 130)
        _state.update { s ->
            val updatedVehicle = estimateGasTelemetry(s.vehicle, clamped, s.vehicle.driveMode)
            s.copy(
                navigation = s.navigation.copy(speedMph = clamped),
                vehicle = updatedVehicle,
            )
        }
        return clamped
    }

    fun swipePanelStack(panelId: PanelId, directionUp: Boolean, wrap: Boolean = true): WidgetId {
        var resultWidget = current.stackFor(panelId).activeWidget
        _state.update { s ->
            val stack = s.stackFor(panelId)
            val len = stack.widgets.size
            if (len <= 1) {
                resultWidget = stack.widgets.first()
                return@update s
            }
            val delta = if (directionUp) 1 else -1
            val nextIdx = if (wrap) {
                (stack.activeIndex + delta + len) % len
            } else {
                (stack.activeIndex + delta).coerceIn(0, len - 1)
            }
            val updatedStack = stack.copy(activeIndex = nextIdx)
            resultWidget = updatedStack.activeWidget
            s.withStack(panelId, updatedStack)
        }
        return resultWidget
    }

    fun jumpToStackIndex(panelId: PanelId, index: Int): Boolean {
        val stack = current.stackFor(panelId)
        if (index !in stack.widgets.indices || index == stack.activeIndex) return false
        _state.update { it.withStack(panelId, stack.copy(activeIndex = index)) }
        return true
    }

    /**
     * Adds `widgetId` to `panelId` and activates it.
     * - Structural changes are blocked while `isMotionLocked` (`speedMph > 0`).
     * - Enforces cross-panel uniqueness: moves the widget from the opposite panel
     *   unless doing so would empty the opposite panel.
     */
    fun addWidgetToStack(panelId: PanelId, widgetId: WidgetId): Boolean {
        val snapshot = current
        val targetStack = snapshot.stackFor(panelId)
        val existingIdx = targetStack.widgets.indexOf(widgetId)
        if (existingIdx != -1) {
            if (targetStack.activeIndex != existingIdx) {
                _state.update { it.withStack(panelId, targetStack.copy(activeIndex = existingIdx)) }
            }
            return false
        }

        if (snapshot.isMotionLocked) return false

        val otherPanel = otherPanelOf(panelId)
        val otherStack = snapshot.stackFor(otherPanel)
        val otherIdx = otherStack.widgets.indexOf(widgetId)

        var updatedOther = otherStack
        if (otherIdx != -1) {
            if (otherStack.widgets.size <= 1) return false
            val remaining = otherStack.widgets.toMutableList().apply { removeAt(otherIdx) }
            val adjustedOtherIndex = if (otherIdx < otherStack.activeIndex) {
                otherStack.activeIndex - 1
            } else {
                min(otherStack.activeIndex, remaining.lastIndex)
            }
            updatedOther = PanelStackState(remaining, adjustedOtherIndex)
        }

        val updatedTargetWidgets = targetStack.widgets + widgetId
        val updatedTarget = PanelStackState(
            widgets = updatedTargetWidgets,
            activeIndex = updatedTargetWidgets.lastIndex,
        )

        _state.update {
            it.withStack(otherPanel, updatedOther).withStack(panelId, updatedTarget)
        }
        return true
    }

    fun removeWidgetFromStack(panelId: PanelId, widgetId: WidgetId): Boolean {
        val snapshot = current
        if (snapshot.isMotionLocked) return false
        val stack = snapshot.stackFor(panelId)
        if (stack.widgets.size <= 1) return false
        val idx = stack.widgets.indexOf(widgetId)
        if (idx == -1) return false

        val remaining = stack.widgets.toMutableList().apply { removeAt(idx) }
        val nextIndex = if (idx < stack.activeIndex) {
            stack.activeIndex - 1
        } else {
            min(stack.activeIndex, remaining.lastIndex)
        }

        _state.update { it.withStack(panelId, PanelStackState(remaining, nextIndex)) }
        return true
    }

    fun reorderWidgetInStack(panelId: PanelId, widgetId: WidgetId, delta: Int): Boolean {
        val snapshot = current
        if (snapshot.isMotionLocked) return false
        val stack = snapshot.stackFor(panelId)
        val idx = stack.widgets.indexOf(widgetId)
        val target = idx + delta
        if (idx == -1 || target !in stack.widgets.indices) return false

        val activeWidget = stack.activeWidget
        val reordered = stack.widgets.toMutableList().apply {
            val item = removeAt(idx)
            add(target, item)
        }
        val nextActiveIdx = reordered.indexOf(activeWidget).coerceAtLeast(0)
        _state.update { it.withStack(panelId, PanelStackState(reordered, nextActiveIdx)) }
        return true
    }

    fun focusWidget(widgetId: WidgetId, preferredPanel: PanelId = PanelId.LEFT): PanelId? {
        for (panel in listOf(PanelId.LEFT, PanelId.RIGHT)) {
            val stack = current.stackFor(panel)
            val idx = stack.widgets.indexOf(widgetId)
            if (idx != -1) {
                if (stack.activeIndex != idx) {
                    _state.update { it.withStack(panel, stack.copy(activeIndex = idx)) }
                }
                return panel
            }
        }
        return if (addWidgetToStack(preferredPanel, widgetId)) preferredPanel else null
    }

    fun resetPanelStacks(): Boolean {
        if (current.isMotionLocked) return false
        _state.update {
            it.copy(
                leftStack = defaultLeftStack(),
                rightStack = defaultRightStack(),
            )
        }
        return true
    }

    fun restorePersistedPreferences(
        leftWidgets: List<WidgetId>?,
        leftActiveIndex: Int,
        rightWidgets: List<WidgetId>?,
        rightActiveIndex: Int,
        displayTheme: DisplayTheme?,
    ) {
        _state.update { s ->
            val sanitizedLeft = leftWidgets?.distinct()?.takeIf { it.isNotEmpty() } ?: s.leftStack.widgets
            val sanitizedRight = rightWidgets
                ?.distinct()
                ?.filterNot { it in sanitizedLeft }
                ?.takeIf { it.isNotEmpty() }
                ?: s.rightStack.widgets.filterNot { it in sanitizedLeft }.ifEmpty { defaultRightStack().widgets }

            s.copy(
                leftStack = PanelStackState(
                    widgets = sanitizedLeft,
                    activeIndex = leftActiveIndex.coerceIn(0, sanitizedLeft.lastIndex),
                ),
                rightStack = PanelStackState(
                    widgets = sanitizedRight,
                    activeIndex = rightActiveIndex.coerceIn(0, sanitizedRight.lastIndex),
                ),
                vehicle = if (displayTheme != null) s.vehicle.copy(displayTheme = displayTheme) else s.vehicle,
            )
        }
    }

    fun togglePlayback(): Boolean {
        var playing = false
        _state.update {
            playing = !it.media.isPlaying
            it.copy(media = it.media.copy(isPlaying = playing))
        }
        return playing
    }

    fun nextTrack() {
        _state.update {
            val nextIdx = (it.media.currentTrackIndex + 1) % it.media.tracks.size
            it.copy(media = it.media.copy(currentTrackIndex = nextIdx, elapsedSec = 0, isPlaying = true))
        }
    }

    fun previousTrack() {
        _state.update {
            val count = it.media.tracks.size
            val prevIdx = (it.media.currentTrackIndex - 1 + count) % count
            it.copy(media = it.media.copy(currentTrackIndex = prevIdx, elapsedSec = 0, isPlaying = true))
        }
    }

    fun selectTrack(index: Int): Boolean {
        if (index !in current.media.tracks.indices) return false
        _state.update {
            it.copy(media = it.media.copy(currentTrackIndex = index, elapsedSec = 0, isPlaying = true))
        }
        return true
    }

    fun advanceMediaSecond(): Boolean {
        val m = current.media
        if (!m.isPlaying) return false
        val nextSec = m.elapsedSec + 1
        return if (nextSec >= m.currentTrack.durationSec) {
            nextTrack()
            true
        } else {
            _state.update { it.copy(media = it.media.copy(elapsedSec = nextSec)) }
            false
        }
    }

    fun selectRoute(routeId: String): Boolean {
        if (current.navigation.routes.none { it.id == routeId }) return false
        _state.update {
            it.copy(navigation = it.navigation.copy(activeRouteId = routeId, isNavigating = true))
        }
        return true
    }

    fun adjustDriverTemp(delta: Int): Int {
        var result = 70
        _state.update {
            result = (it.vehicle.driverTempF + delta).coerceIn(60, 82)
            it.copy(vehicle = it.vehicle.copy(driverTempF = result))
        }
        return result
    }

    fun adjustPassengerTemp(delta: Int): Int {
        var result = 72
        _state.update {
            result = (it.vehicle.passengerTempF + delta).coerceIn(60, 82)
            it.copy(vehicle = it.vehicle.copy(passengerTempF = result))
        }
        return result
    }

    fun setFanLevel(level: Int): Int {
        val clamped = level.coerceIn(1, 5)
        _state.update { it.copy(vehicle = it.vehicle.copy(fanLevel = clamped)) }
        return clamped
    }

    fun cycleSeatHeat(): Int {
        var next = 0
        _state.update {
            next = (it.vehicle.driverSeatHeat + 1) % 4
            it.copy(vehicle = it.vehicle.copy(driverSeatHeat = next))
        }
        return next
    }

    fun toggleDefrost(): Boolean {
        var next = false
        _state.update {
            next = !it.vehicle.defrostOn
            it.copy(vehicle = it.vehicle.copy(defrostOn = next))
        }
        return next
    }

    fun setDriveMode(mode: DriveMode) {
        _state.update { s ->
            val updatedVehicle = estimateGasTelemetry(s.vehicle, s.navigation.speedMph, mode)
            s.copy(vehicle = updatedVehicle)
        }
    }

    fun setDisplayTheme(theme: DisplayTheme) {
        _state.update { it.copy(vehicle = it.vehicle.copy(displayTheme = theme)) }
    }

    fun startOrToggleCall(contactName: String) {
        _state.update {
            if (it.communications.activeCallContact == contactName) {
                it.copy(communications = it.communications.copy(activeCallContact = null, callDurationSec = 0))
            } else {
                it.copy(communications = it.communications.copy(activeCallContact = contactName, callDurationSec = 1))
            }
        }
    }

    fun endCall() {
        _state.update {
            it.copy(communications = it.communications.copy(activeCallContact = null, callDurationSec = 0))
        }
    }

    fun advanceCallSecond() {
        if (current.communications.activeCallContact == null) return
        _state.update {
            it.copy(communications = it.communications.copy(callDurationSec = it.communications.callDurationSec + 1))
        }
    }

    fun sendQuickReply(reply: String) {
        _state.update {
            it.copy(communications = it.communications.copy(lastMessageReply = reply))
        }
    }

    fun triggerVoiceCommand(prompt: String, assistantName: String) {
        _state.update {
            it.copy(
                assistant = it.assistant.copy(
                    active = true,
                    lastPrompt = prompt,
                    lastResponse = "$assistantName: Executing \"$prompt\" via unified vehicle bridge.",
                ),
            )
        }
    }

    fun updateLiveGps(
        latitude: Double,
        longitude: Double,
        speedMph: Int,
        bearingDeg: Float,
        locationLabel: String? = null,
        applySpeedToMotionLock: Boolean = true,
    ) {
        _state.update { s ->
            val clampedSpeed = speedMph.coerceIn(0, 130)
            val effectiveSpeed = if (applySpeedToMotionLock) clampedSpeed else s.navigation.speedMph
            s.copy(
                navigation = s.navigation.copy(
                    gpsActive = true,
                    latitude = latitude,
                    longitude = longitude,
                    bearingDeg = bearingDeg,
                    locationLabel = locationLabel ?: s.navigation.locationLabel,
                    speedMph = effectiveSpeed,
                ),
                vehicle = estimateGasTelemetry(s.vehicle, effectiveSpeed, s.vehicle.driveMode),
            )
        }
    }

    private fun estimateGasTelemetry(
        vehicle: com.universalbridge.automotive.core.model.VehicleState,
        speedMph: Int,
        mode: DriveMode,
    ): com.universalbridge.automotive.core.model.VehicleState {
        // When a real OBD-II adapter is connected, preserve live ECU RPM & coolant temp
        if (vehicle.obdConnected) {
            return vehicle.copy(driveMode = mode)
        }
        val rpmMultiplier = when (mode) {
            DriveMode.ECO -> 0.88
            DriveMode.NORMAL -> 1.0
            DriveMode.SPORT -> 1.28
        }
        val rpm = if (speedMph <= 1) {
            if (mode == DriveMode.SPORT) 900 else 750
        } else {
            (1_150 + speedMph * 26 * rpmMultiplier).toInt().coerceIn(900, 6_200)
        }
        val modeMpgOffset = when (mode) {
            DriveMode.ECO -> 3.4
            DriveMode.NORMAL -> 0.0
            DriveMode.SPORT -> -4.6
        }
        val rawInstant = when {
            speedMph <= 1 -> 0.0
            speedMph < 25 -> 19.5 + (speedMph * 0.35) + modeMpgOffset
            speedMph <= 62 -> 32.5 + ((62 - kotlin.math.abs(speedMph - 52)) * 0.08) + modeMpgOffset
            else -> (34.0 - (speedMph - 62) * 0.25) + modeMpgOffset
        }.coerceIn(0.0, 52.0)
        val roundedInstant = (rawInstant * 10.0).toInt() / 10.0
        val coolant = if (speedMph > 45 && mode == DriveMode.SPORT) 201 else 194
        return vehicle.copy(
            driveMode = mode,
            engineRpm = rpm,
            instantMpg = roundedInstant,
            coolantTempF = coolant,
        )
    }

    fun applyObd2Telemetry(
        connected: Boolean,
        adapterName: String?,
        rpm: Int? = null,
        speedMph: Int? = null,
        coolantTempF: Int? = null,
        fuelPercent: Int? = null,
        batteryVolts: Double? = null,
    ) {
        _state.update { s ->
            val v = s.vehicle
            val nextFuel = fuelPercent?.coerceIn(0, 100) ?: v.fuelPercent
            val nextRange = if (fuelPercent != null) {
                (v.tankCapacityGallons * (nextFuel / 100.0) * v.avgMpg).toInt().coerceAtLeast(0)
            } else {
                v.rangeMiles
            }
            val nextVehicle = v.copy(
                obdConnected = connected,
                obdAdapterName = if (connected) adapterName else null,
                engineRpm = rpm ?: v.engineRpm,
                coolantTempF = coolantTempF ?: v.coolantTempF,
                fuelPercent = nextFuel,
                rangeMiles = nextRange,
                batteryVolts = batteryVolts ?: v.batteryVolts,
            )
            val nextNav = if (connected && speedMph != null) {
                s.navigation.copy(speedMph = speedMph.coerceAtLeast(0))
            } else {
                s.navigation
            }
            if (nextVehicle == v && nextNav == s.navigation) s else s.copy(vehicle = nextVehicle, navigation = nextNav)
        }
    }

    fun updateLiveRoute(
        destinationName: String?,
        summary: String?,
        points: List<GeoPointData>,
    ) {
        _state.update { s ->
            s.copy(
                navigation = s.navigation.copy(
                    liveDestinationName = destinationName,
                    liveDestinationSummary = summary,
                    liveRoutePoints = points,
                ),
            )
        }
    }

    fun addDestinationStop(stop: DestinationStop) {
        _state.update { s ->
            s.copy(navigation = s.navigation.copy(plannedStops = s.navigation.plannedStops + stop))
        }
    }

    fun setPlannedStops(stops: List<DestinationStop>) {
        _state.update { s ->
            s.copy(navigation = s.navigation.copy(plannedStops = stops))
        }
    }

    fun removeDestinationStop(stopId: String) {
        _state.update { s ->
            val updated = s.navigation.plannedStops.filterNot { it.id == stopId }
            s.copy(
                navigation = s.navigation.copy(
                    plannedStops = updated,
                    activeTurnByTurn = if (updated.isEmpty()) null else s.navigation.activeTurnByTurn,
                    liveRoutePoints = if (updated.isEmpty()) emptyList() else s.navigation.liveRoutePoints,
                    liveDestinationName = if (updated.isEmpty()) null else s.navigation.liveDestinationName,
                    liveDestinationSummary = if (updated.isEmpty()) null else s.navigation.liveDestinationSummary,
                ),
            )
        }
    }

    fun reorderDestinationStop(stopId: String, delta: Int): Boolean {
        val currentStops = current.navigation.plannedStops
        val idx = currentStops.indexOfFirst { it.id == stopId }
        val target = idx + delta
        if (idx == -1 || target !in currentStops.indices) return false
        val reordered = currentStops.toMutableList().apply {
            val item = removeAt(idx)
            add(target, item)
        }
        _state.update { s ->
            s.copy(navigation = s.navigation.copy(plannedStops = reordered))
        }
        return true
    }

    fun setActiveTurnByTurnRoute(route: ActiveTurnByTurnRoute?, statusMessage: String? = null) {
        _state.update { s ->
            s.copy(
                navigation = s.navigation.copy(
                    activeTurnByTurn = route,
                    routeStatusMessage = statusMessage,
                    liveRoutePoints = route?.polylinePoints ?: emptyList(),
                    liveDestinationName = route?.finalDestination?.name,
                    liveDestinationSummary = route?.let {
                        val stopSuffix = if (it.stops.size > 1) " · ${it.stops.size} stops" else ""
                        "${com.universalbridge.automotive.core.navigation.TurnByTurnEngine.formatDurationMinutes(it.remainingDurationSec)} · " +
                            "${com.universalbridge.automotive.core.navigation.TurnByTurnEngine.formatDistanceImperial(it.remainingDistanceMeters)}$stopSuffix"
                    },
                ),
            )
        }
    }

    fun setRouteStatusMessage(message: String?) {
        _state.update { s ->
            s.copy(navigation = s.navigation.copy(routeStatusMessage = message))
        }
    }

    fun clearTurnByTurnNavigation() {
        _state.update { s ->
            s.copy(
                navigation = s.navigation.copy(
                    plannedStops = emptyList(),
                    activeTurnByTurn = null,
                    routeStatusMessage = null,
                    liveRoutePoints = emptyList(),
                    liveDestinationName = null,
                    liveDestinationSummary = null,
                ),
            )
        }
    }

    fun toggleVoiceGuidance(): Boolean {
        var enabled = true
        _state.update { s ->
            enabled = !s.navigation.voiceGuidanceEnabled
            s.copy(navigation = s.navigation.copy(voiceGuidanceEnabled = enabled))
        }
        return enabled
    }

    fun updateLiveWeather(weather: WeatherState) {
        _state.update { it.copy(weather = weather) }
    }

    fun updateCalendarEvents(events: List<CalendarAgendaItem>, isLive: Boolean) {
        _state.update { it.copy(calendarEvents = events, calendarIsLive = isLive) }
    }

    fun updateLiveMediaSession(
        isLive: Boolean,
        appName: String? = null,
        title: String? = null,
        artist: String? = null,
        album: String? = null,
        durationSec: Int = 0,
        elapsedSec: Int = 0,
        isPlaying: Boolean = false,
    ) {
        val clampedDuration = durationSec.coerceAtLeast(0)
        val clampedElapsed = elapsedSec.coerceAtLeast(0)
        _state.update { s ->
            val m = s.media
            if (m.isLiveSession == isLive &&
                m.liveAppName == appName &&
                m.liveTitle == title &&
                m.liveArtist == artist &&
                m.liveAlbum == album &&
                m.liveDurationSec == clampedDuration &&
                m.liveElapsedSec == clampedElapsed &&
                m.liveIsPlaying == isPlaying
            ) {
                s
            } else {
                s.copy(
                    media = m.copy(
                        isLiveSession = isLive,
                        liveAppName = appName,
                        liveTitle = title,
                        liveArtist = artist,
                        liveAlbum = album,
                        liveDurationSec = clampedDuration,
                        liveElapsedSec = clampedElapsed,
                        liveIsPlaying = isPlaying,
                    ),
                )
            }
        }
    }

    fun updateLiveMessages(messages: List<QuickMessage>, isLive: Boolean) {
        _state.update { s ->
            s.copy(
                communications = s.communications.copy(
                    messages = if (isLive) messages else defaultMessages(),
                    messagesAreLive = isLive,
                ),
            )
        }
    }

    private fun otherPanelOf(panelId: PanelId): PanelId =
        if (panelId == PanelId.LEFT) PanelId.RIGHT else PanelId.LEFT

    private fun UnifiedSessionState.withStack(panelId: PanelId, stack: PanelStackState): UnifiedSessionState =
        if (panelId == PanelId.LEFT) copy(leftStack = stack) else copy(rightStack = stack)

    companion object {
        fun defaultLeftStack() = PanelStackState(
            widgets = listOf(WidgetId.NAV_MAP, WidgetId.VEHICLE_INFO, WidgetId.WEATHER_ROAD),
            activeIndex = 0,
        )

        fun defaultRightStack() = PanelStackState(
            widgets = listOf(WidgetId.MEDIA_PLAYER, WidgetId.COMMS_HUB, WidgetId.CALENDAR_AGENDA),
            activeIndex = 0,
        )

        fun defaultState(): UnifiedSessionState = UnifiedSessionState(
            navigation = NavigationState(
                activeRouteId = "golden-gate",
                isNavigating = true,
                speedMph = 0,
                routes = listOf(
                    NavigationRoute(
                        id = "golden-gate",
                        shortName = "Marin Headlands",
                        destination = "Marin Headlands Overlook",
                        subtitle = "US-101 N · Fast route",
                        nextTurn = "Keep right toward Conzelman Rd",
                        turnDirection = TurnDirection.RIGHT,
                        distanceToTurn = "0.6 mi",
                        remainingDistance = "4.8 mi",
                        etaMinutes = 11,
                        arrivalTime = "8:35 AM",
                    ),
                    NavigationRoute(
                        id = "ferry-building",
                        shortName = "Ferry Building",
                        destination = "Ferry Building Marketplace",
                        subtitle = "The Embarcadero · Light traffic",
                        nextTurn = "Turn left onto Howard St",
                        turnDirection = TurnDirection.LEFT,
                        distanceToTurn = "0.3 mi",
                        remainingDistance = "2.4 mi",
                        etaMinutes = 8,
                        arrivalTime = "8:32 AM",
                    ),
                    NavigationRoute(
                        id = "fuel-stop",
                        shortName = "Gas Station",
                        destination = "Shell Gas & Convenience",
                        subtitle = "Regular $3.49/gal · Open 24h",
                        nextTurn = "Merge onto I-280 South",
                        turnDirection = TurnDirection.MERGE,
                        distanceToTurn = "1.1 mi",
                        remainingDistance = "6.2 mi",
                        etaMinutes = 14,
                        arrivalTime = "8:38 AM",
                    ),
                ),
            ),
            media = MediaState(
                currentTrackIndex = 0,
                isPlaying = true,
                elapsedSec = 74,
                tracks = listOf(
                    MediaTrack(
                        id = "t1",
                        title = "Pacific Coast Highway",
                        artist = "Kavinsky & Midnight Drive",
                        album = "Coastal Telemetry",
                        durationSec = 238,
                        primaryColorHex = 0xFF0284C7,
                        secondaryColorHex = 0xFF0F172A,
                        accentColorHex = 0xFF38BDF8,
                    ),
                    MediaTrack(
                        id = "t2",
                        title = "Solaris Morning",
                        artist = "Tycho",
                        album = "Awake Sessions",
                        durationSec = 264,
                        primaryColorHex = 0xFF059669,
                        secondaryColorHex = 0xFF064E3B,
                        accentColorHex = 0xFF34D399,
                    ),
                    MediaTrack(
                        id = "t3",
                        title = "Amber Horizon",
                        artist = "Khruangbin",
                        album = "Highway Echoes",
                        durationSec = 215,
                        primaryColorHex = 0xFFD97706,
                        secondaryColorHex = 0xFF451A03,
                        accentColorHex = 0xFFFBBF24,
                    ),
                ),
            ),
            communications = CommunicationsState(
                messages = defaultMessages(),
            ),
            calendarEvents = defaultCalendarEvents(),
            calendarIsLive = false,
            leftStack = defaultLeftStack(),
            rightStack = defaultRightStack(),
        )

        fun defaultMessages(): List<QuickMessage> = listOf(
            QuickMessage(
                id = "m1",
                sender = "Maya Chen",
                preview = "Coffee is ready at the overlook — see you in 10!",
                timestamp = "2m ago",
                appLabel = "Messages",
            ),
            QuickMessage(
                id = "m2",
                sender = "Alex Rivera",
                preview = "Share your live ETA once you get on the highway.",
                timestamp = "9m ago",
                appLabel = "Messages",
            ),
            QuickMessage(
                id = "m3",
                sender = "Jordan Lee",
                preview = "Can you grab ice and drinks on the way over?",
                timestamp = "22m ago",
                appLabel = "SMS",
            ),
            QuickMessage(
                id = "m4",
                sender = "Sam Patel",
                preview = "Garage gate code is 4829 if you arrive first.",
                timestamp = "41m ago",
                appLabel = "Messages",
            ),
            QuickMessage(
                id = "m5",
                sender = "Maya Chen",
                preview = "Parking is open on the north side lot today.",
                timestamp = "1h ago",
                appLabel = "Messages",
            ),
            QuickMessage(
                id = "m6",
                sender = "Chris Morgan",
                preview = "Let me know when you're parked and free to chat.",
                timestamp = "2h ago",
                appLabel = "SMS",
            ),
        )

        fun defaultCalendarEvents(): List<CalendarAgendaItem> = listOf(
            CalendarAgendaItem("ev1", "9:00 AM", "Design Review", "Ferry Building", routeId = "ferry-building"),
            CalendarAgendaItem("ev2", "11:30 AM", "Fuel & Coffee Stop", "Shell Gas & Convenience", routeId = "fuel-stop"),
            CalendarAgendaItem("ev3", "1:15 PM", "Coffee w/ Maya", "Marin Headlands", routeId = "golden-gate"),
        )
    }
}
