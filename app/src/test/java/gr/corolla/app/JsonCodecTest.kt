package gr.corolla.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JsonCodecTest {

    @Test
    fun backupRoundTripPreservesAllData() {
        val original = BackupPayload(
            odometerKm = 148250.5,
            odometerInitialized = true,
            globalLeadKm = 1200,
            carBtAddress = "AA:BB:CC:DD:EE:FF",
            carBtName = "Corolla BT",
            trackingEnabled = true,
            permissionsHidden = true,
            items = listOf(
                MaintenanceItem(
                    id = "engine_oil",
                    name = "Λάδια",
                    intervalKm = 15000,
                    intervalMonths = 12,
                    lastDoneKm = 140000.0,
                    lastDoneDateEpochDay = 20000L,
                    leadKmOverride = 1000
                )
            ),
            documents = listOf(
                CarDocument(
                    id = "kteo",
                    name = "ΚΤΕΟ",
                    expiryEpochDay = 20500L,
                    renewalMonths = 24,
                    leadDays = 30,
                    note = "OK"
                )
            ),
            serviceLog = listOf(
                ServiceLogEntry(
                    id = "log1",
                    epochDay = 20000L,
                    odometerKm = 140000.0,
                    title = "Service",
                    costEur = 120.5,
                    workshop = "Toyota",
                    note = "5W-30"
                )
            ),
            trips = listOf(
                TripRecord(
                    id = "t1",
                    startTimeMs = 1_700_000_000_000L,
                    endTimeMs = 1_700_001_200_000L,
                    distanceKm = 14.3,
                    source = "bluetooth",
                    maxSpeedKmh = 98.0,
                    speedLowKm = 4.0,
                    speedMidKm = 7.3,
                    speedHighKm = 3.0,
                    movingSeconds = 1050L
                )
            ),
            oilCheckState = OilCheckState(
                intervalKm = 1500,
                lastCheckKm = 147000.0,
                lastCheckEpochDay = 20100L,
                topUps = listOf(OilTopUp("u1", 20050L, 145000.0, 0.5, "Topup"))
            ),
            tireBatteryState = TireBatteryState(
                tireInstallKm = 120000.0,
                tireInstallEpochDay = 19500L,
                tireReplacementIntervalKm = 55000,
                tireReplacementWarnKm = 6000,
                tireReplacementMaxYears = 6,
                tireReplacementNotifyEnabled = false,
                batteryInstallEpochDay = 19800L
            ),
            parkingSpot = ParkingSpot(37.9838, 23.7275, 1_700_001_200_000L, 8.5f),
            lpgTankState = LpgTankState(enabled = true, rangeKm = 420, warnBeforeKm = 70, lastFillKm = 148000.0),
            vehicleProfile = VehicleProfile(displayName = "My Corolla", licensePlate = "ΑΒΓ-1234"),
            appearance = AppAppearance(
                themeMode = ThemeModePref.DARK,
                accentPreset = AccentPreset.HYBRID_BLUE,
                customAccentHex = "#112233",
                surfaceStyle = SurfaceStylePref.AMOLED
            )
        )

        val encoded = JsonCodec.encodeBackup(original)
        val decoded = JsonCodec.decodeBackup(encoded)
        assertNotNull(decoded)
        decoded!!
        assertEquals(148250.5, decoded.odometerKm, 0.001)
        assertEquals(1200, decoded.globalLeadKm)
        assertEquals("Corolla BT", decoded.carBtName)
        assertEquals(1, decoded.items.size)
        assertEquals(1, decoded.documents.size)
        assertEquals(1, decoded.serviceLog.size)
        assertEquals(1, decoded.trips.size)
        assertEquals(98.0, decoded.trips.first().maxSpeedKmh, 0.001)
        assertEquals(37.9838, decoded.parkingSpot!!.latitude, 0.0001)
        assertEquals(420, decoded.lpgTankState.rangeKm)
        assertEquals("My Corolla", decoded.vehicleProfile.displayName)
        assertEquals("ΑΒΓ-1234", decoded.vehicleProfile.licensePlate)
        assertEquals(ThemeModePref.DARK, decoded.appearance.themeMode)
        assertEquals("#112233", decoded.appearance.customAccentHex)
        assertEquals(SurfaceStylePref.AMOLED, decoded.appearance.surfaceStyle)
    }

    @Test
    fun backupDecodeBackwardsCompatibleWithOlderSchema() {
        val legacyJson = """
            {
              "odometerKm": 120000,
              "items": [
                { "id": "oil", "name": "Oil" }
              ]
            }
        """.trimIndent()

        val decoded = JsonCodec.decodeBackup(legacyJson)
        assertNotNull(decoded)
        decoded!!
        assertEquals(120000.0, decoded.odometerKm, 0.001)
        assertEquals(1, decoded.items.size)
        assertEquals(DefaultDocuments.createDefaults().size, decoded.documents.size)
        assertEquals("Toyota Corolla", decoded.vehicleProfile.displayName)
        assertEquals(ThemeModePref.SYSTEM, decoded.appearance.themeMode)
    }

    @Test
    fun arrayDecodersSkipMalformedEntryWithoutDroppingValidOnes() {
        val tripsJson = """
            [
              { "id": "ok1", "startTimeMs": 1000, "endTimeMs": 2000, "distanceKm": 5.2 },
              { "id": "bad_missing_dist", "startTimeMs": 1000, "endTimeMs": 2000 },
              { "id": "bad_neg_dist", "startTimeMs": 1000, "endTimeMs": 2000, "distanceKm": -3.0 },
              { "id": "ok2", "startTimeMs": 3000, "endTimeMs": 5000, "distanceKm": 12.0 }
            ]
        """.trimIndent()
        val trips = JsonCodec.decodeTrips(tripsJson)
        assertEquals(2, trips.size)
        assertEquals("ok1", trips[0].id)
        assertEquals("ok2", trips[1].id)

        val itemsJson = """
            [
              { "id": "i1", "name": "Filter" },
              { "broken": true },
              { "id": "i2", "name": "Plugs" }
            ]
        """.trimIndent()
        val items = JsonCodec.decodeItems(itemsJson)
        assertEquals(2, items.size)
        assertEquals("i1", items[0].id)
        assertEquals("i2", items[1].id)
    }

    @Test
    fun invalidParkingAndNegativeOdometerAreRejected() {
        assertNull(JsonCodec.decodeParking("""{"latitude": 120.0, "longitude": 23.0, "timestampMs": 1}"""))
        assertNull(JsonCodec.decodeParking("""{"latitude": 37.9, "longitude": 250.0, "timestampMs": 1}"""))
        assertNull(JsonCodec.decodeBackup("""{"odometerKm": -10, "items": []}"""))
        assertNull(JsonCodec.decodeBackup("""{"odometerKm": 0, "items": []}""".padEnd(JsonCodec.MAX_BACKUP_BYTES + 10, ' ')))
    }

    @Test
    fun activeTripCheckpointRoundTripWorks() {
        val cp = ActiveTripCheckpoint(
            startTimeMs = 1000L,
            lastUpdateMs = 50000L,
            distanceKm = 3.7,
            source = "bluetooth",
            maxSpeedKmh = 64.0,
            speedLowKm = 1.2,
            speedMidKm = 2.5,
            speedHighKm = 0.0,
            movingSeconds = 45L,
            lastLat = 37.98,
            lastLon = 23.72,
            lastAccM = 9.0f
        )
        val decoded = JsonCodec.decodeActiveTripCheckpoint(JsonCodec.encodeActiveTripCheckpoint(cp))
        assertNotNull(decoded)
        assertEquals(cp, decoded)
        assertTrue(decoded!!.distanceKm > 0.0)
    }
}
