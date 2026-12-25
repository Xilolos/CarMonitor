package gr.corolla.app

import kotlin.math.roundToLong

enum class MaintenanceStatus {
    OVERDUE,
    SOON,
    OK,
    UNKNOWN
}

data class MaintenanceItem(
    val id: String,
    val name: String,
    val intervalKm: Int?,
    val intervalMonths: Int?,
    val lastDoneKm: Double?,
    val lastDoneDateEpochDay: Long?,
    val leadKmOverride: Int?,
    val notifiedSoonCycleKey: String? = null,
    val notifiedOverdueCycleKey: String? = null
) {
    fun cycleKey(): String {
        val kmPart = lastDoneKm?.roundToLong()?.toString() ?: "none"
        val datePart = lastDoneDateEpochDay?.toString() ?: "none"
        return "${kmPart}_${datePart}_${intervalKm ?: 0}_${intervalMonths ?: 0}"
    }
}

data class ItemEvaluation(
    val item: MaintenanceItem,
    val status: MaintenanceStatus,
    val remainingKm: Double?,
    val remainingDays: Long?,
    val dueKm: Double?,
    val dueDateEpochDay: Long?,
    val effectiveLeadKm: Int
)

data class TrackingSnapshot(
    val serviceRunning: Boolean = false,
    val btConnected: Boolean = false,
    val manualDriving: Boolean = false,
    val gpsActive: Boolean = false,
    val currentTripKm: Double = 0.0,
    val lastAccuracyM: Float? = null,
    val statusMessage: String = "Σε αναμονή"
)

data class ParkingSpot(
    val latitude: Double,
    val longitude: Double,
    val timestampMs: Long,
    val accuracyM: Float?
)

data class ActiveTripCheckpoint(
    val startTimeMs: Long,
    val lastUpdateMs: Long,
    val distanceKm: Double,
    val source: String,
    val maxSpeedKmh: Double = 0.0,
    val speedLowKm: Double = 0.0,
    val speedMidKm: Double = 0.0,
    val speedHighKm: Double = 0.0,
    val movingSeconds: Long = 0L,
    val lastLat: Double? = null,
    val lastLon: Double? = null,
    val lastAccM: Float? = null
)

enum class TripSpeedZone {
    LOW,
    MID,
    HIGH
}

enum class TripRouteType(val label: String) {
    CITY("Πόλη"),
    SUBURBAN("Περιφερειακή"),
    HIGHWAY("Εθνική")
}

enum class TripViewPeriod(val label: String) {
    DAY("Ημέρα"),
    WEEK("Εβδομάδα"),
    MONTH("Μήνας"),
    YEAR("Έτος")
}

data class TripRecord(
    val id: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val distanceKm: Double,
    val source: String,
    val maxSpeedKmh: Double = 0.0,
    val speedLowKm: Double = 0.0,
    val speedMidKm: Double = 0.0,
    val speedHighKm: Double = 0.0,
    val movingSeconds: Long = 0L
) {
    fun durationSeconds(): Long = ((endTimeMs - startTimeMs) / 1000L).coerceAtLeast(1L)

    fun durationMinutes(): Long = (durationSeconds() / 60L).coerceAtLeast(1L)

    fun avgSpeedKmh(): Double {
        val hours = durationSeconds() / 3600.0
        return if (hours > 0.0) distanceKm / hours else 0.0
    }

    fun isShortCityTrip(): Boolean {
        return distanceKm < 8.0 || (durationSeconds() >= 180L && avgSpeedKmh() < 32.0)
    }

    fun hasSpeedTelemetry(): Boolean = (speedLowKm + speedMidKm + speedHighKm) > 0.05

    fun movingAvgSpeedKmh(): Double =
        if (movingSeconds >= 30L) distanceKm / (movingSeconds / 3600.0) else avgSpeedKmh()

    fun effectiveSpeedZones(): Triple<Double, Double, Double> {
        if (hasSpeedTelemetry()) {
            return Triple(speedLowKm, speedMidKm, speedHighKm)
        }
        val avg = avgSpeedKmh()
        return when {
            avg < 50.0 -> Triple(distanceKm, 0.0, 0.0)
            avg < 90.0 -> Triple(0.0, distanceKm, 0.0)
            else -> Triple(0.0, 0.0, distanceKm)
        }
    }

    fun routeType(): TripRouteType {
        return if (hasSpeedTelemetry()) {
            val sum = speedLowKm + speedMidKm + speedHighKm
            val highShare = speedHighKm / sum
            val lowShare = speedLowKm / sum
            when {
                highShare >= 0.45 || (distanceKm >= 25.0 && avgSpeedKmh() >= 65.0) -> TripRouteType.HIGHWAY
                distanceKm < 8.0 || lowShare >= 0.60 || avgSpeedKmh() < 32.0 -> TripRouteType.CITY
                else -> TripRouteType.SUBURBAN
            }
        } else {
            when {
                avgSpeedKmh() >= 68.0 || (distanceKm >= 30.0 && avgSpeedKmh() >= 58.0) -> TripRouteType.HIGHWAY
                isShortCityTrip() -> TripRouteType.CITY
                else -> TripRouteType.SUBURBAN
            }
        }
    }
}

