package com.universalbridge.automotive.core.model

enum class PlatformType {
    ANDROID,
    IOS,
    UNKNOWN,
}

enum class ConnectionTransport(val displayLabel: String) {
    USB_C("USB-C High-Speed"),
    WIRELESS_WIFI_DIRECT("Wireless 5 GHz Wi-Fi Direct"),
    BLUETOOTH_HANDOFF("Bluetooth HFP / A2DP"),
}

data class DeviceCapabilities(
    val wirelessProjection: Boolean = false,
    val voiceAssistant: Boolean = false,
    val wideScreenSplit: Boolean = false,
    val hapticFeedback: Boolean = false,
)

data class ConnectedDeviceDescriptor(
    val id: String,
    val name: String,
    val model: String,
    val vendorId: String,
    val productId: String,
    val protocolHints: List<String>,
    val osHint: String? = null,
    val osVersion: String,
    val transport: ConnectionTransport,
    val batteryLevel: Int = 85,
    val signalStrength: Int = 4,
    val capabilities: DeviceCapabilities = DeviceCapabilities(),
)

enum class DetectionSignalSource(val label: String) {
    USB_VENDOR("usb-vendor"),
    PROTOCOL_HANDSHAKE("protocol-handshake"),
    OS_DESCRIPTOR("os-descriptor"),
}

data class DetectionSignal(
    val source: DetectionSignalSource,
    val detail: String,
    val platformVote: PlatformType,
    val weight: Double,
)

data class PlatformDetectionResult(
    val platform: PlatformType,
    val confidence: Double,
    val conflictDetected: Boolean,
    val matchedProtocol: String,
    val matchedSignals: List<DetectionSignal>,
    val device: ConnectedDeviceDescriptor,
    val detectedAtIso: String,
)

enum class PanelId {
    LEFT,
    RIGHT,
}

enum class WidgetId(
    val title: String,
    val shortTitle: String,
    val description: String,
) {
    NAV_MAP("Navigation", "Maps", "Turn-by-turn route & live vector map"),
    MEDIA_PLAYER("Now Playing", "Media", "Unified audio player & track queue"),
    COMMS_HUB("Phone & Messages", "Comms", "Hands-free calls, text history & replies"),
    VEHICLE_INFO("Vehicle & Fuel", "Fuel & Trip", "Fuel level, MPG, range, oil & engine temp"),
    CLIMATE_WIDGET("Cabin Climate", "Climate", "Dual-zone HVAC, seat heat & defrost"),
    WEATHER_ROAD("Weather & Road", "Weather", "Route conditions, wind & forecast"),
    CALENDAR_AGENDA("Up Next Agenda", "Agenda", "Scheduled stops with one-tap routing"),
}

data class PanelStackState(
    val widgets: List<WidgetId>,
    val activeIndex: Int = 0,
) {
    val activeWidget: WidgetId
        get() = widgets[activeIndex.coerceIn(0, widgets.lastIndex)]
}

enum class TurnDirection {
    STRAIGHT,
    SLIGHT_LEFT,
    LEFT,
    SHARP_LEFT,
    SLIGHT_RIGHT,
    RIGHT,
    SHARP_RIGHT,
    UTURN,
    ROUNDABOUT,
    MERGE,
    DEPART,
    ARRIVE,
}

data class NavigationRoute(
    val id: String,
    val shortName: String,
    val destination: String,
    val subtitle: String,
    val nextTurn: String,
    val turnDirection: TurnDirection,
    val distanceToTurn: String,
    val remainingDistance: String,
    val etaMinutes: Int,
    val arrivalTime: String,
)

data class MediaTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationSec: Int,
    val primaryColorHex: Long,
    val secondaryColorHex: Long,
    val accentColorHex: Long,
)

data class QuickMessage(
    val id: String,
    val sender: String,
    val preview: String,
    val timestamp: String,
    val unread: Boolean = true,
    val appLabel: String? = null,
    val notificationKey: String? = null,
    val canReply: Boolean = false,
)

data class WeatherForecastSlot(
    val timeLabel: String,
    val tempF: Int,
)

data class WeatherState(
    val locationName: String = "Marin / San Francisco Bay",
    val temperatureF: Int = 64,
    val conditionLabel: String = "Coastal Fog Clearing · Dry Roads",
    val windMph: Int = 11,
    val windDirection: String = "NW",
    val visibilityMiles: Double = 10.0,
    val feelsLikeF: Int = 62,
    val hourlySlots: List<WeatherForecastSlot> = listOf(
        WeatherForecastSlot("9 AM", 65),
        WeatherForecastSlot("11 AM", 69),
        WeatherForecastSlot("1 PM", 72),
    ),
    val isLive: Boolean = false,
    val updatedAtLabel: String = "Sample",
)

data class CalendarAgendaItem(
    val id: String,
    val timeLabel: String,
    val title: String,
    val location: String,
    val routeId: String? = null,
)

data class GeoPointData(
    val latitude: Double,
    val longitude: Double,
)

data class PlaceSearchResult(
    val id: String,
    val name: String,
    val subtitle: String,
    val latitude: Double,
    val longitude: Double,
)

data class DestinationStop(
    val id: String,
    val name: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
)

data class TurnStep(
    val index: Int,
    val instruction: String,
    val roadName: String,
    val turnDirection: TurnDirection,
    val distanceMeters: Double,
    val durationSec: Double,
    val maneuverPoint: GeoPointData,
    val legIndex: Int = 0,
)

