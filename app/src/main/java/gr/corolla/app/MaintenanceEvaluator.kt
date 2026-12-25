package gr.corolla.app

import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

object MaintenanceEvaluator {

    const val SOON_DAYS_THRESHOLD = 30L
    const val TIRE_ROTATION_KM = 10_000.0
    const val TIRE_ROTATION_SOON_KM = 1_000.0
    const val TIRE_REPLACEMENT_KM = 50_000.0
    const val TIRE_REPLACEMENT_SOON_KM = 5_000.0
    const val TIRE_SOON_MONTHS = 48L
    const val TIRE_OVERDUE_MONTHS = 60L
    const val BATTERY_SOON_MONTHS = 42L
    const val BATTERY_OVERDUE_MONTHS = 48L

    private val GREEK_LOCALE = Locale("el", "GR")
    private val DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy", GREEK_LOCALE)
    private val DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", GREEK_LOCALE)
    private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm", GREEK_LOCALE)

    fun evaluate(
        item: MaintenanceItem,
        currentOdometerKm: Double,
        todayEpochDay: Long,
        globalLeadKm: Int
    ): ItemEvaluation {
        val effectiveLead = (item.leadKmOverride ?: globalLeadKm).coerceAtLeast(1)

        var dueKm: Double? = null
        var remainingKm: Double? = null
        var kmStatus: MaintenanceStatus? = null
        if (item.intervalKm != null && item.intervalKm > 0 && item.lastDoneKm != null) {
            val due = item.lastDoneKm + item.intervalKm
            val rem = due - currentOdometerKm
            dueKm = due
            remainingKm = rem
            kmStatus = when {
                rem <= 0.0 -> MaintenanceStatus.OVERDUE
                rem < effectiveLead -> MaintenanceStatus.SOON
                else -> MaintenanceStatus.OK
            }
        }

        var dueDateEpochDay: Long? = null
        var remainingDays: Long? = null
        var dateStatus: MaintenanceStatus? = null
        if (item.intervalMonths != null && item.intervalMonths > 0 && item.lastDoneDateEpochDay != null) {
            val dueDate = LocalDate.ofEpochDay(item.lastDoneDateEpochDay)
                .plusMonths(item.intervalMonths.toLong())
            val remDays = ChronoUnit.DAYS.between(LocalDate.ofEpochDay(todayEpochDay), dueDate)
            dueDateEpochDay = dueDate.toEpochDay()
            remainingDays = remDays
            dateStatus = when {
                remDays <= 0L -> MaintenanceStatus.OVERDUE
                remDays < SOON_DAYS_THRESHOLD -> MaintenanceStatus.SOON
                else -> MaintenanceStatus.OK
            }
        }

        val combined = listOfNotNull(kmStatus, dateStatus).minByOrNull { it.ordinal }
            ?: MaintenanceStatus.UNKNOWN

        return ItemEvaluation(
            item = item,
            status = combined,
            remainingKm = remainingKm,
            remainingDays = remainingDays,
            dueKm = dueKm,
            dueDateEpochDay = dueDateEpochDay,
            effectiveLeadKm = effectiveLead
        )
    }

    fun evaluateAllSorted(
        items: List<MaintenanceItem>,
        currentOdometerKm: Double,
        todayEpochDay: Long,
        globalLeadKm: Int
    ): List<ItemEvaluation> {
        return items
            .map { evaluate(it, currentOdometerKm, todayEpochDay, globalLeadKm) }
            .sortedWith(
                compareBy<ItemEvaluation> { it.status.ordinal }
                    .thenBy { urgencyScore(it) }
                    .thenBy { it.item.name.lowercase(GREEK_LOCALE) }
            )
    }

    fun evaluateDocument(doc: CarDocument, todayEpochDay: Long): DocumentEvaluation {
        val expiry = doc.expiryEpochDay
            ?: return DocumentEvaluation(doc, MaintenanceStatus.UNKNOWN, null)
        val remainingDays = expiry - todayEpochDay
        val status = when {
            remainingDays <= 0L -> MaintenanceStatus.OVERDUE
            remainingDays < doc.leadDays -> MaintenanceStatus.SOON
            else -> MaintenanceStatus.OK
        }
        return DocumentEvaluation(doc, status, remainingDays)
    }

    fun evaluateDocumentsSorted(docs: List<CarDocument>, todayEpochDay: Long): List<DocumentEvaluation> {
        return docs
            .map { evaluateDocument(it, todayEpochDay) }
            .sortedWith(
                compareBy<DocumentEvaluation> { it.status.ordinal }
                    .thenBy { it.remainingDays ?: Long.MAX_VALUE }
                    .thenBy { it.document.name.lowercase(GREEK_LOCALE) }
            )
    }

    fun evaluateOilCheck(state: OilCheckState, currentOdometerKm: Double): OilCheckEvaluation {
        val totalLiters = state.topUps.sumOf { it.liters }
        var litersPer1000: Double? = null
        if (state.topUps.size >= 2) {
            val ordered = state.topUps.sortedBy { it.odometerKm }
            val startKm = ordered.first().odometerKm
            val endKm = maxOf(currentOdometerKm, ordered.last().odometerKm)
            val span = endKm - startKm
            if (span >= 500.0) {
                val burnLiters = ordered.drop(1).sumOf { it.liters }
                litersPer1000 = (burnLiters * 1000.0) / span
            }
        }

        val lastKm = state.lastCheckKm
            ?: return OilCheckEvaluation(MaintenanceStatus.UNKNOWN, null, totalLiters, litersPer1000)

        val remaining = (lastKm + state.intervalKm) - currentOdometerKm
        val status = when {
            remaining <= 0.0 -> MaintenanceStatus.OVERDUE
            remaining < 250.0 -> MaintenanceStatus.SOON
            else -> MaintenanceStatus.OK
        }
        return OilCheckEvaluation(status, remaining, totalLiters, litersPer1000)
    }

