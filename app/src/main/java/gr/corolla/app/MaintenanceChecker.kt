package gr.corolla.app

import android.content.Context
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToLong

enum class CycleAlertAction {
    NOTIFY_OVERDUE,
    NOTIFY_SOON,
    CLEAR_NOTIFIED,
    NO_OP
}

object MaintenanceChecker {

    fun decideAction(item: MaintenanceItem, eval: ItemEvaluation): CycleAlertAction {
        val cycle = item.cycleKey()
        return when (eval.status) {
            MaintenanceStatus.OVERDUE ->
                if (item.notifiedOverdueCycleKey != cycle) CycleAlertAction.NOTIFY_OVERDUE else CycleAlertAction.NO_OP
            MaintenanceStatus.SOON ->
                if (item.notifiedSoonCycleKey != cycle) CycleAlertAction.NOTIFY_SOON else CycleAlertAction.NO_OP
            MaintenanceStatus.OK ->
                if (item.notifiedSoonCycleKey != null || item.notifiedOverdueCycleKey != null) {
                    CycleAlertAction.CLEAR_NOTIFIED
                } else {
                    CycleAlertAction.NO_OP
                }
            MaintenanceStatus.UNKNOWN -> CycleAlertAction.NO_OP
        }
    }

    fun decideDocumentAction(doc: CarDocument, eval: DocumentEvaluation): CycleAlertAction {
        val cycle = doc.cycleKey()
        return when (eval.status) {
            MaintenanceStatus.OVERDUE ->
                if (doc.notifiedOverdueKey != cycle) CycleAlertAction.NOTIFY_OVERDUE else CycleAlertAction.NO_OP
            MaintenanceStatus.SOON ->
                if (doc.notifiedSoonKey != cycle) CycleAlertAction.NOTIFY_SOON else CycleAlertAction.NO_OP
            MaintenanceStatus.OK ->
                if (doc.notifiedSoonKey != null || doc.notifiedOverdueKey != null) {
                    CycleAlertAction.CLEAR_NOTIFIED
                } else {
                    CycleAlertAction.NO_OP
                }
            MaintenanceStatus.UNKNOWN -> CycleAlertAction.NO_OP
        }
    }

    fun decideLpgAction(state: LpgTankState, eval: LpgTankEvaluation): CycleAlertAction {
        val cycle = state.cycleKey()
        return when (eval.status) {
            MaintenanceStatus.OVERDUE ->
                if (state.notifiedEmptyCycleKey != cycle) CycleAlertAction.NOTIFY_OVERDUE else CycleAlertAction.NO_OP
            MaintenanceStatus.SOON ->
                if (state.notifiedSoonCycleKey != cycle) CycleAlertAction.NOTIFY_SOON else CycleAlertAction.NO_OP
            MaintenanceStatus.OK ->
                if (state.notifiedSoonCycleKey != null || state.notifiedEmptyCycleKey != null) {
                    CycleAlertAction.CLEAR_NOTIFIED
                } else {
                    CycleAlertAction.NO_OP
                }
            MaintenanceStatus.UNKNOWN -> CycleAlertAction.NO_OP
        }
    }

    fun decideTireReplacementAction(
        state: TireBatteryState,
        eval: TireBatteryEvaluation
    ): CycleAlertAction {
        if (!state.tireReplacementNotifyEnabled) return CycleAlertAction.NO_OP
        val cycle = state.tireReplacementCycleKey()
        return when (eval.tireReplacementStatus) {
            MaintenanceStatus.OVERDUE ->
                if (state.tireReplaceNotifiedOverdueKey != cycle) CycleAlertAction.NOTIFY_OVERDUE else CycleAlertAction.NO_OP
            MaintenanceStatus.SOON ->
                if (state.tireReplaceNotifiedSoonKey != cycle) CycleAlertAction.NOTIFY_SOON else CycleAlertAction.NO_OP
            MaintenanceStatus.OK ->
                if (state.tireReplaceNotifiedSoonKey != null || state.tireReplaceNotifiedOverdueKey != null) {
                    CycleAlertAction.CLEAR_NOTIFIED
                } else {
                    CycleAlertAction.NO_OP
                }
            MaintenanceStatus.UNKNOWN -> CycleAlertAction.NO_OP
        }
    }

