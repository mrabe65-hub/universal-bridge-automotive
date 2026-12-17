package com.universalbridge.automotive.live

import com.universalbridge.automotive.core.model.ActiveTurnByTurnRoute
import com.universalbridge.automotive.core.model.DestinationStop
import com.universalbridge.automotive.core.model.GeoPointData
import com.universalbridge.automotive.core.model.PlaceSearchResult
import com.universalbridge.automotive.core.model.TurnDirection
import com.universalbridge.automotive.core.model.TurnStep
import com.universalbridge.automotive.core.model.WeatherForecastSlot
import com.universalbridge.automotive.core.model.WeatherState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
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
 * Free, no-API-key automotive network repository:
 * - Live weather & hourly forecast via Open-Meteo
 * - Address & POI search via OpenStreetMap Nominatim (biased around live GPS)
 * - Multi-destination turn-by-turn driving routes via OSRM (`steps=true`)
 */
object LiveWeatherAndRoutingRepository {
    private const val CONNECT_TIMEOUT_MS = 9_000
    private const val READ_TIMEOUT_MS = 9_000
    private const val WEATHER_CACHE_TTL_MS = 10 * 60 * 1_000L
    private const val SEARCH_CACHE_TTL_MS = 5 * 60 * 1_000L
    private const val MAX_CACHE_ENTRIES = 32
    const val DEFAULT_OSRM_BASE_URL = "https://router.project-osrm.org"

    /**
     * Configurable OSRM routing endpoint so deployments can point to a self-hosted
     * OSRM server without code changes.
     */
    @Volatile
    var osrmBaseUrl: String = DEFAULT_OSRM_BASE_URL

    private data class CacheEntry<T>(val value: T, val storedAtMs: Long)

    private val weatherCache = java.util.concurrent.ConcurrentHashMap<String, CacheEntry<WeatherState>>()
    private val placeSearchCache = java.util.concurrent.ConcurrentHashMap<String, CacheEntry<List<PlaceSearchResult>>>()

    fun clearCaches() {
        weatherCache.clear()
        placeSearchCache.clear()
    }

