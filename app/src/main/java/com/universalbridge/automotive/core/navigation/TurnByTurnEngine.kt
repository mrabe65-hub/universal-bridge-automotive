package com.universalbridge.automotive.core.navigation

import com.universalbridge.automotive.core.model.ActiveTurnByTurnRoute
import com.universalbridge.automotive.core.model.GeoPointData
import com.universalbridge.automotive.core.model.TurnDirection
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class NavigationProgressUpdate(
    val route: ActiveTurnByTurnRoute,
    val needsReroute: Boolean,
    val spokenAnnouncement: String? = null,
    val announcementKey: String? = null,
)

/**
 * Pure, deterministic turn-by-turn GPS progression engine:
 * - Calculates distance to the upcoming maneuver and remaining trip totals.
 * - Advances steps automatically when the vehicle reaches a maneuver point.
 * - Tracks completed intermediate stops in multi-destination routes.
 * - Flags off-route deviation so the ViewModel can auto-reroute via OSRM.
 * - Emits deduplicated advance/immediate spoken guidance cues.
 */
object TurnByTurnEngine {
    private const val EARTH_RADIUS_METERS = 6_371_000.0
    private const val STEP_ADVANCE_THRESHOLD_METERS = 35.0
    private const val ARRIVAL_THRESHOLD_METERS = 45.0
    private const val OFF_ROUTE_THRESHOLD_METERS = 110.0
    private const val ADVANCE_CALLOUT_METERS = 480.0 // ~0.3 mi
    private const val IMMEDIATE_CALLOUT_METERS = 95.0 // ~300 ft