    fun decideCustomCheckAction(
        check: CustomCheckItem,
        eval: CustomCheckEvaluation
    ): CycleAlertAction {
        val cycle = check.cycleKey()
        return when (eval.status) {
            MaintenanceStatus.OVERDUE ->
                if (check.notifiedOverdueCycleKey != cycle) CycleAlertAction.NOTIFY_OVERDUE else CycleAlertAction.NO_OP
            MaintenanceStatus.SOON ->
                if (check.notifiedSoonCycleKey != cycle) CycleAlertAction.NOTIFY_SOON else CycleAlertAction.NO_OP
            MaintenanceStatus.OK ->
                if (check.notifiedSoonCycleKey != null || check.notifiedOverdueCycleKey != null) {
                    CycleAlertAction.CLEAR_NOTIFIED
                } else {
                    CycleAlertAction.NO_OP
                }
            MaintenanceStatus.UNKNOWN -> CycleAlertAction.NO_OP
        }
    }

    fun checkAndNotify(
        context: Context,
        todayEpochDay: Long = LocalDate.now().toEpochDay()
    ) {
        val rootPrefs = PrefsRepository(context)
        rootPrefs.ensureDefaultsSeeded()
        val allIds = rootPrefs.getAllVehicleIds()
        val isMultiCar = allIds.size > 1

        for (vId in allIds) {
            val prefs = rootPrefs.forVehicle(vId)
            val odo = prefs.getOdometerKm()
            val globalLead = prefs.getGlobalLeadKm()
            val prefix = if (isMultiCar) prefs.getVehicleProfile().resolvedDisplayName() else null

            checkMaintenanceItems(context, prefs, odo, todayEpochDay, globalLead, vId, prefix)
            checkDocuments(context, prefs, todayEpochDay, vId, prefix)
            if (prefs.getVehicleProfile().fuelType.usesEngineOil) {
                checkOilLevel(context, prefs, odo, vId, prefix)
            }
            checkTiresAndBattery(context, prefs, odo, todayEpochDay, vId, prefix)
            if (prefs.getLpgTankState().enabled) {
                checkLpgTank(context, prefs, odo, vId, prefix)
            }
            checkCustomChecks(context, prefs, odo, todayEpochDay, vId, prefix)
        }
    }

    private fun checkCustomChecks(
        context: Context,
        prefs: PrefsRepository,
        odo: Double,
        todayEpochDay: Long,
        vehicleId: String,
        vehiclePrefix: String?
    ) {
        for (check in prefs.getCustomChecks()) {
            val eval = MaintenanceEvaluator.evaluateCustomCheck(check, odo, todayEpochDay)
            val cycle = check.cycleKey()
            when (decideCustomCheckAction(check, eval)) {
                CycleAlertAction.NOTIFY_OVERDUE -> {
                    val posted = NotificationHelper.notifyCarAlert(
                        context = context,
                        key = "custom_check_${check.id}",
                        title = "Ώρα για έλεγχο: ${check.name}",
                        body = MaintenanceEvaluator.formatCustomCheckRemaining(eval),
                        vehicleId = vehicleId,
                        vehiclePrefix = vehiclePrefix
                    )
                    if (posted) {
                        prefs.updateCustomCheckNotificationState(check.id, cycle, cycle)
                    }
                }
                CycleAlertAction.NOTIFY_SOON -> {
                    val posted = NotificationHelper.notifyCarAlert(
                        context = context,
                        key = "custom_check_${check.id}",
                        title = "Πλησιάζει έλεγχος: ${check.name}",
                        body = MaintenanceEvaluator.formatCustomCheckRemaining(eval),
                        vehicleId = vehicleId,
                        vehiclePrefix = vehiclePrefix
                    )
                    if (posted) {
                        prefs.updateCustomCheckNotificationState(check.id, cycle, check.notifiedOverdueCycleKey)
                    }
                }
                CycleAlertAction.CLEAR_NOTIFIED -> {
                    prefs.updateCustomCheckNotificationState(check.id, null, null)
                }
                CycleAlertAction.NO_OP -> Unit
            }
        }
    }

