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
import android.os.HandlerThread
import android.os.Looper
import androidx.core.content.ContextCompat
import com.universalbridge.automotive.core.navigation.GpsDriftFilter
import com.universalbridge.automotive.core.navigation.RawGpsSample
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
 * Streams stabilized GPS / Fused location and vehicle speed using Android's built-in
 * [LocationManager] (zero Google Play Services requirement — works on phones,
 * tablets, and AOSP Android Automotive OS head units).
 *
 * Runs location callbacks and [GpsDriftFilter] processing on a dedicated background
 * [HandlerThread] so GPS filtering never blocks the UI thread.
 */
class LiveLocationProvider(private val context: Context) {
    private val locationManager =
        context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    private val driftFilter = GpsDriftFilter()
    private var gpsThread: HandlerThread? = null
    private var activeListener: LocationListener? = null
    private var activeCallback: ((LiveLocationFix) -> Unit)? = null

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

        // Keep already-running GPS stream intact on ON_RESUME to avoid injecting stale cached fixes
        if (activeListener != null) {
            activeCallback = onFix
            return true
        }

        activeCallback = onFix
        driftFilter.reset()

        // Prefer freshest accurate high-precision last-known location for instant cold-start hydration
        val candidateProviders = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
        }
        val bestLastKnown = candidateProviders
            .mapNotNull { provider -> runCatching { lm.getLastKnownLocation(provider) }.getOrNull() }
            .filter { loc -> System.currentTimeMillis() - loc.time <= 10 * 60 * 1_000L }
            .minByOrNull { loc ->
                val providerPenalty = if (loc.provider == LocationManager.GPS_PROVIDER || loc.provider == "fused") 0f else 100f
                loc.accuracy + providerPenalty
            }

        if (bestLastKnown != null) {
            processLocation(bestLastKnown)
        }

        val listener = LocationListener { location ->
            processLocation(location)
        }
        activeListener = listener

        val workerThread = HandlerThread("UniversalBridgeGps").apply { start() }
        gpsThread = workerThread
        val gpsLooper = workerThread.looper ?: Looper.getMainLooper()

        var registeredHighPrecision = false
        val primaryProviders = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                runCatching { lm.hasProvider(LocationManager.FUSED_PROVIDER) }.getOrDefault(false)
            ) {
                add(LocationManager.FUSED_PROVIDER)
            }
            add(LocationManager.GPS_PROVIDER)
        }

        for (provider in primaryProviders) {
            val enabled = runCatching { lm.isProviderEnabled(provider) }.getOrDefault(false)
            if (enabled) {
                runCatching {
                    lm.requestLocationUpdates(
                        provider,
                        1_000L,
                        1f,
                        listener,
                        gpsLooper,
                    )
                    registeredHighPrecision = true
                }
            }
        }

        // Only register coarse Network provider as cold-start backup; GpsDriftFilter automatically
        // suppresses network fixes whenever GPS/Fused has reported within the last 12 seconds.
        val networkEnabled = runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)
        var registeredNetwork = false
        if (networkEnabled) {
            runCatching {
                lm.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER,
                    5_000L,
                    15f,
                    listener,
                    gpsLooper,
                )
                registeredNetwork = true
            }
        }

        return registeredHighPrecision || registeredNetwork || bestLastKnown != null
    }

    fun stopUpdates() {
        val listener = activeListener
        activeListener = null
        activeCallback = null
        if (listener != null) {
            runCatching { locationManager?.removeUpdates(listener) }
        }
        gpsThread?.let { thread ->
            runCatching { thread.quitSafely() }
        }
        gpsThread = null
        driftFilter.reset()
    }

    private fun processLocation(location: Location) {
        val rawMph = if (location.hasSpeed()) location.speed * 2.2369363f else 0f
        // Filter sub-2.5 mph GPS jitter to 0 mph so stopped vehicles don't drift
        val filteredMph = if (rawMph < 2.5f) 0 else rawMph.roundToInt()
        val sample = RawGpsSample(
            latitude = location.latitude,
            longitude = location.longitude,
            speedMph = filteredMph,
            bearingDeg = if (location.hasBearing()) location.bearing else 0f,
            accuracyMeters = location.accuracy,
            provider = location.provider ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "fused" else "gps",
            timestampMs = location.time.takeIf { it > 0L } ?: System.currentTimeMillis(),
        )
        val stabilized = driftFilter.filter(sample) ?: return
        activeCallback?.invoke(
            LiveLocationFix(
                latitude = stabilized.latitude,
                longitude = stabilized.longitude,
                speedMph = stabilized.speedMph,
                bearingDeg = stabilized.bearingDeg,
                accuracyMeters = stabilized.accuracyMeters,
                provider = stabilized.provider,
            ),
        )
    }

    @Suppress("DEPRECATION")
    suspend fun reverseGeocodeArea(latitude: Double, longitude: Double): String? =
        withContext(Dispatchers.IO) {
            if (!Geocoder.isPresent()) return@withContext null
            runCatching {
                val geocoder = Geocoder(context, Locale.getDefault())
                val addr = geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
                    ?: return@withContext null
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
                    ?: return@withContext null
                match.latitude to match.longitude
            }.getOrNull()
        }
}