    suspend fun fetchLiveWeather(
        latitude: Double,
        longitude: Double,
        locationName: String,
    ): WeatherState? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        // Key by ~1 km grid cell so small GPS jitter hits the 10-minute weather cache
        val cacheKey = String.format(Locale.US, "%.2f,%.2f", latitude, longitude)
        weatherCache[cacheKey]?.let { entry ->
            if (now - entry.storedAtMs < WEATHER_CACHE_TTL_MS) {
                return@withContext entry.value.copy(locationName = locationName)
            }
        }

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
            ).also { parsed ->
                if (weatherCache.size >= MAX_CACHE_ENTRIES) weatherCache.clear()
                weatherCache[cacheKey] = CacheEntry(parsed, now)
            }
        }.getOrNull()
    }

    /**
     * Searches real addresses and places via OpenStreetMap Nominatim, biased
     * toward the user's current GPS coordinates when available.
     */
    suspend fun searchPlaces(
        query: String,
        nearLat: Double? = null,
        nearLon: Double? = null,
        limit: Int = 5,
    ): List<PlaceSearchResult> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()
        val now = System.currentTimeMillis()
        val cacheKey = String.format(
            Locale.US,
            "%s|%.1f|%.1f|%d",
            trimmed.lowercase(Locale.US),
            nearLat ?: 0.0,
            nearLon ?: 0.0,
            limit,
        )
        placeSearchCache[cacheKey]?.let { entry ->
            if (now - entry.storedAtMs < SEARCH_CACHE_TTL_MS) {
                return@withContext entry.value
            }
        }

        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val viewboxParam = if (nearLat != null && nearLon != null) {
            val left = nearLon - 0.35
            val right = nearLon + 0.35
            val top = nearLat + 0.35
            val bottom = nearLat - 0.35
            String.format(Locale.US, "&viewbox=%.4f,%.4f,%.4f,%.4f", left, top, right, bottom)
        } else {
            ""
        }
        val url = "https://nominatim.openstreetmap.org/search?q=$encoded&format=jsonv2&addressdetails=1&limit=$limit$viewboxParam"
        runCatching {
            val body = httpGet(url)
            parseNominatimResults(body).also { parsed ->
                if (parsed.isNotEmpty()) {
                    if (placeSearchCache.size >= MAX_CACHE_ENTRIES) placeSearchCache.clear()
                    placeSearchCache[cacheKey] = CacheEntry(parsed, now)
                }
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Fetches a full multi-stop turn-by-turn driving route from OSRM:
     * `origin -> stop[0] -> stop[1] -> ... -> stop[n-1]`.
     */
    suspend fun fetchMultiStopTurnByTurnRoute(
        originLat: Double,
        originLon: Double,
        stops: List<DestinationStop>,
    ): ActiveTurnByTurnRoute? = withContext(Dispatchers.IO) {
        if (stops.isEmpty()) return@withContext null
        val waypoints = buildList {
            add(String.format(Locale.US, "%.5f,%.5f", originLon, originLat))
            stops.forEach { stop ->
                add(String.format(Locale.US, "%.5f,%.5f", stop.longitude, stop.latitude))
            }
        }.joinToString(";")

        val base = osrmBaseUrl.trimEnd('/')
        val url = "$base/route/v1/driving/$waypoints?overview=full&geometries=geojson&steps=true"
        runCatching {
            val body = httpGet(url)
            parseOsrmMultiStopRoute(body, stops)
        }.getOrNull()
    }

    suspend fun fetchDrivingRoute(
        originLat: Double,
        originLon: Double,
        destLat: Double,
        destLon: Double,
    ): LiveRouteResult? = withContext(Dispatchers.IO) {
        val base = osrmBaseUrl.trimEnd('/')
        val url = String.format(
            Locale.US,
            "$base/route/v1/driving/%.5f,%.5f;%.5f,%.5f?overview=simplified&geometries=geojson",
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

    fun parseNominatimResults(jsonText: String): List<PlaceSearchResult> {
        val array = JSONArray(jsonText)
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val lat = obj.optString("lat").toDoubleOrNull() ?: continue
                val lon = obj.optString("lon").toDoubleOrNull() ?: continue
                val displayName = obj.optString("display_name").trim()
                val explicitName = obj.optString("name").trim()
                val parts = displayName.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                val title = explicitName.ifBlank { parts.firstOrNull() ?: "Destination" }
                val subtitle = parts
                    .drop(if (explicitName.isBlank() && parts.isNotEmpty()) 1 else 0)
                    .take(3)
                    .joinToString(", ")
                    .ifBlank { displayName }
                val id = obj.optString("place_id").ifBlank { "$lat,$lon,$i" }
                add(
                    PlaceSearchResult(
                        id = id,
                        name = title,
                        subtitle = subtitle,
                        latitude = lat,
                        longitude = lon,
                    ),
                )
            }
        }
    }

    fun parseOsrmMultiStopRoute(
        jsonText: String,
        stops: List<DestinationStop>,
    ): ActiveTurnByTurnRoute? {
        val root = JSONObject(jsonText)
        val routes = root.optJSONArray("routes") ?: return null
        if (routes.length() == 0) return null
        val routeObj = routes.getJSONObject(0)

        val totalDistance = routeObj.optDouble("distance", 0.0)
        val totalDuration = routeObj.optDouble("duration", 0.0)
        val coords = routeObj.optJSONObject("geometry")?.optJSONArray("coordinates") ?: return null

        val polylinePoints = buildList {
            for (i in 0 until coords.length()) {
                val pair = coords.optJSONArray(i) ?: continue
                if (pair.length() >= 2) {
                    add(GeoPointData(latitude = pair.optDouble(1), longitude = pair.optDouble(0)))
                }
            }
        }
        if (polylinePoints.size < 2) return null

        val legs = routeObj.optJSONArray("legs") ?: return null
        val steps = mutableListOf<TurnStep>()
        var globalIdx = 0

        for (legIdx in 0 until legs.length()) {
            val leg = legs.optJSONObject(legIdx) ?: continue
            val legSteps = leg.optJSONArray("steps") ?: continue
            val stopForLeg = stops.getOrNull(legIdx)

            for (s in 0 until legSteps.length()) {
                val stepObj = legSteps.optJSONObject(s) ?: continue
                val maneuver = stepObj.optJSONObject("maneuver") ?: continue
                val loc = maneuver.optJSONArray("location") ?: continue
                if (loc.length() < 2) continue

                val type = maneuver.optString("type", "continue")
                val modifier = maneuver.optString("modifier", "")
                val exitNum = maneuver.optInt("exit", 0)
                val roadName = stepObj.optString("name", "").trim()
                val ref = stepObj.optString("ref", "").trim()
                val roadDisplay = when {
                    roadName.isNotBlank() -> roadName
                    ref.isNotBlank() -> ref
                    else -> ""
                }

                val direction = mapOsrmDirection(type, modifier)
                val isFinalLeg = legIdx == legs.length() - 1
                val instruction = formatOsrmInstruction(
                    type = type,
                    modifier = modifier,
                    roadDisplay = roadDisplay,
                    exitNum = exitNum,
                    stopName = stopForLeg?.name,
                    stopNumber = legIdx + 1,
                    isFinalLeg = isFinalLeg,
                )

                steps += TurnStep(
                    index = globalIdx++,
                    instruction = instruction,
                    roadName = roadDisplay,
                    turnDirection = direction,
                    distanceMeters = stepObj.optDouble("distance", 0.0),
                    durationSec = stepObj.optDouble("duration", 0.0),
                    maneuverPoint = GeoPointData(
                        latitude = loc.optDouble(1),
                        longitude = loc.optDouble(0),
                    ),
                    legIndex = legIdx,
                )
            }
        }

        if (steps.isEmpty()) return null

        val firstUpcomingIdx = if (steps.size > 1 && steps[0].turnDirection == TurnDirection.DEPART) 1 else 0
        val initialManeuverDist = if (firstUpcomingIdx == 1) steps[0].distanceMeters else steps[0].distanceMeters

        return ActiveTurnByTurnRoute(
            stops = stops,
            steps = steps,
            currentStepIndex = firstUpcomingIdx,
            completedStopCount = 0,
            polylinePoints = polylinePoints,
            totalDistanceMeters = totalDistance,
            totalDurationSec = totalDuration,
            remainingDistanceMeters = totalDistance,
            remainingDurationSec = totalDuration,
            nextManeuverDistanceMeters = initialManeuverDist,
            arrived = false,
        )
    }

    private fun mapOsrmDirection(type: String, modifier: String): TurnDirection {
        return when (type.lowercase(Locale.US)) {
            "depart" -> TurnDirection.DEPART
            "arrive" -> TurnDirection.ARRIVE
            "merge" -> TurnDirection.MERGE
            "roundabout", "rotary", "roundabout turn" -> TurnDirection.ROUNDABOUT
            else -> when (modifier.lowercase(Locale.US)) {
                "uturn" -> TurnDirection.UTURN
                "sharp left" -> TurnDirection.SHARP_LEFT
                "left" -> TurnDirection.LEFT
                "slight left" -> TurnDirection.SLIGHT_LEFT
                "sharp right" -> TurnDirection.SHARP_RIGHT
                "right" -> TurnDirection.RIGHT
                "slight right" -> TurnDirection.SLIGHT_RIGHT
                else -> TurnDirection.STRAIGHT
            }
        }
    }

    private fun formatOsrmInstruction(
        type: String,
        modifier: String,
        roadDisplay: String,
        exitNum: Int,
        stopName: String?,
        stopNumber: Int,
        isFinalLeg: Boolean,
    ): String {
        val ontoRoad = if (roadDisplay.isNotBlank()) " onto $roadDisplay" else ""
        val modClean = modifier.lowercase(Locale.US)
        return when (type.lowercase(Locale.US)) {
            "depart" -> if (roadDisplay.isNotBlank()) "Head out on $roadDisplay" else "Start driving"
            "arrive" -> {
                if (isFinalLeg) {
                    "Arrive at ${stopName ?: "destination"}"
                } else {
                    "Arrive at Stop $stopNumber: ${stopName ?: "waypoint"}"
                }
            }

            "merge" -> "Merge${if (modClean.isNotBlank()) " $modClean" else ""}$ontoRoad"
            "on ramp", "off ramp" -> {
                val side = if (modClean.contains("left")) "left" else if (modClean.contains("right")) "right" else ""
                val verb = if (type.equals("off ramp", ignoreCase = true)) "Take exit" else "Take ramp"
                "$verb${if (side.isNotBlank()) " on the $side" else ""}$ontoRoad"
            }

            "fork" -> {
                val keep = if (modClean.contains("left")) "Keep left" else if (modClean.contains("right")) "Keep right" else "Continue"
                "$keep$ontoRoad"
            }

            "roundabout", "rotary", "roundabout turn" -> {
                val ordinal = when (exitNum) {
                    1 -> "1st"
                    2 -> "2nd"
                    3 -> "3rd"
                    in 4..9 -> "${exitNum}th"
                    else -> ""
                }
                if (ordinal.isNotBlank()) "Take the $ordinal exit$ontoRoad" else "Enter roundabout$ontoRoad"
            }

            "turn", "end of road", "new name", "continue" -> when (modClean) {
                "uturn" -> "Make a U-turn$ontoRoad"
                "sharp left" -> "Sharp left$ontoRoad"
                "left" -> "Turn left$ontoRoad"
                "slight left" -> "Keep left$ontoRoad"
                "sharp right" -> "Sharp right$ontoRoad"
                "right" -> "Turn right$ontoRoad"
                "slight right" -> "Keep right$ontoRoad"
                else -> if (roadDisplay.isNotBlank()) "Continue on $roadDisplay" else "Continue straight"
            }

            else -> if (roadDisplay.isNotBlank()) "Continue on $roadDisplay" else "Continue straight"
        }
    }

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
                    add(GeoPointData(latitude = pair.optDouble(1), longitude = pair.optDouble(0)))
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

    private fun httpGet(urlString: String, maxRetries: Int = 2): String {
        var lastError: Throwable? = null
        for (attempt in 0..maxRetries) {
            val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", "UniversalBridgeAutomotive/1.1 (Android; OpenStreetMap)")
            }
            try {
                val code = conn.responseCode
                if (code in 200..299) {
                    return conn.inputStream.bufferedReader().use { it.readText() }
                }
                val retryable = code == 429 || code in 500..599
                lastError = IllegalStateException("HTTP $code from $urlString")
                if (!retryable || attempt == maxRetries) throw lastError
            } catch (err: Throwable) {
                lastError = err
                if (attempt == maxRetries) throw err
            } finally {
                conn.disconnect()
            }
            // Brief exponential backoff (250ms, 600ms) on transient network errors
            runCatching { Thread.sleep(250L * (attempt + 1) * (attempt + 1)) }
        }
        throw lastError ?: IllegalStateException("Failed GET $urlString")
    }
}