    private fun checkMaintenanceItems(
        context: Context,
        prefs: PrefsRepository,
        odo: Double,
        todayEpochDay: Long,
        globalLead: Int,
        vehicleId: String,
        vehiclePrefix: String?
    ) {
        for (item in prefs.getItems()) {
            val eval = MaintenanceEvaluator.evaluate(item, odo, todayEpochDay, globalLead)
            val cycle = item.cycleKey()
            when (decideAction(item, eval)) {
                CycleAlertAction.NOTIFY_OVERDUE -> {
                    if (NotificationHelper.notifyMaintenance(context, eval, isOverdue = true, vehicleId = vehicleId, vehiclePrefix = vehiclePrefix)) {
                        prefs.updateItemNotificationState(item.id, cycle, cycle)
                    }
                }
                CycleAlertAction.NOTIFY_SOON -> {
                    if (NotificationHelper.notifyMaintenance(context, eval, isOverdue = false, vehicleId = vehicleId, vehiclePrefix = vehiclePrefix)) {
                        prefs.updateItemNotificationState(item.id, cycle, item.notifiedOverdueCycleKey)
                    }
                }
                CycleAlertAction.CLEAR_NOTIFIED -> {
                    prefs.updateItemNotificationState(item.id, null, null)
                }
                CycleAlertAction.NO_OP -> Unit
            }
        }
    }

    private fun checkDocuments(
        context: Context,
        prefs: PrefsRepository,
        todayEpochDay: Long,
        vehicleId: String,
        vehiclePrefix: String?
    ) {
        for (doc in prefs.getDocuments()) {
            val eval = MaintenanceEvaluator.evaluateDocument(doc, todayEpochDay)
            val cycle = doc.cycleKey()
            when (decideDocumentAction(doc, eval)) {
                CycleAlertAction.NOTIFY_OVERDUE -> {
                    val posted = NotificationHelper.notifyCarAlert(
                        context = context,
                        key = "doc_${doc.id}",
                        title = "Έληξε: ${doc.name}",
                        body = MaintenanceEvaluator.formatDocumentRemaining(eval),
                        vehicleId = vehicleId,
                        vehiclePrefix = vehiclePrefix
                    )
                    if (posted) {
                        prefs.updateDocumentNotificationState(doc.id, cycle, cycle)
                    }
                }
                CycleAlertAction.NOTIFY_SOON -> {
                    val posted = NotificationHelper.notifyCarAlert(
                        context = context,
                        key = "doc_${doc.id}",
                        title = "Λήγει σύντομα: ${doc.name}",
                        body = MaintenanceEvaluator.formatDocumentRemaining(eval),
                        vehicleId = vehicleId,
                        vehiclePrefix = vehiclePrefix
                    )
                    if (posted) {
                        prefs.updateDocumentNotificationState(doc.id, cycle, doc.notifiedOverdueKey)
                    }
                }
                CycleAlertAction.CLEAR_NOTIFIED -> {
                    prefs.updateDocumentNotificationState(doc.id, null, null)
                }
                CycleAlertAction.NO_OP -> Unit
            }
        }
    }