data class OilTopUp(
    val id: String,
    val epochDay: Long,
    val odometerKm: Double,
    val liters: Double,
    val note: String = ""
)

data class OilCheckState(
    val intervalKm: Int = 1500,
    val lastCheckKm: Double? = null,
    val lastCheckEpochDay: Long? = null,
    val notifiedCycleKey: String? = null,
    val topUps: List<OilTopUp> = emptyList()
) {
    fun cycleKey(): String = "${lastCheckKm?.roundToLong() ?: "none"}_$intervalKm"
}

data class OilCheckEvaluation(
    val status: MaintenanceStatus,
    val remainingKm: Double?,
    val totalLitersAdded: Double,
    val litersPer1000Km: Double?
)

data class TireBatteryState(
    val tireInstallKm: Double? = null,
    val tireInstallEpochDay: Long? = null,
    val tireLastRotationKm: Double? = null,
    val tireNote: String = "",
    val tireNotifiedCycleKey: String? = null,
    val batteryInstallEpochDay: Long? = null,
    val batteryNote: String = "",
    val batteryNotifiedCycleKey: String? = null,
    val tireReplacementIntervalKm: Int = 50_000,
    val tireReplacementWarnKm: Int = 5_000,
    val tireReplacementMaxYears: Int = 5,
    val tireReplacementNotifyEnabled: Boolean = true,
    val tireReplaceNotifiedSoonKey: String? = null,
    val tireReplaceNotifiedOverdueKey: String? = null
) {
    fun tireCycleKey(status: MaintenanceStatus): String {
        val installPart = tireInstallKm?.roundToLong()?.toString() ?: "none"
        val rotPart = (tireLastRotationKm ?: tireInstallKm)?.roundToLong()?.toString() ?: "none"
        return "${status.name}_${installPart}_${rotPart}_${tireInstallEpochDay ?: "none"}"
    }

    fun tireReplacementCycleKey(): String {
        val installPart = tireInstallKm?.roundToLong()?.toString() ?: "none"
        val datePart = tireInstallEpochDay?.toString() ?: "none"
        return "${installPart}_${datePart}_${tireReplacementIntervalKm}_${tireReplacementWarnKm}_${tireReplacementMaxYears}"
    }

    fun batteryCycleKey(status: MaintenanceStatus): String {
        return "${status.name}_${batteryInstallEpochDay ?: "none"}"
    }
}

data class TireBatteryEvaluation(
    val tireStatus: MaintenanceStatus,
    val tireAgeMonths: Long?,
    val tireKmDriven: Double?,
    val rotationRemainingKm: Double?,
    val batteryStatus: MaintenanceStatus,
    val batteryAgeMonths: Long?,
    val replacementRemainingKm: Double? = null,
    val tireRotationStatus: MaintenanceStatus = MaintenanceStatus.UNKNOWN,
    val tireReplacementStatus: MaintenanceStatus = MaintenanceStatus.UNKNOWN,
    val replacementRemainingMonths: Long? = null
)

