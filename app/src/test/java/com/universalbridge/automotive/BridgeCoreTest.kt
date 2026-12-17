package com.universalbridge.automotive

import com.universalbridge.automotive.core.bridge.BridgeManager
import com.universalbridge.automotive.core.detection.PlatformDetector
import com.universalbridge.automotive.core.fixtures.SampleDevices
import com.universalbridge.automotive.core.model.LifecycleStage
import com.universalbridge.automotive.core.model.PanelId
import com.universalbridge.automotive.core.model.PlatformType
import com.universalbridge.automotive.core.model.WidgetId
import com.universalbridge.automotive.core.state.UnifiedSessionStore
import com.universalbridge.automotive.core.views.AndroidAutoView
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class BridgeCoreTest {
    @Test
    fun `detectPlatform classifies Android with normalized vendor ID, strongest protocol, and fixed clock`() {
        val fixed = Instant.parse("2026-12-15T12:00:00Z")
        val res = PlatformDetector.detectPlatform(SampleDevices.pixel9Pro) { fixed }

        assertEquals(PlatformType.ANDROID, res.platform)
        assertEquals(1.0, res.confidence, 0.001)
        assertFalse(res.conflictDetected)
        assertEquals("Android Auto Projection (AAP)", res.matchedProtocol)
        assertEquals(3, res.matchedSignals.size)
        assertEquals("2026-12-15T12:00:00Z", res.detectedAtIso)
    }

    @Test
    fun `detectPlatform classifies iOS with strongest AirPlay CarPlay handshake`() {
        val res = PlatformDetector.detectPlatform(SampleDevices.iphone16Pro)

        assertEquals(PlatformType.IOS, res.platform)
        assertEquals(1.0, res.confidence, 0.001)
        assertFalse(res.conflictDetected)
        assertEquals("CarPlay Wireless (AirPlay 2)", res.matchedProtocol)
        assertEquals(3, res.matchedSignals.size)
    }

    @Test
    fun `normalizeVendorId handles mixed case and missing prefix`() {
        assertEquals("0x05AC", PlatformDetector.normalizeVendorId("0x05ac"))
        assertEquals("0x18D1", PlatformDetector.normalizeVendorId("0X18d1"))
        assertEquals("0x04E8", PlatformDetector.normalizeVendorId(" 04e8 "))
    }

    @Test
    fun `vendor-only Bluetooth audio does not route to projection without handshake`() {
        val samsungBt = SampleDevices.genericBluetooth.copy(
            vendorId = "0x04E8",
            osHint = "Android",
            osVersion = "Android 15",
        )
        val res = PlatformDetector.detectPlatform(samsungBt)
        assertEquals(PlatformType.UNKNOWN, res.platform)
        assertEquals(0.0, res.confidence, 0.001)
        assertFalse(res.conflictDetected)
    }

    @Test
    fun `whole-word OS matching avoids BIOS and radios false positives`() {
        val bios = SampleDevices.genericBluetooth.copy(osVersion = "Car Radio BIOS 2.1")
        assertTrue(PlatformDetector.detectPlatform(bios).matchedSignals.isEmpty())

        val radios = SampleDevices.pixel9Pro.copy(osVersion = "Android 15 (radios fw 2.1)")
        val res = PlatformDetector.detectPlatform(radios)
        assertEquals(PlatformType.ANDROID, res.platform)
        assertFalse(res.conflictDetected)
        assertEquals(1.0, res.confidence, 0.001)
    }

    @Test
    fun `conflicting Apple vendor and Android protocols safely fall back to UNKNOWN`() {
        val spoofed = SampleDevices.iphone16Pro.copy(
            protocolHints = listOf("aoa-2.0", "androidauto-projection"),
            osHint = "Android",
            osVersion = "Android 15",
        )
        val res = PlatformDetector.detectPlatform(spoofed)
        assertTrue(res.conflictDetected)
        assertEquals(PlatformType.UNKNOWN, res.platform)
        assertEquals(0.0, res.confidence, 0.001)
    }

    @Test
    fun `removing widget earlier in stack preserves active widget`() {
        val store = UnifiedSessionStore()
        assertEquals(WidgetId.VEHICLE_INFO, store.swipePanelStack(PanelId.LEFT, directionUp = true))
        assertTrue(store.removeWidgetFromStack(PanelId.LEFT, WidgetId.NAV_MAP))

        val left = store.current.leftStack
        assertEquals(listOf(WidgetId.VEHICLE_INFO, WidgetId.WEATHER_ROAD), left.widgets)
        assertEquals(0, left.activeIndex)
        assertEquals(WidgetId.VEHICLE_INFO, left.activeWidget)
    }

    @Test
    fun `reordering stack preserves currently focused widget`() {
        val store = UnifiedSessionStore()
        store.swipePanelStack(PanelId.LEFT, directionUp = true) // VEHICLE_INFO
        assertTrue(store.reorderWidgetInStack(PanelId.LEFT, WidgetId.WEATHER_ROAD, -1))
        assertEquals(WidgetId.VEHICLE_INFO, store.current.leftStack.activeWidget)
    }

    @Test
    fun `cross-panel uniqueness moves widgets and prevents emptying opposite panel`() {
        val store = UnifiedSessionStore()
        assertTrue(store.addWidgetToStack(PanelId.LEFT, WidgetId.MEDIA_PLAYER))
        assertTrue(WidgetId.MEDIA_PLAYER in store.current.leftStack.widgets)
        assertFalse(WidgetId.MEDIA_PLAYER in store.current.rightStack.widgets)

        assertTrue(store.removeWidgetFromStack(PanelId.RIGHT, WidgetId.CALENDAR_AGENDA))
        assertEquals(listOf(WidgetId.COMMS_HUB), store.current.rightStack.widgets)

        // Cannot move sole widget off right panel
        assertFalse(store.addWidgetToStack(PanelId.LEFT, WidgetId.COMMS_HUB))
        assertEquals(listOf(WidgetId.COMMS_HUB), store.current.rightStack.widgets)
    }

    @Test
    fun `motion lockout disables stack edits when speedMph is positive while keeping swipes active`() {
        val store = UnifiedSessionStore()
        store.setSpeedMph(42)
        assertTrue(store.current.isMotionLocked)

        assertFalse(store.addWidgetToStack(PanelId.LEFT, WidgetId.CLIMATE_WIDGET))
        assertFalse(store.removeWidgetFromStack(PanelId.LEFT, WidgetId.WEATHER_ROAD))
        assertFalse(store.reorderWidgetInStack(PanelId.LEFT, WidgetId.VEHICLE_INFO, -1))
        assertFalse(store.resetPanelStacks())

        assertEquals(WidgetId.VEHICLE_INFO, store.swipePanelStack(PanelId.LEFT, directionUp = true))

        store.setSpeedMph(0)
        assertFalse(store.current.isMotionLocked)
        assertTrue(store.addWidgetToStack(PanelId.LEFT, WidgetId.CLIMATE_WIDGET))
    }

    @Test
    fun `BridgeManager preserves session and stacks across Android to iOS hot-swap`() = runTest {
        val bridge = BridgeManager()
        val android = bridge.connectDevice(SampleDevices.pixel9Pro)
        assertEquals("AndroidAutoView", android.viewSnapshot.moduleId)

        bridge.session.selectRoute("fuel-stop")
        bridge.session.nextTrack()
        bridge.session.adjustDriverTemp(-3)
        bridge.session.swipePanelStack(PanelId.LEFT, directionUp = true)
        bridge.session.addWidgetToStack(PanelId.RIGHT, WidgetId.CLIMATE_WIDGET)

        val ios = bridge.connectDevice(SampleDevices.iphone16Pro)
        assertEquals("AndroidAutoView", ios.handoffFromModule)
        assertEquals("CarPlayView", ios.viewSnapshot.moduleId)
        assertEquals("Shell Gas & Convenience", ios.viewSnapshot.destination)
        assertEquals(67, ios.viewSnapshot.driverTempF)
        assertEquals(WidgetId.VEHICLE_INFO, ios.viewSnapshot.leftStack.activeWidget)
        assertEquals(WidgetId.CLIMATE_WIDGET, ios.viewSnapshot.rightStack.activeWidget)
    }

    @Test
    fun `gas vehicle telemetry updates RPM and instant MPG with speed and migrates legacy EV_TELEMETRY token`() {
        val store = UnifiedSessionStore()
        assertEquals(74, store.current.vehicle.fuelPercent)
        assertEquals(750, store.current.vehicle.engineRpm)
        assertTrue(store.current.communications.messages.size >= 6)

        store.setSpeedMph(55)
        assertTrue(store.current.vehicle.engineRpm > 2_000)
        assertTrue(store.current.vehicle.instantMpg > 25.0)

        assertEquals(
            WidgetId.VEHICLE_INFO,
            com.universalbridge.automotive.data.PreferencesRepository.decodeWidgetToken("EV_TELEMETRY"),
        )
    }

    @Test
    fun `BridgeManager keeps existing view mounted when replacement loader fails`() = runTest {
        val bridge = BridgeManager()
        bridge.connectDevice(SampleDevices.pixel9Pro)
        bridge.registerModule(PlatformType.IOS) {
            throw IllegalStateException("simulated bundle failure")
        }

        val failed = runCatching { bridge.connectDevice(SampleDevices.iphone16Pro) }
        assertTrue(failed.isFailure)
        assertEquals("AndroidAutoView", bridge.getActiveView()?.moduleId)
        assertNotNull(bridge.getCurrentSnapshot())
        assertTrue(bridge.getEventLog().any { it.stage == LifecycleStage.ERROR })
    }

    @Test
    fun `BridgeManager serializes concurrent connectDevice calls cleanly`() = runTest {
        val bridge = BridgeManager()
        var androidUnmounts = 0
        bridge.registerModule(PlatformType.ANDROID) {
            delay(20)
            object : com.universalbridge.automotive.core.views.UniversalCarView by AndroidAutoView() {
                private val delegate = AndroidAutoView()
                override fun mount(
                    session: UnifiedSessionStore,
                    detection: com.universalbridge.automotive.core.model.PlatformDetectionResult,
                ) = delegate.mount(session, detection)

                override fun render() = delegate.render()
                override fun unmount() {
                    androidUnmounts += 1
                    delegate.unmount()
                }
            }
        }

        val outcomes = listOf(
            async { bridge.connectDevice(SampleDevices.pixel9Pro) },
            async { bridge.connectDevice(SampleDevices.iphone16Pro) },
        ).awaitAll()

        assertEquals("AndroidAutoView", outcomes[0].viewSnapshot.moduleId)
        assertEquals("CarPlayView", outcomes[1].viewSnapshot.moduleId)
        assertEquals("AndroidAutoView", outcomes[1].handoffFromModule)
        assertEquals(1, androidUnmounts)
        assertEquals(1, bridge.getEventLog().count { it.stage == LifecycleStage.HANDOFF })
    }

    @Test
    fun `BridgeManager aborts in-flight connect if disconnectDevice is called during load`() = runTest {
        val bridge = BridgeManager()
        val gate = CompletableDeferred<Unit>()
        bridge.registerModule(PlatformType.ANDROID) {
            gate.await()
            AndroidAutoView()
        }

        val pending = async { runCatching { bridge.connectDevice(SampleDevices.pixel9Pro) } }
        delay(5)
        bridge.disconnectDevice()
        gate.complete(Unit)

        assertTrue(pending.await().isFailure)
        assertNull(bridge.getActiveView())
    }

    @Test
    fun `BridgeManager caps lifecycle log size and uses injected clock`() = runTest {
        var sec = 0L
        val bridge = BridgeManager(
            clock = { Instant.parse("2026-12-15T12:00:00Z").plusSeconds(sec++) },
            maxEventLogSize = 5,
        )
        bridge.connectDevice(SampleDevices.pixel9Pro)
        bridge.connectDevice(SampleDevices.iphone16Pro)

        val log = bridge.getEventLog()
        assertEquals(5, log.size)
        assertTrue(log.all { it.timestampIso.startsWith("2026-12-15T12:00:") })
    }
}