    fun distanceMeters(a: GeoPointData, b: GeoPointData): Double =
        distanceMeters(a.latitude, a.longitude, b.latitude, b.longitude)

    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)
        val sinLat = sin(dLat / 2.0)
        val sinLon = sin(dLon / 2.0)
        val h = sinLat.pow(2) + cos(rLat1) * cos(rLat2) * sinLon.pow(2)
        return 2.0 * EARTH_RADIUS_METERS * atan2(sqrt(h), sqrt(1.0 - h))
    }

    fun updateWithLocation(
        route: ActiveTurnByTurnRoute,
        currentPos: GeoPointData,
        lastAnnouncedKey: String?,
    ): NavigationProgressUpdate {
        if (route.arrived || route.steps.isEmpty()) {
            return NavigationProgressUpdate(route = route, needsReroute = false)
        }

        var stepIdx = route.currentStepIndex.coerceIn(0, route.steps.lastIndex)
        var completedStops = route.completedStopCount

        // Advance past steps when reaching the next maneuver (or skipping past DEPART right away)
        while (stepIdx < route.steps.lastIndex) {
            val step = route.steps[stepIdx]
            val nextStep = route.steps[stepIdx + 1]
            val distToNextManeuver = distanceMeters(currentPos, nextStep.maneuverPoint)

            if (step.turnDirection == TurnDirection.DEPART && stepIdx == 0 && route.steps.size > 1) {
                // Immediately show the first real upcoming turn instead of "Head north" once moving
                val distFromStart = distanceMeters(currentPos, step.maneuverPoint)
                if (distFromStart > 25.0 || distToNextManeuver <= step.distanceMeters + 20.0) {
                    stepIdx += 1
                    continue
                }
            }

            if (distToNextManeuver <= STEP_ADVANCE_THRESHOLD_METERS) {
                if (nextStep.turnDirection == TurnDirection.ARRIVE && stepIdx + 1 < route.steps.lastIndex) {
                    completedStops = (nextStep.legIndex + 1).coerceAtMost(route.stops.size)
                }
                stepIdx += 1
            } else {
                break
            }
        }

        val finalStep = route.steps.last()
        val distToFinal = distanceMeters(currentPos, finalStep.maneuverPoint)
        if (stepIdx == route.steps.lastIndex && distToFinal <= ARRIVAL_THRESHOLD_METERS) {
            val arrivedRoute = route.copy(
                currentStepIndex = route.steps.lastIndex,
                completedStopCount = route.stops.size,
                remainingDistanceMeters = 0.0,
                remainingDurationSec = 0.0,
                nextManeuverDistanceMeters = 0.0,
                arrived = true,
            )
            val key = "arrived-${route.stops.lastOrNull()?.id}"
            val announcement = if (lastAnnouncedKey != key) {
                "You have arrived at ${route.stops.lastOrNull()?.name ?: "your destination"}."
            } else {
                null
            }
            return NavigationProgressUpdate(
                route = arrivedRoute,
                needsReroute = false,
                spokenAnnouncement = announcement,
                announcementKey = key,
            )
        }

        // Compute distance to upcoming maneuver point
        val targetStep = route.steps[stepIdx]
        val distToManeuver = distanceMeters(currentPos, targetStep.maneuverPoint)

        // Compute remaining distance & duration across remaining steps
        var remainingDist = distToManeuver
        var remainingDur = 0.0
        if (stepIdx < route.steps.lastIndex) {
            for (i in stepIdx until route.steps.size) {
                if (i > stepIdx) remainingDist += route.steps[i].distanceMeters
                remainingDur += route.steps[i].durationSec
            }
        } else {
            remainingDur = targetStep.durationSec
        }

        // Off-route check against nearest sampled polyline vertex
        val minDistToRoute = minDistanceToPolyline(currentPos, route.polylinePoints)
        val needsReroute = route.polylinePoints.size >= 2 && minDistToRoute > OFF_ROUTE_THRESHOLD_METERS

        // Generate non-spammy spoken guidance milestones
        var spoken: String? = null
        var key: String? = null
        if (!needsReroute) {
            val immediateKey = "step-$stepIdx-now"
            val advanceKey = "step-$stepIdx-adv"
            when {
                distToManeuver <= IMMEDIATE_CALLOUT_METERS && lastAnnouncedKey != immediateKey -> {
                    key = immediateKey
                    spoken = targetStep.instruction
                }

                distToManeuver in (IMMEDIATE_CALLOUT_METERS + 1.0)..ADVANCE_CALLOUT_METERS &&
                    lastAnnouncedKey != advanceKey && lastAnnouncedKey != immediateKey -> {
                    key = advanceKey
                    spoken = "In ${formatDistanceImperial(distToManeuver)}, ${targetStep.instruction}"
                }
            }
        }

        val updated = route.copy(
            currentStepIndex = stepIdx,
            completedStopCount = completedStops,
            remainingDistanceMeters = remainingDist.coerceAtLeast(0.0),
            remainingDurationSec = remainingDur.coerceAtLeast(0.0),
            nextManeuverDistanceMeters = distToManeuver.coerceAtLeast(0.0),
        )
        return NavigationProgressUpdate(
            route = updated,
            needsReroute = needsReroute,
            spokenAnnouncement = spoken,
            announcementKey = key,
        )
    }

    fun formatDistanceImperial(meters: Double): String {
        val feet = meters * 3.28084
        val miles = meters / 1609.344
        return when {
            feet < 500.0 -> "${((feet / 50.0).roundToInt() * 50).coerceAtLeast(50)} ft"
            miles < 0.25 -> "${((feet / 100.0).roundToInt() * 100)} ft"
            miles < 10.0 -> "%.1f mi".format(miles)
            else -> "${miles.roundToInt()} mi"
        }
    }

    fun formatDurationMinutes(seconds: Double): String {
        val totalMin = (seconds / 60.0).roundToInt().coerceAtLeast(1)
        val hrs = totalMin / 60
        val mins = totalMin % 60
        return if (hrs > 0) "${hrs}h ${mins}m" else "$totalMin min"
    }

    const val DEFAULT_MAP_ZOOM = 17.5
    const val MIN_HIGHWAY_MAP_ZOOM = 13.5
    const val MAX_TURN_MAP_ZOOM = 18.0

    /**
     * Computes a smooth speed-responsive OpenStreetMap zoom level:
     * - Starts zoomed in close (17.5) when parked or crawling (0–15 mph) for crisp street detail.
     * - Smoothly zooms out as vehicle speed increases so highway drivers see further ahead.
     * - Gently biases slightly closer (+0.45) when approaching an active turn maneuver (< 250 m).
     */
    fun calculateDynamicMapZoom(
        speedMph: Int,
        isNavigating: Boolean = false,
        nextManeuverDistanceMeters: Double? = null,
    ): Double {
        val s = speedMph.coerceIn(0, 120).toDouble()
        val baseZoom = when {
            s <= 15.0 -> DEFAULT_MAP_ZOOM
            s <= 30.0 -> lerp(17.5, 16.8, (s - 15.0) / 15.0)
            s <= 50.0 -> lerp(16.8, 15.8, (s - 30.0) / 20.0)
            s <= 65.0 -> lerp(15.8, 14.8, (s - 50.0) / 15.0)
            s <= 85.0 -> lerp(14.8, 13.8, (s - 65.0) / 20.0)
            else -> lerp(13.8, MIN_HIGHWAY_MAP_ZOOM, ((s - 85.0) / 20.0).coerceAtMost(1.0))
        }
        val approachBonus = if (
            isNavigating &&
            nextManeuverDistanceMeters != null &&
            nextManeuverDistanceMeters in 1.0..250.0
        ) {
            0.45
        } else {
            0.0
        }
        return (baseZoom + approachBonus).coerceIn(MIN_HIGHWAY_MAP_ZOOM, MAX_TURN_MAP_ZOOM)
    }

    private fun lerp(start: Double, end: Double, fraction: Double): Double =
        start + (end - start) * fraction.coerceIn(0.0, 1.0)

    private fun minDistanceToPolyline(pos: GeoPointData, points: List<GeoPointData>): Double {
        if (points.isEmpty()) return 0.0
        var best = Double.MAX_VALUE
        for (pt in points) {
            best = min(best, distanceMeters(pos, pt))
        }
        return best
    }
}