data class CarDocument(
    val id: String,
    val name: String,
    val expiryEpochDay: Long?,
    val renewalMonths: Int?,
    val leadDays: Int = 30,
    val note: String = "",
    val notifiedSoonKey: String? = null,
    val notifiedOverdueKey: String? = null
) {
    fun cycleKey(): String = "${expiryEpochDay ?: "none"}_$leadDays"
}

data class DocumentEvaluation(
    val document: CarDocument,
    val status: MaintenanceStatus,
    val remainingDays: Long?
)

data class ServiceLogEntry(
    val id: String,
    val epochDay: Long,
    val odometerKm: Double,
    val title: String,
    val costEur: Double?,
    val workshop: String = "",
    val note: String = ""
)

data class TripChartBucket(
    val label: String,
    val distanceKm: Double,
    val tripCount: Int
)

data class TripStats(
    val monthKm: Double,
    val yearKm: Double,
    val monthTrips: Int,
    val yearTrips: Int,
    val avgTripKm: Double,
    val shortCityPercent: Int,
    val isMostlyCityDriving: Boolean,
    val totalKm: Double = 0.0,
    val totalTrips: Int = 0,
    val avgSpeedKmh: Double = 0.0,
    val avgDurationMinutes: Long = 0L,
    val longestTripKm: Double = 0.0,
    val estimatedYearlyKm: Double = 0.0,
    val cityTripsCount: Int = 0,
    val highwayTripsCount: Int = 0,
    val cityOverallPercent: Int = 0,
    val todayKm: Double = 0.0,
    val todayTrips: Int = 0,
    val weekKm: Double = 0.0,
    val weekTrips: Int = 0,
    val last7DaysKm: Double = 0.0,
    val last7DaysTrips: Int = 0,
    val last30DaysKm: Double = 0.0,
    val last30DaysTrips: Int = 0,
    val activeDrivingDays: Int = 0,
    val avgKmPerDay: Double = 0.0,
    val avgKmPerActiveDay: Double = 0.0,
    val avgKmPerWeek: Double = 0.0,
    val avgKmPerMonth: Double = 0.0,
    val avgTripsPerActiveDay: Double = 0.0,
    val busiestDayEpochDay: Long? = null,
    val busiestDayKm: Double = 0.0,
    val totalDurationMinutes: Long = 0L,
    val maxSpeedKmh: Double = 0.0,
    val fastestTripAvgSpeedKmh: Double = 0.0,
    val avgMovingSpeedKmh: Double = 0.0,
    val speedLowKm: Double = 0.0,
    val speedMidKm: Double = 0.0,
    val speedHighKm: Double = 0.0,
    val speedLowPercent: Int = 0,
    val speedMidPercent: Int = 0,
    val speedHighPercent: Int = 0,
    val routeCityCount: Int = 0,
    val routeSuburbanCount: Int = 0,
    val routeHighwayCount: Int = 0,
    val routeCityKm: Double = 0.0,
    val routeSuburbanKm: Double = 0.0,
    val routeHighwayKm: Double = 0.0,
    val busiestWeekdayIndex: Int? = null
)

data class BackupPreview(
    val odometerKm: Double,
    val itemsCount: Int,
    val documentsCount: Int,
    val serviceLogCount: Int,
    val tripsCount: Int
)

data class LpgTankState(
    val enabled: Boolean = true,
    val rangeKm: Int = 400,
    val warnBeforeKm: Int = 60,
    val lastFillKm: Double? = null,
    val lastFillEpochDay: Long? = null,
    val notifiedSoonCycleKey: String? = null,
    val notifiedEmptyCycleKey: String? = null
) {
    fun cycleKey(): String = "${lastFillKm?.roundToLong() ?: "none"}_${rangeKm}_${warnBeforeKm}"
}