    private fun checkOilLevel(
        context: Context,
        prefs: PrefsRepository,
        odo: Double,
        vehicleId: String,
        vehiclePrefix: String?
    ) {
        val state = prefs.getOilCheckState()
        val eval = MaintenanceEvaluator.evaluateOilCheck(state, odo)
        val cycle = state.cycleKey()
        if (eval.status == MaintenanceStatus.OVERDUE) {
            if (state.notifiedCycleKey != cycle) {
                val posted = NotificationHelper.notifyCarAlert(
                    context = context,
                    key = "oil_level_check",
                    title = "Έλεγχος στάθμης λαδιού",
                    body = "Ελέγξτε τον δείκτη λαδιού και συμπληρώστε αν χρειάζεται.",
                    vehicleId = vehicleId,
                    vehiclePrefix = vehiclePrefix
                )
                if (posted) {
                    prefs.saveOilCheckState(state.copy(notifiedCycleKey = cycle))
                }
            }
        } else if (eval.status == MaintenanceStatus.OK && state.notifiedCycleKey != null) {
            prefs.saveOilCheckState(state.copy(notifiedCycleKey = null))
        }
    }

    private fun checkTiresAndBattery(
        context: Context,
        prefs: PrefsRepository,
        odo: Double,
        todayEpochDay: Long,
        vehicleId: String,
        vehiclePrefix: String?
    ) {
        val state = prefs.getTireBatteryState()
        val eval = MaintenanceEvaluator.evaluateTireBattery(state, odo, todayEpochDay)
        val vehicleName = prefs.getVehicleProfile().resolvedDisplayName()
        var updated = state

        val repCycle = updated.tireReplacementCycleKey()
        when (decideTireReplacementAction(updated, eval)) {
            CycleAlertAction.NOTIFY_OVERDUE -> {
                val (title, body) = MaintenanceEvaluator.formatTireReplacementAlert(
                    vehicleName, updated, eval, isOverdue = true
                )
                if (NotificationHelper.notifyCarAlert(context, "tires_replacement", title, body, vehicleId = vehicleId, vehiclePrefix = vehiclePrefix)) {
                    updated = updated.copy(
                        tireReplaceNotifiedSoonKey = repCycle,
                        tireReplaceNotifiedOverdueKey = repCycle
                    )
                }
            }
            CycleAlertAction.NOTIFY_SOON -> {
                val (title, body) = MaintenanceEvaluator.formatTireReplacementAlert(
                    vehicleName, updated, eval, isOverdue = false
                )
                if (NotificationHelper.notifyCarAlert(context, "tires_replacement", title, body, vehicleId = vehicleId, vehiclePrefix = vehiclePrefix)) {
                    updated = updated.copy(tireReplaceNotifiedSoonKey = repCycle)
                }
            }
            CycleAlertAction.CLEAR_NOTIFIED -> {
                updated = updated.copy(
                    tireReplaceNotifiedSoonKey = null,
                    tireReplaceNotifiedOverdueKey = null
                )
            }
            CycleAlertAction.NO_OP -> Unit
        }

        if (eval.tireRotationStatus == MaintenanceStatus.SOON || eval.tireRotationStatus == MaintenanceStatus.OVERDUE) {
            val rotKmKey = (updated.tireLastRotationKm ?: updated.tireInstallKm)?.roundToLong()?.toString() ?: "none"
            val rotKey = "ROT_${eval.tireRotationStatus.name}_$rotKmKey"
            if (updated.tireNotifiedCycleKey != rotKey) {
                val title = "Εναλλαγή ελαστικών — $vehicleName"
                val rem = eval.rotationRemainingKm
                val body = when {
                    rem != null && rem <= 0.0 ->
                        "Ώρα για εναλλαγή μπρος-πίσω (υπέρβαση ${MaintenanceEvaluator.formatKmWhole(abs(rem))})."
                    rem != null ->
                        "Πλησιάζει εναλλαγή μπρος-πίσω σε ${MaintenanceEvaluator.formatKmWhole(rem)}."
                    else ->
                        "Ελέγξτε την εναλλαγή ελαστικών μπρος-πίσω."
                }
                if (NotificationHelper.notifyCarAlert(context, "tires_rotation", title, body, vehicleId = vehicleId, vehiclePrefix = vehiclePrefix)) {
                    updated = updated.copy(tireNotifiedCycleKey = rotKey)
                }
            }
        } else if (eval.tireRotationStatus == MaintenanceStatus.OK && updated.tireNotifiedCycleKey != null) {
            updated = updated.copy(tireNotifiedCycleKey = null)
        }

        if (eval.batteryStatus == MaintenanceStatus.SOON || eval.batteryStatus == MaintenanceStatus.OVERDUE) {
            val batKey = state.batteryCycleKey(eval.batteryStatus)
            if (state.batteryNotifiedCycleKey != batKey) {
                val age = eval.batteryAgeMonths?.let { MaintenanceEvaluator.formatMonthsAsYearsMonths(it) } ?: ""
                val title = if (eval.batteryStatus == MaintenanceStatus.OVERDUE) {
                    "Μπαταρία 12V: έλεγχος / πιθανή αντικατάσταση"
                } else {
                    "Μπαταρία 12V: πλησιάζει τα 4 έτη"
                }
                if (NotificationHelper.notifyCarAlert(context, "battery12v", title, "Ηλικία μπαταρίας: $age", vehicleId = vehicleId, vehiclePrefix = vehiclePrefix)) {
                    updated = updated.copy(batteryNotifiedCycleKey = batKey)
                }
            }
        } else if (eval.batteryStatus == MaintenanceStatus.OK && state.batteryNotifiedCycleKey != null) {
            updated = updated.copy(batteryNotifiedCycleKey = null)
        }

        if (updated != state) {
            prefs.saveTireBatteryState(updated)
        }
    }

