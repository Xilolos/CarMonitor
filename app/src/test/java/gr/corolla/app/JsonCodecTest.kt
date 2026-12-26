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
        assertEquals(VehicleProfile.DEFAULT_DISPLAY_NAME, decoded.vehicleProfile.displayName)
        assertEquals(ThemeModePref.SYSTEM, decoded.appearance.themeMode)
        assertEquals(OdometerStyle.MECHANICAL, decoded.appearance.odometerStyle)
    }

    @Test
    fun vehicleProfileMultiCarRoundTripAndLegacyLpgInference() {
        val evProfile = VehicleProfile(
            displayName = "Model 3",
            make = "Tesla",
            model = "Model 3",
            year = "2023",
            fuelType = FuelType.ELECTRIC,
            timingType = TimingType.NONE
        )
        val encodedEv = JsonCodec.encodeVehicleProfile(evProfile)
        val decodedEv = JsonCodec.decodeVehicleProfile(encodedEv)
        assertEquals("Tesla", decodedEv.make)
        assertEquals("Model 3", decodedEv.model)
        assertEquals(FuelType.ELECTRIC, decodedEv.fuelType)
        assertEquals(TimingType.NONE, decodedEv.timingType)
        assertEquals("Model 3", decodedEv.resolvedDisplayName())

        val legacyLpg = """{"displayName":"Toyota Corolla","fuel":"Βενζίνη / Υγραέριο (LPG)"}"""
        val inferred = JsonCodec.decodeVehicleProfile(legacyLpg)
        assertEquals(FuelType.PETROL_LPG, inferred.fuelType)
        assertEquals(TimingType.CHAIN, inferred.timingType)

        val appJson = JsonCodec.encodeAppearance(
            AppAppearance(odometerStyle = OdometerStyle.DIGITAL_LCD, themeMode = ThemeModePref.DARK)
        )
        val decodedApp = JsonCodec.decodeAppearance(appJson)
        assertEquals(OdometerStyle.DIGITAL_LCD, decodedApp.odometerStyle)
    }

    @Test
    fun defaultSchedulesAndDocumentsAdaptToVehicleType() {
        val petrolChain = DefaultMaintenanceItems.forVehicle(FuelType.PETROL, TimingType.CHAIN)
        assertTrue(petrolChain.any { it.id == "engine_oil" })
        assertTrue(petrolChain.none { it.id == "lpg_vapor_filter" })
        assertTrue(petrolChain.none { it.id == "timing_belt" })

        val dieselBelt = DefaultMaintenanceItems.forVehicle(FuelType.DIESEL, TimingType.BELT)
        assertTrue(dieselBelt.any { it.id == "diesel_filter" })
        assertTrue(dieselBelt.any { it.id == "dpf_egr_check" })
        assertTrue(dieselBelt.any { it.id == "timing_belt" })

        val lpgItems = DefaultMaintenanceItems.forVehicle(FuelType.PETROL_LPG, TimingType.CHAIN)
        assertTrue(lpgItems.any { it.id == "lpg_vapor_filter" })
        assertTrue(lpgItems.any { it.id == "lpg_liquid_filter" })
        assertTrue(lpgItems.any { it.id == "lpg_tank" })

        val hybridItems = DefaultMaintenanceItems.forVehicle(FuelType.HYBRID, TimingType.CHAIN)
        assertTrue(hybridItems.any { it.id == "hybrid_battery_filter" })

        val evItems = DefaultMaintenanceItems.forVehicle(FuelType.ELECTRIC, TimingType.BELT)
        assertTrue(evItems.none { it.id == "engine_oil" })
        assertTrue(evItems.none { it.id == "timing_belt" })

        val evDocs = DefaultDocuments.forVehicle(FuelType.ELECTRIC)
        assertTrue(evDocs.none { it.id == "kek" })
        assertTrue(evDocs.none { it.id == "lpg_tank" })

        val lpgDocs = DefaultDocuments.forVehicle(FuelType.PETROL_LPG)
        assertTrue(lpgDocs.any { it.id == "kek" })
        assertTrue(lpgDocs.none { it.id == "lpg_tank" })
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

    @Test
    fun customChecksRoundTripAndSkipMalformedEntries() {
        val raw = """
            [
              { "id": "c1", "name": "Πίεση ελαστικών", "intervalDays": 30, "lastCheckEpochDay": 20000, "note": "2.2 bar" },
              { "id": "bad_blank", "name": "   ", "intervalDays": 10 },
              { "broken": 1 },
              { "id": "c2", "name": "Ψυκτικό", "intervalKm": 2000, "intervalDays": 60, "lastCheckKm": 150000.0 }
            ]
        """.trimIndent()
        val decoded = JsonCodec.decodeCustomChecks(raw)
        assertEquals(2, decoded.size)
        assertEquals("c1", decoded[0].id)
        assertEquals(30, decoded[0].intervalDays)
        assertEquals("2.2 bar", decoded[0].note)
        assertEquals("c2", decoded[1].id)
        assertEquals(2000, decoded[1].intervalKm)

        val roundTripped = JsonCodec.decodeCustomChecks(JsonCodec.encodeCustomChecks(decoded))
        assertEquals(decoded, roundTripped)

        val backup = BackupPayload(
            odometerKm = 150_000.0,
            odometerInitialized = true,
            globalLeadKm = 1000,
            carBtAddress = null,
            carBtName = null,
            trackingEnabled = false,
            permissionsHidden = false,
            items = emptyList(),
            documents = emptyList(),
            serviceLog = emptyList(),
            trips = emptyList(),
            oilCheckState = OilCheckState(),
            tireBatteryState = TireBatteryState(),
            parkingSpot = null,
            customChecks = decoded
        )
        val decodedBackup = JsonCodec.decodeBackup(JsonCodec.encodeBackup(backup))
        assertNotNull(decodedBackup)
        assertEquals(2, decodedBackup!!.customChecks.size)
        assertEquals("Πίεση ελαστικών", decodedBackup.customChecks[0].name)

        // Legacy backup without customChecks field defaults to emptyList
        val legacy = JsonCodec.decodeBackup("""{"odometerKm": 10000, "items": []}""")
        assertNotNull(legacy)
        assertTrue(legacy!!.customChecks.isEmpty())
    }

    @Test
    fun stringListEncodeDecodeSkipsBlankAndDuplicates() {
        val encoded = JsonCodec.encodeStringList(listOf("default", "veh_a", " ", "veh_a", "veh_b"))
        val decoded = JsonCodec.decodeStringList(encoded)
        assertEquals(listOf("default", "veh_a", "veh_b"), decoded)
        assertTrue(JsonCodec.decodeStringList(null).isEmpty())
        assertTrue(JsonCodec.decodeStringList("not-json").isEmpty())
    }

    @Test
    fun multiVehicleBackupRoundTripPreservesIndependentVehicles() {
        val v1 = VehicleBackupEntry(
            vehicleId = DEFAULT_VEHICLE_ID,
            odometerKm = 148000.0,
            odometerInitialized = true,
            globalLeadKm = 1000,
            carBtAddress = "AA:BB:CC:11:22:33",
            carBtName = "Corolla BT",
            trackingEnabled = true,
            items = listOf(MaintenanceItem("engine_oil", "Λάδια Corolla", 15000, 12, 140000.0, 20000L, null)),
            documents = listOf(CarDocument("kteo", "ΚΤΕΟ", 20500L, 24, 30)),
            serviceLog = emptyList(),
            trips = emptyList(),
            oilCheckState = OilCheckState(intervalKm = 1500, lastCheckKm = 147000.0),
            tireBatteryState = TireBatteryState(),
            parkingSpot = ParkingSpot(37.98, 23.72, 1000L, 5f),
            lpgTankState = LpgTankState(enabled = true, rangeKm = 400),
            vehicleProfile = VehicleProfile(displayName = "Corolla", make = "Toyota", model = "Corolla", fuelType = FuelType.PETROL_LPG),
            appearance = AppAppearance(accentPreset = AccentPreset.TOYOTA_RED, odometerStyle = OdometerStyle.MECHANICAL),
            customChecks = listOf(CustomCheckItem("c1", "Πίεση ελαστικών", null, 30))
        )
        val v2 = VehicleBackupEntry(
            vehicleId = "veh_2",
            odometerKm = 32500.5,
            odometerInitialized = true,
            globalLeadKm = 2000,
            carBtAddress = "DD:EE:FF:44:55:66",
            carBtName = "Yaris BT",
            trackingEnabled = false,
            items = listOf(MaintenanceItem("hybrid_battery_filter", "Φίλτρο Hybrid", 15000, 12, 30000.0, 20100L, null)),
            documents = listOf(CarDocument("insurance", "Ασφάλεια", 20400L, 6, 15)),
            serviceLog = listOf(ServiceLogEntry("s1", 20100L, 30000.0, "Service Yaris", 180.0)),
            trips = emptyList(),
            oilCheckState = OilCheckState(intervalKm = 3000),
            tireBatteryState = TireBatteryState(),
            parkingSpot = null,
            lpgTankState = LpgTankState(enabled = false),
            vehicleProfile = VehicleProfile(displayName = "Yaris", make = "Toyota", model = "Yaris", fuelType = FuelType.HYBRID),
            appearance = AppAppearance(accentPreset = AccentPreset.HYBRID_BLUE, odometerStyle = OdometerStyle.OPTITRON),
            customChecks = emptyList()
        )
        val payload = BackupPayload(
            odometerKm = v2.odometerKm,
            odometerInitialized = true,
            globalLeadKm = 2000,
            carBtAddress = v2.carBtAddress,
            carBtName = v2.carBtName,
            trackingEnabled = false,
            permissionsHidden = false,
            items = v2.items,
            documents = v2.documents,
            serviceLog = v2.serviceLog,
            trips = emptyList(),
            oilCheckState = v2.oilCheckState,
            tireBatteryState = v2.tireBatteryState,
            parkingSpot = null,
            vehicleProfile = v2.vehicleProfile,
            appearance = v2.appearance,
            activeVehicleId = "veh_2",
            vehicles = listOf(v1, v2)
        )

        val encoded = JsonCodec.encodeBackup(payload)
        assertTrue(encoded.contains("\"schemaVersion\": 2"))
        val decoded = JsonCodec.decodeBackup(encoded)
        assertNotNull(decoded)
        decoded!!
        assertEquals("veh_2", decoded.activeVehicleId)
        assertEquals(2, decoded.vehicles.size)
        assertEquals(DEFAULT_VEHICLE_ID, decoded.vehicles[0].vehicleId)
        assertEquals("Corolla", decoded.vehicles[0].vehicleProfile.resolvedDisplayName())
        assertEquals(OdometerStyle.MECHANICAL, decoded.vehicles[0].appearance.odometerStyle)
        assertEquals(AccentPreset.TOYOTA_RED, decoded.vehicles[0].appearance.accentPreset)
        assertEquals(1, decoded.vehicles[0].customChecks.size)
        assertEquals("veh_2", decoded.vehicles[1].vehicleId)
        assertEquals("Yaris", decoded.vehicles[1].vehicleProfile.resolvedDisplayName())
        assertEquals(OdometerStyle.OPTITRON, decoded.vehicles[1].appearance.odometerStyle)
        assertEquals(AccentPreset.HYBRID_BLUE, decoded.vehicles[1].appearance.accentPreset)
        assertEquals("DD:EE:FF:44:55:66", decoded.vehicles[1].carBtAddress)
    }

    @Test
    fun activeTripCheckpointVehicleIdRoundTripAndLegacyDefault() {
        val cp = ActiveTripCheckpoint(
            startTimeMs = 1000L,
            lastUpdateMs = 9000L,
            distanceKm = 4.2,
            source = "bluetooth",
            vehicleId = "veh_second"
        )
        val decoded = JsonCodec.decodeActiveTripCheckpoint(JsonCodec.encodeActiveTripCheckpoint(cp))
        assertNotNull(decoded)
        assertEquals("veh_second", decoded!!.vehicleId)

        val legacy = """{"startTimeMs":1000,"lastUpdateMs":5000,"distanceKm":2.1,"source":"manual"}"""
        val decodedLegacy = JsonCodec.decodeActiveTripCheckpoint(legacy)
        assertNotNull(decodedLegacy)
        assertEquals(DEFAULT_VEHICLE_ID, decodedLegacy!!.vehicleId)
    }
}