data class ActiveTurnByTurnRoute(
    val stops: List<DestinationStop>,
    val steps: List<TurnStep>,
    val currentStepIndex: Int = 0,
    val completedStopCount: Int = 0,
    val polylinePoints: List<GeoPointData>,
    val totalDistanceMeters: Double,
    val totalDurationSec: Double,
    val remainingDistanceMeters: Double = totalDistanceMeters,
    val remainingDurationSec: Double = totalDurationSec,
    val nextManeuverDistanceMeters: Double = steps.firstOrNull()?.distanceMeters ?: 0.0,
    val arrived: Boolean = false,
) {
    val currentStep: TurnStep?
        get() = steps.getOrNull(currentStepIndex)

    val nextStep: TurnStep?
        get() = steps.getOrNull(currentStepIndex + 1)

    val finalDestination: DestinationStop?
        get() = stops.lastOrNull()
}

enum class DisplayTheme {
    NIGHT,
    DAY,
}

enum class DriveMode(val label: String) {
    ECO("Eco"),
    NORMAL("Normal"),
    SPORT("Sport"),
}

data class NavigationState(
    val activeRouteId: String,
    val routes: List<NavigationRoute>,
    val isNavigating: Boolean = true,
    val speedMph: Int = 0, // Starts in Park (0 mph); motion lockout activates when speedMph > 0
    val gpsActive: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val bearingDeg: Float = 0f,
    val locationLabel: String = "San Francisco Bay",
    val plannedStops: List<DestinationStop> = emptyList(),
    val activeTurnByTurn: ActiveTurnByTurnRoute? = null,
    val routeStatusMessage: String? = null,
    val voiceGuidanceEnabled: Boolean = true,
    val liveDestinationName: String? = null,
    val liveDestinationSummary: String? = null,
    val liveRoutePoints: List<GeoPointData> = emptyList(),
)

data class MediaState(
    val tracks: List<MediaTrack>,
    val currentTrackIndex: Int = 0,
    val isPlaying: Boolean = true,
    val elapsedSec: Int = 74,
    val isLiveSession: Boolean = false,
    val liveAppName: String? = null,
    val liveTitle: String? = null,
    val liveArtist: String? = null,
    val liveAlbum: String? = null,
    val liveDurationSec: Int = 0,
    val liveElapsedSec: Int = 0,
    val liveIsPlaying: Boolean = false,
) {
    val currentTrack: MediaTrack
        get() = tracks[currentTrackIndex.coerceIn(0, tracks.lastIndex)]
}

data class CommunicationsState(
    val activeCallContact: String? = null,
    val callDurationSec: Int = 0,
    val lastMessageReply: String? = null,
    val messages: List<QuickMessage>,
    val messagesAreLive: Boolean = false,
)

data class AssistantState(
    val active: Boolean = false,
    val lastPrompt: String = "",
    val lastResponse: String = "",
)

data class VehicleState(
    val driverTempF: Int = 70,
    val passengerTempF: Int = 72,
    val fanLevel: Int = 3,
    val driverSeatHeat: Int = 1, // 0..3
    val defrostOn: Boolean = false,
    val driveMode: DriveMode = DriveMode.NORMAL,
    val rangeMiles: Int = 342,
    val fuelPercent: Int = 74,
    val tankCapacityGallons: Double = 15.8,
    val avgMpg: Double = 28.6,
    val instantMpg: Double = 31.4,
    val coolantTempF: Int = 194,
    val oilLifePercent: Int = 68,
    val tirePressurePsi: Int = 35,
    val batteryVolts: Double = 14.2,
    val engineRpm: Int = 750,
    val obdConnected: Boolean = false,
    val obdAdapterName: String? = null,
    val displayTheme: DisplayTheme = DisplayTheme.NIGHT,
)

data class UnifiedSessionState(
    val navigation: NavigationState,
    val media: MediaState,
    val communications: CommunicationsState,
    val weather: WeatherState = WeatherState(),
    val calendarEvents: List<CalendarAgendaItem> = emptyList(),
    val calendarIsLive: Boolean = false,
    val assistant: AssistantState = AssistantState(),
    val vehicle: VehicleState = VehicleState(),
    val leftStack: PanelStackState,
    val rightStack: PanelStackState,
) {
    val isMotionLocked: Boolean
        get() = navigation.speedMph > 0

    fun stackFor(panelId: PanelId): PanelStackState =
        if (panelId == PanelId.LEFT) leftStack else rightStack

    fun activeRoute(): NavigationRoute =
        navigation.routes.firstOrNull { it.id == navigation.activeRouteId }
            ?: navigation.routes.first()
}

enum class LayoutStyle(val id: String) {
    COOLWALK_DUAL_STACK("coolwalk-dual-stack"),
    CARPLAY_DUAL_STACK("carplay-dual-stack"),
    NATIVE_DUAL_STACK("native-dual-stack"),
}

data class ViewRenderSnapshot(
    val moduleId: String,
    val platform: PlatformType,
    val displayName: String,
    val layoutStyle: LayoutStyle,
    val assistantName: String,
    val mapsProvider: String,
    val mediaProvider: String,
    val activeWidgets: List<WidgetId>,
    val leftStack: PanelStackState,
    val rightStack: PanelStackState,
    val destination: String,
    val nowPlaying: String,
    val isPlaying: Boolean,
    val activeCall: String?,
    val driverTempF: Int,
    val displayTheme: DisplayTheme,
)

enum class LifecycleStage {
    SCAN,
    DETECT,
    ROUTE,
    MODULE_LOAD,
    MOUNT,
    HANDOFF,
    DISCONNECT,
    FALLBACK,
    ERROR,
    SAFETY,
    STACK,
}

data class BridgeLifecycleEvent(
    val id: Long,
    val timestampIso: String,
    val stage: LifecycleStage,
    val message: String,
)
