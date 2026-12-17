package com.universalbridge.automotive.live

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

/**
 * Snapshot of live vehicle telemetry polled from an ELM327 Bluetooth SPP OBD-II adapter.
 */
data class Obd2TelemetrySnapshot(
    val connected: Boolean = false,
    val adapterName: String? = null,
    val rpm: Int? = null,
    val speedMph: Int? = null,
    val coolantTempF: Int? = null,
    val fuelPercent: Int? = null,
    val batteryVolts: Double? = null,
    val updatedAtMs: Long = 0L,
)

/**
 * Real Bluetooth SPP (RFCOMM) ELM327 OBD-II telemetry provider.
 *
 * Automatically locates a paired ELM327 / OBD-II adapter (e.g. OBDLink MX+/LX, Veepeak,
 * BAFX, Carista, generic "OBDII" / "ELM327"), initializes the AT command session, and polls
 * standard Mode 01 PIDs off the main thread on [Dispatchers.IO].
 *
 * Gracefully stays idle (returning `connected = false`) when Bluetooth permission is missing
 * or no OBD-II adapter is paired/powered on, allowing the app to fall back to estimated telemetry.
 */
class Obd2TelemetryProvider(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _telemetry = MutableStateFlow(Obd2TelemetrySnapshot())
    val telemetry: StateFlow<Obd2TelemetrySnapshot> = _telemetry.asStateFlow()

    private var pollingJob: Job? = null

    fun hasBluetoothPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH_CONNECT,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @SuppressLint("MissingPermission")
    fun startPolling() {
        if (pollingJob?.isActive == true) return
        if (!hasBluetoothPermission()) return

        pollingJob = scope.launch {
            while (isActive) {
                val adapter = resolveBluetoothAdapter()
                val targetDevice = adapter?.takeIf { it.isEnabled }
                    ?.let { findPairedObdDevice(it) }

                if (targetDevice == null) {
                    if (_telemetry.value.connected) {
                        _telemetry.value = Obd2TelemetrySnapshot(connected = false)
                    }
                    delay(DISCOVERY_RETRY_MS)
                    continue
                }

                val adapterName = runCatching { targetDevice.name }.getOrNull().orEmpty().ifBlank { "OBD-II" }
                var socket: BluetoothSocket? = null
                try {
                    socket = targetDevice.createRfcommSocketToServiceRecord(SPP_UUID)
                    runCatching { adapter.cancelDiscovery() }
                    socket.connect()

                    val input = socket.inputStream
                    val output = socket.outputStream

                    // Initialize ELM327 session: reset, echo off, linefeeds off, spaces off, auto protocol
                    sendCommand(input, output, "ATZ", waitMs = 600L)
                    sendCommand(input, output, "ATE0")
                    sendCommand(input, output, "ATL0")
                    sendCommand(input, output, "ATS0")
                    sendCommand(input, output, "ATSP0")

                    _telemetry.value = _telemetry.value.copy(
                        connected = true,
                        adapterName = adapterName,
                        updatedAtMs = System.currentTimeMillis(),
                    )

                    var slowCycle = 0
                    while (isActive && socket.isConnected) {
                        val rpm = parseRpmResponse(sendCommand(input, output, "010C"))
                        val speedMph = parseSpeedMphResponse(sendCommand(input, output, "010D"))

                        var coolantF = _telemetry.value.coolantTempF
                        var fuelPct = _telemetry.value.fuelPercent
                        var volts = _telemetry.value.batteryVolts

                        // Poll slower-changing PIDs every 4th cycle (~2s) to keep RPM/Speed responsive
                        if (slowCycle % 4 == 0) {
                            parseCoolantTempFResponse(sendCommand(input, output, "0105"))?.let { coolantF = it }
                            parseFuelLevelPercentResponse(sendCommand(input, output, "012F"))?.let { fuelPct = it }
                            parseBatteryVoltageResponse(sendCommand(input, output, "ATRV"))?.let { volts = it }
                        }
                        slowCycle++

                        _telemetry.value = Obd2TelemetrySnapshot(
                            connected = true,
                            adapterName = adapterName,
                            rpm = rpm ?: _telemetry.value.rpm,
                            speedMph = speedMph ?: _telemetry.value.speedMph,
                            coolantTempF = coolantF,
                            fuelPercent = fuelPct,
                            batteryVolts = volts,
                            updatedAtMs = System.currentTimeMillis(),
                        )

                        delay(POLL_INTERVAL_MS)
                    }
                } catch (_: Throwable) {
                    // Adapter disconnected or out of range; fall back cleanly and retry later
                    _telemetry.value = Obd2TelemetrySnapshot(connected = false)
                } finally {
                    runCatching { socket?.close() }
                }

                delay(RECONNECT_DELAY_MS)
            }
        }
    }

    fun stopPolling() {
        pollingJob?.cancel()
        pollingJob = null
        if (_telemetry.value.connected) {
            _telemetry.value = Obd2TelemetrySnapshot(connected = false)
        }
    }

    private fun resolveBluetoothAdapter(): BluetoothAdapter? {
        val manager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return manager?.adapter
    }

    @SuppressLint("MissingPermission")
    private fun findPairedObdDevice(adapter: BluetoothAdapter): BluetoothDevice? {
        val bonded = runCatching { adapter.bondedDevices }.getOrNull().orEmpty()
        return bonded.firstOrNull { device ->
            val name = runCatching { device.name }.getOrNull().orEmpty()
            isLikelyObdAdapterName(name)
        }
    }

    private fun sendCommand(
        input: InputStream,
        output: OutputStream,
        command: String,
        waitMs: Long = 120L,
    ): String {
        output.write("$command\r".toByteArray(Charsets.US_ASCII))
        output.flush()

        val sb = StringBuilder()
        val deadline = System.currentTimeMillis() + COMMAND_TIMEOUT_MS
        val buf = ByteArray(128)
        if (waitMs > 0) {
            Thread.sleep(waitMs.coerceAtMost(250L))
        }
        while (System.currentTimeMillis() < deadline) {
            if (input.available() > 0) {
                val read = input.read(buf)
                if (read <= 0) break
                val chunk = String(buf, 0, read, Charsets.US_ASCII)
                sb.append(chunk)
                if (chunk.contains('>')) break
            } else {
                Thread.sleep(20L)
            }
        }
        return sb.toString()
    }

    companion object {
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        private const val POLL_INTERVAL_MS = 450L
        private const val DISCOVERY_RETRY_MS = 12_000L
        private const val RECONNECT_DELAY_MS = 6_000L
        private const val COMMAND_TIMEOUT_MS = 1_400L

        private val OBD_NAME_KEYWORDS = listOf(
            "obd",
            "elm327",
            "elm 327",
            "veepeak",
            "obdlink",
            "bafx",
            "carista",
            "vgate",
            "v-link",
            "konnwei",
            "bluedriver",
        )

        fun isLikelyObdAdapterName(deviceName: String?): Boolean {
            val lower = deviceName?.trim()?.lowercase(Locale.US).orEmpty()
            if (lower.isEmpty()) return false
            return OBD_NAME_KEYWORDS.any { lower.contains(it) }
        }

        /**
         * Parses Mode 01 PID 0C (Engine RPM): response `41 0C A B` -> `((A * 256) + B) / 4`.
         */
        fun parseRpmResponse(raw: String): Int? {
            val bytes = extractPidBytes(raw, "410C", expectedDataBytes = 2) ?: return null
            return (((bytes[0] * 256) + bytes[1]) / 4).coerceIn(0, 9_500)
        }

        /**
         * Parses Mode 01 PID 0D (Vehicle Speed km/h -> mph): response `41 0D A`.
         */
        fun parseSpeedMphResponse(raw: String): Int? {
            val bytes = extractPidBytes(raw, "410D", expectedDataBytes = 1) ?: return null
            return (bytes[0] * 0.621371).roundToInt().coerceIn(0, 180)
        }

        /**
         * Parses Mode 01 PID 05 (Engine Coolant Temp °C -> °F): response `41 05 A`, `C = A - 40`.
         */
        fun parseCoolantTempFResponse(raw: String): Int? {
            val bytes = extractPidBytes(raw, "4105", expectedDataBytes = 1) ?: return null
            val celsius = bytes[0] - 40
            return ((celsius * 9.0 / 5.0) + 32.0).roundToInt().coerceIn(-40, 300)
        }

        /**
         * Parses Mode 01 PID 2F (Fuel Tank Level Input %): response `41 2F A`, `pct = A * 100 / 255`.
         */
        fun parseFuelLevelPercentResponse(raw: String): Int? {
            val bytes = extractPidBytes(raw, "412F", expectedDataBytes = 1) ?: return null
            return ((bytes[0] * 100.0) / 255.0).roundToInt().coerceIn(0, 100)
        }

        /**
         * Parses ELM327 `ATRV` battery voltage response (e.g. `"14.2V\r>"` -> `14.2`).
         */
        fun parseBatteryVoltageResponse(raw: String): Double? {
            val match = Regex("""(\d{1,2}\.\d{1,2})\s*[Vv]?""").find(raw) ?: return null
            val volts = match.groupValues[1].toDoubleOrNull() ?: return null
            return volts.takeIf { it in 8.0..18.0 }
        }

        private fun extractPidBytes(
            raw: String,
            headerHex: String,
            expectedDataBytes: Int,
        ): IntArray? {
            val cleaned = raw.uppercase(Locale.US).replace(Regex("[^0-9A-F]"), "")
            val idx = cleaned.indexOf(headerHex)
            if (idx < 0) return null
            val dataStart = idx + headerHex.length
            val neededChars = expectedDataBytes * 2
            if (cleaned.length < dataStart + neededChars) return null
            return IntArray(expectedDataBytes) { i ->
                val hexPair = cleaned.substring(dataStart + i * 2, dataStart + i * 2 + 2)
                hexPair.toIntOrNull(16) ?: return null
            }
        }
    }
}
