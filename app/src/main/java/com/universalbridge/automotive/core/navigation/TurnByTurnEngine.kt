package com.universalbridge.automotive.core.navigation

import com.universalbridge.automotive.core.model.ActiveTurnByTurnRoute
import com.universalbridge.automotive.core.model.GeoPointData
import com.universalbridge.automotive.core.model.TurnDirection
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class PolylineSnapResult(
    val distanceMeters: Double,
    val snappedPoint: GeoPointData,
    val segmentIndex: Int,
)

data class NavigationProgressUpdate(
    val route: ActiveTurnByTurnRoute,
    val needsReroute: Boolean,
    val spokenAnnouncement: String? = null,
    val announcementKey: String? = null,
    val snappedPosition: GeoPointData? = null,
    val distanceFromRouteMeters: Double = 0.0,
)

/**
 * Pure, deterministic turn-by-turn GPS progression engine:
 * - Snaps the vehicle position onto the active route segment (true point-to-segment projection)
 *   so straight roads with sparse vertices never trigger false off-route recalculations.
 * - Uses accuracy-aware and stationary-safe off-route thresholds.
 * - Advances steps automatically when the vehicle reaches a maneuver point.
 * - Tracks completed intermediate stops in multi-destination routes.
 * - Emits deduplicated advance/immediate spoken guidance cues.
 */
object TurnByTurnEngine {
    private const val EARTH_RADIUS_METERS = 6_371_000.0
    private const val STEP_ADVANCE_THRESHOLD_METERS = 35.0
    private const val ARRIVAL_THRESHOLD_METERS = 45.0
    private const val ROAD_SNAP_THRESHOLD_METERS = 35.0
    private const val OFF_ROUTE_BASE_METERS = 65.0
    private const val STATIONARY_OFF_ROUTE_METERS = 150.0
    private const val MAX_ACCURACY_FOR_REROUTE_METERS = 50f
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

    /**
     * Projects [pos] orthogonally onto every polyline segment (A -> B) and returns the
     * closest snapped point and exact perpendicular distance in meters.
     */
    fun snapToPolyline(pos: GeoPointData, points: List<GeoPointData>): PolylineSnapResult? {
        if (points.isEmpty()) return null
        if (points.size == 1) {
            return PolylineSnapResult(
                distanceMeters = distanceMeters(pos, points[0]),
                snappedPoint = points[0],
                segmentIndex = 0,
            )
        }

        var bestDist = Double.MAX_VALUE
        var bestPoint = points[0]
        var bestSegmentIdx = 0

        for (i in 0 until points.lastIndex) {
            val a = points[i]
            val b = points[i + 1]
            val candidate = closestPointOnSegment(pos, a, b)
            val dist = distanceMeters(pos, candidate)
            if (dist < bestDist) {
                bestDist = dist
                bestPoint = candidate
                bestSegmentIdx = i
            }
        }
        return PolylineSnapResult(
            distanceMeters = bestDist,
            snappedPoint = bestPoint,
            segmentIndex = bestSegmentIdx,
        )
    }

    private fun closestPointOnSegment(pos: GeoPointData, a: GeoPointData, b: GeoPointData): GeoPointData {
        val refLatRad = Math.toRadians((a.latitude + b.latitude) * 0.5)
        val cosLat = cos(refLatRad).coerceAtLeast(0.01)

        val abX = Math.toRadians(b.longitude - a.longitude) * EARTH_RADIUS_METERS * cosLat
        val abY = Math.toRadians(b.latitude - a.latitude) * EARTH_RADIUS_METERS
        val apX = Math.toRadians(pos.longitude - a.longitude) * EARTH_RADIUS_METERS * cosLat
        val apY = Math.toRadians(pos.latitude - a.latitude) * EARTH_RADIUS_METERS

        val abLenSq = abX * abX + abY * abY
        if (abLenSq <= 1e-6) return a

        val t = ((apX * abX + apY * abY) / abLenSq).coerceIn(0.0, 1.0)
        return GeoPointData(
            latitude = a.latitude + (b.latitude - a.latitude) * t,
            longitude = a.longitude + (b.longitude - a.longitude) * t,
        )
    }

    fun updateWithLocation(
        route: ActiveTurnByTurnRoute,
        currentPos: GeoPointData,
        lastAnnouncedKey: String?,
        accuracyMeters: Float = 10f,
        speedMph: Int = 25,
    ): NavigationProgressUpdate {
        if (route.arrived || route.steps.isEmpty()) {
            return NavigationProgressUpdate(route = route, needsReroute = false)
        }

        // Compute true perpendicular distance to route segments and snap onto road centerline when close
        val snap = snapToPolyline(currentPos, route.polylinePoints)
        val distanceFromRoute = snap?.distanceMeters ?: 0.0
        val snappedPos = if (snap != null && distanceFromRoute <= ROAD_SNAP_THRESHOLD_METERS) {
            snap.snappedPoint
        } else {
            null
        }
        val effectivePos = snappedPos ?: currentPos

        var stepIdx = route.currentStepIndex.coerceIn(0, route.steps.lastIndex)
        var completedStops = route.completedStopCount

        // Advance past steps when reaching the next maneuver (or skipping past DEPART right away)
        while (stepIdx < route.steps.lastIndex) {
            val step = route.steps[stepIdx]
            val nextStep = route.steps[stepIdx + 1]
            val distToNextManeuver = distanceMeters(effectivePos, nextStep.maneuverPoint)

            if (step.turnDirection == TurnDirection.DEPART && stepIdx == 0 && route.steps.size > 1) {
                // Immediately show the first real upcoming turn instead of "Head north" once moving
                val distFromStart = distanceMeters(effectivePos, step.maneuverPoint)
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
        val distToFinal = distanceMeters(effectivePos, finalStep.maneuverPoint)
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
                snappedPosition = snappedPos,
                distanceFromRouteMeters = distanceFromRoute,
            )
        }

        // Compute distance to upcoming maneuver point
        val targetStep = route.steps[stepIdx]
        val distToManeuver = distanceMeters(effectivePos, targetStep.maneuverPoint)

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

        // Accuracy-aware & stationary-safe off-route check against nearest polyline segment
        val clampedAcc = accuracyMeters.coerceIn(0f, 50f)
        val effectiveOffRouteThreshold = OFF_ROUTE_BASE_METERS + clampedAcc
        val needsReroute = when {
            route.polylinePoints.size < 2 -> false
            accuracyMeters > MAX_ACCURACY_FOR_REROUTE_METERS -> false
            speedMph == 0 -> distanceFromRoute > STATIONARY_OFF_ROUTE_METERS && accuracyMeters <= 25f
            else -> distanceFromRoute > effectiveOffRouteThreshold
        }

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
            snappedPosition = snappedPos,
            distanceFromRouteMeters = distanceFromRoute,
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
}
