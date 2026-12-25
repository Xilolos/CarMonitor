package gr.corolla.app

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class GpsFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyM: Float,
    val hasAccuracy: Boolean,
    val speedMps: Float,
    val hasSpeed: Boolean,
    val timestampMs: Long,
    val elapsedNanos: Long
)

class DistanceFilter(
    private val maxAccuracyM: Float = 40f,
    private val minMovementM: Float = 20f,
    private val maxSpeedMps: Double = 70.0,
    private val distanceMetersFn: (GpsFix, GpsFix) -> Float = ::haversineMeters
) {
    var lastAccepted: GpsFix? = null
        private set

    fun reset() {
        lastAccepted = null
    }

    /**
     * Evaluates a new GPS fix and returns the accepted delta in kilometers, or 0.0 if ignored.
     */
    fun onFix(fix: GpsFix): Double {
        if (!fix.hasAccuracy || fix.accuracyM < 0f || fix.accuracyM > maxAccuracyM) {
            return 0.0
        }
        val prev = lastAccepted
        if (prev == null) {
            lastAccepted = fix
            return 0.0
        }

        val distM = distanceMetersFn(prev, fix).toDouble()
        if (distM.isNaN() || distM.isInfinite() || distM < minMovementM) {
            return 0.0
        }

        val dtSec = computeDeltaSeconds(prev, fix)
        if (dtSec <= 0.0) {
            return 0.0
        }

        val impliedSpeedMps = distM / dtSec
        if (impliedSpeedMps >= maxSpeedMps || (fix.hasSpeed && fix.speedMps >= maxSpeedMps)) {
            if (dtSec >= 10.0) {
                lastAccepted = fix
            }
            return 0.0
        }

        lastAccepted = fix
        return distM / 1000.0
    }

    private fun computeDeltaSeconds(prev: GpsFix, curr: GpsFix): Double {
        if (curr.elapsedNanos > 0L && prev.elapsedNanos > 0L) {
            return (curr.elapsedNanos - prev.elapsedNanos) / 1_000_000_000.0
        }
        return (curr.timestampMs - prev.timestampMs) / 1000.0
    }

    companion object {
        private const val EARTH_RADIUS_METERS = 6_371_000.0

        fun haversineMeters(a: GpsFix, b: GpsFix): Float {
            val lat1 = Math.toRadians(a.latitude)
            val lat2 = Math.toRadians(b.latitude)
            val dLat = lat2 - lat1
            val dLon = Math.toRadians(b.longitude - a.longitude)
            val sinLat = sin(dLat / 2.0)
            val sinLon = sin(dLon / 2.0)
            val h = sinLat * sinLat + cos(lat1) * cos(lat2) * sinLon * sinLon
            val c = 2.0 * atan2(sqrt(h), sqrt((1.0 - h).coerceAtLeast(0.0)))
            return (EARTH_RADIUS_METERS * c).toFloat()
        }
    }
}
