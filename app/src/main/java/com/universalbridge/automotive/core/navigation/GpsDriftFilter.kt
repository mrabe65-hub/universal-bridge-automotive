package com.universalbridge.automotive.core.navigation

import kotlin.math.max

data class RawGpsSample(
    val latitude: Double,
    val longitude: Double,
    val speedMph: Int,
    val bearingDeg: Float,
    val accuracyMeters: Float,
    val provider: String,
    val timestampMs: Long,
)

data class FilteredGpsFix(
    val latitude: Double,
    val longitude: Double,
    val speedMph: Int,
    val bearingDeg: Float,
    val accuracyMeters: Float,
    val provider: String,
)

/**
 * Pure, deterministic GPS stabilizer for automotive head units & phones:
 * 1. Prioritizes high-precision providers (`gps` / `fused`) and ignores noisy `network` /
 *    cell-tower fixes whenever GPS has locked within the last 12 seconds.
 * 2. Rejects blurry low-accuracy readings (> 50 m once locked).
 * 3. Rejects impossible single-fix teleport spikes (> 80 m jump implying > 150 mph), while
 *    recovering cleanly after 3 consistent fixes (e.g. exiting a tunnel).
 * 4. Clamps small stationary GPS jitter at red lights / while parked (`speedMph == 0`).
 * 5. Applies accuracy-weighted exponential smoothing so the vehicle marker glides smoothly.
 */
class GpsDriftFilter {
    private var lastAccepted: FilteredGpsFix? = null
    private var lastAcceptedTimeMs: Long = 0L
    private var lastHighPrecisionTimeMs: Long = 0L
    private var consecutiveSpikeCount: Int = 0

    fun reset() {
        lastAccepted = null
        lastAcceptedTimeMs = 0L
        lastHighPrecisionTimeMs = 0L
        consecutiveSpikeCount = 0
    }

    fun filter(sample: RawGpsSample): FilteredGpsFix? {
        val isHighPrecision = isHighPrecisionProvider(sample.provider)
        val accuracy = sample.accuracyMeters.takeIf { it > 0f } ?: 25f
        val prev = lastAccepted

        // 1. Ignore coarse cell/Wi-Fi network fixes whenever GPS/Fused has reported recently
        if (!isHighPrecision && lastHighPrecisionTimeMs > 0L) {
            val sinceGpsMs = sample.timestampMs - lastHighPrecisionTimeMs
            if (sinceGpsMs in 0L..GPS_PREFERENCE_WINDOW_MS) {
                return null
            }
        }

        // 2. Reject very inaccurate fixes once we already have a reliable lock
        val sincePrevMs = if (prev != null) (sample.timestampMs - lastAcceptedTimeMs).coerceAtLeast(0L) else Long.MAX_VALUE
        if (prev != null && sincePrevMs <= STALE_LOCK_WINDOW_MS && accuracy > MAX_LOCKED_ACCURACY_METERS) {
            return null
        }
        if (prev == null && accuracy > MAX_COLD_START_ACCURACY_METERS) {
            // Still allow if it's a GPS fix, otherwise wait for a better initial fix
            if (!isHighPrecision) return null
        }

        // First accepted fix initializes the filter state
        if (prev == null) {
            val initial = FilteredGpsFix(
                latitude = sample.latitude,
                longitude = sample.longitude,
                speedMph = sample.speedMph,
                bearingDeg = sample.bearingDeg,
                accuracyMeters = accuracy,
                provider = sample.provider,
            )
            accept(initial, sample.timestampMs, isHighPrecision)
            return initial
        }

        // 3. Reject impossible teleport spikes (e.g. bouncing 300 m in 1 second)
        val jumpMeters = TurnByTurnEngine.distanceMeters(
            prev.latitude,
            prev.longitude,
            sample.latitude,
            sample.longitude,
        )
        val dtSec = (sincePrevMs / 1000.0).coerceAtLeast(0.5)
        val impliedSpeedMph = (jumpMeters / dtSec) * 2.2369363
        if (sincePrevMs <= 10_000L && jumpMeters > MAX_SINGLE_JUMP_METERS && impliedSpeedMph > MAX_PLAUSIBLE_SPEED_MPH) {
            consecutiveSpikeCount += 1
            if (consecutiveSpikeCount < SPIKE_RECOVERY_FIX_COUNT) {
                return null
            }
            // 3 consecutive fixes agree on the new area (e.g. tunnel exit) -> snap cleanly
            val recovered = FilteredGpsFix(
                latitude = sample.latitude,
                longitude = sample.longitude,
                speedMph = sample.speedMph,
                bearingDeg = sample.bearingDeg,
                accuracyMeters = accuracy,
                provider = sample.provider,
            )
            accept(recovered, sample.timestampMs, isHighPrecision)
            return recovered
        }
        consecutiveSpikeCount = 0

        // 4. Clamp stationary drift while parked or stopped at a red light
        if (sample.speedMph == 0) {
            val deadbandMeters = max(STATIONARY_MIN_DEADBAND_METERS, accuracy * 0.75)
            if (jumpMeters < deadbandMeters) {
                val held = prev.copy(
                    speedMph = 0,
                    accuracyMeters = accuracy,
                    provider = sample.provider,
                )
                accept(held, sample.timestampMs, isHighPrecision)
                return held
            }
        }

        // 5. Accuracy-weighted exponential smoothing
        val alpha = computeSmoothingAlpha(accuracyMeters = accuracy, speedMph = sample.speedMph, dtSec = dtSec)
        val smoothLat = prev.latitude + (sample.latitude - prev.latitude) * alpha
        val smoothLon = prev.longitude + (sample.longitude - prev.longitude) * alpha
        val smoothBearing = if (sample.speedMph > 2 && sample.bearingDeg != 0f) sample.bearingDeg else prev.bearingDeg

        val filtered = FilteredGpsFix(
            latitude = smoothLat,
            longitude = smoothLon,
            speedMph = sample.speedMph,
            bearingDeg = smoothBearing,
            accuracyMeters = accuracy,
            provider = sample.provider,
        )
        accept(filtered, sample.timestampMs, isHighPrecision)
        return filtered
    }

