package com.universalbridge.automotive

import com.universalbridge.automotive.core.model.CalendarAgendaItem
import com.universalbridge.automotive.core.model.GeoPointData
import com.universalbridge.automotive.core.model.QuickMessage
import com.universalbridge.automotive.core.state.UnifiedSessionStore
import com.universalbridge.automotive.live.LiveMediaSnapshot
import com.universalbridge.automotive.live.LiveWeatherAndRoutingRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveProvidersTest {
    @Test
    fun `parseOpenMeteoWeather extracts live temperature, wind, visibility, and 2h forecast slots`() {
        val sampleJson = """
            {
              "current": {
                "time": "2026-12-15T14:15",
                "temperature_2m": 67.4,
                "apparent_temperature": 65.8,
                "weather_code": 2,
                "wind_speed_10m": 12.6,
                "wind_direction_10m": 315,
                "visibility": 16093.44
              },
              "hourly": {
                "time": [
                  "2026-12-15T13:00",
                  "2026-12-15T14:00",
                  "2026-12-15T15:00",
                  "2026-12-15T16:00",
                  "2026-12-15T17:00",
                  "2026-12-15T18:00",
                  "2026-12-15T19:00",
                  "2026-12-15T20:00"
                ],
                "temperature_2m": [65.0, 67.0, 68.0, 69.2, 66.0, 63.4, 61.0, 58.7]
              }
            }
        """.trimIndent()

        val weather = LiveWeatherAndRoutingRepository.parseOpenMeteoWeather(
            jsonText = sampleJson,
            locationName = "San Francisco, CA",
            updatedAtLabel = "2:15 PM",
        )

        assertTrue(weather.isLive)
        assertEquals("San Francisco, CA", weather.locationName)
        assertEquals(67, weather.temperatureF)
        assertEquals(66, weather.feelsLikeF)
        assertEquals("Partly Cloudy", weather.conditionLabel)
        assertEquals(13, weather.windMph)
        assertEquals("NW", weather.windDirection)
        assertEquals(10.0, weather.visibilityMiles, 0.05)
        assertEquals(3, weather.hourlySlots.size)
        assertEquals("4 PM", weather.hourlySlots[0].timeLabel)
        assertEquals(69, weather.hourlySlots[0].tempF)
        assertEquals("6 PM", weather.hourlySlots[1].timeLabel)
        assertEquals(63, weather.hourlySlots[1].tempF)
        assertEquals("8 PM", weather.hourlySlots[2].timeLabel)
        assertEquals(59, weather.hourlySlots[2].tempF)
    }

    @Test
    fun `parseOsrmRoute converts GeoJSON lon-lat coordinates into GeoPointData polyline`() {
        val osrmJson = """
            {
              "routes": [
                {
                  "distance": 4828.032,
                  "duration": 540.0,
                  "geometry": {
                    "type": "LineString",
                    "coordinates": [
                      [-122.4194, 37.7749],
                      [-122.4080, 37.7850],
                      [-122.3933, 37.7955]
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val route = LiveWeatherAndRoutingRepository.parseOsrmRoute(osrmJson)
        assertNotNull(route)
        assertEquals(3.0, route!!.distanceMiles, 0.05)
        assertEquals(9, route.etaMinutes)
        assertEquals(3, route.polylinePoints.size)
        assertEquals(GeoPointData(37.7749, -122.4194), route.polylinePoints.first())
        assertEquals(GeoPointData(37.7955, -122.3933), route.polylinePoints.last())
    }

    @Test
    fun `compass direction helper wraps full 360 degrees accurately`() {
        assertEquals("N", LiveWeatherAndRoutingRepository.degreesToCompass(0.0))
        assertEquals("N", LiveWeatherAndRoutingRepository.degreesToCompass(359.0))
        assertEquals("E", LiveWeatherAndRoutingRepository.degreesToCompass(90.0))
        assertEquals("S", LiveWeatherAndRoutingRepository.degreesToCompass(180.0))
        assertEquals("W", LiveWeatherAndRoutingRepository.degreesToCompass(270.0))
    }

    @Test
    fun `UnifiedSessionStore applies live GPS speed to motion lockout and stores live media, calendar, and messages`() {
        val store = UnifiedSessionStore()
        assertFalse(store.current.isMotionLocked)

        store.updateLiveGps(
            latitude = 37.7749,
            longitude = -122.4194,
            speedMph = 35,
            bearingDeg = 90f,
            locationLabel = "San Francisco, CA",
            applySpeedToMotionLock = true,
        )
        assertTrue(store.current.navigation.gpsActive)
        assertTrue(store.current.isMotionLocked)
        assertEquals(35, store.current.navigation.speedMph)
        assertEquals("San Francisco, CA", store.current.navigation.locationLabel)

        store.updateLiveMediaSession(
            isLive = true,
            appName = "Spotify",
            title = "Nightcall",
            artist = "Kavinsky",
            album = "OutRun",
            durationSec = 258,
            elapsedSec = 42,
            isPlaying = true,
        )
        assertTrue(store.current.media.isLiveSession)
        assertEquals("Spotify", store.current.media.liveAppName)
        assertEquals("Nightcall", store.current.media.liveTitle)

        store.updateCalendarEvents(
            listOf(CalendarAgendaItem("c1", "3:00 PM", "Dentist", "123 Market St")),
            isLive = true,
        )
        assertTrue(store.current.calendarIsLive)
        assertEquals(1, store.current.calendarEvents.size)

        store.updateLiveMessages(
            listOf(QuickMessage("n1", "Alex", "See you soon!", "2:10 PM", appLabel = "Messages", notificationKey = "key-1", canReply = true)),
            isLive = true,
        )
        assertTrue(store.current.communications.messagesAreLive)
        assertEquals("key-1", store.current.communications.messages.first().notificationKey)
    }

    @Test
    fun `LiveMediaSnapshot extrapolates playback position smoothly while playing and freezes while paused`() {
        val playing = LiveMediaSnapshot(
            packageName = "com.google.android.apps.youtube.music",
            appName = "YouTube Music",
            title = "Midnight City",
            artist = "M83",
            album = "Hurry Up, We're Dreaming",
            durationSec = 244,
            basePositionMs = 30_000L,
            positionUpdateElapsedRealtimeMs = 1_000_000L,
            playbackSpeed = 1.0f,
            isPlaying = true,
        )

        assertEquals(30, playing.currentElapsedSec(nowElapsedRealtimeMs = 1_000_000L))
        assertEquals(45, playing.currentElapsedSec(nowElapsedRealtimeMs = 1_015_000L))
        assertEquals(244, playing.currentElapsedSec(nowElapsedRealtimeMs = 1_500_000L))

        val paused = playing.copy(isPlaying = false)
        assertEquals(30, paused.currentElapsedSec(nowElapsedRealtimeMs = 1_060_000L))
    }

    @Test
    fun `VoiceGuidanceSpeaker keeps nav voice at 100 percent and scales music cleanly to 20 percent`() {
        assertEquals(1.0f, com.universalbridge.automotive.live.VoiceGuidanceSpeaker.NAV_VOICE_VOLUME, 0.001f)
        assertEquals(0.20f, com.universalbridge.automotive.live.VoiceGuidanceSpeaker.DUCK_VOLUME_RATIO, 0.001f)
        assertEquals(3, com.universalbridge.automotive.live.VoiceGuidanceSpeaker.computeDuckedVolume(15))
        assertEquals(2, com.universalbridge.automotive.live.VoiceGuidanceSpeaker.computeDuckedVolume(10))
        assertEquals(1, com.universalbridge.automotive.live.VoiceGuidanceSpeaker.computeDuckedVolume(5))
        assertEquals(1, com.universalbridge.automotive.live.VoiceGuidanceSpeaker.computeDuckedVolume(1))
        assertEquals(0, com.universalbridge.automotive.live.VoiceGuidanceSpeaker.computeDuckedVolume(0))
    }
}
