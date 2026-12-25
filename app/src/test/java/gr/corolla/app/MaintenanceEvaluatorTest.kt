package gr.corolla.app

import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothProfile
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class MaintenanceEvaluatorTest {

    @Test
    fun petrolLpgDefaultsAndDocumentsMatchSchedule() {
        val defaults = DefaultMaintenanceItems.forVehicle(FuelType.PETROL_LPG, TimingType.CHAIN)
        assertEquals(13, defaults.size)

        val oil = defaults.first { it.id == "engine_oil" }
        assertEquals(15_000, oil.intervalKm)
        assertEquals(12, oil.intervalMonths)

        val lpgVapor = defaults.first { it.id == "lpg_vapor_filter" }
        assertEquals(15_000, lpgVapor.intervalKm)
        assertEquals(12, lpgVapor.intervalMonths)

        val lpgLiquid = defaults.first { it.id == "lpg_liquid_filter" }
        assertEquals(30_000, lpgLiquid.intervalKm)
        assertEquals(24, lpgLiquid.intervalMonths)

        val plugs = defaults.first { it.id == "spark_plugs" }
        assertEquals(30_000, plugs.intervalKm)
        assertEquals(24, plugs.intervalMonths)

        val valves = defaults.first { it.id == "valve_clearance" }
        assertEquals(35_000, valves.intervalKm)
        assertEquals(36, valves.intervalMonths)

        val lpgTank = defaults.first { it.id == "lpg_tank" }
        assertNull(lpgTank.intervalKm)
        assertEquals(120, lpgTank.intervalMonths)

        val docs = DefaultDocuments.forVehicle(FuelType.PETROL_LPG)
        assertEquals(4, docs.size)
        assertTrue(docs.none { it.id == "lpg_tank" })
    }

    @Test
    fun wholeKmAndTripFormattingHaveNoDecimalDigit() {
        val formattedOdo = MaintenanceEvaluator.formatKmWhole(185_420.6)
        assertFalse("Should not contain decimal comma", formattedOdo.contains(","))
        assertEquals("185.421 km", formattedOdo)

        assertEquals("0 km", MaintenanceEvaluator.formatTripDistance(0.002))
        assertEquals("350 m", MaintenanceEvaluator.formatTripDistance(0.35))
        assertEquals("4 km", MaintenanceEvaluator.formatTripDistance(4.2))
    }

    @Test
    fun unknownWhenNoLastDoneRecorded() {
        val oil = DefaultMaintenanceItems.createDefaults().first { it.id == "engine_oil" }
        val eval = MaintenanceEvaluator.evaluate(
            item = oil,
            currentOdometerKm = 185_000.0,
            todayEpochDay = LocalDate.of(2026, 12, 5).toEpochDay(),
            globalLeadKm = 1000
        )
        assertEquals(MaintenanceStatus.UNKNOWN, eval.status)
    }

    @Test
    fun kmThresholdsAndLeadOverride() {
        val base = MaintenanceItem(
            id = "oil",
            name = "Λάδια",
            intervalKm = 15_000,
            intervalMonths = null,
            lastDoneKm = 100_000.0,
            lastDoneDateEpochDay = null,
            leadKmOverride = null
        )
        val day = LocalDate.of(2026, 12, 5).toEpochDay()

        assertEquals(MaintenanceStatus.OK, MaintenanceEvaluator.evaluate(base, 113_500.0, day, 1000).status)
        assertEquals(MaintenanceStatus.SOON, MaintenanceEvaluator.evaluate(base, 114_100.0, day, 1000).status)
        assertEquals(MaintenanceStatus.OVERDUE, MaintenanceEvaluator.evaluate(base, 115_000.0, day, 1000).status)

        val customLead = base.copy(leadKmOverride = 500)
        assertEquals(MaintenanceStatus.OK, MaintenanceEvaluator.evaluate(customLead, 114_100.0, day, 1000).status)
        assertEquals(MaintenanceStatus.SOON, MaintenanceEvaluator.evaluate(customLead, 114_600.0, day, 1000).status)
    }

    @Test
    fun documentEvaluationAndCycleDedupe() {
        val today = LocalDate.of(2026, 12, 5).toEpochDay()
        val kteo = CarDocument("kteo", "ΚΤΕΟ", expiryEpochDay = today + 45L, renewalMonths = 24, leadDays = 30)
        assertEquals(MaintenanceStatus.OK, MaintenanceEvaluator.evaluateDocument(kteo, today).status)

        val soonKteo = kteo.copy(expiryEpochDay = today + 15L)
        val soonEval = MaintenanceEvaluator.evaluateDocument(soonKteo, today)
        assertEquals(MaintenanceStatus.SOON, soonEval.status)
        assertEquals(CycleAlertAction.NOTIFY_SOON, MaintenanceChecker.decideDocumentAction(soonKteo, soonEval))

        val alreadySoon = soonKteo.copy(notifiedSoonKey = soonKteo.cycleKey())
        assertEquals(CycleAlertAction.NO_OP, MaintenanceChecker.decideDocumentAction(alreadySoon, soonEval))

        val expiredKteo = alreadySoon.copy(expiryEpochDay = today)
        val expEval = MaintenanceEvaluator.evaluateDocument(expiredKteo, today)
        assertEquals(MaintenanceStatus.OVERDUE, expEval.status)
        assertEquals(CycleAlertAction.NOTIFY_OVERDUE, MaintenanceChecker.decideDocumentAction(expiredKteo, expEval))
    }

    @Test
    fun oilCheckAndBurnRateCalculation() {
        val state = OilCheckState(
            intervalKm = 1500,
            lastCheckKm = 180_000.0,
            topUps = listOf(
                OilTopUp("2", 100L, 182_000.0, 0.5),
                OilTopUp("1", 50L, 180_000.0, 0.4)
            )
        )
        val evalSoon = MaintenanceEvaluator.evaluateOilCheck(state, 181_300.0)
        assertEquals(MaintenanceStatus.SOON, evalSoon.status)

        val evalOverdue = MaintenanceEvaluator.evaluateOilCheck(state, 182_000.0)
        assertEquals(MaintenanceStatus.OVERDUE, evalOverdue.status)
        assertNotNull(evalOverdue.litersPer1000Km)
        assertEquals(0.25, evalOverdue.litersPer1000Km!!, 0.01)
    }

    @Test
    fun tireRotationAndBatteryAgeEvaluation() {
        val installDay = LocalDate.of(2022, 1, 1).toEpochDay()
        val state = TireBatteryState(
            tireInstallKm = 150_000.0,
            tireInstallEpochDay = installDay,
            tireLastRotationKm = 160_000.0,
            batteryInstallEpochDay = installDay
        )
        val today = LocalDate.of(2026, 2, 15).toEpochDay() // ~49 months old
        val eval = MaintenanceEvaluator.evaluateTireBattery(state, 169_300.0, today)
        assertEquals(MaintenanceStatus.SOON, eval.tireStatus) // 700 km to rotation & 49m old
        assertEquals(MaintenanceStatus.OVERDUE, eval.batteryStatus) // >= 48m old
    }

    @Test
    fun tripStatsDetectCityDriving() {
        val zone = ZoneId.of("Europe/Athens")
        val day = LocalDate.of(2026, 12, 5)
        val baseMs = day.atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
        val trips = (0 until 6).map { i ->
            val start = baseMs + i * 3_600_000L
            TripRecord("t$i", start, start + 600_000L, distanceKm = 4.5, source = "bluetooth")
        }
        val stats = MaintenanceEvaluator.analyzeTrips(trips, day.toEpochDay(), zone)
        assertEquals(6, stats.monthTrips)
        assertEquals(27.0, stats.monthKm, 0.01)
        assertEquals(100, stats.shortCityPercent)
        assertTrue(stats.isMostlyCityDriving)
    }

    @Test
    fun notificationCycleDedupeResetsWhenDone() {
        val day = LocalDate.of(2026, 6, 1).toEpochDay()
        val item = MaintenanceItem(
            id = "oil",
            name = "Λάδια",
            intervalKm = 15_000,
            intervalMonths = 12,
            lastDoneKm = 100_000.0,
            lastDoneDateEpochDay = LocalDate.of(2026, 1, 1).toEpochDay(),
            leadKmOverride = null
        )
        val cycle = item.cycleKey()

        val evalOk = MaintenanceEvaluator.evaluate(item, 105_000.0, day, 1000)
        assertEquals(CycleAlertAction.NO_OP, MaintenanceChecker.decideAction(item, evalOk))

        val evalSoon = MaintenanceEvaluator.evaluate(item, 114_200.0, day, 1000)
        assertEquals(CycleAlertAction.NOTIFY_SOON, MaintenanceChecker.decideAction(item, evalSoon))

        val afterSoonNotified = item.copy(notifiedSoonCycleKey = cycle)
        assertEquals(CycleAlertAction.NO_OP, MaintenanceChecker.decideAction(afterSoonNotified, evalSoon))

        val evalOverdue = MaintenanceEvaluator.evaluate(afterSoonNotified, 115_100.0, day, 1000)
        assertEquals(CycleAlertAction.NOTIFY_OVERDUE, MaintenanceChecker.decideAction(afterSoonNotified, evalOverdue))

        val afterOverdueNotified = afterSoonNotified.copy(notifiedOverdueCycleKey = cycle)
        assertEquals(CycleAlertAction.NO_OP, MaintenanceChecker.decideAction(afterOverdueNotified, evalOverdue))

        val nextCycle = item.copy(
            lastDoneKm = 115_100.0,
            lastDoneDateEpochDay = day,
            notifiedSoonCycleKey = null,
            notifiedOverdueCycleKey = null
        )
        assertNotEquals(cycle, nextCycle.cycleKey())
    }

    @Test
    fun lpgTankRangeEvaluationAndNotificationCycle() {
        val uninitialized = LpgTankState(enabled = true)
        assertEquals(
            MaintenanceStatus.UNKNOWN,
            MaintenanceEvaluator.evaluateLpgTank(uninitialized, 180_000.0).status
        )

        val state = uninitialized.copy(lastFillKm = 180_000.0, lastFillEpochDay = 20_000L)
        val cycle = state.cycleKey()

        val evalOk = MaintenanceEvaluator.evaluateLpgTank(state, 180_200.0)
        assertEquals(MaintenanceStatus.OK, evalOk.status)
        assertEquals(50, evalOk.percentRemaining)
        assertEquals(CycleAlertAction.NO_OP, MaintenanceChecker.decideLpgAction(state, evalOk))

        // 340 km driven => 60 km left (warnBeforeKm = 60) -> SOON
        val evalSoon = MaintenanceEvaluator.evaluateLpgTank(state, 180_340.0)
        assertEquals(MaintenanceStatus.SOON, evalSoon.status)
        assertEquals(15, evalSoon.percentRemaining)
        assertEquals(CycleAlertAction.NOTIFY_SOON, MaintenanceChecker.decideLpgAction(state, evalSoon))

        val afterSoon = state.copy(notifiedSoonCycleKey = cycle)
        assertEquals(CycleAlertAction.NO_OP, MaintenanceChecker.decideLpgAction(afterSoon, evalSoon))

        // 405 km driven -> OVERDUE
        val evalEmpty = MaintenanceEvaluator.evaluateLpgTank(afterSoon, 180_405.0)
        assertEquals(MaintenanceStatus.OVERDUE, evalEmpty.status)
        assertEquals(0, evalEmpty.percentRemaining)
        assertEquals(CycleAlertAction.NOTIFY_OVERDUE, MaintenanceChecker.decideLpgAction(afterSoon, evalEmpty))

        val afterEmpty = afterSoon.copy(notifiedEmptyCycleKey = cycle)
        assertEquals(CycleAlertAction.NO_OP, MaintenanceChecker.decideLpgAction(afterEmpty, evalEmpty))

        // Refilled -> resets cycle and returns to OK 100%
        val refilled = state.copy(lastFillKm = 180_405.0, lastFillEpochDay = 20_005L)
        assertNotEquals(cycle, refilled.cycleKey())
        val evalFull = MaintenanceEvaluator.evaluateLpgTank(refilled, 180_405.0)
        assertEquals(MaintenanceStatus.OK, evalFull.status)
        assertEquals(100, evalFull.percentRemaining)
    }

    @Test
    fun lpgTankKmAgoCalculationAndEvaluation() {
        val odo = 185_000.0
        val baseState = LpgTankState(enabled = true, rangeKm = 400, warnBeforeKm = 60)

        // Presets: 0, 100, 200, 300 km ago
        val presetExpectations = listOf(
            Triple(0L, 400.0, 100),
            Triple(100L, 300.0, 75),
            Triple(200L, 200.0, 50),
            Triple(300L, 100.0, 25)
        )
        for ((kmAgo, expectedRemaining, expectedPct) in presetExpectations) {
            val lastFill = MaintenanceEvaluator.lpgLastFillKmFromKmAgo(odo, kmAgo.toDouble())
            assertEquals(odo - kmAgo.toDouble(), lastFill, 1e-6)
            assertEquals(kmAgo, MaintenanceEvaluator.lpgKmAgoFromLastFill(odo, lastFill))

            val eval = MaintenanceEvaluator.evaluateLpgTank(baseState.copy(lastFillKm = lastFill), odo)
            assertEquals(MaintenanceStatus.OK, eval.status)
            assertEquals(kmAgo.toDouble(), eval.drivenKm!!, 1e-6)
            assertEquals(expectedRemaining, eval.remainingKm!!, 1e-6)
            assertEquals(expectedPct, eval.percentRemaining)
        }

        // Driving +50 km from the 300 km-ago state -> 350 km driven, 50 km remaining -> SOON
        val state300 = baseState.copy(lastFillKm = MaintenanceEvaluator.lpgLastFillKmFromKmAgo(odo, 300.0))
        val evalSoon = MaintenanceEvaluator.evaluateLpgTank(state300, odo + 50.0)
        assertEquals(350.0, evalSoon.drivenKm!!, 1e-6)
        assertEquals(50.0, evalSoon.remainingKm!!, 1e-6)
        assertEquals(MaintenanceStatus.SOON, evalSoon.status)
        assertEquals(CycleAlertAction.NOTIFY_SOON, MaintenanceChecker.decideLpgAction(state300, evalSoon))

        // 420 km ago -> OVERDUE, 0%
        val fill420 = MaintenanceEvaluator.lpgLastFillKmFromKmAgo(odo, 420.0)
        val evalOverdue = MaintenanceEvaluator.evaluateLpgTank(baseState.copy(lastFillKm = fill420), odo)
        assertEquals(MaintenanceStatus.OVERDUE, evalOverdue.status)
        assertEquals(0, evalOverdue.percentRemaining)

        // Edge case: negative input clamps to 0.0 km ago
        val fillNegative = MaintenanceEvaluator.lpgLastFillKmFromKmAgo(odo, -25.0)
        assertEquals(odo, fillNegative, 1e-6)
        val evalNegative = MaintenanceEvaluator.evaluateLpgTank(baseState.copy(lastFillKm = fillNegative), odo)
        assertEquals(MaintenanceStatus.OK, evalNegative.status)
        assertEquals(100, evalNegative.percentRemaining)

        // Edge case: null lastFillKm returns null km ago
        assertNull(MaintenanceEvaluator.lpgKmAgoFromLastFill(odo, null))

        // Edge case: uninitialized odometer (0.0) with 200 km ago
        val fillZeroOdo = MaintenanceEvaluator.lpgLastFillKmFromKmAgo(0.0, 200.0)
        assertEquals(-200.0, fillZeroOdo, 1e-6)
        val evalZeroOdo = MaintenanceEvaluator.evaluateLpgTank(baseState.copy(lastFillKm = fillZeroOdo), 0.0)
        assertEquals(200.0, evalZeroOdo.drivenKm!!, 1e-6)
        assertEquals(200.0, evalZeroOdo.remainingKm!!, 1e-6)
        assertEquals(50, evalZeroOdo.percentRemaining)
        assertEquals(MaintenanceStatus.OK, evalZeroOdo.status)
        assertEquals(200L, MaintenanceEvaluator.lpgKmAgoFromLastFill(0.0, fillZeroOdo))
    }

    @Test
    fun tripStatsComputeRichMetricsAndYearlyEstimate() {
        val zone = ZoneId.of("Europe/Athens")
        val today = LocalDate.of(2026, 12, 6)
        fun ms(d: LocalDate, h: Int, m: Int): Long =
            d.atTime(h, m).atZone(zone).toInstant().toEpochMilli()

        val trips = listOf(
            TripRecord("t1", ms(today, 10, 0), ms(today, 10, 15), distanceKm = 4.0, source = "bluetooth"),
            TripRecord("t2", ms(today, 14, 0), ms(today, 15, 0), distanceKm = 60.0, source = "bluetooth"),
            TripRecord("t3", ms(LocalDate.of(2026, 12, 2), 9, 0), ms(LocalDate.of(2026, 12, 2), 9, 20), distanceKm = 6.0, source = "bluetooth"),
            TripRecord("t4", ms(LocalDate.of(2026, 11, 27), 12, 0), ms(LocalDate.of(2026, 11, 27), 13, 0), distanceKm = 80.0, source = "manual")
        )

        val stats = MaintenanceEvaluator.analyzeTrips(trips, today.toEpochDay(), zone)
        assertEquals(150.0, stats.totalKm, 1e-6)
        assertEquals(4, stats.totalTrips)
        assertEquals(80.0, stats.longestTripKm, 1e-6)
        assertEquals(58.06, stats.avgSpeedKmh, 0.05)
        assertEquals(39L, stats.avgDurationMinutes)
        assertEquals(2, stats.cityTripsCount)
        assertEquals(2, stats.highwayTripsCount)
        assertEquals(50, stats.cityOverallPercent)
        assertEquals(3, stats.monthTrips)
        assertEquals(70.0, stats.monthKm, 1e-6)
        assertEquals(4, stats.yearTrips)
        assertEquals(150.0, stats.yearKm, 1e-6)
        assertEquals(5475.0, stats.estimatedYearlyKm, 1e-3)
    }

    @Test
    fun tripChartBucketsFor7DaysAnd6Months() {
        val zone = ZoneId.of("Europe/Athens")
        val today = LocalDate.of(2026, 2, 15) // Sunday -> Κυ
        fun ms(y: Int, mo: Int, d: Int, h: Int): Long =
            LocalDate.of(y, mo, d).atTime(h, 0).atZone(zone).toInstant().toEpochMilli()

        val trips = listOf(
            TripRecord("a", ms(2026, 2, 15, 9), ms(2026, 2, 15, 9) + 600_000L, 3.5, "bluetooth"),
            TripRecord("b", ms(2026, 2, 15, 16), ms(2026, 2, 15, 16) + 900_000L, 6.5, "bluetooth"),
            TripRecord("c", ms(2026, 2, 11, 11), ms(2026, 2, 11, 11) + 900_000L, 12.0, "bluetooth"),
            TripRecord("d", ms(2026, 2, 1, 12), ms(2026, 2, 1, 12) + 1_200_000L, 20.0, "bluetooth"),
            TripRecord("e", ms(2025, 11, 10, 10), ms(2025, 11, 10, 11), 45.0, "bluetooth"),
            TripRecord("old", ms(2025, 8, 1, 10), ms(2025, 8, 1, 12), 100.0, "bluetooth")
        )

        val buckets7d = MaintenanceEvaluator.buildLast7DaysTripBuckets(trips, today.toEpochDay(), zone)
        assertEquals(listOf("Δε", "Τρ", "Τε", "Πε", "Πα", "Σα", "Κυ"), buckets7d.map { it.label })
        assertEquals(12.0, buckets7d[2].distanceKm, 1e-6)
        assertEquals(1, buckets7d[2].tripCount)
        assertEquals(10.0, buckets7d[6].distanceKm, 1e-6)
        assertEquals(2, buckets7d[6].tripCount)
        assertEquals(0.0, buckets7d[0].distanceKm, 1e-6)

        val buckets6m = MaintenanceEvaluator.buildLast6MonthsTripBuckets(trips, today.toEpochDay(), zone)
        assertEquals(listOf("Σεπ", "Οκτ", "Νοε", "Δεκ", "Ιαν", "Φεβ"), buckets6m.map { it.label })
        assertEquals(45.0, buckets6m[2].distanceKm, 1e-6)
        assertEquals(1, buckets6m[2].tripCount)
        assertEquals(42.0, buckets6m[5].distanceKm, 1e-6)
        assertEquals(4, buckets6m[5].tripCount)
        assertEquals(0.0, buckets6m[0].distanceKm, 1e-6)
    }

    @Test
    fun odometerDigitWheelSplitAndCombine() {
        assertArrayEquals(intArrayOf(0, 0, 0, 0, 0, 0), MaintenanceEvaluator.splitOdometerDigits(0.0))
        assertArrayEquals(intArrayOf(1, 4, 8, 0, 0, 0), MaintenanceEvaluator.splitOdometerDigits(148_000.0))
        assertArrayEquals(intArrayOf(1, 8, 5, 4, 2, 1), MaintenanceEvaluator.splitOdometerDigits(185_420.6))
        assertArrayEquals(intArrayOf(9, 9, 9, 9, 9, 9), MaintenanceEvaluator.splitOdometerDigits(999_999.0))
        assertArrayEquals(intArrayOf(0, 0, 0, 0, 0, 0), MaintenanceEvaluator.splitOdometerDigits(-50.0))
        assertArrayEquals(intArrayOf(9, 9, 9, 9, 9, 9), MaintenanceEvaluator.splitOdometerDigits(1_234_567.0))

        assertEquals(148_000L, MaintenanceEvaluator.combineOdometerDigits(intArrayOf(1, 4, 8, 0, 0, 0)))
        assertEquals(190_053L, MaintenanceEvaluator.combineOdometerDigits(intArrayOf(1, 14, -2, 0, 5, 3)))
    }

    @Test
    fun serviceNotificationIncludesOdometerInTitleAndBody() {
        val activeSnapshot = TrackingSnapshot(
            serviceRunning = true,
            btConnected = true,
            gpsActive = true,
            currentTripKm = 3.24,
            statusMessage = "Καταγραφή GPS"
        )
        val (activeTitle, activeBody) = MaintenanceEvaluator.formatServiceNotificationText(activeSnapshot, 148_000.0)
        assertEquals("Οδόμετρο: 148.000 km", activeTitle)
        assertEquals("Σύνολο: 148.000 km • Διαδρομή: +3,2 km", activeBody)

        val idleSnapshot = TrackingSnapshot(
            serviceRunning = true,
            gpsActive = false,
            statusMessage = "Κοιμάται (0% μπαταρία)"
        )
        val (idleTitle, idleBody) = MaintenanceEvaluator.formatServiceNotificationText(idleSnapshot, 148_000.0)
        assertEquals("Οδόμετρο: 148.000 km", idleTitle)
        assertEquals("Σύνολο: 148.000 km • Κοιμάται (0% μπαταρία)", idleBody)
    }

    @Test
    fun bluetoothDeviceClassificationAndSorting() {
        assertEquals("Αυτοκίνητο", BluetoothHelper.classifyDeviceType(0x0400, 0x0420, "Device"))
        assertEquals("Ήχος / Ηχείο", BluetoothHelper.classifyDeviceType(0x0400, 0x0414, "JBL Go"))
        assertEquals("Ακουστικά", BluetoothHelper.classifyDeviceType(0x0400, 0x0418, "Headphones"))
        assertEquals("Αυτοκίνητο / FM", BluetoothHelper.classifyDeviceType(0, 0, "FM Transmitter"))
        assertEquals("Bluetooth", BluetoothHelper.classifyDeviceType(0, 0, "Generic BT"))

        val unsorted = listOf(
            BtDeviceRowInfo("Beta", "00:00:00:00:00:02", "Bluetooth", isConnected = false, isSelected = false),
            BtDeviceRowInfo("Selected Car", "00:00:00:00:00:03", "Αυτοκίνητο", isConnected = false, isSelected = true),
            BtDeviceRowInfo("Alpha", "00:00:00:00:00:01", "Ήχος / Ηχείο", isConnected = false, isSelected = false),
            BtDeviceRowInfo("Zebra Speaker", "00:00:00:00:00:04", "Ήχος / Ηχείο", isConnected = true, isSelected = false)
        )
        val sorted = BluetoothHelper.sortDevices(unsorted)
        assertEquals(
            listOf("Zebra Speaker", "Selected Car", "Alpha", "Beta"),
            sorted.map { it.name }
        )
    }

    @Test
    fun tireSetReplacementMileageAndNewSetReset() {
        val installDay = LocalDate.of(2024, 6, 1).toEpochDay()
        val today = LocalDate.of(2026, 12, 6).toEpochDay()
        val state = TireBatteryState(
            tireInstallKm = 150_000.0,
            tireInstallEpochDay = installDay,
            tireLastRotationKm = 195_000.0
        )

        val evalOk = MaintenanceEvaluator.evaluateTireBattery(state, 194_000.0, today)
        assertEquals(MaintenanceStatus.OK, evalOk.tireStatus)
        assertEquals(6_000.0, evalOk.replacementRemainingKm!!, 1e-6)

        val evalSoon = MaintenanceEvaluator.evaluateTireBattery(state, 196_000.0, today)
        assertEquals(MaintenanceStatus.SOON, evalSoon.tireStatus)
        assertEquals(4_000.0, evalSoon.replacementRemainingKm!!, 1e-6)

        val evalOverdue = MaintenanceEvaluator.evaluateTireBattery(state, 201_000.0, today)
        assertEquals(MaintenanceStatus.OVERDUE, evalOverdue.tireStatus)
        assertEquals(-1_000.0, evalOverdue.replacementRemainingKm!!, 1e-6)

        val newSet = state.copy(
            tireInstallKm = 201_000.0,
            tireInstallEpochDay = today,
            tireLastRotationKm = 201_000.0,
            tireNote = "Michelin 175/65 R14",
            tireNotifiedCycleKey = null
        )
        assertNotEquals(
            state.tireCycleKey(MaintenanceStatus.OVERDUE),
            newSet.tireCycleKey(MaintenanceStatus.OK)
        )

        val evalNew = MaintenanceEvaluator.evaluateTireBattery(newSet, 201_000.0, today)
        assertEquals(MaintenanceStatus.OK, evalNew.tireStatus)
        assertEquals(0.0, evalNew.tireKmDriven!!, 1e-6)
        assertEquals(50_000.0, evalNew.replacementRemainingKm!!, 1e-6)
        assertEquals(10_000.0, evalNew.rotationRemainingKm!!, 1e-6)
        assertEquals(0L, evalNew.tireAgeMonths)
    }

    @Test
    fun themeResolutionRespectsModeAccentCustomHexAndSurface() {
        val forcedLight = UiTheme.resolvePalette(
            systemIsDark = true,
            appearance = AppAppearance(themeMode = ThemeModePref.LIGHT)
        )
        assertFalse(forcedLight.isDark)
        assertEquals(AccentPreset.TOYOTA_RED.colorInt, forcedLight.accent)

        val forcedDark = UiTheme.resolvePalette(
            systemIsDark = false,
            appearance = AppAppearance(themeMode = ThemeModePref.DARK)
        )
        assertTrue(forcedDark.isDark)

        assertFalse(UiTheme.resolvePalette(systemIsDark = false, appearance = AppAppearance()).isDark)
        assertTrue(UiTheme.resolvePalette(systemIsDark = true, appearance = AppAppearance()).isDark)

        assertEquals(0xFF1E88E5.toInt(), UiTheme.parseHexColor("#1e88e5"))
        assertEquals(0xFF1E88E5.toInt(), UiTheme.parseHexColor(" 1E88E5 "))
        assertNull(UiTheme.parseHexColor("#12345"))
        assertNull(UiTheme.parseHexColor("GGGGGG"))
        assertNull(UiTheme.parseHexColor("-12345"))
        assertNull(UiTheme.parseHexColor(null))
        assertEquals("#1E88E5", UiTheme.formatHexColor(0xFF1E88E5.toInt()))

        val customBright = UiTheme.resolvePalette(
            systemIsDark = false,
            appearance = AppAppearance(
                themeMode = ThemeModePref.LIGHT,
                accentPreset = AccentPreset.HYBRID_BLUE,
                customAccentHex = "#facc15"
            )
        )
        assertEquals(0xFFFACC15.toInt(), customBright.accent)
        assertEquals(0xFF14171D.toInt(), customBright.accentText)

        val fallbackToPreset = UiTheme.resolvePalette(
            systemIsDark = false,
            appearance = AppAppearance(
                accentPreset = AccentPreset.ECO_GREEN,
                customAccentHex = "not-a-color"
            )
        )
        assertEquals(AccentPreset.ECO_GREEN.colorInt, fallbackToPreset.accent)
        assertEquals(0xFFFFFFFF.toInt(), fallbackToPreset.accentText)

        val amoledDark = UiTheme.resolvePalette(
            systemIsDark = false,
            appearance = AppAppearance(
                themeMode = ThemeModePref.DARK,
                surfaceStyle = SurfaceStylePref.AMOLED
            )
        )
        assertEquals(0xFF000000.toInt(), amoledDark.bg)

        val warmLight = UiTheme.resolvePalette(
            systemIsDark = false,
            appearance = AppAppearance(
                themeMode = ThemeModePref.LIGHT,
                surfaceStyle = SurfaceStylePref.WARM
            )
        )
        assertNotEquals(forcedLight.bg, warmLight.bg)

        val brightened = UiTheme.brightenColor(0xFF0072CE.toInt(), 0.25f)
        assertEquals(0xFF, (brightened ushr 24) and 0xFF)
        assertTrue(((brightened shr 16) and 0xFF) > 0)
    }

    @Test
    fun vehicleProfileAndAppearanceEnumFallbacks() {
        val defaultProfile = VehicleProfile()
        assertEquals(VehicleProfile.DEFAULT_DISPLAY_NAME, defaultProfile.displayName)
        assertEquals(FuelType.PETROL, defaultProfile.fuelType)
        assertEquals(TimingType.CHAIN, defaultProfile.timingType)
        assertEquals("", defaultProfile.licensePlate)

        val custom = VehicleProfile(make = "VW", model = "Golf", year = "2020", fuelType = FuelType.DIESEL)
        assertEquals("VW Golf", custom.resolvedDisplayName())
        assertEquals("2020 • Diesel", custom.subtitleLine())

        assertEquals(ThemeModePref.DARK, ThemeModePref.fromKey("DARK"))
        assertEquals(ThemeModePref.SYSTEM, ThemeModePref.fromKey("unknown"))
        assertEquals(ThemeModePref.SYSTEM, ThemeModePref.fromKey(null))

        assertEquals(AccentPreset.HYBRID_BLUE, AccentPreset.fromKey("hybrid_blue"))
        assertEquals(AccentPreset.TOYOTA_RED, AccentPreset.fromKey("bad"))

        assertEquals(SurfaceStylePref.AMOLED, SurfaceStylePref.fromKey("amoled"))
        assertEquals(SurfaceStylePref.CLEAN, SurfaceStylePref.fromKey(""))

        assertEquals(OdometerStyle.OPTITRON, OdometerStyle.fromKey("optitron"))
        assertEquals(OdometerStyle.MECHANICAL, OdometerStyle.fromKey("invalid"))
    }

    @Test
    fun tireReplacementNotificationDecisionAndFormatting() {
        val installDay = LocalDate.of(2025, 1, 1).toEpochDay()
        val today = LocalDate.of(2026, 12, 6).toEpochDay()
        val state = TireBatteryState(
            tireInstallKm = 150_000.0,
            tireInstallEpochDay = installDay,
            tireLastRotationKm = 180_000.0,
            tireNote = "Bridgestone 175/65 R14",
            tireReplacementIntervalKm = 40_000,
            tireReplacementWarnKm = 4_000,
            tireReplacementMaxYears = 4,
            tireReplacementNotifyEnabled = true
        )

        val evalOk = MaintenanceEvaluator.evaluateTireBattery(state, 185_000.0, today)
        assertEquals(MaintenanceStatus.OK, evalOk.tireReplacementStatus)
        assertEquals(5_000.0, evalOk.replacementRemainingKm!!, 1e-6)
        assertEquals(CycleAlertAction.NO_OP, MaintenanceChecker.decideTireReplacementAction(state, evalOk))

        val evalSoon = MaintenanceEvaluator.evaluateTireBattery(state, 187_000.0, today)
        assertEquals(MaintenanceStatus.SOON, evalSoon.tireReplacementStatus)
        assertEquals(3_000.0, evalSoon.replacementRemainingKm!!, 1e-6)
        assertEquals(CycleAlertAction.NOTIFY_SOON, MaintenanceChecker.decideTireReplacementAction(state, evalSoon))

        val alreadySoon = state.copy(tireReplaceNotifiedSoonKey = state.tireReplacementCycleKey())
        assertEquals(CycleAlertAction.NO_OP, MaintenanceChecker.decideTireReplacementAction(alreadySoon, evalSoon))

        val evalOverdue = MaintenanceEvaluator.evaluateTireBattery(alreadySoon, 191_000.0, today)
        assertEquals(MaintenanceStatus.OVERDUE, evalOverdue.tireReplacementStatus)
        assertEquals(CycleAlertAction.NOTIFY_OVERDUE, MaintenanceChecker.decideTireReplacementAction(alreadySoon, evalOverdue))

        val disabled = alreadySoon.copy(tireReplacementNotifyEnabled = false)
        assertEquals(CycleAlertAction.NO_OP, MaintenanceChecker.decideTireReplacementAction(disabled, evalOverdue))

        val newSetWithOldAlertKeys = alreadySoon.copy(
            tireInstallKm = 191_000.0,
            tireInstallEpochDay = today,
            tireLastRotationKm = 191_000.0
        )
        val evalNew = MaintenanceEvaluator.evaluateTireBattery(newSetWithOldAlertKeys, 191_000.0, today)
        assertEquals(MaintenanceStatus.OK, evalNew.tireReplacementStatus)
        assertEquals(CycleAlertAction.CLEAR_NOTIFIED, MaintenanceChecker.decideTireReplacementAction(newSetWithOldAlertKeys, evalNew))

        val ageSoonDay = LocalDate.of(2028, 2, 1).toEpochDay() // 37 months (>= 36 soon threshold for 4 years)
        val evalAgeSoon = MaintenanceEvaluator.evaluateTireBattery(state, 160_000.0, ageSoonDay)
        assertEquals(MaintenanceStatus.SOON, evalAgeSoon.tireReplacementStatus)

        val ageOverdueDay = LocalDate.of(2029, 2, 1).toEpochDay() // 49 months (>= 48 max)
        val evalAgeOverdue = MaintenanceEvaluator.evaluateTireBattery(state, 160_000.0, ageOverdueDay)
        assertEquals(MaintenanceStatus.OVERDUE, evalAgeOverdue.tireReplacementStatus)

        val (soonTitle, soonBody) = MaintenanceEvaluator.formatTireReplacementAlert(
            "Corolla E110", state, evalSoon, isOverdue = false
        )
        assertTrue(soonTitle.contains("Corolla E110"))
        assertTrue(soonTitle.contains("αλλαγή ελαστικών"))
        assertTrue(soonBody.contains("40.000 km"))
        assertTrue(soonBody.contains("4 έτη"))
        assertTrue(soonBody.contains("Bridgestone 175/65 R14"))

        val (overdueTitle, _) = MaintenanceEvaluator.formatTireReplacementAlert(
            "Corolla E110", state, evalOverdue, isOverdue = true
        )
        assertTrue(overdueTitle.contains("Αλλαγή ελαστικών τώρα"))
    }

    @Test
    fun tripStatsDailyWeeklyMonthlySpeedZonesAndRoutes() {
        val zone = ZoneId.of("Europe/Athens")
        val today = LocalDate.of(2026, 12, 6) // Sunday
        fun ms(y: Int, mo: Int, d: Int, h: Int, m: Int): Long =
            LocalDate.of(y, mo, d).atTime(h, m).atZone(zone).toInstant().toEpochMilli()

        val trips = listOf(
            TripRecord(
                id = "t1",
                startTimeMs = ms(2026, 12, 6, 9, 0),
                endTimeMs = ms(2026, 12, 6, 9, 20),
                distanceKm = 5.0,
                source = "bluetooth",
                maxSpeedKmh = 48.0,
                speedLowKm = 4.5,
                speedMidKm = 0.5,
                speedHighKm = 0.0,
                movingSeconds = 900L
            ),
            TripRecord(
                id = "t2",
                startTimeMs = ms(2026, 12, 6, 14, 0),
                endTimeMs = ms(2026, 12, 6, 14, 40),
                distanceKm = 60.0,
                source = "bluetooth",
                maxSpeedKmh = 128.0,
                speedLowKm = 4.0,
                speedMidKm = 12.0,
                speedHighKm = 44.0,
                movingSeconds = 2100L
            ),
            TripRecord(
                id = "t3_legacy_suburban",
                startTimeMs = ms(2026, 12, 2, 11, 0),
                endTimeMs = ms(2026, 12, 2, 11, 22),
                distanceKm = 15.0,
                source = "bluetooth"
            ),
            TripRecord(
                id = "t4_prev_week",
                startTimeMs = ms(2026, 11, 26, 10, 0),
                endTimeMs = ms(2026, 11, 26, 11, 15),
                distanceKm = 100.0,
                source = "manual",
                maxSpeedKmh = 118.0,
                speedLowKm = 5.0,
                speedMidKm = 35.0,
                speedHighKm = 60.0,
                movingSeconds = 4200L
            )
        )

        val stats = MaintenanceEvaluator.analyzeTrips(trips, today.toEpochDay(), zone)
        assertEquals(65.0, stats.todayKm, 1e-6)
        assertEquals(2, stats.todayTrips)
        assertEquals(80.0, stats.weekKm, 1e-6)
        assertEquals(3, stats.weekTrips)
        assertEquals(80.0, stats.monthKm, 1e-6)
        assertEquals(3, stats.monthTrips)
        assertEquals(180.0, stats.yearKm, 1e-6)
        assertEquals(80.0, stats.last7DaysKm, 1e-6)
        assertEquals(3, stats.last7DaysTrips)
        assertEquals(180.0, stats.last30DaysKm, 1e-6)
        assertEquals(4, stats.last30DaysTrips)
        assertEquals(3, stats.activeDrivingDays)
        assertEquals(60.0, stats.avgKmPerActiveDay, 1e-6)
        assertEquals(LocalDate.of(2026, 11, 26).toEpochDay(), stats.busiestDayEpochDay)
        assertEquals(100.0, stats.busiestDayKm, 1e-6)
        assertEquals(180.0 / 11.0, stats.avgKmPerDay, 1e-6)
        assertEquals((180.0 / 11.0) * 7.0, stats.avgKmPerWeek, 1e-6)
        assertEquals((180.0 / 11.0) * 30.4375, stats.avgKmPerMonth, 1e-6)
        assertEquals(128.0, stats.maxSpeedKmh, 1e-6)
        assertTrue(stats.avgMovingSpeedKmh > stats.avgSpeedKmh)

        assertEquals(28.5, stats.speedLowKm, 1e-6)
        assertEquals(47.5, stats.speedMidKm, 1e-6)
        assertEquals(104.0, stats.speedHighKm, 1e-6)
        assertEquals(100, stats.speedLowPercent + stats.speedMidPercent + stats.speedHighPercent)

        assertEquals(1, stats.routeCityCount)
        assertEquals(1, stats.routeSuburbanCount)
        assertEquals(2, stats.routeHighwayCount)
        assertEquals(5.0, stats.routeCityKm, 1e-6)
        assertEquals(15.0, stats.routeSuburbanKm, 1e-6)
        assertEquals(160.0, stats.routeHighwayKm, 1e-6)
        assertEquals(4, stats.busiestWeekdayIndex) // Thursday

        val buckets4w = MaintenanceEvaluator.buildLast4WeeksTripBuckets(trips, today.toEpochDay(), zone)
        assertEquals(4, buckets4w.size)
        assertEquals("Αυτή", buckets4w[3].label)
        assertEquals(80.0, buckets4w[3].distanceKm, 1e-6)
        assertEquals(100.0, buckets4w[2].distanceKm, 1e-6)
        assertEquals(0.0, buckets4w[0].distanceKm, 1e-6)

        val bucketsWd = MaintenanceEvaluator.buildWeekdayTripBuckets(trips, zone)
        assertEquals(7, bucketsWd.size)
        assertEquals(100.0, bucketsWd[3].distanceKm, 1e-6)
        assertEquals(65.0, bucketsWd[6].distanceKm, 1e-6)
        assertEquals(15.0, bucketsWd[2].distanceKm, 1e-6)

        assertEquals(4, MaintenanceEvaluator.filterTripsByPeriod(trips, 0, today.toEpochDay(), zone).size)
        assertEquals(2, MaintenanceEvaluator.filterTripsByPeriod(trips, 1, today.toEpochDay(), zone).size)
        assertEquals(3, MaintenanceEvaluator.filterTripsByPeriod(trips, 2, today.toEpochDay(), zone).size)
        assertEquals(3, MaintenanceEvaluator.filterTripsByPeriod(trips, 3, today.toEpochDay(), zone).size)
    }

    @Test
    fun navigablePeriodViewsAndPastTimeStepping() {
        val zone = ZoneId.of("Europe/Athens")
        val todayDate = LocalDate.of(2026, 12, 6)
        val today = todayDate.toEpochDay()
        fun ms(y: Int, mo: Int, d: Int, h: Int, m: Int): Long =
            LocalDate.of(y, mo, d).atTime(h, m).atZone(zone).toInstant().toEpochMilli()

        // 1. Stepping into past and clamping forward
        assertFalse(MaintenanceEvaluator.canStepForward(today, TripViewPeriod.DAY, today))
        assertFalse(MaintenanceEvaluator.canStepForward(today, TripViewPeriod.WEEK, today))
        assertFalse(MaintenanceEvaluator.canStepForward(today, TripViewPeriod.MONTH, today))
        assertFalse(MaintenanceEvaluator.canStepForward(today, TripViewPeriod.YEAR, today))

        val prevDay = MaintenanceEvaluator.shiftTripAnchorDate(today, TripViewPeriod.DAY, -1, today)
        assertEquals(today - 1L, prevDay)
        assertTrue(MaintenanceEvaluator.canStepForward(prevDay, TripViewPeriod.DAY, today))
        assertEquals(today, MaintenanceEvaluator.shiftTripAnchorDate(prevDay, TripViewPeriod.DAY, +2, today))

        val prevWeek = MaintenanceEvaluator.shiftTripAnchorDate(today, TripViewPeriod.WEEK, -1, today)
        assertTrue(MaintenanceEvaluator.canStepForward(prevWeek, TripViewPeriod.WEEK, today))

        val prevMonth = MaintenanceEvaluator.shiftTripAnchorDate(today, TripViewPeriod.MONTH, -1, today)
        assertEquals(11, LocalDate.ofEpochDay(prevMonth).monthValue)
        assertTrue(MaintenanceEvaluator.canStepForward(prevMonth, TripViewPeriod.MONTH, today))

        val prevYear = MaintenanceEvaluator.shiftTripAnchorDate(today, TripViewPeriod.YEAR, -1, today)
        assertEquals(2025, LocalDate.ofEpochDay(prevYear).year)
        assertTrue(MaintenanceEvaluator.canStepForward(prevYear, TripViewPeriod.YEAR, today))

        val trips = listOf(
            // Afternoon before morning in list -> buildDayTripsBuckets should sort chronologically
            TripRecord("day_p2", ms(2026, 12, 5, 17, 45), ms(2026, 12, 5, 18, 15), 22.0, "bluetooth"),
            TripRecord("day_p1", ms(2026, 12, 5, 8, 10), ms(2026, 12, 5, 8, 25), 7.5, "bluetooth"),
            TripRecord("past_week_mon", ms(2026, 11, 23, 9, 0), ms(2026, 11, 23, 9, 30), 31.0, "bluetooth"),
            TripRecord("dec_late", ms(2026, 12, 30, 10, 0), ms(2026, 12, 30, 10, 20), 14.0, "manual"),
            TripRecord("feb_2025", ms(2025, 2, 18, 12, 0), ms(2025, 2, 18, 13, 0), 55.0, "bluetooth")
        )

        // 2. Day view individual trips
        val dec5Trips = MaintenanceEvaluator.tripsInSelectedPeriod(trips, TripViewPeriod.DAY, prevDay, zone)
        assertEquals(2, dec5Trips.size)
        val (dayBuckets, orderedDay) = MaintenanceEvaluator.buildDayTripsBuckets(dec5Trips, zone)
        assertEquals(listOf("08:10", "17:45"), dayBuckets.map { it.label })
        assertEquals(listOf(7.5, 22.0), dayBuckets.map { it.distanceKm })
        assertEquals(listOf("day_p1", "day_p2"), orderedDay.map { it.id })

        // 3. Past week daily buckets (week of Nov 23..Nov 29, 2026)
        val nov25 = LocalDate.of(2026, 11, 25).toEpochDay()
        val (weekBuckets, monday) = MaintenanceEvaluator.buildWeekDailyBuckets(trips, nov25, zone)
        assertEquals(7, weekBuckets.size)
        assertEquals(LocalDate.of(2026, 11, 23).toEpochDay(), monday)
        assertEquals(31.0, weekBuckets[0].distanceKm, 1e-6)
        assertEquals(0.0, weekBuckets[1].distanceKm, 1e-6)

        // 4. Month span buckets (Feb 2025 = 28 days -> 4 spans; Dec 2026 = 31 days -> 5 spans)
        val feb2025Day = LocalDate.of(2025, 2, 10).toEpochDay()
        val (febBuckets, febStarts) = MaintenanceEvaluator.buildMonthSpanBuckets(trips, feb2025Day, zone)
        assertEquals(4, febBuckets.size)
        assertEquals(listOf("1–7", "8–14", "15–21", "22–28"), febBuckets.map { it.label })
        assertEquals(55.0, febBuckets[2].distanceKm, 1e-6)
        assertEquals(LocalDate.of(2025, 2, 15).toEpochDay(), febStarts[2])

        val (decBuckets, _) = MaintenanceEvaluator.buildMonthSpanBuckets(trips, today, zone)
        assertEquals(5, decBuckets.size)
        assertEquals("29–31", decBuckets[4].label)
        assertEquals(29.5, decBuckets[0].distanceKm, 1e-6)
        assertEquals(14.0, decBuckets[4].distanceKm, 1e-6)

        // 5. Year monthly buckets
        val (y2025Buckets, yVal) = MaintenanceEvaluator.buildYearMonthlyBuckets(trips, feb2025Day, zone)
        assertEquals(2025, yVal)
        assertEquals(12, y2025Buckets.size)
        assertEquals(55.0, y2025Buckets[1].distanceKm, 1e-6)
        assertEquals(0.0, y2025Buckets[11].distanceKm, 1e-6)

        // 6. Navigator labels
        assertTrue(MaintenanceEvaluator.formatPeriodNavigatorLabel(TripViewPeriod.DAY, today, today).startsWith("Σήμερα"))
        assertTrue(MaintenanceEvaluator.formatPeriodNavigatorLabel(TripViewPeriod.DAY, prevDay, today).startsWith("Χθες"))
        assertEquals("23/11 – 29/11/2026", MaintenanceEvaluator.formatPeriodNavigatorLabel(TripViewPeriod.WEEK, nov25, today))
        assertEquals("Δεκέμβριος 2026", MaintenanceEvaluator.formatPeriodNavigatorLabel(TripViewPeriod.MONTH, today, today))
        assertEquals("Έτος 2025", MaintenanceEvaluator.formatPeriodNavigatorLabel(TripViewPeriod.YEAR, prevYear, today))
    }

    @Test
    fun bluetoothConnectionEventParsingAndAutoStartDiagnostics() {
        assertEquals(
            true,
            BluetoothHelper.parseConnectionEvent(
                BluetoothDevice.ACTION_ACL_CONNECTED,
                BluetoothProfile.STATE_DISCONNECTED
            )
        )
        assertEquals(
            false,
            BluetoothHelper.parseConnectionEvent(
                BluetoothDevice.ACTION_ACL_DISCONNECTED,
                BluetoothProfile.STATE_CONNECTED
            )
        )
        assertEquals(
            true,
            BluetoothHelper.parseConnectionEvent(
                BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED,
                BluetoothProfile.STATE_CONNECTED
            )
        )
        assertEquals(
            true,
            BluetoothHelper.parseConnectionEvent(
                BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED,
                BluetoothProfile.STATE_CONNECTED
            )
        )
        assertNull(
            BluetoothHelper.parseConnectionEvent(
                BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED,
                BluetoothProfile.STATE_DISCONNECTED
            )
        )
        assertNull(
            BluetoothHelper.parseConnectionEvent(
                BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED,
                BluetoothProfile.STATE_CONNECTING
            )
        )
        assertNull(BluetoothHelper.parseConnectionEvent("unknown.ACTION", BluetoothProfile.STATE_CONNECTED))
        assertNull(BluetoothHelper.parseConnectionEvent(null, BluetoothProfile.STATE_CONNECTED))

        val missingFine = CarConnectionHandler.buildAutoStartBlockReason(
            hasFineLocation = false,
            hasBackgroundLocation = true,
            isIgnoringBatteryOpt = true,
            sdkInt = 34
        )
        assertTrue(missingFine.contains("GPS"))

        val missingBg14 = CarConnectionHandler.buildAutoStartBlockReason(
            hasFineLocation = true,
            hasBackgroundLocation = false,
            isIgnoringBatteryOpt = true,
            sdkInt = 34
        )
        assertTrue(missingBg14.contains("Να επιτρέπεται πάντα"))

        val missingBattery = CarConnectionHandler.buildAutoStartBlockReason(
            hasFineLocation = true,
            hasBackgroundLocation = true,
            isIgnoringBatteryOpt = false,
            sdkInt = 34
        )
        assertTrue(missingBattery.contains("Χωρίς περιορισμό"))

        val allGranted = CarConnectionHandler.buildAutoStartBlockReason(
            hasFineLocation = true,
            hasBackgroundLocation = true,
            isIgnoringBatteryOpt = true,
            sdkInt = 34
        )
        assertTrue(allGranted.contains("Android"))
    }

    @Test
    fun customCheckEvaluationSortingAndAlertDedupe() {
        val today = LocalDate.of(2026, 12, 25).toEpochDay()
        val odo = 150_000.0

        val unknown = CustomCheckItem("u1", "Υαλοκαθαριστήρες", intervalDays = 30)
        val okCheck = CustomCheckItem(
            id = "ok1",
            name = "Πίεση ελαστικών",
            intervalDays = 30,
            lastCheckEpochDay = today - 5L
        )
        val soonCheck = CustomCheckItem(
            id = "s1",
            name = "Ψυκτικό",
            intervalKm = 2000,
            intervalDays = 60,
            lastCheckKm = 148_250.0,
            lastCheckEpochDay = today - 10L
        )
        val overdueCheck = CustomCheckItem(
            id = "o1",
            name = "Υγρά φρένων",
            intervalKm = 5000,
            lastCheckKm = 144_900.0
        )

        assertEquals(MaintenanceStatus.UNKNOWN, MaintenanceEvaluator.evaluateCustomCheck(unknown, odo, today).status)
        assertEquals(MaintenanceStatus.OK, MaintenanceEvaluator.evaluateCustomCheck(okCheck, odo, today).status)

        val soonEval = MaintenanceEvaluator.evaluateCustomCheck(soonCheck, odo, today)
        assertEquals(MaintenanceStatus.SOON, soonEval.status)
        assertEquals(250.0, soonEval.remainingKm!!, 1e-6)
        assertEquals(CycleAlertAction.NOTIFY_SOON, MaintenanceChecker.decideCustomCheckAction(soonCheck, soonEval))
        val soonNotified = soonCheck.copy(notifiedSoonCycleKey = soonCheck.cycleKey())
        assertEquals(CycleAlertAction.NO_OP, MaintenanceChecker.decideCustomCheckAction(soonNotified, soonEval))

        val overdueEval = MaintenanceEvaluator.evaluateCustomCheck(overdueCheck, odo, today)
        assertEquals(MaintenanceStatus.OVERDUE, overdueEval.status)
        assertEquals(-100.0, overdueEval.remainingKm!!, 1e-6)
        assertEquals(CycleAlertAction.NOTIFY_OVERDUE, MaintenanceChecker.decideCustomCheckAction(overdueCheck, overdueEval))
        val overdueCleared = overdueCheck.copy(lastCheckKm = odo, notifiedSoonCycleKey = "old", notifiedOverdueCycleKey = "old")
        val clearedEval = MaintenanceEvaluator.evaluateCustomCheck(overdueCleared, odo, today)
        assertEquals(MaintenanceStatus.OK, clearedEval.status)
        assertEquals(CycleAlertAction.CLEAR_NOTIFIED, MaintenanceChecker.decideCustomCheckAction(overdueCleared, clearedEval))

        val sorted = MaintenanceEvaluator.evaluateCustomChecksSorted(
            listOf(unknown, okCheck, soonCheck, overdueCheck), odo, today
        )
        assertEquals(listOf("o1", "s1", "ok1", "u1"), sorted.map { it.check.id })
    }

    @Test
    fun lpgTankMaintenanceItem10YearDateEvaluation() {
        val lastInstalled = LocalDate.of(2016, 12, 20).toEpochDay()
        val lpgTank = MaintenanceItem("lpg_tank", "Δεξαμενή υγραερίου (10ετία)", null, 120, null, lastInstalled, null)
        val okEval = MaintenanceEvaluator.evaluate(lpgTank, 150_000.0, LocalDate.of(2026, 6, 1).toEpochDay(), 1000)
        assertEquals(MaintenanceStatus.OK, okEval.status)

        val soonEval = MaintenanceEvaluator.evaluate(lpgTank, 150_000.0, LocalDate.of(2026, 12, 1).toEpochDay(), 1000)
        assertEquals(MaintenanceStatus.SOON, soonEval.status)

        val overdueEval = MaintenanceEvaluator.evaluate(lpgTank, 150_000.0, LocalDate.of(2026, 12, 25).toEpochDay(), 1000)
        assertEquals(MaintenanceStatus.OVERDUE, overdueEval.status)
    }
}
