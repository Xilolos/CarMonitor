package gr.corolla.app

import kotlin.math.roundToLong

const val DEFAULT_VEHICLE_ID = "default"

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
    val statusMessage: String = "Σε αναμονή",
    val recordingVehicleId: String? = null,
    val recordingVehicleName: String? = null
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
    val lastAccM: Float? = null,
    val vehicleId: String = DEFAULT_VEHICLE_ID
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
    val tripsCount: Int,
    val customChecksCount: Int = 0,
    val vehiclesCount: Int = 1
)

data class GarageVehicleSummary(
    val id: String,
    val profile: VehicleProfile,
    val odometerKm: Double,
    val appearance: AppAppearance,
    val overdueCount: Int,
    val soonCount: Int,
    val isActive: Boolean
)

data class CustomCheckItem(
    val id: String,
    val name: String,
    val intervalKm: Int? = null,
    val intervalDays: Int? = null,
    val lastCheckKm: Double? = null,
    val lastCheckEpochDay: Long? = null,
    val note: String = "",
    val notifiedSoonCycleKey: String? = null,
    val notifiedOverdueCycleKey: String? = null
) {
    fun cycleKey(): String {
        val kmPart = lastCheckKm?.roundToLong()?.toString() ?: "none"
        val dayPart = lastCheckEpochDay?.toString() ?: "none"
        return "${kmPart}_${dayPart}_${intervalKm ?: 0}_${intervalDays ?: 0}"
    }
}

data class CustomCheckEvaluation(
    val check: CustomCheckItem,
    val status: MaintenanceStatus,
    val remainingKm: Double?,
    val remainingDays: Long?
)

data class CustomCheckPreset(
    val name: String,
    val intervalKm: Int?,
    val intervalDays: Int?
)

object CustomCheckPresets {
    val ALL: List<CustomCheckPreset> = listOf(
        CustomCheckPreset("Πίεση ελαστικών", null, 30),
        CustomCheckPreset("Υγρό υαλοκαθαριστήρων", null, 30),
        CustomCheckPreset("Στάθμη ψυκτικού υγρού", 2000, 60),
        CustomCheckPreset("Στάθμη υγρών φρένων", 5000, 90),
        CustomCheckPreset("Φώτα & υαλοκαθαριστήρες", null, 60),
        CustomCheckPreset("Ρεζέρβα / Κιτ επισκευής", null, 90),
        CustomCheckPreset("Καθαρισμός A/C", null, 180)
    )
}

data class LpgTankState(
    val enabled: Boolean = false,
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

enum class FuelType(
    val key: String,
    val label: String,
    val shortLabel: String,
    val supportsLpg: Boolean,
    val usesEngineOil: Boolean
) {
    PETROL("petrol", "Βενζίνη", "Βενζίνη", false, true),
    DIESEL("diesel", "Πετρέλαιο (Diesel)", "Diesel", false, true),
    PETROL_LPG("petrol_lpg", "Βενζίνη / LPG", "LPG", true, true),
    HYBRID("hybrid", "Υβριδικό (Hybrid)", "Hybrid", false, true),
    ELECTRIC("electric", "Ηλεκτρικό (EV)", "EV", false, false);

    companion object {
        fun fromKey(raw: String?): FuelType =
            values().firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) } ?: PETROL

        fun inferFromLegacyFuelText(raw: String?): FuelType {
            val s = raw?.trim()?.lowercase(java.util.Locale.ROOT).orEmpty()
            return when {
                s.contains("lpg") || s.contains("υγραέρ") || s.contains("αέριο") -> PETROL_LPG
                s.contains("diesel") || s.contains("πετρέλ") -> DIESEL
                s.contains("hybrid") || s.contains("υβριδ") -> HYBRID
                s.contains("electric") || s.contains("ηλεκτρ") || s == "ev" -> ELECTRIC
                else -> PETROL
            }
        }
    }
}

enum class TimingType(val key: String, val label: String, val shortLabel: String) {
    CHAIN("chain", "Καδένα χρονισμού", "Καδένα"),
    BELT("belt", "Ιμάντας χρονισμού", "Ιμάντας"),
    NONE("none", "Χωρίς (EV / Άλλο)", "Χωρίς");

    companion object {
        fun fromKey(raw: String?): TimingType =
            values().firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) } ?: CHAIN
    }
}

enum class OdometerStyle(val key: String, val label: String, val description: String) {
    MECHANICAL("mechanical", "Μηχανικό", "Κυλινδρικά ρολά με δέκατα"),
    DIGITAL_LCD("digital_lcd", "Ψηφιακό LCD", "7-segment ρετρό οθόνη"),
    OPTITRON("optitron", "Optitron LED", "Φωτιζόμενο καντράν αντίθεσης"),
    COCKPIT("cockpit", "Cockpit", "Σύγχρονος ψηφιακός πίνακας");

    companion object {
        fun fromKey(raw: String?): OdometerStyle =
            values().firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) } ?: MECHANICAL
    }
}