data class LpgTankEvaluation(
    val status: MaintenanceStatus,
    val drivenKm: Double?,
    val remainingKm: Double?,
    val percentRemaining: Int?
)

data class VehicleProfile(
    val displayName: String = "Toyota Corolla",
    val modelSpec: String = "Toyota Corolla E110 (ZZE111)",
    val year: String = "2000",
    val engine: String = "4ZZ-FE • 1.4 VVT-i (καδένα χρονισμού)",
    val fuel: String = "Βενζίνη / Υγραέριο (LPG)",
    val oilSpec: String = "5W-30 • 15.000 km / 12 μήνες (πόλη: 7.500 km / 6 μήνες)",
    val licensePlate: String = "",
    val vin: String = "",
    val notes: String = ""
)

enum class ThemeModePref(val key: String, val label: String) {
    SYSTEM("system", "Αυτόματο"),
    LIGHT("light", "Φωτεινό"),
    DARK("dark", "Σκούρο");

    companion object {
        fun fromKey(raw: String?): ThemeModePref =
            values().firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) } ?: SYSTEM
    }
}

enum class AccentPreset(val key: String, val label: String, val colorInt: Int) {
    TOYOTA_RED("toyota_red", "Toyota Red", 0xFFEB0A1E.toInt()),
    HYBRID_BLUE("hybrid_blue", "Hybrid Blue", 0xFF0072CE.toInt()),
    COBALT("cobalt", "Cobalt", 0xFF2563EB.toInt()),
    ECO_GREEN("eco_green", "Eco Green", 0xFF059669.toInt()),
    OPTITRON_AMBER("optitron_amber", "Optitron Amber", 0xFFD97706.toInt()),
    SLATE_MONO("slate_mono", "Minimal Slate", 0xFF475569.toInt());

    companion object {
        fun fromKey(raw: String?): AccentPreset =
            values().firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) } ?: TOYOTA_RED
    }
}

enum class SurfaceStylePref(val key: String, val label: String) {
    CLEAN("clean", "Minimal"),
    WARM("warm", "Θερμό"),
    AMOLED("amoled", "OLED Μαύρο");

    companion object {
        fun fromKey(raw: String?): SurfaceStylePref =
            values().firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) } ?: CLEAN
    }
}

data class AppAppearance(
    val themeMode: ThemeModePref = ThemeModePref.SYSTEM,
    val accentPreset: AccentPreset = AccentPreset.TOYOTA_RED,
    val customAccentHex: String? = null,
    val surfaceStyle: SurfaceStylePref = SurfaceStylePref.CLEAN
)

