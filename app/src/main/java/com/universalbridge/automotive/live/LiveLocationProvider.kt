package com.universalbridge.automotive.live

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

data class LiveLocationFix(
    val latitude: Double,
    val longitude: Double,
    val speedMph: Int,
    val bearingDeg: Float,
    val accuracyMeters: Float,
    val provider: String,
)

/**
 * Streams real GPS / Network location and vehicle speed using Android's built-in
 * [LocationManager] (zero Google Play Services requirement — works on phones,
 * tablets, and AOSP Android Automotive OS head units).
 */
class LiveLocationProvider(private val context: Context) {
    private val locationManager =
        context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    private var activeListener: LocationListener? = null

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @SuppressLint("MissingPermission")
    fun startUpdates(onFix: (LiveLocationFix) -> Unit): Boolean {
        if (!hasLocationPermission()) return false
        val lm = locationManager ?: return false
        stopUpdates()

        // Emit freshest known location immediately so map & weather hydrate without waiting for cold GPS lock
        val bestLastKnown = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER,
        ).mapNotNull { provider ->
            runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
        }.maxByOrNull { it.time }

        if (bestLastKnown != null) {
            onFix(bestLastKnown.toFix())
        }

        val listener = LocationListener { location ->
            onFix(location.toFix())
        }
        activeListener = listener

        var registeredAny = false
        for (provider in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
            val enabled = runCatching { lm.isProviderEnabled(provider) }.getOrDefault(false)
            if (enabled) {
                runCatching {
                    lm.requestLocationUpdates(
                        provider,
                        1_500L,
                        2f,
                        listener,
                        Looper.getMainLooper(),
                    )
                    registeredAny = true
                }
            }
        }
        return registeredAny || bestLastKnown != null
    }

    fun stopUpdates() {
        val listener = activeListener ?: return
        activeListener = null
        runCatching { locationManager?.removeUpdates(listener) }
    }

    @Suppress("DEPRECATION")
    suspend fun reverseGeocodeArea(latitude: Double, longitude: Double): String? =
        withContext(Dispatchers.IO) {
            if (!Geocoder.isPresent()) return@withContext null
            runCatching {
                val geocoder = Geocoder(context, Locale.getDefault())
                val addr = geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
                    ?: return@runCatching null
                val locality = addr.locality ?: addr.subAdminArea ?: addr.subLocality
                val admin = addr.adminArea
                listOfNotNull(locality, admin).joinToString(", ").takeIf { it.isNotBlank() }
            }.getOrNull()
        }

    @Suppress("DEPRECATION")
    suspend fun geocodeAddress(query: String): Pair<Double, Double>? =
        withContext(Dispatchers.IO) {
            if (query.isBlank() || !Geocoder.isPresent()) return@withContext null
            runCatching {
                val geocoder = Geocoder(context, Locale.getDefault())
                val match = geocoder.getFromLocationName(query, 1)?.firstOrNull()
                    ?: return@runCatching null
                match.latitude to match.longitude
            }.getOrNull()
        }

    private fun Location.toFix(): LiveLocationFix {
        // Filter sub-2 mph GPS jitter to 0 mph so parked phones don't flicker into motion lockout
        val rawMph = if (hasSpeed()) speed * 2.2369363f else 0f
        val filteredMph = if (rawMph < 2.2f) 0 else rawMph.roundToInt()
        return LiveLocationFix(
            latitude = latitude,
            longitude = longitude,
            speedMph = filteredMph,
            bearingDeg = if (hasBearing()) bearing else 0f,
            accuracyMeters = accuracy,
            provider = provider ?: if (Build.VERSION.SDK_INT >= 31) "fused" else "gps",
        )
    }
}