    fun classifySpeedZone(speedKmh: Double): TripSpeedZone = when {
        speedKmh < 50.0 -> TripSpeedZone.LOW
        speedKmh < 90.0 -> TripSpeedZone.MID
        else -> TripSpeedZone.HIGH
    }

    fun evaluateTireBattery(
        state: TireBatteryState,
        currentOdometerKm: Double,
        todayEpochDay: Long
    ): TireBatteryEvaluation {
        val todayDate = LocalDate.ofEpochDay(todayEpochDay)

        val intervalKm = state.tireReplacementIntervalKm.coerceAtLeast(5_000).toDouble()
        val warnKm = state.tireReplacementWarnKm
            .coerceIn(500, (intervalKm.toInt() - 1).coerceAtLeast(500))
            .toDouble()
        val maxMonths = state.tireReplacementMaxYears.coerceIn(2, 10) * 12L
        val soonMonths = (maxMonths - 12L).coerceAtLeast(12L)

        val tireAgeMonths = state.tireInstallEpochDay?.let {
            ChronoUnit.MONTHS.between(LocalDate.ofEpochDay(it), todayDate).coerceAtLeast(0L)
        }
        val tireKmDriven = state.tireInstallKm?.let {
            (currentOdometerKm - it).coerceAtLeast(0.0)
        }
        val replacementRemaining = state.tireInstallKm?.let { (it + intervalKm) - currentOdometerKm }
        val replacementRemainingMonths = tireAgeMonths?.let { maxMonths - it }
        val rotBaseKm = state.tireLastRotationKm ?: state.tireInstallKm
        val rotationRemaining = rotBaseKm?.let { (it + TIRE_ROTATION_KM) - currentOdometerKm }

        val rotStatus = rotationRemaining?.let {
            when {
                it <= 0.0 -> MaintenanceStatus.OVERDUE
                it < TIRE_ROTATION_SOON_KM -> MaintenanceStatus.SOON
                else -> MaintenanceStatus.OK
            }
        }
        val tireAgeStatus = tireAgeMonths?.let {
            when {
                it >= maxMonths -> MaintenanceStatus.OVERDUE
                it >= soonMonths -> MaintenanceStatus.SOON
                else -> MaintenanceStatus.OK
            }
        }
        val replacementKmStatus = replacementRemaining?.let {
            when {
                it <= 0.0 -> MaintenanceStatus.OVERDUE
                it < warnKm -> MaintenanceStatus.SOON
                else -> MaintenanceStatus.OK
            }
        }
        val tireRotationStatus = rotStatus ?: MaintenanceStatus.UNKNOWN
        val tireReplacementStatus = listOfNotNull(replacementKmStatus, tireAgeStatus).minByOrNull { it.ordinal }
            ?: MaintenanceStatus.UNKNOWN
        val tireStatus = listOfNotNull(rotStatus, tireAgeStatus, replacementKmStatus).minByOrNull { it.ordinal }
            ?: MaintenanceStatus.UNKNOWN

        val batteryAgeMonths = state.batteryInstallEpochDay?.let {
            ChronoUnit.MONTHS.between(LocalDate.ofEpochDay(it), todayDate).coerceAtLeast(0L)
        }
        val batteryStatus = batteryAgeMonths?.let {
            when {
                it >= BATTERY_OVERDUE_MONTHS -> MaintenanceStatus.OVERDUE
                it >= BATTERY_SOON_MONTHS -> MaintenanceStatus.SOON
                else -> MaintenanceStatus.OK
            }
        } ?: MaintenanceStatus.UNKNOWN

        return TireBatteryEvaluation(
            tireStatus = tireStatus,
            tireAgeMonths = tireAgeMonths,
            tireKmDriven = tireKmDriven,
            rotationRemainingKm = rotationRemaining,
            batteryStatus = batteryStatus,
            batteryAgeMonths = batteryAgeMonths,
            replacementRemainingKm = replacementRemaining,
            tireRotationStatus = tireRotationStatus,
            tireReplacementStatus = tireReplacementStatus,
            replacementRemainingMonths = replacementRemainingMonths
        )
    }

    fun formatTireReplacementAlert(
        vehicleName: String,
        state: TireBatteryState,
        eval: TireBatteryEvaluation,
        isOverdue: Boolean
    ): Pair<String, String> {
        val title = if (isOverdue) {
            "Αλλαγή ελαστικών τώρα — $vehicleName"
        } else {
            "Πλησιάζει αλλαγή ελαστικών — $vehicleName"
        }
        val parts = ArrayList<String>(3)
        eval.replacementRemainingKm?.let { rem ->
            if (rem <= 0.0) {
                parts.add("Υπέρβαση ${formatKmWhole(abs(rem))} (όριο ${formatKmWhole(state.tireReplacementIntervalKm)})")
            } else {
                parts.add("Απομένουν ${formatKmWhole(rem)} από ${formatKmWhole(state.tireReplacementIntervalKm)}")
            }
        }
        eval.tireAgeMonths?.let { age ->
            parts.add("Ηλικία ${formatMonthsAsYearsMonths(age)} (όριο ${state.tireReplacementMaxYears} έτη)")
        }
        if (state.tireNote.isNotBlank()) {
            parts.add("Σετ: ${state.tireNote}")
        }
        val body = if (parts.isEmpty()) {
            "Ελέγξτε την κατάσταση και το πέλμα των ελαστικών."
        } else {
            parts.joinToString(" • ")
        }
        return title to body
    }

