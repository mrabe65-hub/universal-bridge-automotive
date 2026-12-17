package com.universalbridge.automotive

import com.universalbridge.automotive.core.model.DestinationStop
import com.universalbridge.automotive.core.model.GeoPointData
import com.universalbridge.automotive.core.model.TurnDirection
import com.universalbridge.automotive.core.navigation.TurnByTurnEngine
import com.universalbridge.automotive.core.state.UnifiedSessionStore
import com.universalbridge.automotive.live.LiveWeatherAndRoutingRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TurnByTurnNavigationTest {
    @Test
    fun `parseNominatimResults parses place titles, subtitles, and coordinates`() {
        val json = """
            [
              {
                "place_id": 1001,
                "name": "Presque Isle State Park",
                "display_name": "Presque Isle State Park, Erie, Erie County, Pennsylvania, United States",
                "lat": "42.1631",
                "lon": "-80.1006"
              },
              {
                "place_id": 1002,
                "name": "",
                "display_name": "123 State St, Erie, PA 16501",
                "lat": "42.1325",
                "lon": "-80.0880"
              }
            ]
        """.trimIndent()

        val results = LiveWeatherAndRoutingRepository.parseNominatimResults(json)
        assertEquals(2, results.size)
        assertEquals("Presque Isle State Park", results[0].name)
        assertEquals(42.1631, results[0].latitude, 0.0001)
        assertEquals(-80.1006, results[0].longitude, 0.0001)
        assertEquals("123 State St", results[1].name)
    }

    @Test
    fun `parseOsrmMultiStopRoute extracts multi-leg steps and instructions across multiple stops`() {
        val stops = listOf(
            DestinationStop("s1", "Sheetz Coffee", "Peach St, Erie, PA", 42.1100, -80.0850),
            DestinationStop("s2", "Presque Isle", "Peninsula Dr, Erie, PA", 42.1631, -80.1006),
        )
        val osrmJson = """
            {
              "routes": [
                {
                  "distance": 8400.0,
                  "duration": 780.0,
                  "geometry": {
                    "type": "LineString",
                    "coordinates": [
                      [-80.0851, 42.1292],
                      [-80.0850, 42.1200],
                      [-80.0850, 42.1100],
                      [-80.0950, 42.1400],
                      [-80.1006, 42.1631]
                    ]
                  },
                  "legs": [
                    {
                      "steps": [
                        {
                          "distance": 1000.0,
                          "duration": 120.0,
                          "name": "State St",
                          "maneuver": { "type": "depart", "modifier": "south", "location": [-80.0851, 42.1292] }
                        },
                        {
                          "distance": 1100.0,
                          "duration": 130.0,
                          "name": "Peach St",
                          "maneuver": { "type": "turn", "modifier": "right", "location": [-80.0850, 42.1200] }
                        },
                        {
                          "distance": 0.0,
                          "duration": 0.0,
                          "name": "Peach St",
                          "maneuver": { "type": "arrive", "location": [-80.0850, 42.1100] }
                        }
                      ]
                    },
                    {
                      "steps": [
                        {
                          "distance": 3500.0,
                          "duration": 310.0,
                          "name": "W 12th St",
                          "maneuver": { "type": "depart", "modifier": "west", "location": [-80.0850, 42.1100] }
                        },
                        {
                          "distance": 2800.0,
                          "duration": 220.0,
                          "name": "Peninsula Dr",
                          "maneuver": { "type": "roundabout", "exit": 2, "location": [-80.0950, 42.1400] }
                        },
                        {
                          "distance": 0.0,
                          "duration": 0.0,
                          "name": "Peninsula Dr",
                          "maneuver": { "type": "arrive", "location": [-80.1006, 42.1631] }
                        }
                      ]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val route = LiveWeatherAndRoutingRepository.parseOsrmMultiStopRoute(osrmJson, stops)
        assertNotNull(route)
        assertEquals(2, route!!.stops.size)
        assertEquals(6, route.steps.size)
        // Starts directly on first real turn (skips index 0 DEPART)
        assertEquals(1, route.currentStepIndex)
        assertEquals("Turn right onto Peach St", route.currentStep?.instruction)
        assertEquals(TurnDirection.RIGHT, route.currentStep?.turnDirection)
        assertEquals("Arrive at Stop 1: Sheetz Coffee", route.steps[2].instruction)
        assertEquals("Take the 2nd exit onto Peninsula Dr", route.steps[4].instruction)
        assertEquals(TurnDirection.ROUNDABOUT, route.steps[4].turnDirection)
        assertEquals("Arrive at Presque Isle", route.steps[5].instruction)
    }

    @Test
    fun `TurnByTurnEngine advances steps, emits spoken guidance, detects off-route, and marks arrival`() {
        val stops = listOf(
            DestinationStop("s1", "Coffee Stop", "Peach St", 42.1100, -80.0850),
        )
        val osrmJson = """
            {
              "routes": [
                {
                  "distance": 1200.0,
                  "duration": 140.0,
                  "geometry": {
                    "type": "LineString",
                    "coordinates": [
                      [-80.0850, 42.1200],
                      [-80.0850, 42.1150],
                      [-80.0850, 42.1100]
                    ]
                  },
                  "legs": [
                    {
                      "steps": [
                        {
                          "distance": 550.0,
                          "duration": 60.0,
                          "name": "State St",
                          "maneuver": { "type": "depart", "location": [-80.0850, 42.1200] }
                        },
                        {
                          "distance": 650.0,
                          "duration": 80.0,
                          "name": "Peach St",
                          "maneuver": { "type": "turn", "modifier": "left", "location": [-80.0850, 42.1150] }
                        },
                        {
                          "distance": 0.0,
                          "duration": 0.0,
                          "name": "Peach St",
                          "maneuver": { "type": "arrive", "location": [-80.0850, 42.1100] }
                        }
                      ]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val initial = LiveWeatherAndRoutingRepository.parseOsrmMultiStopRoute(osrmJson, stops)!!

        // 1. Approaching left turn (~50m away) -> emits immediate spoken cue
        val nearTurn = TurnByTurnEngine.updateWithLocation(
            route = initial,
            currentPos = GeoPointData(42.1154, -80.0850),
            lastAnnouncedKey = null,
        )
        assertFalse(nearTurn.needsReroute)
        assertEquals("Turn left onto Peach St", nearTurn.spokenAnnouncement)

        // 2. Way off-route (~500m east) -> triggers reroute flag
        val offRoute = TurnByTurnEngine.updateWithLocation(
            route = nearTurn.route,
            currentPos = GeoPointData(42.1150, -80.0780),
            lastAnnouncedKey = nearTurn.announcementKey,
        )
        assertTrue(offRoute.needsReroute)

        // 3. Arriving at final destination -> marks arrived and announces arrival
        val arrived = TurnByTurnEngine.updateWithLocation(
            route = nearTurn.route.copy(currentStepIndex = 2),
            currentPos = GeoPointData(42.1101, -80.0850),
            lastAnnouncedKey = nearTurn.announcementKey,
        )
        assertTrue(arrived.route.arrived)
        assertEquals(1, arrived.route.completedStopCount)
        assertTrue(arrived.spokenAnnouncement!!.contains("arrived", ignoreCase = true))
    }

    @Test
    fun `UnifiedSessionStore supports adding, reordering, and removing multiple destination stops`() {
        val store = UnifiedSessionStore()
        val s1 = DestinationStop("s1", "Stop A", "100 Main St", 42.11, -80.08)
        val s2 = DestinationStop("s2", "Stop B", "200 Oak Ave", 42.12, -80.09)
        val s3 = DestinationStop("s3", "Stop C", "300 Lake Rd", 42.13, -80.10)

        store.addDestinationStop(s1)
        store.addDestinationStop(s2)
        store.addDestinationStop(s3)
        assertEquals(listOf("s1", "s2", "s3"), store.current.navigation.plannedStops.map { it.id })

        assertTrue(store.reorderDestinationStop("s3", -1))
        assertEquals(listOf("s1", "s3", "s2"), store.current.navigation.plannedStops.map { it.id })

        store.removeDestinationStop("s3")
        assertEquals(listOf("s1", "s2"), store.current.navigation.plannedStops.map { it.id })

        store.clearTurnByTurnNavigation()
        assertTrue(store.current.navigation.plannedStops.isEmpty())
    }

    @Test
    fun `calculateDynamicMapZoom uses higher parked default and smoothly zooms out with speed`() {
        val parked = TurnByTurnEngine.calculateDynamicMapZoom(speedMph = 0)
        val city = TurnByTurnEngine.calculateDynamicMapZoom(speedMph = 25)
        val arterial = TurnByTurnEngine.calculateDynamicMapZoom(speedMph = 45)
        val highway = TurnByTurnEngine.calculateDynamicMapZoom(speedMph = 65)
        val interstate = TurnByTurnEngine.calculateDynamicMapZoom(speedMph = 85)

        assertEquals(17.5, parked, 0.01)
        assertTrue(parked > city)
        assertTrue(city > arterial)
        assertTrue(arterial > highway)
        assertTrue(highway > interstate)
        assertTrue(interstate >= TurnByTurnEngine.MIN_HIGHWAY_MAP_ZOOM)

        val approachingTurn = TurnByTurnEngine.calculateDynamicMapZoom(
            speedMph = 45,
            isNavigating = true,
            nextManeuverDistanceMeters = 120.0,
        )
        assertTrue(approachingTurn > arterial)
    }
}