data class VehicleProfile(
    val displayName: String = DEFAULT_DISPLAY_NAME,
    val make: String = "",
    val model: String = "",
    val modelSpec: String = "",
    val year: String = "",
    val engine: String = "",
    val fuelType: FuelType = FuelType.PETROL,
    val timingType: TimingType = TimingType.CHAIN,
    val fuel: String = "",
    val oilSpec: String = "",
    val licensePlate: String = "",
    val vin: String = "",
    val notes: String = ""
) {
    fun resolvedDisplayName(): String {
        val explicit = displayName.trim()
        if (explicit.isNotEmpty() && explicit != DEFAULT_DISPLAY_NAME) return explicit
        val composed = listOf(make.trim(), model.trim()).filter { it.isNotEmpty() }.joinToString(" ")
        return composed.ifBlank { explicit.ifBlank { DEFAULT_DISPLAY_NAME } }
    }

    fun effectiveModelSpec(): String {
        val explicit = modelSpec.trim()
        if (explicit.isNotEmpty()) return explicit
        return listOf(make.trim(), model.trim()).filter { it.isNotEmpty() }.joinToString(" ")
    }

    fun effectiveFuelLabel(): String = fuel.trim().ifBlank { fuelType.label }

    fun subtitleLine(): String {
        val parts = ArrayList<String>(3)
        if (year.isNotBlank()) parts.add(year.trim())
        parts.add(fuelType.shortLabel)
        if (engine.isNotBlank()) parts.add(engine.trim())
        return parts.joinToString(" • ")
    }

    companion object {
        const val DEFAULT_DISPLAY_NAME = "Το Όχημά μου"
    }
}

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
    TOYOTA_RED("toyota_red", "Κόκκινο Sport", 0xFFEB0A1E.toInt()),
    HYBRID_BLUE("hybrid_blue", "Μπλε Hybrid", 0xFF0072CE.toInt()),
    COBALT("cobalt", "Κοβάλτιο", 0xFF2563EB.toInt()),
    ECO_GREEN("eco_green", "Πράσινο Eco", 0xFF059669.toInt()),
    OPTITRON_AMBER("optitron_amber", "Κεχριμπάρι", 0xFFD97706.toInt()),
    SLATE_MONO("slate_mono", "Γραφίτης", 0xFF475569.toInt());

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
    val surfaceStyle: SurfaceStylePref = SurfaceStylePref.CLEAN,
    val odometerStyle: OdometerStyle = OdometerStyle.MECHANICAL
)

object DefaultMaintenanceItems {
    fun createDefaults(): List<MaintenanceItem> = forVehicle(FuelType.PETROL, TimingType.CHAIN)