    fun evaluateLpgTank(state: LpgTankState, currentOdometerKm: Double): LpgTankEvaluation {
        val lastFill = state.lastFillKm
        if (!state.enabled || lastFill == null) {
            return LpgTankEvaluation(MaintenanceStatus.UNKNOWN, null, null, null)
        }
        val safeRange = state.rangeKm.coerceAtLeast(1)
        val driven = (currentOdometerKm - lastFill).coerceAtLeast(0.0)
        val remaining = (lastFill + safeRange) - currentOdometerKm
        val pct = ((remaining / safeRange.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
        val status = when {
            remaining <= 0.0 -> MaintenanceStatus.OVERDUE
            remaining <= state.warnBeforeKm -> MaintenanceStatus.SOON
            else -> MaintenanceStatus.OK
        }
        return LpgTankEvaluation(status, driven, remaining, pct)
    }

    fun lpgLastFillKmFromKmAgo(currentOdometerKm: Double, kmAgo: Double): Double {
        val safeAgo = kmAgo.coerceAtLeast(0.0)
        return currentOdometerKm - safeAgo
    }

    fun lpgKmAgoFromLastFill(currentOdometerKm: Double, lastFillKm: Double?): Long? {
        val fill = lastFillKm ?: return null
        return (currentOdometerKm - fill).coerceAtLeast(0.0).roundToLong()
    }

    fun analyzeTrips(
        trips: List<TripRecord>,
        todayEpochDay: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): TripStats {
        if (trips.isEmpty()) {
            return TripStats(0.0, 0.0, 0, 0, 0.0, 0, false)
        }
        val today = LocalDate.ofEpochDay(todayEpochDay)
        val weekStartDay = todayEpochDay - (today.dayOfWeek.value - 1).toLong()
        val last7StartDay = todayEpochDay - 6L
        val last30StartDay = todayEpochDay - 29L

        var monthKm = 0.0
        var yearKm = 0.0
        var monthTrips = 0
        var yearTrips = 0
        var totalKm = 0.0
        var totalDurationSec = 0L
        var longestTripKm = 0.0
        var cityTripsCount = 0
        var recent365Km = 0.0
        var earliestRecentDay: Long? = null

        var todayKm = 0.0
        var todayTrips = 0
        var weekKm = 0.0
        var weekTrips = 0
        var last7DaysKm = 0.0
        var last7DaysTrips = 0
        var last30DaysKm = 0.0
        var last30DaysTrips = 0
        val kmByDay = HashMap<Long, Double>()
        val kmByWeekday = DoubleArray(7)
        var maxSpeedKmh = 0.0
        var fastestTripAvgSpeedKmh = 0.0
        var movingDistKm = 0.0
        var movingSecTotal = 0L
        var speedLowKm = 0.0
        var speedMidKm = 0.0
        var speedHighKm = 0.0
        var routeCityCount = 0
        var routeSuburbanCount = 0
        var routeHighwayCount = 0
        var routeCityKm = 0.0
        var routeSuburbanKm = 0.0
        var routeHighwayKm = 0.0

        for (trip in trips) {
            totalKm += trip.distanceKm
            totalDurationSec += trip.durationSeconds()
            if (trip.distanceKm > longestTripKm) {
                longestTripKm = trip.distanceKm
            }
            if (trip.isShortCityTrip()) {
                cityTripsCount++
            }
            val tripAvg = trip.avgSpeedKmh()
            if (tripAvg > fastestTripAvgSpeedKmh) {
                fastestTripAvgSpeedKmh = tripAvg
            }
            if (trip.maxSpeedKmh > maxSpeedKmh) {
                maxSpeedKmh = trip.maxSpeedKmh
            }
            if (trip.movingSeconds >= 30L) {
                movingDistKm += trip.distanceKm
                movingSecTotal += trip.movingSeconds
            }
            val (loKm, midKm, hiKm) = trip.effectiveSpeedZones()
            speedLowKm += loKm
            speedMidKm += midKm
            speedHighKm += hiKm
            when (trip.routeType()) {
                TripRouteType.CITY -> {
                    routeCityCount++
                    routeCityKm += trip.distanceKm
                }
                TripRouteType.SUBURBAN -> {
                    routeSuburbanCount++
                    routeSuburbanKm += trip.distanceKm
                }
                TripRouteType.HIGHWAY -> {
                    routeHighwayCount++
                    routeHighwayKm += trip.distanceKm
                }
            }

            val d = Instant.ofEpochMilli(trip.startTimeMs).atZone(zoneId).toLocalDate()
            val tripDay = d.toEpochDay()
            if (d.year == today.year) {
                yearKm += trip.distanceKm
                yearTrips++
                if (d.monthValue == today.monthValue) {
                    monthKm += trip.distanceKm
                    monthTrips++
                }
            }
            if (tripDay >= todayEpochDay - 364L) {
                recent365Km += trip.distanceKm
                if (earliestRecentDay == null || tripDay < earliestRecentDay) {
                    earliestRecentDay = tripDay
                }
            }
            if (tripDay == todayEpochDay) {
                todayKm += trip.distanceKm
                todayTrips++
            }
            if (tripDay in weekStartDay..todayEpochDay) {
                weekKm += trip.distanceKm
                weekTrips++
            }
            if (tripDay in last7StartDay..todayEpochDay) {
                last7DaysKm += trip.distanceKm
                last7DaysTrips++
            }
            if (tripDay in last30StartDay..todayEpochDay) {
                last30DaysKm += trip.distanceKm
                last30DaysTrips++
            }
            kmByDay[tripDay] = (kmByDay[tripDay] ?: 0.0) + trip.distanceKm
            kmByWeekday[d.dayOfWeek.value - 1] += trip.distanceKm
        }

        val recent = trips.take(20)
        val shortCount = recent.count { it.isShortCityTrip() }
        val shortPercent = (shortCount * 100) / recent.size
        val mostlyCity = recent.size >= 5 && shortPercent >= 65
        val avgSpeedKmh = if (totalDurationSec > 0L) totalKm / (totalDurationSec / 3600.0) else 0.0
        val avgDurationMinutes = ((totalDurationSec / trips.size.toDouble()) / 60.0)
            .roundToLong()
            .coerceAtLeast(1L)
        val highwayTripsCount = trips.size - cityTripsCount
        val cityOverallPercent = ((cityTripsCount * 100.0) / trips.size)
            .roundToInt()
            .coerceIn(0, 100)
        val estimatedYearlyKm = if (earliestRecentDay != null) {
            val spanDays = (todayEpochDay - earliestRecentDay + 1L).coerceIn(1L, 365L)
            (recent365Km / spanDays.toDouble()) * 365.0
        } else {
            yearKm
        }

        val activeDrivingDays = kmByDay.size
        val busiestEntry = kmByDay.maxByOrNull { it.value }
        val busiestDayEpochDay = busiestEntry?.key
        val busiestDayKm = busiestEntry?.value ?: 0.0
        var busiestWeekdayIndex: Int? = null
        var bestWdKm = 0.0
        for (i in 0 until 7) {
            if (kmByWeekday[i] > bestWdKm) {
                bestWdKm = kmByWeekday[i]
                busiestWeekdayIndex = i + 1
            }
        }
        val avgKmPerDay = estimatedYearlyKm / 365.0
        val avgKmPerActiveDay = if (activeDrivingDays > 0) totalKm / activeDrivingDays.toDouble() else 0.0
        val avgKmPerWeek = avgKmPerDay * 7.0
        val avgKmPerMonth = avgKmPerDay * 30.4375
        val avgTripsPerActiveDay = if (activeDrivingDays > 0) trips.size.toDouble() / activeDrivingDays.toDouble() else 0.0
        val totalDurationMinutes = (totalDurationSec / 60L).coerceAtLeast(1L)
        val avgMovingSpeedKmh = if (movingSecTotal >= 30L) {
            movingDistKm / (movingSecTotal / 3600.0)
        } else {
            avgSpeedKmh
        }
        val speedZoneTotal = speedLowKm + speedMidKm + speedHighKm
        val speedLowPercent: Int
        val speedMidPercent: Int
        val speedHighPercent: Int
        if (speedZoneTotal > 0.0001) {
            val lo = ((speedLowKm * 100.0) / speedZoneTotal).roundToInt().coerceIn(0, 100)
            val hi = ((speedHighKm * 100.0) / speedZoneTotal).roundToInt().coerceIn(0, 100 - lo)
            speedLowPercent = lo
            speedHighPercent = hi
            speedMidPercent = (100 - lo - hi).coerceIn(0, 100)
        } else {
            speedLowPercent = 0
            speedMidPercent = 0
            speedHighPercent = 0
        }

        return TripStats(
            monthKm = monthKm,
            yearKm = yearKm,
            monthTrips = monthTrips,
            yearTrips = yearTrips,
            avgTripKm = totalKm / trips.size.toDouble(),
            shortCityPercent = shortPercent,
            isMostlyCityDriving = mostlyCity,
            totalKm = totalKm,
            totalTrips = trips.size,
            avgSpeedKmh = avgSpeedKmh,
            avgDurationMinutes = avgDurationMinutes,
            longestTripKm = longestTripKm,
            estimatedYearlyKm = estimatedYearlyKm,
            cityTripsCount = cityTripsCount,
            highwayTripsCount = highwayTripsCount,
            cityOverallPercent = cityOverallPercent,
            todayKm = todayKm,
            todayTrips = todayTrips,
            weekKm = weekKm,
            weekTrips = weekTrips,
            last7DaysKm = last7DaysKm,
            last7DaysTrips = last7DaysTrips,
            last30DaysKm = last30DaysKm,
            last30DaysTrips = last30DaysTrips,
            activeDrivingDays = activeDrivingDays,
            avgKmPerDay = avgKmPerDay,
            avgKmPerActiveDay = avgKmPerActiveDay,
            avgKmPerWeek = avgKmPerWeek,
            avgKmPerMonth = avgKmPerMonth,
            avgTripsPerActiveDay = avgTripsPerActiveDay,
            busiestDayEpochDay = busiestDayEpochDay,
            busiestDayKm = busiestDayKm,
            totalDurationMinutes = totalDurationMinutes,
            maxSpeedKmh = maxSpeedKmh,
            fastestTripAvgSpeedKmh = fastestTripAvgSpeedKmh,
            avgMovingSpeedKmh = avgMovingSpeedKmh,
            speedLowKm = speedLowKm,
            speedMidKm = speedMidKm,
            speedHighKm = speedHighKm,
            speedLowPercent = speedLowPercent,
            speedMidPercent = speedMidPercent,
            speedHighPercent = speedHighPercent,
            routeCityCount = routeCityCount,
            routeSuburbanCount = routeSuburbanCount,
            routeHighwayCount = routeHighwayCount,
            routeCityKm = routeCityKm,
            routeSuburbanKm = routeSuburbanKm,
            routeHighwayKm = routeHighwayKm,
            busiestWeekdayIndex = busiestWeekdayIndex
        )
    }

    fun buildLast7DaysTripBuckets(
        trips: List<TripRecord>,
        todayEpochDay: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<TripChartBucket> {
        val startDay = todayEpochDay - 6L
        val kmByDay = DoubleArray(7)
        val countByDay = IntArray(7)
        for (trip in trips) {
            val tripDay = Instant.ofEpochMilli(trip.startTimeMs).atZone(zoneId).toLocalDate().toEpochDay()
            if (tripDay in startDay..todayEpochDay) {
                val idx = (tripDay - startDay).toInt()
                kmByDay[idx] += trip.distanceKm
                countByDay[idx]++
            }
        }
        return (0 until 7).map { idx ->
            val d = LocalDate.ofEpochDay(startDay + idx.toLong())
            TripChartBucket(
                label = greekShortDayLabel(d.dayOfWeek),
                distanceKm = kmByDay[idx],
                tripCount = countByDay[idx]
            )
        }
    }

    fun buildLast6MonthsTripBuckets(
        trips: List<TripRecord>,
        todayEpochDay: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<TripChartBucket> {
        val endMonth = YearMonth.from(LocalDate.ofEpochDay(todayEpochDay))
        val months = (5 downTo 0).map { endMonth.minusMonths(it.toLong()) }
        val kmByMonth = DoubleArray(6)
        val countByMonth = IntArray(6)
        for (trip in trips) {
            val ym = YearMonth.from(Instant.ofEpochMilli(trip.startTimeMs).atZone(zoneId).toLocalDate())
            val idx = months.indexOf(ym)
            if (idx >= 0) {
                kmByMonth[idx] += trip.distanceKm
                countByMonth[idx]++
            }
        }
        return months.mapIndexed { idx, ym ->
            TripChartBucket(
                label = greekShortMonthLabel(ym.monthValue),
                distanceKm = kmByMonth[idx],
                tripCount = countByMonth[idx]
            )
        }
    }

    fun buildLast4WeeksTripBuckets(
        trips: List<TripRecord>,
        todayEpochDay: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<TripChartBucket> {
        val today = LocalDate.ofEpochDay(todayEpochDay)
        val currentWeekMonday = todayEpochDay - (today.dayOfWeek.value - 1).toLong()
        val weekStarts = (3 downTo 0).map { currentWeekMonday - it.toLong() * 7L }
        val kmByWeek = DoubleArray(4)
        val countByWeek = IntArray(4)

        for (trip in trips) {
            val tripDay = Instant.ofEpochMilli(trip.startTimeMs).atZone(zoneId).toLocalDate().toEpochDay()
            for (idx in 0 until 4) {
                val start = weekStarts[idx]
                if (tripDay in start..(start + 6L)) {
                    kmByWeek[idx] += trip.distanceKm
                    countByWeek[idx]++
                    break
                }
            }
        }

        return weekStarts.mapIndexed { idx, startDay ->
            val label = if (idx == 3) {
                "Αυτή"
            } else {
                val d = LocalDate.ofEpochDay(startDay)
                "${d.dayOfMonth}/${d.monthValue}"
            }
            TripChartBucket(label, kmByWeek[idx], countByWeek[idx])
        }
    }

    fun buildWeekdayTripBuckets(
        trips: List<TripRecord>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<TripChartBucket> {
        val kmByDay = DoubleArray(7)
        val countByDay = IntArray(7)
        for (trip in trips) {
            val dow = Instant.ofEpochMilli(trip.startTimeMs).atZone(zoneId).toLocalDate().dayOfWeek.value - 1
            kmByDay[dow] += trip.distanceKm
            countByDay[dow]++
        }
        return (0 until 7).map { idx ->
            TripChartBucket(
                label = greekShortDayLabel(DayOfWeek.of(idx + 1)),
                distanceKm = kmByDay[idx],
                tripCount = countByDay[idx]
            )
        }
    }

    fun filterTripsByPeriod(
        trips: List<TripRecord>,
        filterMode: Int,
        todayEpochDay: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<TripRecord> {
        if (filterMode <= 0) return trips
        val today = LocalDate.ofEpochDay(todayEpochDay)
        val weekStartDay = todayEpochDay - (today.dayOfWeek.value - 1).toLong()
        return trips.filter { trip ->
            val d = Instant.ofEpochMilli(trip.startTimeMs).atZone(zoneId).toLocalDate()
            val tripDay = d.toEpochDay()
            when (filterMode) {
                1 -> tripDay == todayEpochDay
                2 -> tripDay in weekStartDay..todayEpochDay
                3 -> d.year == today.year && d.monthValue == today.monthValue
                else -> true
            }
        }
    }

    fun greekFullWeekdayName(dayIndex1To7: Int): String = when (dayIndex1To7) {
        1 -> "Δευτέρα"
        2 -> "Τρίτη"
        3 -> "Τετάρτη"
        4 -> "Πέμπτη"
        5 -> "Παρασκευή"
        6 -> "Σάββατο"
        7 -> "Κυριακή"
        else -> ""
    }

    fun shiftTripAnchorDate(
        anchorEpochDay: Long,
        period: TripViewPeriod,
        delta: Int,
        todayEpochDay: Long
    ): Long {
        val clampedAnchor = anchorEpochDay.coerceAtMost(todayEpochDay)
        val anchorDate = LocalDate.ofEpochDay(clampedAnchor)
        val shifted = when (period) {
            TripViewPeriod.DAY -> anchorDate.plusDays(delta.toLong())
            TripViewPeriod.WEEK -> anchorDate.plusWeeks(delta.toLong())
            TripViewPeriod.MONTH -> anchorDate.plusMonths(delta.toLong())
            TripViewPeriod.YEAR -> anchorDate.plusYears(delta.toLong())
        }
        return shifted.toEpochDay().coerceAtMost(todayEpochDay)
    }

    fun canStepForward(
        anchorEpochDay: Long,
        period: TripViewPeriod,
        todayEpochDay: Long
    ): Boolean {
        val clampedAnchor = anchorEpochDay.coerceAtMost(todayEpochDay)
        val anchor = LocalDate.ofEpochDay(clampedAnchor)
        val today = LocalDate.ofEpochDay(todayEpochDay)
        return when (period) {
            TripViewPeriod.DAY -> clampedAnchor < todayEpochDay
            TripViewPeriod.WEEK -> {
                val anchorMon = clampedAnchor - (anchor.dayOfWeek.value - 1).toLong()
                val todayMon = todayEpochDay - (today.dayOfWeek.value - 1).toLong()
                anchorMon < todayMon
            }
            TripViewPeriod.MONTH -> YearMonth.from(anchor) < YearMonth.from(today)
            TripViewPeriod.YEAR -> anchor.year < today.year
        }
    }

    fun tripsInSelectedPeriod(
        trips: List<TripRecord>,
        period: TripViewPeriod,
        anchorEpochDay: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<TripRecord> {
        val anchor = LocalDate.ofEpochDay(anchorEpochDay)
        val weekMon = anchorEpochDay - (anchor.dayOfWeek.value - 1).toLong()
        val weekSun = weekMon + 6L
        val anchorYm = YearMonth.from(anchor)
        return trips.filter { trip ->
            val d = Instant.ofEpochMilli(trip.startTimeMs).atZone(zoneId).toLocalDate()
            val day = d.toEpochDay()
            when (period) {
                TripViewPeriod.DAY -> day == anchorEpochDay
                TripViewPeriod.WEEK -> day in weekMon..weekSun
                TripViewPeriod.MONTH -> YearMonth.from(d) == anchorYm
                TripViewPeriod.YEAR -> d.year == anchor.year
            }
        }
    }

    fun buildDayTripsBuckets(
        dayTrips: List<TripRecord>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Pair<List<TripChartBucket>, List<TripRecord>> {
        val ordered = dayTrips.sortedBy { it.startTimeMs }
        val buckets = ordered.map { trip ->
            TripChartBucket(
                label = formatTime(trip.startTimeMs, zoneId),
                distanceKm = trip.distanceKm,
                tripCount = 1
            )
        }
        return buckets to ordered
    }

    fun buildWeekDailyBuckets(
        trips: List<TripRecord>,
        anchorEpochDay: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Pair<List<TripChartBucket>, Long> {
        val anchor = LocalDate.ofEpochDay(anchorEpochDay)
        val mondayEpochDay = anchorEpochDay - (anchor.dayOfWeek.value - 1).toLong()
        val kmByDay = DoubleArray(7)
        val countByDay = IntArray(7)
        for (trip in trips) {
            val tripDay = Instant.ofEpochMilli(trip.startTimeMs).atZone(zoneId).toLocalDate().toEpochDay()
            if (tripDay in mondayEpochDay..(mondayEpochDay + 6L)) {
                val idx = (tripDay - mondayEpochDay).toInt()
                kmByDay[idx] += trip.distanceKm
                countByDay[idx]++
            }
        }
        val buckets = (0 until 7).map { idx ->
            TripChartBucket(
                label = greekShortDayLabel(DayOfWeek.of(idx + 1)),
                distanceKm = kmByDay[idx],
                tripCount = countByDay[idx]
            )
        }
        return buckets to mondayEpochDay
    }

    fun buildMonthSpanBuckets(
        trips: List<TripRecord>,
        anchorEpochDay: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Pair<List<TripChartBucket>, List<Long>> {
        val ym = YearMonth.from(LocalDate.ofEpochDay(anchorEpochDay))
        val daysInMonth = ym.lengthOfMonth()
        val spanRanges = ArrayList<IntRange>(5).apply {
            add(1..7)
            add(8..14)
            add(15..21)
            add(22..28)
            if (daysInMonth > 28) add(29..daysInMonth)
        }
        val kmBySpan = DoubleArray(spanRanges.size)
        val countBySpan = IntArray(spanRanges.size)
        for (trip in trips) {
            val d = Instant.ofEpochMilli(trip.startTimeMs).atZone(zoneId).toLocalDate()
            if (YearMonth.from(d) == ym) {
                val spanIdx = ((d.dayOfMonth - 1) / 7).coerceIn(0, spanRanges.lastIndex)
                kmBySpan[spanIdx] += trip.distanceKm
                countBySpan[spanIdx]++
            }
        }
        val buckets = spanRanges.mapIndexed { idx, range ->
            val label = if (range.first == range.last) {
                range.first.toString()
            } else {
                "${range.first}–${range.last}"
            }
            TripChartBucket(label, kmBySpan[idx], countBySpan[idx])
        }
        val spanStarts = spanRanges.map { range -> ym.atDay(range.first).toEpochDay() }
        return buckets to spanStarts
    }

    fun buildYearMonthlyBuckets(
        trips: List<TripRecord>,
        anchorEpochDay: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Pair<List<TripChartBucket>, Int> {
        val year = LocalDate.ofEpochDay(anchorEpochDay).year
        val kmByMonth = DoubleArray(12)
        val countByMonth = IntArray(12)
        for (trip in trips) {
            val d = Instant.ofEpochMilli(trip.startTimeMs).atZone(zoneId).toLocalDate()
            if (d.year == year) {
                val idx = d.monthValue - 1
                kmByMonth[idx] += trip.distanceKm
                countByMonth[idx]++
            }
        }
        val buckets = (0 until 12).map { idx ->
            TripChartBucket(
                label = greekShortMonthLabel(idx + 1),
                distanceKm = kmByMonth[idx],
                tripCount = countByMonth[idx]
            )
        }
        return buckets to year
    }

    fun formatPeriodNavigatorLabel(
        period: TripViewPeriod,
        anchorEpochDay: Long,
        todayEpochDay: Long
    ): String {
        val anchor = LocalDate.ofEpochDay(anchorEpochDay)
        return when (period) {
            TripViewPeriod.DAY -> when (anchorEpochDay) {
                todayEpochDay -> "Σήμερα • ${formatDate(anchorEpochDay)}"
                todayEpochDay - 1L -> "Χθες • ${formatDate(anchorEpochDay)}"
                else -> "${greekShortDayLabel(anchor.dayOfWeek)} ${formatDate(anchorEpochDay)}"
            }
            TripViewPeriod.WEEK -> {
                val mon = LocalDate.ofEpochDay(anchorEpochDay - (anchor.dayOfWeek.value - 1).toLong())
                val sun = mon.plusDays(6L)
                "${mon.dayOfMonth}/${mon.monthValue} – ${sun.dayOfMonth}/${sun.monthValue}/${sun.year}"
            }
            TripViewPeriod.MONTH -> "${greekFullMonthName(anchor.monthValue)} ${anchor.year}"
            TripViewPeriod.YEAR -> "Έτος ${anchor.year}"
        }
    }

    fun greekFullMonthName(monthValue: Int): String = when (monthValue) {
        1 -> "Ιανουάριος"
        2 -> "Φεβρουάριος"
        3 -> "Μάρτιος"
        4 -> "Απρίλιος"
        5 -> "Μάιος"
        6 -> "Ιούνιος"
        7 -> "Ιούλιος"
        8 -> "Αύγουστος"
        9 -> "Σεπτέμβριος"
        10 -> "Οκτώβριος"
        11 -> "Νοέμβριος"
        12 -> "Δεκέμβριος"
        else -> ""
    }

    private fun greekShortDayLabel(dayOfWeek: DayOfWeek): String = when (dayOfWeek) {
        DayOfWeek.MONDAY -> "Δε"
        DayOfWeek.TUESDAY -> "Τρ"
        DayOfWeek.WEDNESDAY -> "Τε"
        DayOfWeek.THURSDAY -> "Πε"
        DayOfWeek.FRIDAY -> "Πα"
        DayOfWeek.SATURDAY -> "Σα"
        DayOfWeek.SUNDAY -> "Κυ"
    }

    private fun greekShortMonthLabel(monthValue: Int): String = when (monthValue) {
        1 -> "Ιαν"
        2 -> "Φεβ"
        3 -> "Μαρ"
        4 -> "Απρ"
        5 -> "Μαϊ"
        6 -> "Ιουν"
        7 -> "Ιουλ"
        8 -> "Αυγ"
        9 -> "Σεπ"
        10 -> "Οκτ"
        11 -> "Νοε"
        12 -> "Δεκ"
        else -> ""
    }

    fun splitOdometerDigits(km: Double): IntArray {
        val safe = km.roundToLong().coerceIn(0L, 999_999L)
        val digits = IntArray(6)
        var rem = safe
        for (i in 5 downTo 0) {
            digits[i] = (rem % 10L).toInt()
            rem /= 10L
        }
        return digits
    }

    fun combineOdometerDigits(digits: IntArray): Long {
        var total = 0L
        val count = minOf(digits.size, 6)
        for (i in 0 until count) {
            total = total * 10L + digits[i].coerceIn(0, 9).toLong()
        }
        return total.coerceIn(0L, 999_999L)
    }

    private fun urgencyScore(eval: ItemEvaluation): Double {
        val kmRatio = eval.remainingKm?.let { it / eval.effectiveLeadKm.toDouble() }
        val dayRatio = eval.remainingDays?.let { it / SOON_DAYS_THRESHOLD.toDouble() }
        return listOfNotNull(kmRatio, dayRatio).minOrNull() ?: Double.MAX_VALUE
    }

    fun formatKmWhole(km: Double): String {
        return formatKmWhole(km.roundToLong())
    }

    fun formatKmWhole(km: Number): String {
        val fmt = NumberFormat.getIntegerInstance(GREEK_LOCALE)
        return "${fmt.format(km.toLong())} km"
    }

    fun formatTripDistance(tripKm: Double): String {
        if (tripKm < 0.005) return "0 km"
        if (tripKm < 1.0) {
            return "${(tripKm * 1000.0).roundToInt()} m"
        }
        return formatKmWhole(tripKm)
    }

    fun formatTripKmOneDecimal(tripKm: Double): String {
        val safe = tripKm.coerceAtLeast(0.0)
        val fmt = NumberFormat.getNumberInstance(GREEK_LOCALE).apply {
            minimumFractionDigits = 1
            maximumFractionDigits = 1
        }
        return "${fmt.format(safe)} km"
    }

    fun formatServiceNotificationText(snapshot: TrackingSnapshot, odometerKm: Double): Pair<String, String> {
        val odoText = formatKmWhole(odometerKm)
        val title = "Οδόμετρο: $odoText"
        val body = if (snapshot.gpsActive) {
            "Σύνολο: $odoText • Διαδρομή: +${formatTripKmOneDecimal(snapshot.currentTripKm)}"
        } else {
            "Σύνολο: $odoText • ${snapshot.statusMessage}"
        }
        return title to body
    }

    fun formatEur(amount: Double): String {
        val fmt = NumberFormat.getNumberInstance(GREEK_LOCALE).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
        return "${fmt.format(amount)} €"
    }

    fun formatLiters(liters: Double): String {
        val fmt = NumberFormat.getNumberInstance(GREEK_LOCALE).apply {
            minimumFractionDigits = 1
            maximumFractionDigits = 2
        }
        return "${fmt.format(liters)} L"
    }

    fun formatDate(epochDay: Long): String {
        return LocalDate.ofEpochDay(epochDay).format(DATE_FORMAT)
    }

    fun formatDateTime(timeMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        return Instant.ofEpochMilli(timeMs).atZone(zoneId).format(DATE_TIME_FORMAT)
    }

    fun formatTime(timeMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        return Instant.ofEpochMilli(timeMs).atZone(zoneId).format(TIME_FORMAT)
    }

    fun formatDurationMinutes(minutes: Long): String {
        val h = minutes / 60L
        val m = minutes % 60L
        return if (h > 0L) "${h}ω ${m}λ" else "$m λεπτά"
    }

    fun formatMonthsAsYearsMonths(months: Long): String {
        val years = months / 12L
        val remMonths = months % 12L
        return when {
            years == 0L -> "$remMonths μήνες"
            remMonths == 0L -> if (years == 1L) "1 έτος" else "$years έτη"
            else -> "${if (years == 1L) "1 έτος" else "$years έτη"} & $remMonths μήν."
        }
    }

    fun formatInterval(item: MaintenanceItem): String {
        val parts = ArrayList<String>(2)
        item.intervalKm?.let { parts.add(formatKmWhole(it)) }
        item.intervalMonths?.let { m ->
            parts.add(if (m == 1) "1 μήνα" else "$m μήνες")
        }
        val base = if (parts.isEmpty()) "Χωρίς όριο" else "Κάθε ${parts.joinToString(" / ")}"
        return if (item.leadKmOverride != null) {
            "$base • ειδοπ. ${formatKmWhole(item.leadKmOverride)}"
        } else {
            base
        }
    }

    fun formatLastDone(item: MaintenanceItem): String {
        val kmPart = item.lastDoneKm?.let { formatKmWhole(it) }
        val datePart = item.lastDoneDateEpochDay?.let { formatDate(it) }
        return when {
            kmPart != null && datePart != null -> "Τελευταία: $kmPart • $datePart"
            kmPart != null -> "Τελευταία: $kmPart"
            datePart != null -> "Τελευταία: $datePart"
            else -> "Δεν έχει καταχωρηθεί προηγούμενη συντήρηση"
        }
    }

    fun formatStatusLabel(status: MaintenanceStatus): String = when (status) {
        MaintenanceStatus.OVERDUE -> "Εκπρόθεσμο"
        MaintenanceStatus.SOON -> "Σύντομα"
        MaintenanceStatus.OK -> "Εντάξει"
        MaintenanceStatus.UNKNOWN -> "Άγνωστο"
    }

    fun formatRemainingDetails(eval: ItemEvaluation): String {
        if (eval.status == MaintenanceStatus.UNKNOWN) {
            return "Πατήστε «Έγινε» ή «Επεξεργασία» για αρχικοποίηση"
        }
        val parts = ArrayList<String>(2)
        eval.remainingKm?.let { rem ->
            if (rem <= 0.0) {
                parts.add("Υπέρβαση ${formatKmWhole(abs(rem).roundToLong())}")
            } else {
                parts.add("Απομένουν ${formatKmWhole(rem.roundToLong())}")
            }
        }
        eval.remainingDays?.let { days ->
            when {
                days <= 0L -> {
                    val over = abs(days)
                    parts.add(if (over == 0L) "Έληξε σήμερα" else "Υπέρβαση $over ημ.")
                }
                else -> parts.add("Απομένουν $days ημ.")
            }
        }
        return parts.joinToString(" • ")
    }

    fun formatDocumentRemaining(eval: DocumentEvaluation): String {
        val days = eval.remainingDays ?: return "Πατήστε «Επεξεργασία» για να ορίσετε ημερομηνία λήξης"
        return when {
            days < 0L -> "Έληξε πριν ${abs(days)} ημέρες"
            days == 0L -> "Λήγει σήμερα!"
            days == 1L -> "Λήγει αύριο"
            else -> "Απομένουν $days ημέρες"
        }
    }

    fun evaluateCustomCheck(
        check: CustomCheckItem,
        currentOdometerKm: Double,
        todayEpochDay: Long
    ): CustomCheckEvaluation {
        var remainingKm: Double? = null
        var kmStatus: MaintenanceStatus? = null
        if (check.intervalKm != null && check.intervalKm > 0 && check.lastCheckKm != null) {
            val rem = (check.lastCheckKm + check.intervalKm) - currentOdometerKm
            val soonThreshold = (check.intervalKm * 0.15).coerceIn(100.0, 500.0)
            remainingKm = rem
            kmStatus = when {
                rem <= 0.0 -> MaintenanceStatus.OVERDUE
                rem <= soonThreshold -> MaintenanceStatus.SOON
                else -> MaintenanceStatus.OK
            }
        }

        var remainingDays: Long? = null
        var dayStatus: MaintenanceStatus? = null
        if (check.intervalDays != null && check.intervalDays > 0 && check.lastCheckEpochDay != null) {
            val rem = (check.lastCheckEpochDay + check.intervalDays.toLong()) - todayEpochDay
            val soonThreshold = (check.intervalDays.toLong() / 5L).coerceIn(3L, 14L)
            remainingDays = rem
            dayStatus = when {
                rem <= 0L -> MaintenanceStatus.OVERDUE
                rem <= soonThreshold -> MaintenanceStatus.SOON
                else -> MaintenanceStatus.OK
            }
        }

        val combined = listOfNotNull(kmStatus, dayStatus).minByOrNull { it.ordinal }
            ?: MaintenanceStatus.UNKNOWN
        return CustomCheckEvaluation(
            check = check,
            status = combined,
            remainingKm = remainingKm,
            remainingDays = remainingDays
        )
    }

    fun evaluateCustomChecksSorted(
        checks: List<CustomCheckItem>,
        currentOdometerKm: Double,
        todayEpochDay: Long
    ): List<CustomCheckEvaluation> {
        return checks
            .map { evaluateCustomCheck(it, currentOdometerKm, todayEpochDay) }
            .sortedWith(
                compareBy<CustomCheckEvaluation> { it.status.ordinal }
                    .thenBy { eval ->
                        val kmRatio = eval.remainingKm?.let { rem ->
                            val interval = (eval.check.intervalKm ?: 1).coerceAtLeast(1).toDouble()
                            rem / interval
                        }
                        val dayRatio = eval.remainingDays?.let { rem ->
                            val interval = (eval.check.intervalDays ?: 1).coerceAtLeast(1).toDouble()
                            rem / interval
                        }
                        listOfNotNull(kmRatio, dayRatio).minOrNull() ?: Double.MAX_VALUE
                    }
                    .thenBy { it.check.name.lowercase(GREEK_LOCALE) }
            )
    }

    fun formatCustomCheckInterval(check: CustomCheckItem): String {
        val parts = ArrayList<String>(2)
        check.intervalKm?.let { if (it > 0) parts.add(formatKmWhole(it)) }
        check.intervalDays?.let { d ->
            if (d > 0) parts.add(if (d == 1) "1 ημέρα" else "$d ημέρες")
        }
        return if (parts.isEmpty()) "Χωρίς όριο" else "Κάθε ${parts.joinToString(" / ")}"
    }

    fun formatCustomCheckRemaining(eval: CustomCheckEvaluation): String {
        if (eval.status == MaintenanceStatus.UNKNOWN) {
            return "Δεν έχει καταχωρηθεί έλεγχος"
        }
        val parts = ArrayList<String>(2)
        eval.remainingKm?.let { rem ->
            if (rem <= 0.0) {
                parts.add("Υπέρβαση ${formatKmWhole(abs(rem).roundToLong())}")
            } else {
                parts.add("Σε ${formatKmWhole(rem.roundToLong())}")
            }
        }
        eval.remainingDays?.let { days ->
            when {
                days < 0L -> parts.add("Υπέρβαση ${abs(days)} ημ.")
                days == 0L -> parts.add("Σήμερα")
                else -> parts.add("Σε $days ημ.")
            }
        }
        return parts.joinToString(" • ")
    }
}
