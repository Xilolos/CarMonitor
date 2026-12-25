package gr.corolla.app

enum class OnboardingStep(val index: Int, val title: String) {
    WELCOME(0, "Καλώς ήρθες"),
    VEHICLE(1, "Το όχημά σου"),
    ODOMETER(2, "Οδόμετρο"),
    PERMISSIONS(3, "Άδειες"),
    BLUETOOTH(4, "Έτοιμο");

    companion object {
        fun fromIndex(index: Int): OnboardingStep {
            val all = values()
            return all[index.coerceIn(0, all.lastIndex)]
        }
    }
}

data class OnboardingReadiness(
    val grantedCount: Int,
    val totalCount: Int,
    val silentAutoStartReady: Boolean,
    val summaryText: String
)

object OnboardingLogic {

    fun buildSchedulePreviewSummary(fuelType: FuelType, timingType: TimingType): String {
        val parts = ArrayList<String>()
        when (fuelType) {
            FuelType.PETROL -> {
                parts.add("Λάδια, φίλτρα, μπουζί, φρένα, ψυκτικό & βαλβολίνες")
            }
            FuelType.PETROL_LPG -> {
                parts.add("Πλήρες πρόγραμμα βενζίνης + φίλτρα LPG, διάκενα βαλβίδων, δεξαμενή 10ετίας & μετρητής γεμίσματος υγραερίου")
            }
            FuelType.DIESEL -> {
                parts.add("Λάδια, φίλτρο πετρελαίου, έλεγχος DPF / EGR, φρένα & ψυκτικό")
            }
            FuelType.HYBRID -> {
                parts.add("Λάδια, φίλτρο υβριδικής μπαταρίας, μπουζί ιριδίου & ψυκτικό inverter")
            }
            FuelType.ELECTRIC -> {
                parts.add("Φίλτρο καμπίνας, φρένα, ανάρτηση & ψυκτικό μπαταρίας (χωρίς λάδια & ΚΕΚ)")
            }
        }
        if (fuelType != FuelType.ELECTRIC && timingType == TimingType.BELT) {
            parts.add("Περιλαμβάνει ιμάντα χρονισμού & αντλία νερού")
        }
        parts.add("Έγγραφα: ΚΤΕΟ, Ασφάλεια, Τέλη" + if (fuelType != FuelType.ELECTRIC) ", ΚΕΚ" else "")
        return parts.joinToString("\n• ", prefix = "• ")
    }

    fun evaluateReadiness(
        hasFineLocation: Boolean,
        hasBgLocation: Boolean,
        hasBluetoothConnect: Boolean,
        needsBluetoothPerm: Boolean,
        hasNotifications: Boolean,
        needsNotifPerm: Boolean,
        ignoringBatteryOpt: Boolean,
        hasCarBtDevice: Boolean
    ): OnboardingReadiness {
        var total = 3 // Fine location, Background location, Battery optimization
        var granted = 0
        if (hasFineLocation) granted++
        if (hasBgLocation) granted++
        if (ignoringBatteryOpt) granted++

        if (needsBluetoothPerm) {
            total++
            if (hasBluetoothConnect) granted++
        }
        if (needsNotifPerm) {
            total++
            if (hasNotifications) granted++
        }

        val btReady = !needsBluetoothPerm || hasBluetoothConnect
        val permsReady = hasFineLocation && hasBgLocation && btReady && ignoringBatteryOpt
        val silentReady = permsReady && hasCarBtDevice

        val summary = when {
            silentReady -> "Όλα έτοιμα για πλήρως αυτόματη καταγραφή!"
            permsReady && !hasCarBtDevice -> "Οι άδειες είναι έτοιμες. Επίλεξε Bluetooth στο επόμενο βήμα."
            hasFineLocation && !hasBgLocation -> "Απομένει η άδεια «Να επιτρέπεται πάντα» για αυτόματη έναρξη."
            !hasFineLocation -> "Χρειάζεται τουλάχιστον η ακριβής τοποθεσία (GPS)."
            !btReady -> "Δώσε άδεια Bluetooth για ανίχνευση του αυτοκινήτου."
            else -> "Εξαίρεση μπαταρίας για αξιόπιστη καταγραφή στο παρασκήνιο."
        }

        return OnboardingReadiness(
            grantedCount = granted,
            totalCount = total,
            silentAutoStartReady = silentReady,
            summaryText = summary
        )
    }
}
