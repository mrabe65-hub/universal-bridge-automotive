package com.universalbridge.automotive.hardware

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.universalbridge.automotive.core.model.ConnectedDeviceDescriptor
import com.universalbridge.automotive.core.model.ConnectionTransport
import com.universalbridge.automotive.core.model.DeviceCapabilities

/**
 * Inspects real USB Host accessories and paired Bluetooth devices on an Android
 * tablet or AAOS head unit and converts them into [ConnectedDeviceDescriptor]s
 * for [com.universalbridge.automotive.core.bridge.BridgeManager].
 *
 * Security note: Raw USB enumeration alone does NOT grant verified CarPlay or
 * Android Auto protocol handshakes unless an AOA / iAP2 accessory interface is
 * genuinely advertised by the attached hardware; unverified devices naturally
 * route to FallbackUniversalView.
 */
class HardwareDeviceBridge(private val context: Context) {
    private val usbManager: UsbManager? =
        context.getSystemService(Context.USB_SERVICE) as? UsbManager
    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager

    fun scanAttachedHardware(): List<ConnectedDeviceDescriptor> {
        val discovered = mutableListOf<ConnectedDeviceDescriptor>()
        discovered += scanUsbDevices()
        discovered += scanBondedBluetoothDevices()
        return discovered
    }

    fun scanUsbDevices(): List<ConnectedDeviceDescriptor> {
        val manager = usbManager ?: return emptyList()
        return manager.deviceList.values.map { usb -> usbDeviceToDescriptor(usb) }
    }

    @SuppressLint("MissingPermission")
    fun scanBondedBluetoothDevices(): List<ConnectedDeviceDescriptor> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return emptyList()
        }

        val adapter = bluetoothManager?.adapter ?: return emptyList()
        if (!adapter.isEnabled) return emptyList()

        return adapter.bondedDevices.orEmpty().map { bt ->
            ConnectedDeviceDescriptor(
                id = "bt-${bt.address}",
                name = bt.name ?: "Bluetooth Audio Device",
                model = "Bluetooth Paired Device",
                vendorId = "0x0000",
                productId = "0x0000",
                protocolHints = listOf("bt-hfp", "bt-a2dp"),
                osHint = null,
                osVersion = "Bluetooth Audio Profile",
                transport = ConnectionTransport.BLUETOOTH_HANDOFF,
                batteryLevel = 80,
                signalStrength = 3,
                capabilities = DeviceCapabilities(),
            )
        }
    }

    fun registerUsbListener(
        onAttached: (ConnectedDeviceDescriptor) -> Unit,
        onDetached: () -> Unit,
    ): BroadcastReceiver {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                        val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
                        } else {
                            @Suppress("DEPRECATION")
                            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
                        }
                        if (device != null) {
                            onAttached(usbDeviceToDescriptor(device))
                        }
                    }

                    UsbManager.ACTION_USB_DEVICE_DETACHED -> onDetached()
                }
            }
        }

        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        return receiver
    }

    private fun usbDeviceToDescriptor(usb: UsbDevice): ConnectedDeviceDescriptor {
        val vidHex = "0x%04X".format(usb.vendorId)
        val pidHex = "0x%04X".format(usb.productId)
        val hints = mutableListOf<String>()

        // Android Open Accessory (AOA) standard USB Product IDs (0x2D00..0x2D05)
        if (usb.vendorId == 0x18D1 && usb.productId in 0x2D00..0x2D05) {
            hints += "aoa-2.0"
        }

        // Check USB interfaces for Apple iAP2 vendor-specific subclass (0xF0 / 0x01)
        for (i in 0 until usb.interfaceCount) {
            val iface = usb.getInterface(i)
            if (usb.vendorId == 0x05AC && iface.interfaceClass == 0xFF && iface.interfaceSubclass == 0xF0) {
                hints += "iap2"
                break
            }
        }

        val displayName = usb.productName?.takeIf { it.isNotBlank() }
            ?: usb.manufacturerName?.takeIf { it.isNotBlank() }
            ?: "USB Accessory ($vidHex)"

        return ConnectedDeviceDescriptor(
            id = "usb-${usb.deviceId}-$vidHex-$pidHex",
            name = displayName,
            model = usb.manufacturerName ?: "USB Host Device",
            vendorId = vidHex,
            productId = pidHex,
            protocolHints = hints,
            osHint = null,
            osVersion = "USB Host Enumeration",
            transport = ConnectionTransport.USB_C,
            batteryLevel = 90,
            signalStrength = 4,
            capabilities = DeviceCapabilities(
                wirelessProjection = false,
                voiceAssistant = hints.isNotEmpty(),
                wideScreenSplit = true,
                hapticFeedback = true,
            ),
        )
    }
}