    private fun accept(fix: FilteredGpsFix, timestampMs: Long, isHighPrecision: Boolean) {
        lastAccepted = fix
        lastAcceptedTimeMs = timestampMs
        if (isHighPrecision) {
            lastHighPrecisionTimeMs = timestampMs
        }
        consecutiveSpikeCount = 0
    }

    private fun computeSmoothingAlpha(accuracyMeters: Float, speedMph: Int, dtSec: Double): Double {
        // Fresh, high-accuracy, or fast-moving fixes trust new measurements more;
        // slower/blurrier fixes smooth more aggressively to eliminate drift.
        val accuracyFactor = when {
            accuracyMeters <= 8f -> 0.85
            accuracyMeters <= 15f -> 0.72
            accuracyMeters <= 25f -> 0.55
            else -> 0.38
        }
        val speedBoost = if (speedMph >= 25) 0.12 else 0.0
        val timeBoost = if (dtSec >= 3.0) 0.15 else 0.0
        return (accuracyFactor + speedBoost + timeBoost).coerceIn(0.35, 0.92)
    }

    private fun isHighPrecisionProvider(provider: String): Boolean {
        val p = provider.lowercase()
        return p == "gps" || p == "fused"
    }

    companion object {
        private const val GPS_PREFERENCE_WINDOW_MS = 12_000L
        private const val STALE_LOCK_WINDOW_MS = 15_000L
        private const val MAX_LOCKED_ACCURACY_METERS = 50f
        private const val MAX_COLD_START_ACCURACY_METERS = 150f
        private const val MAX_SINGLE_JUMP_METERS = 80.0
        private const val MAX_PLAUSIBLE_SPEED_MPH = 150.0
        private const val SPIKE_RECOVERY_FIX_COUNT = 3
        private const val STATIONARY_MIN_DEADBAND_METERS = 12.0
    }
}
