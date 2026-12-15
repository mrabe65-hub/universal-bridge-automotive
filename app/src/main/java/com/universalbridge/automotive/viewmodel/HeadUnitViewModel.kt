package com.universalbridge.automotive.viewmodel

import android.app.Application
import android.content.BroadcastReceiver
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.universalbridge.automotive.core.bridge.BridgeManager
import com.universalbridge.automotive.core.bridge.BridgeRuntimeState
import com.universalbridge.automotive.core.fixtures.SampleDevices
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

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
    val voiceOverlayVisible: Boolean = false,
    val voiceStatusMessage: String = "Listening — choose a quick voice command",
    val devDrawerVisible: Boolean = false,
    val discoveredHardware: List<ConnectedDeviceDescriptor> = emptyList(),
)

class HeadUnitViewModel(application: Application) : AndroidViewModel(application) {
    private val preferences = PreferencesRepository(application)
    private val hardwareBridge = HardwareDeviceBridge(application)
    val bridgeManager = BridgeManager()
    val session = bridgeManager.session

    val sessionState: StateFlow<UnifiedSessionState> = session.state
    val bridgeState: StateFlow<BridgeRuntimeState> = bridgeManager.runtimeState

    private val _uiState = MutableStateFlow(HeadUnitUiState())
    val uiState: StateFlow<HeadUnitUiState> = _uiState.asStateFlow()

    private var usbReceiver: BroadcastReceiver? = null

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

            // Prefer attached physical USB hardware if present; otherwise connect Pixel 9 Pro demo device.
            val physical = hardwareBridge.scanAttachedHardware()
            _uiState.update { it.copy(discoveredHardware = physical) }
            val initialDevice = physical.firstOrNull() ?: SampleDevices.pixel9Pro
            connectDevice(initialDevice)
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

        // Lightweight 1-second media & call duration ticker scoped to ViewModel lifecycle
        viewModelScope.launch {
            while (isActive) {
                delay(1_000L)
                session.advanceMediaSecond()
                session.advanceCallSecond()
            }
        }
    }

    override fun onCleared() {
        usbReceiver?.let { receiver ->
            runCatching { getApplication<Application>().unregisterReceiver(receiver) }
        }
        usbReceiver = null
        super.onCleared()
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
            batteryLevel = 88,
            signalStrength = 4,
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

    fun toggleMotionState() {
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
                session.nextTrack()
                "$assistant: Now playing \"${session.current.media.currentTrack.title}\"."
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
        session.selectRoute(routeId)
        if (focusNav) focusWidget(WidgetId.NAV_MAP, PanelId.LEFT)
    }

    fun togglePlayback() = session.togglePlayback()
    fun nextTrack() = session.nextTrack()
    fun previousTrack() = session.previousTrack()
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
    fun sendQuickReply(reply: String) = session.sendQuickReply(reply)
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
