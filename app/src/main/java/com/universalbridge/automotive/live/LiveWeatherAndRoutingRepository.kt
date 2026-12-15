package com.universalbridge.automotive.live

import com.universalbridge.automotive.core.model.GeoPointData
import com.universalbridge.automotive.core.model.WeatherForecastSlot
import com.universalbridge.automotive.core.model.WeatherState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

data class LiveRouteResult(
    val distanceMiles: Double,
    val etaMinutes: Int,
    val polylinePoints: List<GeoPointData>,
)

/**
 * Fetches free, no-API-key live weather from Open-Meteo and free road routing
 * geometry from the public OSRM demo server using built-in [HttpURLConnection].
 */
object LiveWeatherAndRoutingRepository {
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 8_000

    suspend fun fetchLiveWeather(
        latitude: Double,
        longitude: Double,
        locationName: String,
    ): WeatherState? = withContext(Dispatchers.IO) {
        val url = String.format(
            Locale.US,
            "https://api.open-meteo.com/v1/forecast?latitude=%.5f&longitude=%.5f" +
                "&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m,wind_direction_10m,visibility" +
                "&hourly=temperature_2m&temperature_unit=fahrenheit&wind_speed_unit=mph&timezone=auto&forecast_days=2",
            latitude,
            longitude,
        )
        runCatching {
            val body = httpGet(url)
            parseOpenMeteoWeather(
                jsonText = body,
                locationName = locationName,
                updatedAtLabel = LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm a")),
            )
        }.getOrNull()
    }

    suspend fun fetchDrivingRoute(
        originLat: Double,
        originLon: Double,
        destLat: Double,
        destLon: Double,
    ): LiveRouteResult? = withContext(Dispatchers.IO) {
        val url = String.format(
            Locale.US,
            "https://router.project-osrm.org/route/v1/driving/%.5f,%.5f;%.5f,%.5f?overview=simplified&geometries=geojson",
            originLon,
            originLat,
            destLon,
            destLat,
        )
        runCatching {
            val body = httpGet(url)
            parseOsrmRoute(body)
        }.getOrNull()
    }

    /**
     * Pure JSON parser for Open-Meteo responses (unit-tested without network).
     */
    fun parseOpenMeteoWeather(
        jsonText: String,
        locationName: String,
        updatedAtLabel: String,
    ): WeatherState {
        val root = JSONObject(jsonText)
        val current = root.getJSONObject("current")
        val tempF = current.optDouble("temperature_2m", 64.0).roundToInt()
        val feelsLikeF = current.optDouble("apparent_temperature", tempF.toDouble()).roundToInt()
        val weatherCode = current.optInt("weather_code", 0)
        val windMph = current.optDouble("wind_speed_10m", 0.0).roundToInt()
        val windDeg = current.optDouble("wind_direction_10m", 0.0)
        val visibilityMeters = current.optDouble("visibility", 16_093.0)
        val visibilityMiles = ((visibilityMeters / 1609.344) * 10.0).roundToInt() / 10.0
        val currentTimeStr = current.optString("time", "")

        val slots = mutableListOf<WeatherForecastSlot>()
        val hourly = root.optJSONObject("hourly")
        if (hourly != null) {
            val times = hourly.optJSONArray("time")
            val temps = hourly.optJSONArray("temperature_2m")
            if (times != null && temps != null) {
                var startIdx = 0
                if (currentTimeStr.length >= 13) {
                    val hourPrefix = currentTimeStr.substring(0, 13)
                    for (i in 0 until times.length()) {
                        if (times.optString(i).startsWith(hourPrefix)) {
                            startIdx = i
                            break
                        }
                    }
                }
                for (offset in listOf(2, 4, 6)) {
                    val idx = startIdx + offset
                    if (idx < times.length() && idx < temps.length()) {
                        val label = formatIsoHour(times.optString(idx))
                        val slotTemp = temps.optDouble(idx, tempF.toDouble()).roundToInt()
                        slots += WeatherForecastSlot(label, slotTemp)
                    }
                }
            }
        }

        return WeatherState(
            locationName = locationName,
            temperatureF = tempF,
            conditionLabel = wmoCodeToCondition(weatherCode),
            windMph = windMph,
            windDirection = degreesToCompass(windDeg),
            visibilityMiles = visibilityMiles.coerceAtLeast(0.1),
            feelsLikeF = feelsLikeF,
            hourlySlots = slots.ifEmpty {
                listOf(
                    WeatherForecastSlot("+2h", tempF),
                    WeatherForecastSlot("+4h", tempF),
                    WeatherForecastSlot("+6h", tempF),
                )
            },
            isLive = true,
            updatedAtLabel = updatedAtLabel,
        )
    }

    fun parseOsrmRoute(jsonText: String): LiveRouteResult? {
        val root = JSONObject(jsonText)
        val routes = root.optJSONArray("routes") ?: return null
        if (routes.length() == 0) return null
        val first = routes.getJSONObject(0)
        val distanceMeters = first.optDouble("distance", 0.0)
        val durationSec = first.optDouble("duration", 0.0)
        val coords = first.optJSONObject("geometry")?.optJSONArray("coordinates") ?: return null

        val points = buildList {
            for (i in 0 until coords.length()) {
                val pair = coords.optJSONArray(i) ?: continue
                if (pair.length() >= 2) {
                    val lon = pair.optDouble(0)
                    val lat = pair.optDouble(1)
                    add(GeoPointData(latitude = lat, longitude = lon))
                }
            }
        }
        if (points.size < 2) return null

        return LiveRouteResult(
            distanceMiles = ((distanceMeters / 1609.344) * 10.0).roundToInt() / 10.0,
            etaMinutes = (durationSec / 60.0).roundToInt().coerceAtLeast(1),
            polylinePoints = points,
        )
    }

    fun wmoCodeToCondition(code: Int): String = when (code) {
        0 -> "Clear Sky · Dry Roads"
        1 -> "Mainly Clear · Good Visibility"
        2 -> "Partly Cloudy"
        3 -> "Overcast"
        45, 48 -> "Fog · Reduced Visibility"
        51, 53, 55 -> "Light Drizzle · Damp Roads"
        56, 57 -> "Freezing Drizzle · Icy"
        61, 63, 65 -> "Rain · Wet Roads"
        66, 67 -> "Freezing Rain · Caution"
        71, 73, 75, 77 -> "Snow · Winter Traction"
        80, 81, 82 -> "Rain Showers · Wet Roads"
        85, 86 -> "Snow Showers"
        95, 96, 99 -> "Thunderstorm · Drive Carefully"
        else -> "Mixed Conditions"
    }

    fun degreesToCompass(degrees: Double): String {
        val dirs = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        val normalized = ((degrees % 360.0) + 360.0) % 360.0
        val idx = ((normalized + 22.5) / 45.0).toInt() % 8
        return dirs[idx]
    }

    private fun formatIsoHour(isoLocal: String): String = runCatching {
        LocalDateTime.parse(isoLocal).format(DateTimeFormatter.ofPattern("h a", Locale.US))
    }.getOrElse { isoLocal.takeLast(5) }

    private fun httpGet(urlString: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("User-Agent", "UniversalBridgeAutomotive/1.0 (Android)")
        }
        return try {
            val code = conn.responseCode
            check(code in 200..299) { "HTTP $code from $urlString" }
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