    fun forVehicle(fuelType: FuelType, timingType: TimingType): List<MaintenanceItem> {
        val items = ArrayList<MaintenanceItem>()
        when (fuelType) {
            FuelType.PETROL, FuelType.PETROL_LPG -> {
                items.add(MaintenanceItem("engine_oil", "Λάδια κινητήρα & φίλτρο", 15000, 12, null, null, null))
                if (fuelType == FuelType.PETROL_LPG) {
                    items.add(MaintenanceItem("lpg_vapor_filter", "Φίλτρο αέριας φάσης LPG", 15000, 12, null, null, null))
                }
                items.add(MaintenanceItem("cabin_filter", "Φίλτρο καμπίνας (A/C)", 15000, 12, null, null, null))
                items.add(MaintenanceItem("brakes_check", "Έλεγχος φρένων (τακάκια / δίσκοι)", 15000, 12, null, null, null))
                if (fuelType == FuelType.PETROL_LPG) {
                    items.add(MaintenanceItem("lpg_liquid_filter", "Φίλτρο υγρής φάσης LPG", 30000, 24, null, null, null))
                }
                items.add(MaintenanceItem("air_filter", "Φίλτρο αέρα κινητήρα", 30000, 24, null, null, null))
                items.add(
                    MaintenanceItem(
                        "spark_plugs",
                        if (fuelType == FuelType.PETROL_LPG) "Μπουζί (για υγραέριο LPG)" else "Μπουζί",
                        30000,
                        24,
                        null,
                        null,
                        null
                    )
                )
                if (fuelType == FuelType.PETROL_LPG) {
                    items.add(MaintenanceItem("valve_clearance", "Έλεγχος διακένων βαλβίδων (LPG)", 35000, 36, null, null, null))
                }
                items.add(MaintenanceItem("brake_fluid", "Υγρά φρένων (DOT 4)", 30000, 24, null, null, null))
                items.add(MaintenanceItem("drive_belts", "Έλεγχος ιμάντα παρελκομένων", 30000, 24, null, null, null))
                items.add(MaintenanceItem("coolant", "Ψυκτικό υγρό κινητήρα", 60000, 48, null, null, null))
                items.add(MaintenanceItem("gearbox_oil", "Βαλβολίνες κιβωτίου", 60000, 48, null, null, null))
                if (fuelType == FuelType.PETROL_LPG) {
                    items.add(MaintenanceItem("lpg_tank", "Δεξαμενή υγραερίου (10ετία)", null, 120, null, null, null))
                }
            }

            FuelType.DIESEL -> {
                items.add(MaintenanceItem("engine_oil", "Λάδια κινητήρα & φίλτρο", 15000, 12, null, null, null))
                items.add(MaintenanceItem("cabin_filter", "Φίλτρο καμπίνας (A/C)", 15000, 12, null, null, null))
                items.add(MaintenanceItem("brakes_check", "Έλεγχος φρένων (τακάκια / δίσκοι)", 15000, 12, null, null, null))
                items.add(MaintenanceItem("diesel_filter", "Φίλτρο πετρελαίου", 30000, 24, null, null, null))
                items.add(MaintenanceItem("air_filter", "Φίλτρο αέρα κινητήρα", 30000, 24, null, null, null))
                items.add(MaintenanceItem("dpf_egr_check", "Έλεγχος DPF / EGR", 30000, 24, null, null, null))
                items.add(MaintenanceItem("brake_fluid", "Υγρά φρένων (DOT 4)", 30000, 24, null, null, null))
                items.add(MaintenanceItem("drive_belts", "Έλεγχος ιμάντα παρελκομένων", 30000, 24, null, null, null))
                items.add(MaintenanceItem("coolant", "Ψυκτικό υγρό κινητήρα", 60000, 48, null, null, null))
                items.add(MaintenanceItem("gearbox_oil", "Βαλβολίνες κιβωτίου", 60000, 48, null, null, null))
                if (fuelType == FuelType.PETROL_LPG) {
                    items.add(MaintenanceItem("lpg_tank", "Δεξαμενή υγραερίου (10ετία)", null, 120, null, null, null))
                }
            }

            FuelType.HYBRID -> {
                items.add(MaintenanceItem("engine_oil", "Λάδια κινητήρα & φίλτρο", 15000, 12, null, null, null))
                items.add(MaintenanceItem("cabin_filter", "Φίλτρο καμπίνας (A/C)", 15000, 12, null, null, null))
                items.add(MaintenanceItem("hybrid_battery_filter", "Καθαρισμός φίλτρου υβριδικής μπαταρίας", 15000, 12, null, null, null))
                items.add(MaintenanceItem("brakes_check", "Έλεγχος φρένων (τακάκια / δίσκοι)", 15000, 12, null, null, null))
                items.add(MaintenanceItem("air_filter", "Φίλτρο αέρα κινητήρα", 30000, 24, null, null, null))
                items.add(MaintenanceItem("brake_fluid", "Υγρά φρένων (DOT 4)", 30000, 24, null, null, null))
                items.add(MaintenanceItem("spark_plugs", "Μπουζί ιριδίου", 60000, 48, null, null, null))
                items.add(MaintenanceItem("coolant", "Ψυκτικό υγρό κινητήρα & inverter", 60000, 48, null, null, null))
            }

            FuelType.ELECTRIC -> {
                items.add(MaintenanceItem("cabin_filter", "Φίλτρο καμπίνας (A/C)", 15000, 12, null, null, null))
                items.add(MaintenanceItem("brakes_check", "Έλεγχος & λίπανση φρένων", 20000, 24, null, null, null))
                items.add(MaintenanceItem("suspension_wipers", "Έλεγχος ανάρτησης & υαλοκαθαριστήρων", 20000, 12, null, null, null))
                items.add(MaintenanceItem("brake_fluid", "Υγρά φρένων (DOT 4)", 30000, 24, null, null, null))
                items.add(MaintenanceItem("coolant", "Ψυκτικό μπαταρίας / inverter", 60000, 48, null, null, null))
            }
        }

        if (timingType == TimingType.BELT && fuelType != FuelType.ELECTRIC) {
            items.add(
                MaintenanceItem(
                    id = "timing_belt",
                    name = "Ιμάντας χρονισμού & αντλία νερού",
                    intervalKm = 90000,
                    intervalMonths = 60,
                    lastDoneKm = null,
                    lastDoneDateEpochDay = null,
                    leadKmOverride = null
                )
            )
        }
        return items
    }
}

object DefaultDocuments {
    fun createDefaults(): List<CarDocument> = forVehicle(FuelType.PETROL)

    fun forVehicle(fuelType: FuelType): List<CarDocument> {
        val docs = ArrayList<CarDocument>()
        docs.add(CarDocument("kteo", "ΚΤΕΟ", null, 24, 30))
        if (fuelType != FuelType.ELECTRIC) {
            docs.add(CarDocument("kek", "Κάρτα Ελέγχου Καυσαερίων (ΚΕΚ)", null, 12, 30))
        }
        docs.add(CarDocument("insurance", "Ασφάλεια οχήματος", null, 6, 15))
        docs.add(CarDocument("road_tax", "Τέλη κυκλοφορίας", null, 12, 30))
        return docs
    }
}
