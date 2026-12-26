package gr.corolla.app

import android.content.Context
import android.content.SharedPreferences
import java.time.LocalDate
import java.util.UUID

class PrefsRepository(
    context: Context,
    private val pinnedVehicleId: String? = null
) {

    private val appContext: Context = context.applicationContext
    private val globalPrefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val prefs: SharedPreferences
        get() = vehiclePrefsLocked(resolvedVehicleIdLocked())

    private fun resolvedVehicleIdLocked(): String {
        val pinned = pinnedVehicleId?.takeIf { it.isNotBlank() }
        if (pinned != null) return pinned
        return getActiveVehicleIdLocked()
    }

    private fun vehiclePrefsLocked(vehicleId: String): SharedPreferences {
        return if (vehicleId == DEFAULT_VEHICLE_ID) {
            globalPrefs
        } else {
            appContext.getSharedPreferences(VEHICLE_PREFS_PREFIX + vehicleId, Context.MODE_PRIVATE)
        }
    }

    private fun getAllVehicleIdsLocked(): List<String> {
        val raw = globalPrefs.getString(KEY_GARAGE_VEHICLES_JSON, null)
        val decoded = JsonCodec.decodeStringList(raw).toMutableList()
        if (decoded.isEmpty()) {
            decoded.add(DEFAULT_VEHICLE_ID)
        }
        return decoded
    }

    private fun saveVehicleIdsLocked(ids: List<String>) {
        val safe = ids.filter { it.isNotBlank() }.distinct().ifEmpty { listOf(DEFAULT_VEHICLE_ID) }
        globalPrefs.edit().putString(KEY_GARAGE_VEHICLES_JSON, JsonCodec.encodeStringList(safe)).apply()
    }

    private fun getActiveVehicleIdLocked(): String {
        val ids = getAllVehicleIdsLocked()
        val stored = globalPrefs.getString(KEY_ACTIVE_VEHICLE_ID, null)?.takeIf { it.isNotBlank() }
        return if (stored != null && stored in ids) stored else ids.first()
    }

    fun getAllVehicleIds(): List<String> {
        synchronized(LOCK) {
            return getAllVehicleIdsLocked()
        }
    }

    fun getActiveVehicleId(): String {
        synchronized(LOCK) {
            return getActiveVehicleIdLocked()
        }
    }

    fun setActiveVehicleId(vehicleId: String): Boolean {
        synchronized(LOCK) {
            val ids = getAllVehicleIdsLocked()
            if (vehicleId !in ids) return false
            globalPrefs.edit().putString(KEY_ACTIVE_VEHICLE_ID, vehicleId).apply()
            return true
        }
    }

    fun forVehicle(vehicleId: String): PrefsRepository =
        PrefsRepository(appContext, pinnedVehicleId = vehicleId)

    fun findVehicleIdByBluetoothAddress(address: String?): String? {
        val clean = address?.trim() ?: return null
        if (clean.isEmpty()) return null
        synchronized(LOCK) {
            for (vId in getAllVehicleIdsLocked()) {
                val vp = vehiclePrefsLocked(vId)
                val enabled = vp.getBoolean(KEY_TRACKING_ENABLED, false)
                val btAddr = vp.getString(KEY_BT_ADDRESS, null)
                if (enabled && btAddr != null && btAddr.equals(clean, ignoreCase = true)) {
                    return vId
                }
            }
            return null
        }
    }

    fun getGarageSummaries(todayEpochDay: Long = LocalDate.now().toEpochDay()): List<GarageVehicleSummary> {
        synchronized(LOCK) {
            val ids = getAllVehicleIdsLocked()
            val activeId = getActiveVehicleIdLocked()
            return ids.map { vId ->
                val vRepo = forVehicle(vId)
                val odo = vRepo.getOdometerKm()
                val lead = vRepo.getGlobalLeadKm()
                val itemEvals = MaintenanceEvaluator.evaluateAllSorted(vRepo.getItems(), odo, todayEpochDay, lead)
                val docEvals = MaintenanceEvaluator.evaluateDocumentsSorted(vRepo.getDocuments(), todayEpochDay)
                val checkEvals = MaintenanceEvaluator.evaluateCustomChecksSorted(vRepo.getCustomChecks(), odo, todayEpochDay)
                val overdue = itemEvals.count { it.status == MaintenanceStatus.OVERDUE } +
                    docEvals.count { it.status == MaintenanceStatus.OVERDUE } +
                    checkEvals.count { it.status == MaintenanceStatus.OVERDUE }
                val soon = itemEvals.count { it.status == MaintenanceStatus.SOON } +
                    docEvals.count { it.status == MaintenanceStatus.SOON } +
                    checkEvals.count { it.status == MaintenanceStatus.SOON }
                GarageVehicleSummary(
                    id = vId,
                    profile = vRepo.getVehicleProfile(),
                    odometerKm = odo,
                    appearance = vRepo.getAppAppearance(),
                    overdueCount = overdue,
                    soonCount = soon,
                    isActive = (vId == activeId)
                )
            }
        }
    }

    fun addNewVehicle(
        profile: VehicleProfile,
        initialOdometerKm: Double,
        appearance: AppAppearance,
        activateImmediately: Boolean = true
    ): String {
        val newId = "veh_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val safeKm = initialOdometerKm.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
        synchronized(LOCK) {
            val ids = getAllVehicleIdsLocked().toMutableList()
            ids.add(newId)
            saveVehicleIdsLocked(ids)

            val vPrefs = vehiclePrefsLocked(newId)
            val normalizedProfile = normalizeProfile(profile)
            vPrefs.edit()
                .putString(KEY_VEHICLE_PROFILE_JSON, JsonCodec.encodeVehicleProfile(normalizedProfile))
                .putBoolean(KEY_VEHICLE_CONFIGURED, true)
                .putString(KEY_APPEARANCE_JSON, JsonCodec.encodeAppearance(appearance))
                .putLong(KEY_ODOMETER_BITS, java.lang.Double.doubleToRawLongBits(safeKm))
                .putBoolean(KEY_ODOMETER_INITIALIZED, true)
                .putInt(KEY_GLOBAL_LEAD_KM, DEFAULT_GLOBAL_LEAD_KM)
                .putString(
                    KEY_ITEMS_JSON,
                    JsonCodec.encodeItems(DefaultMaintenanceItems.forVehicle(normalizedProfile.fuelType, normalizedProfile.timingType))
                )
                .putString(
                    KEY_DOCUMENTS_JSON,
                    JsonCodec.encodeDocuments(DefaultDocuments.forVehicle(normalizedProfile.fuelType))
                )
                .putString(
                    KEY_LPG_TANK_JSON,
                    JsonCodec.encodeLpgTank(LpgTankState(enabled = normalizedProfile.fuelType.supportsLpg))
                )
                .putBoolean(KEY_DEFAULTS_SEEDED, true)
                .putBoolean(KEY_DOCS_SEEDED, true)
                .putInt(KEY_DEFAULTS_VERSION, CURRENT_DEFAULTS_VERSION)
                .putBoolean(KEY_TRACKING_ENABLED, false)
                .commit()

            if (activateImmediately) {
                globalPrefs.edit().putString(KEY_ACTIVE_VEHICLE_ID, newId).apply()
            }
        }
        return newId
    }

    fun deleteVehicle(vehicleId: String): Boolean {
        synchronized(LOCK) {
            val ids = getAllVehicleIdsLocked().toMutableList()
            if (ids.size <= 1 || vehicleId !in ids) return false
            ids.remove(vehicleId)
            saveVehicleIdsLocked(ids)

            val activeId = getActiveVehicleIdLocked()
            if (activeId == vehicleId) {
                globalPrefs.edit().putString(KEY_ACTIVE_VEHICLE_ID, ids.first()).apply()
            }

            clearVehiclePrefsLocked(vehicleId)
            return true
        }
    }

    private fun clearVehiclePrefsLocked(vehicleId: String) {
        if (vehicleId == DEFAULT_VEHICLE_ID) {
            val ed = globalPrefs.edit()
            PER_VEHICLE_KEYS.forEach { ed.remove(it) }
            ed.commit()
        } else {
            vehiclePrefsLocked(vehicleId).edit().clear().commit()
            try {
                appContext.deleteSharedPreferences(VEHICLE_PREFS_PREFIX + vehicleId)
            } catch (_: Throwable) {
            }
        }
    }

    fun ensureDefaultsSeeded() {
        synchronized(LOCK) {
            if (!globalPrefs.contains(KEY_GARAGE_VEHICLES_JSON)) {
                saveVehicleIdsLocked(listOf(DEFAULT_VEHICLE_ID))
            }
            if (!globalPrefs.contains(KEY_ACTIVE_VEHICLE_ID)) {
                globalPrefs.edit().putString(KEY_ACTIVE_VEHICLE_ID, getAllVehicleIdsLocked().first()).apply()
            }

            val idsToSeed = if (pinnedVehicleId != null) listOf(pinnedVehicleId) else getAllVehicleIdsLocked()
            for (vId in idsToSeed) {
                ensureSingleVehicleSeededLocked(vId)
            }
        }
    }

    private fun ensureSingleVehicleSeededLocked(vehicleId: String) {
        val vp = vehiclePrefsLocked(vehicleId)
        if (!vp.getBoolean(KEY_DEFAULTS_SEEDED, false)) {
            val profile = JsonCodec.decodeVehicleProfile(vp.getString(KEY_VEHICLE_PROFILE_JSON, null))
            vp.edit()
                .putString(KEY_ITEMS_JSON, JsonCodec.encodeItems(DefaultMaintenanceItems.forVehicle(profile.fuelType, profile.timingType)))
                .putString(KEY_DOCUMENTS_JSON, JsonCodec.encodeDocuments(DefaultDocuments.forVehicle(profile.fuelType)))
                .putBoolean(KEY_DEFAULTS_SEEDED, true)
                .putBoolean(KEY_DOCS_SEEDED, true)
                .putInt(KEY_DEFAULTS_VERSION, CURRENT_DEFAULTS_VERSION)
                .apply()
            return
        }

        if (!vp.getBoolean(KEY_DOCS_SEEDED, false)) {
            val profile = JsonCodec.decodeVehicleProfile(vp.getString(KEY_VEHICLE_PROFILE_JSON, null))
            vp.edit()
                .putString(KEY_DOCUMENTS_JSON, JsonCodec.encodeDocuments(DefaultDocuments.forVehicle(profile.fuelType)))
                .putBoolean(KEY_DOCS_SEEDED, true)
                .apply()
        }

        val savedVersion = vp.getInt(KEY_DEFAULTS_VERSION, 1)
        if (savedVersion < 3) {
            val profile = JsonCodec.decodeVehicleProfile(vp.getString(KEY_VEHICLE_PROFILE_JSON, null))
            val existing = JsonCodec.decodeItems(vp.getString(KEY_ITEMS_JSON, null) ?: "[]")
            val untouched = existing.all {
                it.lastDoneKm == null && it.lastDoneDateEpochDay == null
            }
            if (untouched) {
                vp.edit()
                    .putString(KEY_ITEMS_JSON, JsonCodec.encodeItems(DefaultMaintenanceItems.forVehicle(profile.fuelType, profile.timingType)))
                    .apply()
            }
        }
        if (savedVersion < CURRENT_DEFAULTS_VERSION) {
            migrateLpgTankDocToMaintenanceLocked(vp, addIfMissingForLpg = true)
            vp.edit().putInt(KEY_DEFAULTS_VERSION, CURRENT_DEFAULTS_VERSION).apply()
        }
    }

    private fun migrateLpgTankDocToMaintenanceLocked(vp: SharedPreferences, addIfMissingForLpg: Boolean) {
        val docs = JsonCodec.decodeDocuments(vp.getString(KEY_DOCUMENTS_JSON, null) ?: "[]")
        val items = JsonCodec.decodeItems(vp.getString(KEY_ITEMS_JSON, null) ?: "[]").toMutableList()
        var itemsChanged = false

        val lpgDoc = docs.firstOrNull { it.id == "lpg_tank" }
        if (lpgDoc != null) {
            if (items.none { it.id == "lpg_tank" }) {
                val months = (lpgDoc.renewalMonths ?: 120).coerceAtLeast(1)
                val migratedLastDone = lpgDoc.expiryEpochDay?.let { expiry ->
                    LocalDate.ofEpochDay(expiry).minusMonths(months.toLong()).toEpochDay()
                }
                items.add(
                    MaintenanceItem(
                        id = "lpg_tank",
                        name = lpgDoc.name.ifBlank { "Δεξαμενή υγραερίου (10ετία)" },
                        intervalKm = null,
                        intervalMonths = months,
                        lastDoneKm = null,
                        lastDoneDateEpochDay = migratedLastDone,
                        leadKmOverride = null
                    )
                )
                itemsChanged = true
            }
            vp.edit().putString(KEY_DOCUMENTS_JSON, JsonCodec.encodeDocuments(docs.filterNot { it.id == "lpg_tank" })).apply()
        }

        val profile = JsonCodec.decodeVehicleProfile(vp.getString(KEY_VEHICLE_PROFILE_JSON, null))
        if (addIfMissingForLpg &&
            profile.fuelType == FuelType.PETROL_LPG &&
            items.none { it.id == "lpg_tank" }
        ) {
            items.add(
                MaintenanceItem(
                    id = "lpg_tank",
                    name = "Δεξαμενή υγραερίου (10ετία)",
                    intervalKm = null,
                    intervalMonths = 120,
                    lastDoneKm = null,
                    lastDoneDateEpochDay = null,
                    leadKmOverride = null
                )
            )
            itemsChanged = true
        }

        if (itemsChanged) {
            vp.edit().putString(KEY_ITEMS_JSON, JsonCodec.encodeItems(items)).apply()
        }
    }

    fun resetToOfficialDefaults() {
        synchronized(LOCK) {
            val profile = getVehicleProfile()
            saveItemsInternal(DefaultMaintenanceItems.forVehicle(profile.fuelType, profile.timingType))
            prefs.edit()
                .putBoolean(KEY_DEFAULTS_SEEDED, true)
                .putInt(KEY_DEFAULTS_VERSION, CURRENT_DEFAULTS_VERSION)
                .apply()
        }
    }

    fun getOdometerKm(): Double {
        synchronized(LOCK) {
            val bits = prefs.getLong(KEY_ODOMETER_BITS, java.lang.Double.doubleToRawLongBits(0.0))
            return java.lang.Double.longBitsToDouble(bits)
        }
    }

    fun isOdometerInitialized(): Boolean {
        synchronized(LOCK) {
            return prefs.getBoolean(KEY_ODOMETER_INITIALIZED, false)
        }
    }

    fun setOdometerKm(km: Double) {
        val safeKm = km.coerceAtLeast(0.0)
        synchronized(LOCK) {
            prefs.edit()
                .putLong(KEY_ODOMETER_BITS, java.lang.Double.doubleToRawLongBits(safeKm))
                .putBoolean(KEY_ODOMETER_INITIALIZED, true)
                .apply()
        }
    }

    fun addOdometerDelta(deltaKm: Double): Double {
        if (deltaKm <= 0.0 || deltaKm.isNaN() || deltaKm.isInfinite()) {
            return getOdometerKm()
        }
        synchronized(LOCK) {
            val vp = prefs
            val current = java.lang.Double.longBitsToDouble(
                vp.getLong(KEY_ODOMETER_BITS, java.lang.Double.doubleToRawLongBits(0.0))
            )
            val updated = (current + deltaKm).coerceAtLeast(0.0)
            vp.edit()
                .putLong(KEY_ODOMETER_BITS, java.lang.Double.doubleToRawLongBits(updated))
                .apply()
            return updated
        }
    }

    fun getCarBtAddress(): String? {
        synchronized(LOCK) {
            return prefs.getString(KEY_BT_ADDRESS, null)
        }
    }

    fun getCarBtName(): String? {
        synchronized(LOCK) {
            return prefs.getString(KEY_BT_NAME, null)
        }
    }

    fun setCarBtDevice(address: String?, name: String?) {
        synchronized(LOCK) {
            val editor = prefs.edit()
            if (address == null) {
                editor.remove(KEY_BT_ADDRESS).remove(KEY_BT_NAME)
            } else {
                editor.putString(KEY_BT_ADDRESS, address).putString(KEY_BT_NAME, name ?: address)
            }
            editor.apply()
        }
    }

    fun isTrackingEnabled(): Boolean {
        synchronized(LOCK) {
            return prefs.getBoolean(KEY_TRACKING_ENABLED, false)
        }
    }

    fun setTrackingEnabled(enabled: Boolean) {
        synchronized(LOCK) {
            prefs.edit().putBoolean(KEY_TRACKING_ENABLED, enabled).apply()
        }
    }

    fun isPermissionsCardHidden(): Boolean {
        synchronized(LOCK) {
            return globalPrefs.getBoolean(KEY_PERMISSIONS_HIDDEN, false)
        }
    }

    fun setPermissionsCardHidden(hidden: Boolean) {
        synchronized(LOCK) {
            globalPrefs.edit().putBoolean(KEY_PERMISSIONS_HIDDEN, hidden).apply()
        }
    }

    fun getLastAutoStartIssue(): String? {
        synchronized(LOCK) {
            return globalPrefs.getString(KEY_LAST_AUTO_START_ISSUE, null)?.takeIf { it.isNotBlank() }
        }
    }

    fun setLastAutoStartIssue(issue: String?) {
        synchronized(LOCK) {
            val editor = globalPrefs.edit()
            if (issue.isNullOrBlank()) {
                editor.remove(KEY_LAST_AUTO_START_ISSUE)
            } else {
                editor.putString(KEY_LAST_AUTO_START_ISSUE, issue)
            }
            editor.apply()
        }
    }

    fun getGlobalLeadKm(): Int {
        synchronized(LOCK) {
            return prefs.getInt(KEY_GLOBAL_LEAD_KM, DEFAULT_GLOBAL_LEAD_KM).coerceAtLeast(1)
        }
    }

    fun setGlobalLeadKm(leadKm: Int) {
        synchronized(LOCK) {
            prefs.edit().putInt(KEY_GLOBAL_LEAD_KM, leadKm.coerceAtLeast(1)).apply()
        }
    }

    fun getItems(): List<MaintenanceItem> {
        synchronized(LOCK) {
            val raw = prefs.getString(KEY_ITEMS_JSON, null) ?: return emptyList()
            return JsonCodec.decodeItems(raw)
        }
    }

    fun upsertItem(item: MaintenanceItem) {
        synchronized(LOCK) {
            val list = getItems().toMutableList()
            val idx = list.indexOfFirst { it.id == item.id }
            if (idx >= 0) {
                list[idx] = item
            } else {
                list.add(item)
            }
            saveItemsInternal(list)
        }
    }

    fun deleteItem(id: String) {
        synchronized(LOCK) {
            saveItemsInternal(getItems().filterNot { it.id == id })
        }
    }

    fun markItemDone(id: String, currentKm: Double, todayEpochDay: Long) {
        synchronized(LOCK) {
            val list = getItems().map { item ->
                if (item.id == id) {
                    item.copy(
                        lastDoneKm = currentKm,
                        lastDoneDateEpochDay = todayEpochDay,
                        notifiedSoonCycleKey = null,
                        notifiedOverdueCycleKey = null
                    )
                } else {
                    item
                }
            }
            saveItemsInternal(list)
        }
    }

    fun updateItemNotificationState(
        id: String,
        notifiedSoonCycleKey: String?,
        notifiedOverdueCycleKey: String?
    ) {
        synchronized(LOCK) {
            val list = getItems().map { item ->
                if (item.id == id) {
                    item.copy(
                        notifiedSoonCycleKey = notifiedSoonCycleKey,
                        notifiedOverdueCycleKey = notifiedOverdueCycleKey
                    )
                } else {
                    item
                }
            }
            saveItemsInternal(list)
        }
    }

    fun getParkingSpot(): ParkingSpot? {
        synchronized(LOCK) {
            val raw = prefs.getString(KEY_PARKING_JSON, null) ?: return null
            return JsonCodec.decodeParking(raw)
        }
    }

    fun setParkingSpot(spot: ParkingSpot?) {
        synchronized(LOCK) {
            val ed = prefs.edit()
            if (spot == null) {
                ed.remove(KEY_PARKING_JSON)
            } else {
                ed.putString(KEY_PARKING_JSON, JsonCodec.encodeParking(spot))
            }
            ed.apply()
        }
    }

    fun getTrips(): List<TripRecord> {
        synchronized(LOCK) {
            val raw = prefs.getString(KEY_TRIPS_JSON, null) ?: return emptyList()
            return JsonCodec.decodeTrips(raw)
        }
    }

    fun addTrip(trip: TripRecord) {
        synchronized(LOCK) {
            val updated = (listOf(trip) + getTrips()).take(MAX_TRIPS_STORED)
            prefs.edit().putString(KEY_TRIPS_JSON, JsonCodec.encodeTrips(updated)).apply()
        }
    }

    fun deleteTrip(id: String) {
        synchronized(LOCK) {
            val updated = getTrips().filterNot { it.id == id }
            prefs.edit().putString(KEY_TRIPS_JSON, JsonCodec.encodeTrips(updated)).apply()
        }
    }

    fun clearTrips() {
        synchronized(LOCK) {
            prefs.edit().remove(KEY_TRIPS_JSON).apply()
        }
    }

    fun getOilCheckState(): OilCheckState {
        synchronized(LOCK) {
            val raw = prefs.getString(KEY_OIL_CHECK_JSON, null) ?: return OilCheckState()
            return JsonCodec.decodeOilState(raw)
        }
    }

    fun saveOilCheckState(state: OilCheckState) {
        synchronized(LOCK) {
            prefs.edit().putString(KEY_OIL_CHECK_JSON, JsonCodec.encodeOilState(state)).apply()
        }
    }

    fun recordOilCheck(
        currentKm: Double,
        todayEpochDay: Long,
        litersAdded: Double?,
        note: String = ""
    ) {
        synchronized(LOCK) {
            val curr = getOilCheckState()
            val updatedTopUps = if (litersAdded != null && litersAdded > 0.0) {
                val entry = OilTopUp(
                    id = UUID.randomUUID().toString(),
                    epochDay = todayEpochDay,
                    odometerKm = currentKm,
                    liters = litersAdded,
                    note = note
                )
                (listOf(entry) + curr.topUps).take(100)
            } else {
                curr.topUps
            }
            saveOilCheckState(
                curr.copy(
                    lastCheckKm = currentKm,
                    lastCheckEpochDay = todayEpochDay,
                    notifiedCycleKey = null,
                    topUps = updatedTopUps
                )
            )
        }
    }

    fun getTireBatteryState(): TireBatteryState {
        synchronized(LOCK) {
            val raw = prefs.getString(KEY_TIRE_BATTERY_JSON, null) ?: return TireBatteryState()
            return JsonCodec.decodeTireBattery(raw)
        }
    }

    fun saveTireBatteryState(state: TireBatteryState) {
        synchronized(LOCK) {
            prefs.edit().putString(KEY_TIRE_BATTERY_JSON, JsonCodec.encodeTireBattery(state)).apply()
        }
    }

    fun getLpgTankState(): LpgTankState {
        synchronized(LOCK) {
            val raw = prefs.getString(KEY_LPG_TANK_JSON, null) ?: return LpgTankState()
            return JsonCodec.decodeLpgTank(raw)
        }
    }

    fun saveLpgTankState(state: LpgTankState) {
        synchronized(LOCK) {
            prefs.edit().putString(KEY_LPG_TANK_JSON, JsonCodec.encodeLpgTank(state)).apply()
        }
    }

    fun markLpgFilled(currentKm: Double, todayEpochDay: Long) {
        synchronized(LOCK) {
            val curr = getLpgTankState()
            saveLpgTankState(
                curr.copy(
                    enabled = true,
                    lastFillKm = currentKm,
                    lastFillEpochDay = todayEpochDay,
                    notifiedSoonCycleKey = null,
                    notifiedEmptyCycleKey = null
                )
            )
        }
    }

    fun getDocuments(): List<CarDocument> {
        synchronized(LOCK) {
            val raw = prefs.getString(KEY_DOCUMENTS_JSON, null) ?: return emptyList()
            return JsonCodec.decodeDocuments(raw)
        }
    }

    fun upsertDocument(doc: CarDocument) {
        synchronized(LOCK) {
            val list = getDocuments().toMutableList()
            val idx = list.indexOfFirst { it.id == doc.id }
            if (idx >= 0) {
                list[idx] = doc
            } else {
                list.add(doc)
            }
            saveDocumentsInternal(list)
        }
    }

    fun deleteDocument(id: String) {
        synchronized(LOCK) {
            saveDocumentsInternal(getDocuments().filterNot { it.id == id })
        }
    }

    fun updateDocumentNotificationState(
        id: String,
        notifiedSoonKey: String?,
        notifiedOverdueKey: String?
    ) {
        synchronized(LOCK) {
            val list = getDocuments().map { doc ->
                if (doc.id == id) {
                    doc.copy(
                        notifiedSoonKey = notifiedSoonKey,
                        notifiedOverdueKey = notifiedOverdueKey
                    )
                } else {
                    doc
                }
            }
            saveDocumentsInternal(list)
        }
    }

    fun getServiceLog(): List<ServiceLogEntry> {
        synchronized(LOCK) {
            val raw = prefs.getString(KEY_SERVICE_LOG_JSON, null) ?: return emptyList()
            return JsonCodec.decodeServiceLog(raw)
                .sortedWith(compareByDescending<ServiceLogEntry> { it.epochDay }.thenByDescending { it.odometerKm })
        }
    }

    fun upsertServiceLog(entry: ServiceLogEntry) {
        synchronized(LOCK) {
            val list = getServiceLog().toMutableList()
            val idx = list.indexOfFirst { it.id == entry.id }
            if (idx >= 0) {
                list[idx] = entry
            } else {
                list.add(0, entry)
            }
            val sorted = list.sortedWith(
                compareByDescending<ServiceLogEntry> { it.epochDay }.thenByDescending { it.odometerKm }
            )
            prefs.edit().putString(KEY_SERVICE_LOG_JSON, JsonCodec.encodeServiceLog(sorted)).apply()
        }
    }

    fun deleteServiceLog(id: String) {
        synchronized(LOCK) {
            val updated = getServiceLog().filterNot { it.id == id }
            prefs.edit().putString(KEY_SERVICE_LOG_JSON, JsonCodec.encodeServiceLog(updated)).apply()
        }
    }

    fun getCustomChecks(): List<CustomCheckItem> {
        synchronized(LOCK) {
            val raw = prefs.getString(KEY_CUSTOM_CHECKS_JSON, null) ?: return emptyList()
            return JsonCodec.decodeCustomChecks(raw)
        }
    }

    fun saveCustomChecks(checks: List<CustomCheckItem>) {
        synchronized(LOCK) {
            prefs.edit().putString(KEY_CUSTOM_CHECKS_JSON, JsonCodec.encodeCustomChecks(checks)).apply()
        }
    }

    fun upsertCustomCheck(check: CustomCheckItem) {
        synchronized(LOCK) {
            val list = getCustomChecks().toMutableList()
            val idx = list.indexOfFirst { it.id == check.id }
            if (idx >= 0) {
                list[idx] = check
            } else {
                list.add(check)
            }
            prefs.edit().putString(KEY_CUSTOM_CHECKS_JSON, JsonCodec.encodeCustomChecks(list)).apply()
        }
    }

    fun deleteCustomCheck(id: String) {
        synchronized(LOCK) {
            val updated = getCustomChecks().filterNot { it.id == id }
            prefs.edit().putString(KEY_CUSTOM_CHECKS_JSON, JsonCodec.encodeCustomChecks(updated)).apply()
        }
    }

    fun markCustomCheckDone(id: String, currentKm: Double, todayEpochDay: Long) {
        synchronized(LOCK) {
            val updated = getCustomChecks().map { check ->
                if (check.id == id) {
                    check.copy(
                        lastCheckKm = currentKm,
                        lastCheckEpochDay = todayEpochDay,
                        notifiedSoonCycleKey = null,
                        notifiedOverdueCycleKey = null
                    )
                } else {
                    check
                }
            }
            prefs.edit().putString(KEY_CUSTOM_CHECKS_JSON, JsonCodec.encodeCustomChecks(updated)).apply()
        }
    }

    fun updateCustomCheckNotificationState(
        id: String,
        notifiedSoonCycleKey: String?,
        notifiedOverdueCycleKey: String?
    ) {
        synchronized(LOCK) {
            val updated = getCustomChecks().map { check ->
                if (check.id == id) {
                    check.copy(
                        notifiedSoonCycleKey = notifiedSoonCycleKey,
                        notifiedOverdueCycleKey = notifiedOverdueCycleKey
                    )
                } else {
                    check
                }
            }
            prefs.edit().putString(KEY_CUSTOM_CHECKS_JSON, JsonCodec.encodeCustomChecks(updated)).apply()
        }
    }

    fun getVehicleProfile(): VehicleProfile {
        synchronized(LOCK) {
            val raw = prefs.getString(KEY_VEHICLE_PROFILE_JSON, null)
            return JsonCodec.decodeVehicleProfile(raw)
        }
    }

    fun saveVehicleProfile(profile: VehicleProfile) {
        val normalized = normalizeProfile(profile)
        synchronized(LOCK) {
            prefs.edit()
                .putString(KEY_VEHICLE_PROFILE_JSON, JsonCodec.encodeVehicleProfile(normalized))
                .putBoolean(KEY_VEHICLE_CONFIGURED, true)
                .apply()
        }
    }

    private fun normalizeProfile(profile: VehicleProfile): VehicleProfile =
        profile.copy(
            displayName = profile.resolvedDisplayName(),
            make = profile.make.trim(),
            model = profile.model.trim(),
            modelSpec = profile.modelSpec.trim(),
            year = profile.year.trim(),
            engine = profile.engine.trim(),
            fuel = profile.effectiveFuelLabel(),
            oilSpec = profile.oilSpec.trim(),
            licensePlate = profile.licensePlate.trim(),
            vin = profile.vin.trim(),
            notes = profile.notes.trim()
        )

    fun isVehicleConfigured(): Boolean {
        synchronized(LOCK) {
            return prefs.getBoolean(KEY_VEHICLE_CONFIGURED, false) ||
                prefs.contains(KEY_VEHICLE_PROFILE_JSON) ||
                isOdometerInitialized()
        }
    }

    fun setVehicleConfigured(configured: Boolean) {
        synchronized(LOCK) {
            prefs.edit().putBoolean(KEY_VEHICLE_CONFIGURED, configured).apply()
        }
    }

    fun isOnboardingCompleted(): Boolean {
        synchronized(LOCK) {
            return globalPrefs.getBoolean(KEY_ONBOARDING_COMPLETED, false) || isVehicleConfigured()
        }
    }

    fun setOnboardingCompleted(completed: Boolean) {
        synchronized(LOCK) {
            globalPrefs.edit().putBoolean(KEY_ONBOARDING_COMPLETED, completed).apply()
        }
    }

    fun applyVehicleSetup(
        profile: VehicleProfile,
        applyRecommendedSchedule: Boolean,
        initialOdometerKm: Double? = null
    ) {
        synchronized(LOCK) {
            saveVehicleProfile(profile)
            val currLpg = getLpgTankState()
            saveLpgTankState(currLpg.copy(enabled = profile.fuelType.supportsLpg))
            if (initialOdometerKm != null && initialOdometerKm.isFinite() && initialOdometerKm >= 0.0) {
                setOdometerKm(initialOdometerKm)
            }
            if (applyRecommendedSchedule) {
                saveItemsInternal(DefaultMaintenanceItems.forVehicle(profile.fuelType, profile.timingType))
                val existingDocs = getDocuments().associateBy { it.id }
                val recommendedDocs = DefaultDocuments.forVehicle(profile.fuelType)
                val mergedDocs = recommendedDocs.map { existingDocs[it.id] ?: it }
                saveDocumentsInternal(mergedDocs)
            }
        }
    }

    fun getAppAppearance(): AppAppearance {
        synchronized(LOCK) {
            val raw = prefs.getString(KEY_APPEARANCE_JSON, null)
            return JsonCodec.decodeAppearance(raw)
        }
    }

    fun saveAppAppearance(appearance: AppAppearance) {
        synchronized(LOCK) {
            prefs.edit().putString(KEY_APPEARANCE_JSON, JsonCodec.encodeAppearance(appearance)).apply()
        }
    }

    fun getLastUpdateCheckMs(): Long {
        synchronized(LOCK) {
            return globalPrefs.getLong(KEY_LAST_UPDATE_CHECK_MS, 0L)
        }
    }

    fun setLastUpdateCheckMs(timeMs: Long) {
        synchronized(LOCK) {
            globalPrefs.edit().putLong(KEY_LAST_UPDATE_CHECK_MS, timeMs.coerceAtLeast(0L)).apply()
        }
    }

    fun getSkippedUpdateTag(): String? {
        synchronized(LOCK) {
            return globalPrefs.getString(KEY_SKIPPED_UPDATE_TAG, null)?.takeIf { it.isNotBlank() }
        }
    }

    fun setSkippedUpdateTag(tag: String?) {
        synchronized(LOCK) {
            val ed = globalPrefs.edit()
            if (tag.isNullOrBlank()) {
                ed.remove(KEY_SKIPPED_UPDATE_TAG)
            } else {
                ed.putString(KEY_SKIPPED_UPDATE_TAG, tag.trim())
            }
            ed.apply()
        }
    }

    fun getActiveTripCheckpoint(): ActiveTripCheckpoint? {
        synchronized(LOCK) {
            return JsonCodec.decodeActiveTripCheckpoint(globalPrefs.getString(KEY_ACTIVE_TRIP_CHECKPOINT, null))
        }
    }

    fun saveActiveTripCheckpoint(checkpoint: ActiveTripCheckpoint?) {
        synchronized(LOCK) {
            val ed = globalPrefs.edit()
            if (checkpoint == null) {
                ed.remove(KEY_ACTIVE_TRIP_CHECKPOINT)
            } else {
                ed.putString(KEY_ACTIVE_TRIP_CHECKPOINT, JsonCodec.encodeActiveTripCheckpoint(checkpoint))
            }
            ed.apply()
        }
    }

    fun recoverInterruptedTripIfAny(): Boolean {
        synchronized(LOCK) {
            val cp = getActiveTripCheckpoint() ?: return false
            val targetId = if (cp.vehicleId in getAllVehicleIdsLocked()) cp.vehicleId else getActiveVehicleIdLocked()
            val targetRepo = forVehicle(targetId)
            var recovered = false
            if (cp.lastLat != null && cp.lastLon != null) {
                targetRepo.setParkingSpot(
                    ParkingSpot(
                        latitude = cp.lastLat,
                        longitude = cp.lastLon,
                        timestampMs = cp.lastUpdateMs,
                        accuracyM = cp.lastAccM
                    )
                )
                recovered = true
            }
            if (cp.distanceKm >= 0.1 && cp.startTimeMs > 0L) {
                targetRepo.addTrip(
                    TripRecord(
                        id = UUID.randomUUID().toString(),
                        startTimeMs = cp.startTimeMs,
                        endTimeMs = cp.lastUpdateMs.coerceAtLeast(cp.startTimeMs + 1000L),
                        distanceKm = cp.distanceKm,
                        source = cp.source,
                        maxSpeedKmh = cp.maxSpeedKmh,
                        speedLowKm = cp.speedLowKm,
                        speedMidKm = cp.speedMidKm,
                        speedHighKm = cp.speedHighKm,
                        movingSeconds = cp.movingSeconds
                    )
                )
                recovered = true
            }
            saveActiveTripCheckpoint(null)
            return recovered
        }
    }

    private fun buildVehicleBackupEntryLocked(vehicleId: String): VehicleBackupEntry {
        val vRepo = forVehicle(vehicleId)
        return VehicleBackupEntry(
            vehicleId = vehicleId,
            odometerKm = vRepo.getOdometerKm(),
            odometerInitialized = vRepo.isOdometerInitialized(),
            globalLeadKm = vRepo.getGlobalLeadKm(),
            carBtAddress = vRepo.getCarBtAddress(),
            carBtName = vRepo.getCarBtName(),
            trackingEnabled = vRepo.isTrackingEnabled(),
            items = vRepo.getItems(),
            documents = vRepo.getDocuments(),
            serviceLog = vRepo.getServiceLog(),
            trips = vRepo.getTrips(),
            oilCheckState = vRepo.getOilCheckState(),
            tireBatteryState = vRepo.getTireBatteryState(),
            parkingSpot = vRepo.getParkingSpot(),
            lpgTankState = vRepo.getLpgTankState(),
            vehicleProfile = vRepo.getVehicleProfile(),
            appearance = vRepo.getAppAppearance(),
            customChecks = vRepo.getCustomChecks()
        )
    }

    private fun writeVehicleBackupEntryLocked(entry: VehicleBackupEntry) {
        val vp = vehiclePrefsLocked(entry.vehicleId)
        val editor = vp.edit()
        editor.putLong(KEY_ODOMETER_BITS, java.lang.Double.doubleToRawLongBits(entry.odometerKm))
        editor.putBoolean(KEY_ODOMETER_INITIALIZED, entry.odometerInitialized)
        editor.putInt(KEY_GLOBAL_LEAD_KM, entry.globalLeadKm)
        if (entry.carBtAddress == null) {
            editor.remove(KEY_BT_ADDRESS).remove(KEY_BT_NAME)
        } else {
            editor.putString(KEY_BT_ADDRESS, entry.carBtAddress)
            editor.putString(KEY_BT_NAME, entry.carBtName ?: entry.carBtAddress)
        }
        editor.putBoolean(KEY_TRACKING_ENABLED, entry.trackingEnabled)
        editor.putString(KEY_ITEMS_JSON, JsonCodec.encodeItems(entry.items))
        editor.putString(KEY_DOCUMENTS_JSON, JsonCodec.encodeDocuments(entry.documents))
        editor.putString(KEY_SERVICE_LOG_JSON, JsonCodec.encodeServiceLog(entry.serviceLog))
        editor.putString(KEY_TRIPS_JSON, JsonCodec.encodeTrips(entry.trips.take(MAX_TRIPS_STORED)))
        editor.putString(KEY_OIL_CHECK_JSON, JsonCodec.encodeOilState(entry.oilCheckState))
        editor.putString(KEY_TIRE_BATTERY_JSON, JsonCodec.encodeTireBattery(entry.tireBatteryState))
        editor.putString(KEY_LPG_TANK_JSON, JsonCodec.encodeLpgTank(entry.lpgTankState))
        editor.putString(KEY_VEHICLE_PROFILE_JSON, JsonCodec.encodeVehicleProfile(entry.vehicleProfile))
        editor.putBoolean(KEY_VEHICLE_CONFIGURED, true)
        editor.putString(KEY_APPEARANCE_JSON, JsonCodec.encodeAppearance(entry.appearance))
        editor.putString(KEY_CUSTOM_CHECKS_JSON, JsonCodec.encodeCustomChecks(entry.customChecks))
        if (entry.parkingSpot == null) {
            editor.remove(KEY_PARKING_JSON)
        } else {
            editor.putString(KEY_PARKING_JSON, JsonCodec.encodeParking(entry.parkingSpot))
        }
        editor.putBoolean(KEY_DEFAULTS_SEEDED, true)
        editor.putBoolean(KEY_DOCS_SEEDED, true)
        editor.putInt(KEY_DEFAULTS_VERSION, CURRENT_DEFAULTS_VERSION)
        editor.commit()
        migrateLpgTankDocToMaintenanceLocked(vp, addIfMissingForLpg = false)
    }

    fun exportBackupJson(): String {
        synchronized(LOCK) {
            val activeId = getActiveVehicleIdLocked()
            val allIds = getAllVehicleIdsLocked()
            val activeEntry = buildVehicleBackupEntryLocked(activeId)
            val allEntries = allIds.map { buildVehicleBackupEntryLocked(it) }
            val payload = BackupPayload(
                odometerKm = activeEntry.odometerKm,
                odometerInitialized = activeEntry.odometerInitialized,
                globalLeadKm = activeEntry.globalLeadKm,
                carBtAddress = activeEntry.carBtAddress,
                carBtName = activeEntry.carBtName,
                trackingEnabled = activeEntry.trackingEnabled,
                permissionsHidden = isPermissionsCardHidden(),
                items = activeEntry.items,
                documents = activeEntry.documents,
                serviceLog = activeEntry.serviceLog,
                trips = activeEntry.trips,
                oilCheckState = activeEntry.oilCheckState,
                tireBatteryState = activeEntry.tireBatteryState,
                parkingSpot = activeEntry.parkingSpot,
                lpgTankState = activeEntry.lpgTankState,
                vehicleProfile = activeEntry.vehicleProfile,
                appearance = activeEntry.appearance,
                customChecks = activeEntry.customChecks,
                activeVehicleId = activeId,
                vehicles = allEntries
            )
            return JsonCodec.encodeBackup(payload)
        }
    }

    fun previewBackupJson(raw: String): BackupPreview? {
        val payload = JsonCodec.decodeBackup(raw) ?: return null
        return if (payload.vehicles.isNotEmpty()) {
            BackupPreview(
                odometerKm = payload.odometerKm,
                itemsCount = payload.vehicles.sumOf { it.items.size },
                documentsCount = payload.vehicles.sumOf { it.documents.size },
                serviceLogCount = payload.vehicles.sumOf { it.serviceLog.size },
                tripsCount = payload.vehicles.sumOf { it.trips.size },
                customChecksCount = payload.vehicles.sumOf { it.customChecks.size },
                vehiclesCount = payload.vehicles.size
            )
        } else {
            BackupPreview(
                odometerKm = payload.odometerKm,
                itemsCount = payload.items.size,
                documentsCount = payload.documents.size,
                serviceLogCount = payload.serviceLog.size,
                tripsCount = payload.trips.size,
                customChecksCount = payload.customChecks.size,
                vehiclesCount = 1
            )
        }
    }

    fun importBackupJson(raw: String): Boolean {
        val payload = JsonCodec.decodeBackup(raw) ?: return false
        synchronized(LOCK) {
            val oldIds = getAllVehicleIdsLocked()
            val entriesToWrite = if (payload.vehicles.isNotEmpty()) {
                payload.vehicles
            } else {
                listOf(
                    VehicleBackupEntry(
                        vehicleId = DEFAULT_VEHICLE_ID,
                        odometerKm = payload.odometerKm,
                        odometerInitialized = payload.odometerInitialized,
                        globalLeadKm = payload.globalLeadKm,
                        carBtAddress = payload.carBtAddress,
                        carBtName = payload.carBtName,
                        trackingEnabled = payload.trackingEnabled,
                        items = payload.items,
                        documents = payload.documents,
                        serviceLog = payload.serviceLog,
                        trips = payload.trips,
                        oilCheckState = payload.oilCheckState,
                        tireBatteryState = payload.tireBatteryState,
                        parkingSpot = payload.parkingSpot,
                        lpgTankState = payload.lpgTankState,
                        vehicleProfile = payload.vehicleProfile,
                        appearance = payload.appearance,
                        customChecks = payload.customChecks
                    )
                )
            }
            val newIds = entriesToWrite.map { it.vehicleId }.distinct()
            for (oldId in oldIds) {
                if (oldId !in newIds) {
                    clearVehiclePrefsLocked(oldId)
                }
            }
            for (entry in entriesToWrite) {
                writeVehicleBackupEntryLocked(entry)
            }
            val nextActive = if (payload.activeVehicleId in newIds) payload.activeVehicleId else newIds.first()
            saveVehicleIdsLocked(newIds)
            globalPrefs.edit()
                .putString(KEY_ACTIVE_VEHICLE_ID, nextActive)
                .putBoolean(KEY_PERMISSIONS_HIDDEN, payload.permissionsHidden)
                .putBoolean(KEY_ONBOARDING_COMPLETED, true)
                .commit()
        }
        return true
    }

    private fun saveItemsInternal(items: List<MaintenanceItem>) {
        prefs.edit().putString(KEY_ITEMS_JSON, JsonCodec.encodeItems(items)).apply()
    }

    private fun saveDocumentsInternal(docs: List<CarDocument>) {
        prefs.edit().putString(KEY_DOCUMENTS_JSON, JsonCodec.encodeDocuments(docs)).apply()
    }

    companion object {
        private val LOCK = Any()
        private const val PREFS_NAME = "corolla_e110_prefs"
        private const val VEHICLE_PREFS_PREFIX = "carmonitor_veh_"

        // Global keys (stored only in PREFS_NAME)
        private const val KEY_GARAGE_VEHICLES_JSON = "garage_vehicles_json"
        private const val KEY_ACTIVE_VEHICLE_ID = "active_vehicle_id"
        private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
        private const val KEY_PERMISSIONS_HIDDEN = "permissions_card_hidden"
        private const val KEY_LAST_AUTO_START_ISSUE = "last_auto_start_issue"
        private const val KEY_LAST_UPDATE_CHECK_MS = "last_update_check_ms"
        private const val KEY_SKIPPED_UPDATE_TAG = "skipped_update_tag"
        private const val KEY_ACTIVE_TRIP_CHECKPOINT = "active_trip_checkpoint_json"

        // Per-vehicle keys (stored in PREFS_NAME for DEFAULT_VEHICLE_ID, dedicated prefs file for others)
        private const val KEY_ODOMETER_BITS = "odometer_km_bits"
        private const val KEY_ODOMETER_INITIALIZED = "odometer_initialized"
        private const val KEY_BT_ADDRESS = "car_bt_address"
        private const val KEY_BT_NAME = "car_bt_name"
        private const val KEY_TRACKING_ENABLED = "tracking_enabled"
        private const val KEY_GLOBAL_LEAD_KM = "global_lead_km"
        private const val KEY_ITEMS_JSON = "maintenance_items_json"
        private const val KEY_DEFAULTS_SEEDED = "defaults_seeded"
        private const val KEY_DEFAULTS_VERSION = "defaults_version"
        private const val KEY_DOCS_SEEDED = "documents_seeded"
        private const val KEY_DOCUMENTS_JSON = "documents_json"
        private const val KEY_SERVICE_LOG_JSON = "service_log_json"
        private const val KEY_TRIPS_JSON = "trips_json"
        private const val KEY_PARKING_JSON = "parking_json"
        private const val KEY_OIL_CHECK_JSON = "oil_check_json"
        private const val KEY_TIRE_BATTERY_JSON = "tire_battery_json"
        private const val KEY_LPG_TANK_JSON = "lpg_tank_json"
        private const val KEY_VEHICLE_PROFILE_JSON = "vehicle_profile_json"
        private const val KEY_VEHICLE_CONFIGURED = "vehicle_configured"
        private const val KEY_APPEARANCE_JSON = "appearance_json"
        private const val KEY_CUSTOM_CHECKS_JSON = "custom_checks_json"

        private val PER_VEHICLE_KEYS = listOf(
            KEY_ODOMETER_BITS,
            KEY_ODOMETER_INITIALIZED,
            KEY_BT_ADDRESS,
            KEY_BT_NAME,
            KEY_TRACKING_ENABLED,
            KEY_GLOBAL_LEAD_KM,
            KEY_ITEMS_JSON,
            KEY_DEFAULTS_SEEDED,
            KEY_DEFAULTS_VERSION,
            KEY_DOCS_SEEDED,
            KEY_DOCUMENTS_JSON,
            KEY_SERVICE_LOG_JSON,
            KEY_TRIPS_JSON,
            KEY_PARKING_JSON,
            KEY_OIL_CHECK_JSON,
            KEY_TIRE_BATTERY_JSON,
            KEY_LPG_TANK_JSON,
            KEY_VEHICLE_PROFILE_JSON,
            KEY_VEHICLE_CONFIGURED,
            KEY_APPEARANCE_JSON,
            KEY_CUSTOM_CHECKS_JSON
        )

        private const val CURRENT_DEFAULTS_VERSION = 4
        private const val MAX_TRIPS_STORED = 500
        const val DEFAULT_GLOBAL_LEAD_KM = 1000
    }
}
