package com.universalbridge.automotive.core.fixtures

import com.universalbridge.automotive.core.model.ConnectedDeviceDescriptor
import com.universalbridge.automotive.core.model.ConnectionTransport
import com.universalbridge.automotive.core.model.DeviceCapabilities

object SampleDevices {
    val pixel9Pro = ConnectedDeviceDescriptor(
        id = "dev-pixel-9-pro",
        name = "Alex's Pixel 9 Pro",
        model = "Google Pixel 9 Pro",
        vendorId = "0x18D1",
        productId = "0x4EE7",
        protocolHints = listOf("aoa-2.0", "androidauto-projection", "aap-wifi"),
        osHint = "Android",
        osVersion = "Android 15",
        transport = ConnectionTransport.WIRELESS_WIFI_DIRECT,
        batteryLevel = 84,
        signalStrength = 4,
        capabilities = DeviceCapabilities(
            wirelessProjection = true,
            voiceAssistant = true,
            wideScreenSplit = true,
            hapticFeedback = true,
        ),
    )

    val iphone16Pro = ConnectedDeviceDescriptor(
        id = "dev-iphone-16-pro",
        name = "Maya's iPhone 16 Pro",
        model = "Apple iPhone 16 Pro",
        vendorId = "0x05AC",
        productId = "0x12A8",
        protocolHints = listOf("iap2", "carplay-airplay", "mfi-auth"),
        osHint = "iOS",
        osVersion = "iOS 18.4",
        transport = ConnectionTransport.USB_C,
        batteryLevel = 92,
        signalStrength = 4,
        capabilities = DeviceCapabilities(
            wirelessProjection = true,
            voiceAssistant = true,
            wideScreenSplit = true,
            hapticFeedback = true,
        ),
    )

    val galaxyS25 = ConnectedDeviceDescriptor(
        id = "dev-galaxy-s25",
        name = "Sam's Galaxy S25 Ultra",
        model = "Samsung Galaxy S25 Ultra",
        vendorId = "0x04E8",
        productId = "0x6860",
        protocolHints = listOf("aoa-2.0", "androidauto-projection"),
        osHint = "Android",
        osVersion = "Android 15 · One UI 7",
        transport = ConnectionTransport.USB_C,
        batteryLevel = 76,
        signalStrength = 3,
        capabilities = DeviceCapabilities(
            wirelessProjection = true,
            voiceAssistant = true,
            wideScreenSplit = true,
            hapticFeedback = true,
        ),
    )

    val genericBluetooth = ConnectedDeviceDescriptor(
        id = "dev-generic-bt",
        name = "Legacy Audio Player",
        model = "Generic BT HFP/A2DP",
        vendorId = "0x0000",
        productId = "0x0001",
        protocolHints = listOf("bt-hfp", "bt-a2dp"),
        osHint = "RTOS",
        osVersion = "Embedded RTOS",
        transport = ConnectionTransport.BLUETOOTH_HANDOFF,
        batteryLevel = 61,
        signalStrength = 2,
        capabilities = DeviceCapabilities(),
    )

    val all: List<ConnectedDeviceDescriptor> = listOf(
        pixel9Pro,
        iphone16Pro,
        galaxyS25,
        genericBluetooth,
    )
}
