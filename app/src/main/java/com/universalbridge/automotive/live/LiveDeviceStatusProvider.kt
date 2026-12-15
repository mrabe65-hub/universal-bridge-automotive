package com.universalbridge.automotive.live

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager

data class LiveDeviceTelemetry(
    val batteryPercent: Int,
    val networkLabel: String,
    val signalBars: Int,
)

/**
 * Reads live device battery percentage and network transport type (Wi-Fi / 5G / Offline)
 * for the head-unit status rail.
 */
class LiveDeviceStatusProvider(private val context: Context) {
    fun readTelemetry(): LiveDeviceTelemetry {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            ?.takeIf { it in 1..100 }
            ?: 85

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val (netLabel, bars) = when {
            caps == null -> "OFF" to 0
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi" to 4
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "5G" to 4
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ETH" to 4
            else -> "LINK" to 3
        }

        return LiveDeviceTelemetry(
            batteryPercent = pct,
            networkLabel = netLabel,
            signalBars = bars,
        )
    }
}
