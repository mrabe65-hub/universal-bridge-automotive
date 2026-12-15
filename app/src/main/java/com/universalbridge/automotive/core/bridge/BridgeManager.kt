package com.universalbridge.automotive.core.bridge

import com.universalbridge.automotive.core.detection.PlatformDetector
import com.universalbridge.automotive.core.model.BridgeLifecycleEvent
import com.universalbridge.automotive.core.model.ConnectedDeviceDescriptor
import com.universalbridge.automotive.core.model.LifecycleStage
import com.universalbridge.automotive.core.model.PlatformDetectionResult
import com.universalbridge.automotive.core.model.PlatformType
import com.universalbridge.automotive.core.model.ViewRenderSnapshot
import com.universalbridge.automotive.core.state.UnifiedSessionStore
import com.universalbridge.automotive.core.views.AndroidAutoView
import com.universalbridge.automotive.core.views.CarPlayView
import com.universalbridge.automotive.core.views.FallbackUniversalView
import com.universalbridge.automotive.core.views.UniversalCarView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.util.concurrent.atomic.AtomicLong

typealias ViewModuleLoader = suspend () -> UniversalCarView

data class BridgeConnectionOutcome(
    val detection: PlatformDetectionResult,
    val viewSnapshot: ViewRenderSnapshot,
    val handoffFromModule: String?,
)

data class BridgeRuntimeState(
    val activeModuleId: String? = null,
    val activeDetection: PlatformDetectionResult? = null,
    val lastSnapshot: ViewRenderSnapshot? = null,
    val events: List<BridgeLifecycleEvent> = emptyList(),
)

/**
 * Coordinates device detection, serialized coroutine-safe connection handoffs,
 * load-before-unmount view swaps, bounded lifecycle auditing, and session preservation.
 */
class BridgeManager(
    val session: UnifiedSessionStore = UnifiedSessionStore(),
    private val clock: () -> Instant = { Instant.now() },
    maxEventLogSize: Int = 200,
) {
    private val maxLogSize = maxEventLogSize.coerceAtLeast(1)
    private val loaders = mutableMapOf<PlatformType, ViewModuleLoader>(
        PlatformType.ANDROID to { AndroidAutoView() },
        PlatformType.IOS to { CarPlayView() },
        PlatformType.UNKNOWN to { FallbackUniversalView() },
    )

    private val connectMutex = Mutex()
    private val disconnectEpoch = AtomicLong(0L)
    private var nextEventId = 1L
    private val eventBuffer = ArrayDeque<BridgeLifecycleEvent>()

    private var activeView: UniversalCarView? = null
    private var activeDetection: PlatformDetectionResult? = null

    private val _runtimeState = MutableStateFlow(BridgeRuntimeState())
    val runtimeState: StateFlow<BridgeRuntimeState> = _runtimeState.asStateFlow()

    fun registerModule(platform: PlatformType, loader: ViewModuleLoader) {
        loaders[platform] = loader
    }

    suspend fun connectDevice(device: ConnectedDeviceDescriptor): BridgeConnectionOutcome {
        val capturedEpoch = disconnectEpoch.get()
        return connectMutex.withLock {
            check(capturedEpoch == disconnectEpoch.get()) {
                "Connection aborted because disconnectDevice() was called."
            }

            recordEvent(
                LifecycleStage.SCAN,
                "Detected ${device.transport.displayLabel} link from \"${device.name}\" (${device.model})",
            )

            val detection = PlatformDetector.detectPlatform(device, clock)
            recordEvent(
                LifecycleStage.DETECT,
                "detectPlatform() -> ${detection.platform.name} (${(detection.confidence * 100).toInt()}%) via ${detection.matchedProtocol}",
            )

            val resolvedPlatform = if (loaders.containsKey(detection.platform)) {
                detection.platform
            } else {
                PlatformType.UNKNOWN
            }

            if (resolvedPlatform == PlatformType.UNKNOWN) {
                recordEvent(
                    LifecycleStage.FALLBACK,
                    if (detection.conflictDetected) {
                        "Conflicting platform signals detected; routing safely to FallbackUniversalView"
                    } else {
                        "No verified projection handshake matched; routing to FallbackUniversalView"
                    },
                )
            } else {
                recordEvent(
                    LifecycleStage.ROUTE,
                    "Routing ${resolvedPlatform.name} session to specialized UI module",
                )
            }

            // Load replacement module BEFORE unmounting the active view so a
            // load failure never leaves the head unit dangling or unmounted.
            val loader = requireNotNull(loaders[resolvedPlatform])
            val nextView = try {
                loader()
            } catch (err: Throwable) {
                recordEvent(
                    LifecycleStage.ERROR,
                    "Failed to load module for ${resolvedPlatform.name}: ${err.message ?: err::class.simpleName}",
                )
                throw err
            }

            check(capturedEpoch == disconnectEpoch.get()) {
                "Connection aborted because disconnectDevice() was called during module load."
            }

            recordEvent(
                LifecycleStage.MODULE_LOAD,
                "Loaded ${nextView.moduleId} (${nextView.displayName})",
            )

            var handoffFromModule: String? = null
            activeView?.let { prev ->
                handoffFromModule = prev.moduleId
                activeView = null
                activeDetection = null
                prev.unmount()
                recordEvent(
                    LifecycleStage.HANDOFF,
                    "Unmounted $handoffFromModule; preserved navigation, media, climate & dual-panel stacks",
                )
            }

            val snapshot = nextView.mount(session, detection)
            activeView = nextView
            activeDetection = detection

            recordEvent(
                LifecycleStage.MOUNT,
                "Mounted ${nextView.moduleId} (${snapshot.layoutStyle.id})",
            )
            publishState(snapshot)

            BridgeConnectionOutcome(
                detection = detection,
                viewSnapshot = snapshot,
                handoffFromModule = handoffFromModule,
            )
        }
    }

    fun disconnectDevice() {
        disconnectEpoch.incrementAndGet()
        val prev = activeView
        activeView = null
        activeDetection = null
        if (prev != null) {
            prev.unmount()
            recordEvent(
                LifecycleStage.DISCONNECT,
                "Disconnected device and cleanly tore down ${prev.moduleId}",
            )
        }
        publishState(null)
    }

    fun getActiveView(): UniversalCarView? = activeView

    fun getActiveDetection(): PlatformDetectionResult? = activeDetection

    fun getCurrentSnapshot(): ViewRenderSnapshot? = activeView?.render()

    fun getEventLog(): List<BridgeLifecycleEvent> = eventBuffer.toList()

    fun logCustomEvent(stage: LifecycleStage, message: String) {
        recordEvent(stage, message)
        publishState(activeView?.render())
    }

    fun clearEventLog() {
        eventBuffer.clear()
        publishState(activeView?.render())
    }

    private fun recordEvent(stage: LifecycleStage, message: String) {
        eventBuffer.addLast(
            BridgeLifecycleEvent(
                id = nextEventId++,
                timestampIso = clock().toString(),
                stage = stage,
                message = message,
            ),
        )
        while (eventBuffer.size > maxLogSize) {
            eventBuffer.removeFirst()
        }
    }

    private fun publishState(snapshot: ViewRenderSnapshot?) {
        _runtimeState.value = BridgeRuntimeState(
            activeModuleId = activeView?.moduleId,
            activeDetection = activeDetection,
            lastSnapshot = snapshot,
            events = eventBuffer.toList().asReversed(),
        )
    }
}
