package gr.corolla.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DistanceFilterTest {

    private fun fix(
        lat: Double,
        lon: Double,
        accuracyM: Float = 8f,
        hasAccuracy: Boolean = true,
        speedMps: Float = 15f,
        hasSpeed: Boolean = true,
        sec: Long = 0L
    ): GpsFix = GpsFix(
        latitude = lat,
        longitude = lon,
        accuracyM = accuracyM,
        hasAccuracy = hasAccuracy,
        speedMps = speedMps,
        hasSpeed = hasSpeed,
        timestampMs = 1_700_000_000_000L + sec * 1000L,
        elapsedNanos = 1_000_000_000_000L + sec * 1_000_000_000L
    )

    // ~111,111 meters per degree of latitude
    private fun latDeltaForMeters(meters: Double): Double = meters / 111_194.9

    @Test
    fun ignoresPoorOrMissingAccuracy() {
        val filter = DistanceFilter()
        assertEquals(0.0, filter.onFix(fix(37.9800, 23.7200, accuracyM = 10f, sec = 0)), 1e-9)

        // > 40 m accuracy must be ignored
        val deltaBadAcc = filter.onFix(
            fix(37.9800 + latDeltaForMeters(500.0), 23.7200, accuracyM = 40.5f, sec = 30)
        )
        assertEquals(0.0, deltaBadAcc, 1e-9)

        // Missing accuracy must be ignored
        val deltaNoAcc = filter.onFix(
            fix(37.9800 + latDeltaForMeters(500.0), 23.7200, hasAccuracy = false, sec = 40)
        )
        assertEquals(0.0, deltaNoAcc, 1e-9)

        // Exactly 40.0 m accuracy is accepted
        val deltaOk = filter.onFix(
            fix(37.9800 + latDeltaForMeters(500.0), 23.7200, accuracyM = 40.0f, sec = 50)
        )
        assertTrue(deltaOk in 0.49..0.51)
    }

    @Test
    fun ignoresJitterBelow20mButAccumulatesSlowRealTravel() {
        val filter = DistanceFilter()
        val baseLat = 37.9800
        assertEquals(0.0, filter.onFix(fix(baseLat, 23.7200, sec = 0)), 1e-9)

        // Jitter +12m then back to base -> both ignored, zero creep
        assertEquals(0.0, filter.onFix(fix(baseLat + latDeltaForMeters(12.0), 23.7200, sec = 3)), 1e-9)
        assertEquals(0.0, filter.onFix(fix(baseLat, 23.7200, sec = 6)), 1e-9)

        // Slow progress: +12m (ignored, anchor remains baseLat) then +25m from baseLat (accepted)
        assertEquals(0.0, filter.onFix(fix(baseLat + latDeltaForMeters(12.0), 23.7200, sec = 9)), 1e-9)
        val accepted = filter.onFix(fix(baseLat + latDeltaForMeters(25.0), 23.7200, sec = 12))
        assertTrue("Expected ~0.025 km, got $accepted", accepted in 0.024..0.026)
    }

    @Test
    fun rejectsUnrealisticSpeedJumps() {
        val filter = DistanceFilter()
        val baseLat = 37.9800
        assertEquals(0.0, filter.onFix(fix(baseLat, 23.7200, sec = 0)), 1e-9)

        // 150 m in 1 s => 150 m/s (>= 70 m/s) -> rejected
        val jumpImplied = filter.onFix(
            fix(baseLat + latDeltaForMeters(150.0), 23.7200, speedMps = 15f, sec = 1)
        )
        assertEquals(0.0, jumpImplied, 1e-9)

        // 100 m in 5 s (20 m/s implied) but reported speed >= 70 m/s -> rejected
        val jumpReported = filter.onFix(
            fix(baseLat + latDeltaForMeters(100.0), 23.7200, speedMps = 72f, sec = 5)
        )
        assertEquals(0.0, jumpReported, 1e-9)

        // Valid 100 m in 8 s at 12.5 m/s -> accepted
        val valid = filter.onFix(
            fix(baseLat + latDeltaForMeters(100.0), 23.7200, speedMps = 12.5f, sec = 8)
        )
        assertTrue("Expected ~0.100 km, got $valid", valid in 0.095..0.105)
    }

    @Test
    fun accumulatesMultiSegmentDriveInKm() {
        val filter = DistanceFilter()
        var lat = 37.9800
        var totalKm = 0.0
        totalKm += filter.onFix(fix(lat, 23.7200, sec = 0))

        for (step in 1..4) {
            lat += latDeltaForMeters(45.0)
            totalKm += filter.onFix(fix(lat, 23.7200, speedMps = 15f, sec = step * 3L))
        }
        assertTrue("Expected ~0.180 km, got $totalKm", totalKm in 0.175..0.185)
    }
}