object DefaultMaintenanceItems {
    /**
     * Official Toyota Europe periodic maintenance intervals for the 2000 Corolla E110 (ZZE111)
     * with the 1.4L VVT-i 4ZZ-FE petrol engine adapted for LPG (Autogas) operation in Greece.
     */
    fun createDefaults(): List<MaintenanceItem> = listOf(
        MaintenanceItem(
            id = "engine_oil",
            name = "Λάδια κινητήρα & φίλτρο (5W-30)",
            intervalKm = 15000,
            intervalMonths = 12,
            lastDoneKm = null,
            lastDoneDateEpochDay = null,
            leadKmOverride = null
        ),
        MaintenanceItem(
            id = "lpg_vapor_filter",
            name = "Φίλτρο αέριας φάσης υγραερίου (LPG)",
            intervalKm = 15000,
            intervalMonths = 12,
            lastDoneKm = null,
            lastDoneDateEpochDay = null,
            leadKmOverride = null
        ),
        MaintenanceItem(
            id = "cabin_filter",
            name = "Φίλτρο καμπίνας (A/C)",
            intervalKm = 15000,
            intervalMonths = 12,
            lastDoneKm = null,
            lastDoneDateEpochDay = null,
            leadKmOverride = null
        ),
        MaintenanceItem(
            id = "brakes_check",
            name = "Έλεγχος φρένων (τακάκια, δίσκοι, σωληνάκια)",
            intervalKm = 15000,
            intervalMonths = 12,
            lastDoneKm = null,
            lastDoneDateEpochDay = null,
            leadKmOverride = null
        ),
        MaintenanceItem(
            id = "lpg_liquid_filter",
            name = "Φίλτρο υγρής φάσης υγραερίου (LPG)",
            intervalKm = 30000,
            intervalMonths = 24,
            lastDoneKm = null,
            lastDoneDateEpochDay = null,
            leadKmOverride = null
        ),
        MaintenanceItem(
            id = "spark_plugs",
            name = "Μπουζί (για υγραέριο LPG)",
            intervalKm = 30000,
            intervalMonths = 24,
            lastDoneKm = null,
            lastDoneDateEpochDay = null,
            leadKmOverride = null
        ),
        MaintenanceItem(
            id = "valve_clearance",
            name = "Έλεγχος διακένων βαλβίδων (4ZZ-FE + LPG)",
            intervalKm = 35000,
            intervalMonths = 36,
            lastDoneKm = null,
            lastDoneDateEpochDay = null,
            leadKmOverride = null
        ),
        MaintenanceItem(
            id = "air_filter",
            name = "Φίλτρο αέρα κινητήρα",
            intervalKm = 30000,
            intervalMonths = 24,
            lastDoneKm = null,
            lastDoneDateEpochDay = null,
            leadKmOverride = null
        ),
        MaintenanceItem(
            id = "brake_fluid",
            name = "Υγρά φρένων (DOT 3 / DOT 4)",
            intervalKm = 30000,
            intervalMonths = 24,
            lastDoneKm = null,
            lastDoneDateEpochDay = null,
            leadKmOverride = null
        ),
        MaintenanceItem(
            id = "coolant",
            name = "Ψυκτικό υγρό (Toyota LLC κόκκινο)",
            intervalKm = 30000,
            intervalMonths = 24,
            lastDoneKm = null,
            lastDoneDateEpochDay = null,
            leadKmOverride = null
        ),
        MaintenanceItem(
            id = "drive_belts",
            name = "Έλεγχος ιμάντα παρελκομένων (δυναμό / A/C)",
            intervalKm = 30000,
            intervalMonths = 24,
            lastDoneKm = null,
            lastDoneDateEpochDay = null,
            leadKmOverride = null
        ),
        MaintenanceItem(
            id = "gearbox_oil",
            name = "Βαλβολίνες κιβωτίου (75W-90 GL-4/GL-5)",
            intervalKm = 60000,
            intervalMonths = 48,
            lastDoneKm = null,
            lastDoneDateEpochDay = null,
            leadKmOverride = null
        ),
        MaintenanceItem(
            id = "fuel_filter",
            name = "Φίλτρο βενζίνης (εντός ρεζερβουάρ)",
            intervalKm = 60000,
            intervalMonths = 48,
            lastDoneKm = null,
            lastDoneDateEpochDay = null,
            leadKmOverride = null
        )
    )
}

object DefaultDocuments {
    fun createDefaults(): List<CarDocument> = listOf(
        CarDocument(
            id = "kteo",
            name = "ΚΤΕΟ",
            expiryEpochDay = null,
            renewalMonths = 24,
            leadDays = 30
        ),
        CarDocument(
            id = "kek",
            name = "Κάρτα Ελέγχου Καυσαερίων (ΚΕΚ)",
            expiryEpochDay = null,
            renewalMonths = 12,
            leadDays = 30
        ),
        CarDocument(
            id = "insurance",
            name = "Ασφάλεια αυτοκινήτου",
            expiryEpochDay = null,
            renewalMonths = 6,
            leadDays = 15
        ),
        CarDocument(
            id = "road_tax",
            name = "Τέλη κυκλοφορίας",
            expiryEpochDay = null,
            renewalMonths = 12,
            leadDays = 30
        ),
        CarDocument(
            id = "lpg_tank",
            name = "Δεξαμενή υγραερίου (10ετία)",
            expiryEpochDay = null,
            renewalMonths = 120,
            leadDays = 90
        )
    )
}
