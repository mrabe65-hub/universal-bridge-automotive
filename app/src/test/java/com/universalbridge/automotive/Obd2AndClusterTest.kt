package com.universalbridge.automotive

import com.universalbridge.automotive.core.model.DriveMode
import com.universalbridge.automotive.core.state.UnifiedSessionStore
import com.universalbridge.automotive.live.LiveWeatherAndRoutingRepository
import com.universalbridge.automotive.live.Obd2TelemetryProvider
import com.universalbridge.automotive.ui.widgets.estimateGearIndicator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class Obd2AndClusterTest {

    @Test
    fun obdAdapterNameDetectionMatchesCommonAdapters() {
        assertTrue(Obd2TelemetryProvider.isLikelyObdAdapterName("OBDLink MX+"))
        assertTrue(Obd2TelemetryProvider.isLikelyObdAdapterName("Veepeak OBDCheck BLE"))
        assertTrue(Obd2TelemetryProvider.isLikelyObdAdapterName("OBDII"))
        assertTrue(Obd2TelemetryProvider.isLikelyObdAdapterName("BAFX Products ELM327"))
        assertFalse(Obd2TelemetryProvider.isLikelyObdAdapterName("Pixel 9 Pro"))
        assertFalse(Obd2TelemetryProvider.isLikelyObdAdapterName(""))
        assertFalse(Obd2TelemetryProvider.isLikelyObdAdapterName(null))
    }

    @Test
    fun obdMode01PidParsersDecodeRpmSpeedCoolantFuelAndVoltage() {
        // 41 0C 1A F8 -> ((0x1A * 256) + 0xF8) / 4 = 6904 / 4 = 1726 RPM
        assertEquals(1726, Obd2TelemetryProvider.parseRpmResponse("41 0C 1A F8\r>"))
        assertEquals(1726, Obd2TelemetryProvider.parseRpmResponse("410C1AF8>"))
        assertNull(Obd2TelemetryProvider.parseRpmResponse("NO DATA>"))

        // 41 0D 64 -> 100 km/h * 0.621371 = 62 mph
        assertEquals(62, Obd2TelemetryProvider.parseSpeedMphResponse("41 0D 64\r>"))

        // 41 05 82 -> 0x82 = 130 -> 90°C -> 194°F
        assertEquals(194, Obd2TelemetryProvider.parseCoolantTempFResponse("41 05 82\r>"))

        // 41 2F 80 -> 128 * 100 / 255 = 50%
        assertEquals(50, Obd2TelemetryProvider.parseFuelLevelPercentResponse("41 2F 80\r>"))

        // ATRV -> 14.3V
        assertEquals(14.3, Obd2TelemetryProvider.parseBatteryVoltageResponse("14.3V\r>")!!, 0.01)
        assertNull(Obd2TelemetryProvider.parseBatteryVoltageResponse("ERR>"))
    }

    @Test
    fun instrumentClusterGearIndicatorReflectsSpeedAndDriveMode() {
        assertEquals("P", estimateGearIndicator(0, DriveMode.NORMAL))
        assertEquals("D1", estimateGearIndicator(8, DriveMode.NORMAL))
        assertEquals("D4", estimateGearIndicator(45, DriveMode.ECO))
        assertEquals("D6", estimateGearIndicator(72, DriveMode.NORMAL))
        assertEquals("S3", estimateGearIndicator(30, DriveMode.SPORT))
        assertEquals("S6", estimateGearIndicator(75, DriveMode.SPORT))
    }

    @Test
    fun sessionStoreAppliesLiveObd2AndPreservesItAcrossDriveModeChanges() {
        val store = UnifiedSessionStore()
        store.applyObd2Telemetry(
            connected = true,
            adapterName = "OBDLink MX+",
            rpm = 2450,
            speedMph = 58,
            coolantTempF = 198,
            fuelPercent = 60,
            batteryVolts = 14.4,
        )

        val afterObd = store.current
        assertTrue(afterObd.vehicle.obdConnected)
        assertEquals("OBDLink MX+", afterObd.vehicle.obdAdapterName)
        assertEquals(2450, afterObd.vehicle.engineRpm)
        assertEquals(58, afterObd.navigation.speedMph)
        assertEquals(198, afterObd.vehicle.coolantTempF)
        assertEquals(60, afterObd.vehicle.fuelPercent)
        assertEquals(14.4, afterObd.vehicle.batteryVolts, 0.01)

        // Changing drive mode should not overwrite real OBD-II RPM/coolant
        store.setDriveMode(DriveMode.SPORT)
        assertEquals(DriveMode.SPORT, store.current.vehicle.driveMode)
        assertEquals(2450, store.current.vehicle.engineRpm)
        assertEquals(198, store.current.vehicle.coolantTempF)
    }

    @Test
    fun liveMediaSessionDeduplicatesIdenticalUpdates() {
        val store = UnifiedSessionStore()
        store.updateLiveMediaSession(
            isLive = true,
            appName = "YouTube Music",
            title = "Midnight City",
            artist = "M83",
            album = "Hurry Up",
            durationSec = 243,
            elapsedSec = 42,
            isPlaying = true,
        )
        val firstSnapshot = store.state.value
        store.updateLiveMediaSession(
            isLive = true,
            appName = "YouTube Music",
            title = "Midnight City",
            artist = "M83",
            album = "Hurry Up",
            durationSec = 243,
            elapsedSec = 42,
            isPlaying = true,
        )
        assertSame(firstSnapshot, store.state.value)
    }

    @Test
    fun routingRepositorySupportsConfigurableOsrmBaseUrlAndCacheClear() {
        val original = LiveWeatherAndRoutingRepository.osrmBaseUrl
        try {
            LiveWeatherAndRoutingRepository.osrmBaseUrl = "https://osrm.example.internal"
            assertEquals("https://osrm.example.internal", LiveWeatherAndRoutingRepository.osrmBaseUrl)
            LiveWeatherAndRoutingRepository.clearCaches()
        } finally {
            LiveWeatherAndRoutingRepository.osrmBaseUrl = original
        }
    }
}