    private fun checkLpgTank(
        context: Context,
        prefs: PrefsRepository,
        odo: Double,
        vehicleId: String,
        vehiclePrefix: String?
    ) {
        val state = prefs.getLpgTankState()
        val eval = MaintenanceEvaluator.evaluateLpgTank(state, odo)
        val cycle = state.cycleKey()
        when (decideLpgAction(state, eval)) {
            CycleAlertAction.NOTIFY_OVERDUE -> {
                val driven = eval.drivenKm ?: 0.0
                val posted = NotificationHelper.notifyCarAlert(
                    context = context,
                    key = "lpg_refuel",
                    title = "Γέμισμα υγραερίου (LPG) τώρα!",
                    body = "Έχετε κάνει ${MaintenanceEvaluator.formatKmWhole(driven)} από το τελευταίο γέμισμα (όριο ${MaintenanceEvaluator.formatKmWhole(state.rangeKm)}).",
                    vehicleId = vehicleId,
                    vehiclePrefix = vehiclePrefix
                )
                if (posted) {
                    prefs.saveLpgTankState(
                        state.copy(notifiedSoonCycleKey = cycle, notifiedEmptyCycleKey = cycle)
                    )
                }
            }
            CycleAlertAction.NOTIFY_SOON -> {
                val driven = eval.drivenKm ?: 0.0
                val remaining = (eval.remainingKm ?: 0.0).coerceAtLeast(0.0)
                val posted = NotificationHelper.notifyCarAlert(
                    context = context,
                    key = "lpg_refuel",
                    title = "Ώρα για γέμισμα υγραερίου (LPG)",
                    body = "Έχετε κάνει ${MaintenanceEvaluator.formatKmWhole(driven)} • απομένουν περίπου ${MaintenanceEvaluator.formatKmWhole(remaining)}.",
                    vehicleId = vehicleId,
                    vehiclePrefix = vehiclePrefix
                )
                if (posted) {
                    prefs.saveLpgTankState(state.copy(notifiedSoonCycleKey = cycle))
                }
            }
            CycleAlertAction.CLEAR_NOTIFIED -> {
                prefs.saveLpgTankState(
                    state.copy(notifiedSoonCycleKey = null, notifiedEmptyCycleKey = null)
                )
            }
            CycleAlertAction.NO_OP -> Unit
        }
    }
}
