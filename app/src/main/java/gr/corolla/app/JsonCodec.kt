package gr.corolla.app

import org.json.JSONArray
import org.json.JSONObject

data class VehicleBackupEntry(
    val vehicleId: String,
    val odometerKm: Double,
    val odometerInitialized: Boolean,
    val globalLeadKm: Int,
    val carBtAddress: String?,
    val carBtName: String?,
    val trackingEnabled: Boolean,
    val items: List<MaintenanceItem>,
    val documents: List<CarDocument>,
    val serviceLog: List<ServiceLogEntry>,
    val trips: List<TripRecord>,
    val oilCheckState: OilCheckState,
    val tireBatteryState: TireBatteryState,
    val parkingSpot: ParkingSpot?,
    val lpgTankState: LpgTankState = LpgTankState(),
    val vehicleProfile: VehicleProfile = VehicleProfile(),
    val appearance: AppAppearance = AppAppearance(),
    val customChecks: List<CustomCheckItem> = emptyList()
)

data class BackupPayload(
    val odometerKm: Double,
    val odometerInitialized: Boolean,
    val globalLeadKm: Int,
    val carBtAddress: String?,
    val carBtName: String?,
    val trackingEnabled: Boolean,
    val permissionsHidden: Boolean,
    val items: List<MaintenanceItem>,
    val documents: List<CarDocument>,
    val serviceLog: List<ServiceLogEntry>,
    val trips: List<TripRecord>,
    val oilCheckState: OilCheckState,
    val tireBatteryState: TireBatteryState,
    val parkingSpot: ParkingSpot?,
    val lpgTankState: LpgTankState = LpgTankState(),
    val vehicleProfile: VehicleProfile = VehicleProfile(),
    val appearance: AppAppearance = AppAppearance(),
    val customChecks: List<CustomCheckItem> = emptyList(),
    val activeVehicleId: String = DEFAULT_VEHICLE_ID,
    val vehicles: List<VehicleBackupEntry> = emptyList()
)

object JsonCodec {

    fun encodeStringList(list: List<String>): String {
        val arr = JSONArray()
        for (item in list) {
            if (item.isNotBlank()) arr.put(item)
        }
        return arr.toString()
    }

    fun decodeStringList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            val result = ArrayList<String>(arr.length())
            for (i in 0 until arr.length()) {
                val value = arr.optString(i, "").trim()
                if (value.isNotEmpty() && value !in result) {
                    result.add(value)
                }
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun encodeItems(items: List<MaintenanceItem>): String = itemsToArray(items).toString()

    fun decodeItems(raw: String): List<MaintenanceItem> {
        return try {
            arrayToItems(JSONArray(raw))
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun encodeDocuments(docs: List<CarDocument>): String = docsToArray(docs).toString()

    fun decodeDocuments(raw: String): List<CarDocument> {
        return try {
            arrayToDocs(JSONArray(raw))
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun encodeServiceLog(entries: List<ServiceLogEntry>): String = serviceLogToArray(entries).toString()

    fun decodeServiceLog(raw: String): List<ServiceLogEntry> {
        return try {
            arrayToServiceLog(JSONArray(raw))
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun encodeTrips(trips: List<TripRecord>): String = tripsToArray(trips).toString()

    fun decodeTrips(raw: String): List<TripRecord> {
        return try {
            arrayToTrips(JSONArray(raw))
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun encodeParking(spot: ParkingSpot): String = parkingToObject(spot).toString()

    fun decodeParking(raw: String): ParkingSpot? {
        return try {
            objectToParking(JSONObject(raw))
        } catch (_: Exception) {
            null
        }
    }

    fun encodeOilState(state: OilCheckState): String = oilStateToObject(state).toString()

    fun decodeOilState(raw: String): OilCheckState {
        return try {
            objectToOilState(JSONObject(raw))
        } catch (_: Exception) {
            OilCheckState()
        }
    }

    fun encodeTireBattery(state: TireBatteryState): String = tireBatteryToObject(state).toString()

    fun decodeTireBattery(raw: String): TireBatteryState {
        return try {
            objectToTireBattery(JSONObject(raw))
        } catch (_: Exception) {
            TireBatteryState()
        }
    }

    fun encodeLpgTank(state: LpgTankState): String = lpgTankToObject(state).toString()

    fun decodeLpgTank(raw: String): LpgTankState {
        return try {
            objectToLpgTank(JSONObject(raw))
        } catch (_: Exception) {
            LpgTankState()
        }
    }

    fun encodeCustomChecks(checks: List<CustomCheckItem>): String = customChecksToArray(checks).toString()

    fun decodeCustomChecks(raw: String): List<CustomCheckItem> {
        return try {
            arrayToCustomChecks(JSONArray(raw))
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun encodeBackup(payload: BackupPayload): String {
        val root = JSONObject()
        root.put("schemaVersion", 2)
        root.put("appId", "gr.corolla.app")
        root.put("exportedAtMs", System.currentTimeMillis())
        root.put("activeVehicleId", payload.activeVehicleId)
        root.put("odometerKm", payload.odometerKm)
        root.put("odometerInitialized", payload.odometerInitialized)
        root.put("globalLeadKm", payload.globalLeadKm)
        payload.carBtAddress?.let { root.put("carBtAddress", it) }
        payload.carBtName?.let { root.put("carBtName", it) }
        root.put("trackingEnabled", payload.trackingEnabled)
        root.put("permissionsHidden", payload.permissionsHidden)
        root.put("items", itemsToArray(payload.items))
        root.put("documents", docsToArray(payload.documents))
        root.put("serviceLog", serviceLogToArray(payload.serviceLog))
        root.put("trips", tripsToArray(payload.trips))
        root.put("oilCheckState", oilStateToObject(payload.oilCheckState))
        root.put("tireBatteryState", tireBatteryToObject(payload.tireBatteryState))
        root.put("lpgTankState", lpgTankToObject(payload.lpgTankState))
        payload.parkingSpot?.let { root.put("parkingSpot", parkingToObject(it)) }
        root.put("vehicleProfile", vehicleProfileToObject(payload.vehicleProfile))
        root.put("appearance", appearanceToObject(payload.appearance))
        root.put("customChecks", customChecksToArray(payload.customChecks))
        if (payload.vehicles.isNotEmpty()) {
            root.put("vehicles", vehiclesToArray(payload.vehicles))
        }
        return root.toString(2)
    }

    fun decodeBackup(raw: String): BackupPayload? {
        if (raw.length > MAX_BACKUP_BYTES) return null
        return try {
            val root = JSONObject(raw)
            if (!root.has("odometerKm") || !root.has("items")) return null
            val odo = root.getDouble("odometerKm")
            if (odo.isNaN() || odo.isInfinite() || odo < 0.0) return null

            BackupPayload(
                odometerKm = odo,
                odometerInitialized = root.optBoolean("odometerInitialized", true),
                globalLeadKm = root.optInt("globalLeadKm", PrefsRepository.DEFAULT_GLOBAL_LEAD_KM).coerceAtLeast(1),
                carBtAddress = optNullableString(root, "carBtAddress"),
                carBtName = optNullableString(root, "carBtName"),
                trackingEnabled = root.optBoolean("trackingEnabled", false),
                permissionsHidden = root.optBoolean("permissionsHidden", false),
                items = arrayToItems(root.getJSONArray("items")),
                documents = if (root.has("documents") && !root.isNull("documents")) {
                    arrayToDocs(root.getJSONArray("documents"))
                } else {
                    DefaultDocuments.createDefaults()
                },
                serviceLog = if (root.has("serviceLog") && !root.isNull("serviceLog")) {
                    arrayToServiceLog(root.getJSONArray("serviceLog"))
                } else {
                    emptyList()
                },
                trips = if (root.has("trips") && !root.isNull("trips")) {
                    arrayToTrips(root.getJSONArray("trips"))
                } else {
                    emptyList()
                },
                oilCheckState = if (root.has("oilCheckState") && !root.isNull("oilCheckState")) {
                    objectToOilState(root.getJSONObject("oilCheckState"))
                } else {
                    OilCheckState()
                },
                tireBatteryState = if (root.has("tireBatteryState") && !root.isNull("tireBatteryState")) {
                    objectToTireBattery(root.getJSONObject("tireBatteryState"))
                } else {
                    TireBatteryState()
                },
                parkingSpot = if (root.has("parkingSpot") && !root.isNull("parkingSpot")) {
                    objectToParking(root.getJSONObject("parkingSpot"))
                } else {
                    null
                },
                lpgTankState = if (root.has("lpgTankState") && !root.isNull("lpgTankState")) {
                    objectToLpgTank(root.getJSONObject("lpgTankState"))
                } else {
                    LpgTankState()
                },
                vehicleProfile = if (root.has("vehicleProfile") && !root.isNull("vehicleProfile")) {
                    objectToVehicleProfile(root.getJSONObject("vehicleProfile"))
                } else {
                    VehicleProfile()
                },
                appearance = if (root.has("appearance") && !root.isNull("appearance")) {
                    objectToAppearance(root.getJSONObject("appearance"))
                } else {
                    AppAppearance()
                },
                customChecks = if (root.has("customChecks") && !root.isNull("customChecks")) {
                    arrayToCustomChecks(root.getJSONArray("customChecks"))
                } else {
                    emptyList()
                },
                activeVehicleId = optNullableString(root, "activeVehicleId")?.takeIf { it.isNotBlank() }
                    ?: DEFAULT_VEHICLE_ID,
                vehicles = if (root.has("vehicles") && !root.isNull("vehicles")) {
                    arrayToVehicles(root.getJSONArray("vehicles"))
                } else {
                    emptyList()
                }
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun itemsToArray(items: List<MaintenanceItem>): JSONArray {
        val arr = JSONArray()
        for (item in items) {
            val obj = JSONObject()
            obj.put("id", item.id)
            obj.put("name", item.name)
            item.intervalKm?.let { obj.put("intervalKm", it) }
            item.intervalMonths?.let { obj.put("intervalMonths", it) }
            item.lastDoneKm?.let { obj.put("lastDoneKm", it) }
            item.lastDoneDateEpochDay?.let { obj.put("lastDoneDateEpochDay", it) }
            item.leadKmOverride?.let { obj.put("leadKmOverride", it) }
            item.notifiedSoonCycleKey?.let { obj.put("notifiedSoonCycleKey", it) }
            item.notifiedOverdueCycleKey?.let { obj.put("notifiedOverdueCycleKey", it) }
            arr.put(obj)
        }
        return arr
    }

    private fun arrayToItems(arr: JSONArray): List<MaintenanceItem> {
        val result = ArrayList<MaintenanceItem>(arr.length())
        for (i in 0 until arr.length()) {
            try {
                val obj = arr.getJSONObject(i)
                result.add(
                    MaintenanceItem(
                        id = obj.getString("id"),
                        name = obj.getString("name"),
                        intervalKm = optNullableInt(obj, "intervalKm"),
                        intervalMonths = optNullableInt(obj, "intervalMonths"),
                        lastDoneKm = optNullableDouble(obj, "lastDoneKm")?.takeIf { it.isFinite() && it >= 0.0 },
                        lastDoneDateEpochDay = optNullableLong(obj, "lastDoneDateEpochDay"),
                        leadKmOverride = optNullableInt(obj, "leadKmOverride"),
                        notifiedSoonCycleKey = optNullableString(obj, "notifiedSoonCycleKey"),
                        notifiedOverdueCycleKey = optNullableString(obj, "notifiedOverdueCycleKey")
                    )
                )
            } catch (_: Exception) {
                // Skip malformed entry instead of dropping the whole list.
            }
        }
        return result
    }

    private fun docsToArray(docs: List<CarDocument>): JSONArray {
        val arr = JSONArray()
        for (doc in docs) {
            val obj = JSONObject()
            obj.put("id", doc.id)
            obj.put("name", doc.name)
            doc.expiryEpochDay?.let { obj.put("expiryEpochDay", it) }
            doc.renewalMonths?.let { obj.put("renewalMonths", it) }
            obj.put("leadDays", doc.leadDays)
            if (doc.note.isNotEmpty()) obj.put("note", doc.note)
            doc.notifiedSoonKey?.let { obj.put("notifiedSoonKey", it) }
            doc.notifiedOverdueKey?.let { obj.put("notifiedOverdueKey", it) }
            arr.put(obj)
        }
        return arr
    }

    private fun arrayToDocs(arr: JSONArray): List<CarDocument> {
        val result = ArrayList<CarDocument>(arr.length())
        for (i in 0 until arr.length()) {
            try {
                val obj = arr.getJSONObject(i)
                result.add(
                    CarDocument(
                        id = obj.getString("id"),
                        name = obj.getString("name"),
                        expiryEpochDay = optNullableLong(obj, "expiryEpochDay"),
                        renewalMonths = optNullableInt(obj, "renewalMonths"),
                        leadDays = obj.optInt("leadDays", 30).coerceAtLeast(1),
                        note = obj.optString("note", ""),
                        notifiedSoonKey = optNullableString(obj, "notifiedSoonKey"),
                        notifiedOverdueKey = optNullableString(obj, "notifiedOverdueKey")
                    )
                )
            } catch (_: Exception) {
                // Skip malformed entry instead of dropping the whole list.
            }
        }
        return result
    }

    private fun serviceLogToArray(entries: List<ServiceLogEntry>): JSONArray {
        val arr = JSONArray()
        for (entry in entries) {
            val obj = JSONObject()
            obj.put("id", entry.id)
            obj.put("epochDay", entry.epochDay)
            obj.put("odometerKm", entry.odometerKm)
            obj.put("title", entry.title)
            entry.costEur?.let { obj.put("costEur", it) }
            if (entry.workshop.isNotEmpty()) obj.put("workshop", entry.workshop)
            if (entry.note.isNotEmpty()) obj.put("note", entry.note)
            arr.put(obj)
        }
        return arr
    }

    private fun arrayToServiceLog(arr: JSONArray): List<ServiceLogEntry> {
        val result = ArrayList<ServiceLogEntry>(arr.length())
        for (i in 0 until arr.length()) {
            try {
                val obj = arr.getJSONObject(i)
                val odo = obj.getDouble("odometerKm")
                if (!odo.isFinite() || odo < 0.0) continue
                val cost = optNullableDouble(obj, "costEur")
                if (cost != null && (!cost.isFinite() || cost < 0.0)) continue
                result.add(
                    ServiceLogEntry(
                        id = obj.getString("id"),
                        epochDay = obj.getLong("epochDay"),
                        odometerKm = odo,
                        title = obj.getString("title"),
                        costEur = cost,
                        workshop = obj.optString("workshop", ""),
                        note = obj.optString("note", "")
                    )
                )
            } catch (_: Exception) {
                // Skip malformed entry instead of dropping the whole list.
            }
        }
        return result
    }

    private fun tripsToArray(trips: List<TripRecord>): JSONArray {
        val arr = JSONArray()
        for (trip in trips) {
            val obj = JSONObject()
            obj.put("id", trip.id)
            obj.put("startTimeMs", trip.startTimeMs)
            obj.put("endTimeMs", trip.endTimeMs)
            obj.put("distanceKm", trip.distanceKm)
            obj.put("source", trip.source)
            if (trip.maxSpeedKmh > 0.0) obj.put("maxSpeedKmh", trip.maxSpeedKmh)
            if (trip.speedLowKm > 0.0) obj.put("speedLowKm", trip.speedLowKm)
            if (trip.speedMidKm > 0.0) obj.put("speedMidKm", trip.speedMidKm)
            if (trip.speedHighKm > 0.0) obj.put("speedHighKm", trip.speedHighKm)
            if (trip.movingSeconds > 0L) obj.put("movingSeconds", trip.movingSeconds)
            arr.put(obj)
        }
        return arr
    }

    private fun arrayToTrips(arr: JSONArray): List<TripRecord> {
        val result = ArrayList<TripRecord>(arr.length())
        for (i in 0 until arr.length()) {
            try {
                val obj = arr.getJSONObject(i)
                val dist = obj.getDouble("distanceKm")
                if (!dist.isFinite() || dist < 0.0) continue
                val maxSpeed = safeNonNegDouble(obj, "maxSpeedKmh")
                val lowKm = safeNonNegDouble(obj, "speedLowKm")
                val midKm = safeNonNegDouble(obj, "speedMidKm")
                val highKm = safeNonNegDouble(obj, "speedHighKm")
                result.add(
                    TripRecord(
                        id = obj.getString("id"),
                        startTimeMs = obj.getLong("startTimeMs"),
                        endTimeMs = obj.getLong("endTimeMs"),
                        distanceKm = dist,
                        source = obj.optString("source", "bluetooth"),
                        maxSpeedKmh = maxSpeed,
                        speedLowKm = lowKm,
                        speedMidKm = midKm,
                        speedHighKm = highKm,
                        movingSeconds = obj.optLong("movingSeconds", 0L).coerceAtLeast(0L)
                    )
                )
            } catch (_: Exception) {
                // Skip malformed entry instead of dropping the whole list.
            }
        }
        return result
    }

    private fun objectToParking(obj: JSONObject): ParkingSpot? {
        val lat = obj.getDouble("latitude")
        val lon = obj.getDouble("longitude")
        if (!lat.isFinite() || lat !in -90.0..90.0 || !lon.isFinite() || lon !in -180.0..180.0) {
            return null
        }
        val acc = optNullableDouble(obj, "accuracyM")?.takeIf { it.isFinite() && it >= 0.0 }?.toFloat()
        return ParkingSpot(
            latitude = lat,
            longitude = lon,
            timestampMs = obj.getLong("timestampMs"),
            accuracyM = acc
        )
    }

    private fun vehiclesToArray(vehicles: List<VehicleBackupEntry>): JSONArray {
        val arr = JSONArray()
        for (v in vehicles) {
            val obj = JSONObject()
            obj.put("vehicleId", v.vehicleId)
            obj.put("odometerKm", v.odometerKm)
            obj.put("odometerInitialized", v.odometerInitialized)
            obj.put("globalLeadKm", v.globalLeadKm)
            v.carBtAddress?.let { obj.put("carBtAddress", it) }
            v.carBtName?.let { obj.put("carBtName", it) }
            obj.put("trackingEnabled", v.trackingEnabled)
            obj.put("items", itemsToArray(v.items))
            obj.put("documents", docsToArray(v.documents))
            obj.put("serviceLog", serviceLogToArray(v.serviceLog))
            obj.put("trips", tripsToArray(v.trips))
            obj.put("oilCheckState", oilStateToObject(v.oilCheckState))
            obj.put("tireBatteryState", tireBatteryToObject(v.tireBatteryState))
            obj.put("lpgTankState", lpgTankToObject(v.lpgTankState))
            v.parkingSpot?.let { obj.put("parkingSpot", parkingToObject(it)) }
            obj.put("vehicleProfile", vehicleProfileToObject(v.vehicleProfile))
            obj.put("appearance", appearanceToObject(v.appearance))
            obj.put("customChecks", customChecksToArray(v.customChecks))
            arr.put(obj)
        }
        return arr
    }

    private fun arrayToVehicles(arr: JSONArray): List<VehicleBackupEntry> {
        val result = ArrayList<VehicleBackupEntry>(arr.length())
        for (i in 0 until arr.length()) {
            try {
                val obj = arr.getJSONObject(i)
                val vId = obj.getString("vehicleId").trim()
                if (vId.isEmpty()) continue
                val odo = obj.getDouble("odometerKm")
                if (!odo.isFinite() || odo < 0.0) continue
                result.add(
                    VehicleBackupEntry(
                        vehicleId = vId,
                        odometerKm = odo,
                        odometerInitialized = obj.optBoolean("odometerInitialized", true),
                        globalLeadKm = obj.optInt("globalLeadKm", PrefsRepository.DEFAULT_GLOBAL_LEAD_KM).coerceAtLeast(1),
                        carBtAddress = optNullableString(obj, "carBtAddress"),
                        carBtName = optNullableString(obj, "carBtName"),
                        trackingEnabled = obj.optBoolean("trackingEnabled", false),
                        items = if (obj.has("items") && !obj.isNull("items")) arrayToItems(obj.getJSONArray("items")) else emptyList(),
                        documents = if (obj.has("documents") && !obj.isNull("documents")) arrayToDocs(obj.getJSONArray("documents")) else emptyList(),
                        serviceLog = if (obj.has("serviceLog") && !obj.isNull("serviceLog")) arrayToServiceLog(obj.getJSONArray("serviceLog")) else emptyList(),
                        trips = if (obj.has("trips") && !obj.isNull("trips")) arrayToTrips(obj.getJSONArray("trips")) else emptyList(),
                        oilCheckState = if (obj.has("oilCheckState") && !obj.isNull("oilCheckState")) objectToOilState(obj.getJSONObject("oilCheckState")) else OilCheckState(),
                        tireBatteryState = if (obj.has("tireBatteryState") && !obj.isNull("tireBatteryState")) objectToTireBattery(obj.getJSONObject("tireBatteryState")) else TireBatteryState(),
                        parkingSpot = if (obj.has("parkingSpot") && !obj.isNull("parkingSpot")) objectToParking(obj.getJSONObject("parkingSpot")) else null,
                        lpgTankState = if (obj.has("lpgTankState") && !obj.isNull("lpgTankState")) objectToLpgTank(obj.getJSONObject("lpgTankState")) else LpgTankState(),
                        vehicleProfile = if (obj.has("vehicleProfile") && !obj.isNull("vehicleProfile")) objectToVehicleProfile(obj.getJSONObject("vehicleProfile")) else VehicleProfile(),
                        appearance = if (obj.has("appearance") && !obj.isNull("appearance")) objectToAppearance(obj.getJSONObject("appearance")) else AppAppearance(),
                        customChecks = if (obj.has("customChecks") && !obj.isNull("customChecks")) arrayToCustomChecks(obj.getJSONArray("customChecks")) else emptyList()
                    )
                )
            } catch (_: Exception) {
                // Skip malformed vehicle entry instead of dropping the whole garage.
            }
        }
        return result
    }

    fun encodeActiveTripCheckpoint(cp: ActiveTripCheckpoint): String {
        return JSONObject().apply {
            put("startTimeMs", cp.startTimeMs)
            put("lastUpdateMs", cp.lastUpdateMs)
            put("distanceKm", cp.distanceKm)
            put("source", cp.source)
            put("maxSpeedKmh", cp.maxSpeedKmh)
            put("speedLowKm", cp.speedLowKm)
            put("speedMidKm", cp.speedMidKm)
            put("speedHighKm", cp.speedHighKm)
            put("movingSeconds", cp.movingSeconds)
            put("vehicleId", cp.vehicleId)
            cp.lastLat?.let { put("lastLat", it) }
            cp.lastLon?.let { put("lastLon", it) }
            cp.lastAccM?.let { put("lastAccM", it.toDouble()) }
        }.toString()
    }

    fun decodeActiveTripCheckpoint(raw: String?): ActiveTripCheckpoint? {
        if (raw.isNullOrBlank()) return null
        return try {
            val obj = JSONObject(raw)
            val dist = obj.getDouble("distanceKm")
            if (!dist.isFinite() || dist < 0.0) return null
            val lat = optNullableDouble(obj, "lastLat")?.takeIf { it.isFinite() && it in -90.0..90.0 }
            val lon = optNullableDouble(obj, "lastLon")?.takeIf { it.isFinite() && it in -180.0..180.0 }
            val acc = optNullableDouble(obj, "lastAccM")?.takeIf { it.isFinite() && it >= 0.0 }?.toFloat()
            ActiveTripCheckpoint(
                startTimeMs = obj.getLong("startTimeMs"),
                lastUpdateMs = obj.getLong("lastUpdateMs"),
                distanceKm = dist,
                source = obj.optString("source", "bluetooth"),
                maxSpeedKmh = safeNonNegDouble(obj, "maxSpeedKmh"),
                speedLowKm = safeNonNegDouble(obj, "speedLowKm"),
                speedMidKm = safeNonNegDouble(obj, "speedMidKm"),
                speedHighKm = safeNonNegDouble(obj, "speedHighKm"),
                movingSeconds = obj.optLong("movingSeconds", 0L).coerceAtLeast(0L),
                lastLat = if (lat != null && lon != null) lat else null,
                lastLon = if (lat != null && lon != null) lon else null,
                lastAccM = if (lat != null && lon != null) acc else null,
                vehicleId = optNullableString(obj, "vehicleId")?.takeIf { it.isNotBlank() } ?: DEFAULT_VEHICLE_ID
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun safeNonNegDouble(obj: JSONObject, key: String): Double {
        val v = obj.optDouble(key, 0.0)
        return if (v.isFinite() && v >= 0.0) v else 0.0
    }

    private fun oilStateToObject(state: OilCheckState): JSONObject {
        val topArr = JSONArray()
        for (top in state.topUps) {
            val t = JSONObject()
            t.put("id", top.id)
            t.put("epochDay", top.epochDay)
            t.put("odometerKm", top.odometerKm)
            t.put("liters", top.liters)
            if (top.note.isNotEmpty()) t.put("note", top.note)
            topArr.put(t)
        }
        return JSONObject().apply {
            put("intervalKm", state.intervalKm)
            state.lastCheckKm?.let { put("lastCheckKm", it) }
            state.lastCheckEpochDay?.let { put("lastCheckEpochDay", it) }
            state.notifiedCycleKey?.let { put("notifiedCycleKey", it) }
            put("topUps", topArr)
        }
    }

    private fun objectToOilState(obj: JSONObject): OilCheckState {
        val topUps = ArrayList<OilTopUp>()
        if (obj.has("topUps") && !obj.isNull("topUps")) {
            val arr = obj.getJSONArray("topUps")
            for (i in 0 until arr.length()) {
                try {
                    val t = arr.getJSONObject(i)
                    val odo = t.getDouble("odometerKm")
                    val liters = t.getDouble("liters")
                    if (!odo.isFinite() || odo < 0.0 || !liters.isFinite() || liters < 0.0) continue
                    topUps.add(
                        OilTopUp(
                            id = t.getString("id"),
                            epochDay = t.getLong("epochDay"),
                            odometerKm = odo,
                            liters = liters,
                            note = t.optString("note", "")
                        )
                    )
                } catch (_: Exception) {
                    // Skip malformed entry instead of dropping all top-ups.
                }
            }
        }
        return OilCheckState(
            intervalKm = obj.optInt("intervalKm", 1500).coerceAtLeast(100),
            lastCheckKm = optNullableDouble(obj, "lastCheckKm"),
            lastCheckEpochDay = optNullableLong(obj, "lastCheckEpochDay"),
            notifiedCycleKey = optNullableString(obj, "notifiedCycleKey"),
            topUps = topUps
        )
    }

    private fun tireBatteryToObject(state: TireBatteryState): JSONObject {
        return JSONObject().apply {
            state.tireInstallKm?.let { put("tireInstallKm", it) }
            state.tireInstallEpochDay?.let { put("tireInstallEpochDay", it) }
            state.tireLastRotationKm?.let { put("tireLastRotationKm", it) }
            if (state.tireNote.isNotEmpty()) put("tireNote", state.tireNote)
            state.tireNotifiedCycleKey?.let { put("tireNotifiedCycleKey", it) }
            state.batteryInstallEpochDay?.let { put("batteryInstallEpochDay", it) }
            if (state.batteryNote.isNotEmpty()) put("batteryNote", state.batteryNote)
            state.batteryNotifiedCycleKey?.let { put("batteryNotifiedCycleKey", it) }
            put("tireReplacementIntervalKm", state.tireReplacementIntervalKm)
            put("tireReplacementWarnKm", state.tireReplacementWarnKm)
            put("tireReplacementMaxYears", state.tireReplacementMaxYears)
            put("tireReplacementNotifyEnabled", state.tireReplacementNotifyEnabled)
            state.tireReplaceNotifiedSoonKey?.let { put("tireReplaceNotifiedSoonKey", it) }
            state.tireReplaceNotifiedOverdueKey?.let { put("tireReplaceNotifiedOverdueKey", it) }
        }
    }

    private fun objectToTireBattery(obj: JSONObject): TireBatteryState {
        val interval = obj.optInt("tireReplacementIntervalKm", 50_000).coerceIn(5_000, 200_000)
        val warn = obj.optInt("tireReplacementWarnKm", 5_000).coerceIn(500, (interval - 1).coerceAtLeast(500))
        val maxYears = obj.optInt("tireReplacementMaxYears", 5).coerceIn(2, 10)
        return TireBatteryState(
            tireInstallKm = optNullableDouble(obj, "tireInstallKm"),
            tireInstallEpochDay = optNullableLong(obj, "tireInstallEpochDay"),
            tireLastRotationKm = optNullableDouble(obj, "tireLastRotationKm"),
            tireNote = obj.optString("tireNote", ""),
            tireNotifiedCycleKey = optNullableString(obj, "tireNotifiedCycleKey"),
            batteryInstallEpochDay = optNullableLong(obj, "batteryInstallEpochDay"),
            batteryNote = obj.optString("batteryNote", ""),
            batteryNotifiedCycleKey = optNullableString(obj, "batteryNotifiedCycleKey"),
            tireReplacementIntervalKm = interval,
            tireReplacementWarnKm = warn,
            tireReplacementMaxYears = maxYears,
            tireReplacementNotifyEnabled = obj.optBoolean("tireReplacementNotifyEnabled", true),
            tireReplaceNotifiedSoonKey = optNullableString(obj, "tireReplaceNotifiedSoonKey"),
            tireReplaceNotifiedOverdueKey = optNullableString(obj, "tireReplaceNotifiedOverdueKey")
        )
    }

    private fun lpgTankToObject(state: LpgTankState): JSONObject {
        return JSONObject().apply {
            put("enabled", state.enabled)
            put("rangeKm", state.rangeKm)
            put("warnBeforeKm", state.warnBeforeKm)
            state.lastFillKm?.let { put("lastFillKm", it) }
            state.lastFillEpochDay?.let { put("lastFillEpochDay", it) }
            state.notifiedSoonCycleKey?.let { put("notifiedSoonCycleKey", it) }
            state.notifiedEmptyCycleKey?.let { put("notifiedEmptyCycleKey", it) }
        }
    }

    private fun objectToLpgTank(obj: JSONObject): LpgTankState {
        val range = obj.optInt("rangeKm", 400).coerceAtLeast(50)
        val warn = obj.optInt("warnBeforeKm", 60).coerceIn(1, (range - 1).coerceAtLeast(1))
        return LpgTankState(
            enabled = obj.optBoolean("enabled", false),
            rangeKm = range,
            warnBeforeKm = warn,
            lastFillKm = optNullableDouble(obj, "lastFillKm"),
            lastFillEpochDay = optNullableLong(obj, "lastFillEpochDay"),
            notifiedSoonCycleKey = optNullableString(obj, "notifiedSoonCycleKey"),
            notifiedEmptyCycleKey = optNullableString(obj, "notifiedEmptyCycleKey")
        )
    }

    fun encodeVehicleProfile(profile: VehicleProfile): String = vehicleProfileToObject(profile).toString()

    fun decodeVehicleProfile(raw: String?): VehicleProfile {
        if (raw.isNullOrBlank()) return VehicleProfile()
        return try {
            objectToVehicleProfile(JSONObject(raw))
        } catch (_: Exception) {
            VehicleProfile()
        }
    }

    fun encodeAppearance(appearance: AppAppearance): String = appearanceToObject(appearance).toString()

    fun decodeAppearance(raw: String?): AppAppearance {
        if (raw.isNullOrBlank()) return AppAppearance()
        return try {
            objectToAppearance(JSONObject(raw))
        } catch (_: Exception) {
            AppAppearance()
        }
    }

    private fun vehicleProfileToObject(profile: VehicleProfile): JSONObject {
        return JSONObject().apply {
            put("displayName", profile.displayName)
            put("make", profile.make)
            put("model", profile.model)
            put("modelSpec", profile.modelSpec)
            put("year", profile.year)
            put("engine", profile.engine)
            put("fuelType", profile.fuelType.key)
            put("timingType", profile.timingType.key)
            put("fuel", profile.fuel)
            put("oilSpec", profile.oilSpec)
            put("licensePlate", profile.licensePlate)
            put("vin", profile.vin)
            put("notes", profile.notes)
        }
    }

    private fun objectToVehicleProfile(obj: JSONObject): VehicleProfile {
        val d = VehicleProfile()
        fun strOrDefault(key: String, fallback: String): String =
            if (obj.has(key) && !obj.isNull(key)) obj.getString(key) else fallback

        val fuelText = strOrDefault("fuel", d.fuel)
        val explicitFuelType = optNullableString(obj, "fuelType")
        val resolvedFuelType = if (!explicitFuelType.isNullOrBlank()) {
            FuelType.fromKey(explicitFuelType)
        } else {
            FuelType.inferFromLegacyFuelText(fuelText)
        }
        val explicitTimingType = optNullableString(obj, "timingType")
        val resolvedTimingType = if (!explicitTimingType.isNullOrBlank()) {
            TimingType.fromKey(explicitTimingType)
        } else if (resolvedFuelType == FuelType.ELECTRIC) {
            TimingType.NONE
        } else {
            TimingType.CHAIN
        }

        return VehicleProfile(
            displayName = strOrDefault("displayName", d.displayName).trim().ifBlank { d.displayName },
            make = strOrDefault("make", d.make),
            model = strOrDefault("model", d.model),
            modelSpec = strOrDefault("modelSpec", d.modelSpec),
            year = strOrDefault("year", d.year),
            engine = strOrDefault("engine", d.engine),
            fuelType = resolvedFuelType,
            timingType = resolvedTimingType,
            fuel = fuelText,
            oilSpec = strOrDefault("oilSpec", d.oilSpec),
            licensePlate = strOrDefault("licensePlate", d.licensePlate),
            vin = strOrDefault("vin", d.vin),
            notes = strOrDefault("notes", d.notes)
        )
    }

    private fun appearanceToObject(appearance: AppAppearance): JSONObject {
        return JSONObject().apply {
            put("themeMode", appearance.themeMode.key)
            put("accentPreset", appearance.accentPreset.key)
            appearance.customAccentHex?.let { put("customAccentHex", it) }
            put("surfaceStyle", appearance.surfaceStyle.key)
            put("odometerStyle", appearance.odometerStyle.key)
        }
    }

    private fun objectToAppearance(obj: JSONObject): AppAppearance {
        return AppAppearance(
            themeMode = ThemeModePref.fromKey(optNullableString(obj, "themeMode")),
            accentPreset = AccentPreset.fromKey(optNullableString(obj, "accentPreset")),
            customAccentHex = optNullableString(obj, "customAccentHex")?.takeIf { it.isNotBlank() },
            surfaceStyle = SurfaceStylePref.fromKey(optNullableString(obj, "surfaceStyle")),
            odometerStyle = OdometerStyle.fromKey(optNullableString(obj, "odometerStyle"))
        )
    }

    private fun customChecksToArray(checks: List<CustomCheckItem>): JSONArray {
        val arr = JSONArray()
        for (check in checks) {
            val obj = JSONObject()
            obj.put("id", check.id)
            obj.put("name", check.name)
            check.intervalKm?.let { obj.put("intervalKm", it) }
            check.intervalDays?.let { obj.put("intervalDays", it) }
            check.lastCheckKm?.let { obj.put("lastCheckKm", it) }
            check.lastCheckEpochDay?.let { obj.put("lastCheckEpochDay", it) }
            if (check.note.isNotEmpty()) obj.put("note", check.note)
            check.notifiedSoonCycleKey?.let { obj.put("notifiedSoonCycleKey", it) }
            check.notifiedOverdueCycleKey?.let { obj.put("notifiedOverdueCycleKey", it) }
            arr.put(obj)
        }
        return arr
    }

    private fun arrayToCustomChecks(arr: JSONArray): List<CustomCheckItem> {
        val result = ArrayList<CustomCheckItem>(arr.length())
        for (i in 0 until arr.length()) {
            try {
                val obj = arr.getJSONObject(i)
                val name = obj.getString("name").trim()
                if (name.isEmpty()) continue
                val intervalKm = optNullableInt(obj, "intervalKm")?.takeIf { it > 0 }
                val intervalDays = optNullableInt(obj, "intervalDays")?.takeIf { it > 0 }
                val lastKm = optNullableDouble(obj, "lastCheckKm")?.takeIf { it.isFinite() && it >= 0.0 }
                result.add(
                    CustomCheckItem(
                        id = obj.getString("id"),
                        name = name,
                        intervalKm = intervalKm,
                        intervalDays = intervalDays,
                        lastCheckKm = lastKm,
                        lastCheckEpochDay = optNullableLong(obj, "lastCheckEpochDay"),
                        note = obj.optString("note", ""),
                        notifiedSoonCycleKey = optNullableString(obj, "notifiedSoonCycleKey"),
                        notifiedOverdueCycleKey = optNullableString(obj, "notifiedOverdueCycleKey")
                    )
                )
            } catch (_: Exception) {
                // Skip malformed entry instead of dropping the whole list.
            }
        }
        return result
    }

    private fun optNullableInt(obj: JSONObject, key: String): Int? =
        if (obj.has(key) && !obj.isNull(key)) obj.getInt(key) else null

    private fun optNullableLong(obj: JSONObject, key: String): Long? =
        if (obj.has(key) && !obj.isNull(key)) obj.getLong(key) else null

    private fun optNullableDouble(obj: JSONObject, key: String): Double? =
        if (obj.has(key) && !obj.isNull(key)) obj.getDouble(key) else null

    private fun optNullableString(obj: JSONObject, key: String): String? =
        if (obj.has(key) && !obj.isNull(key)) obj.getString(key) else null

    private fun parkingToObject(spot: ParkingSpot): JSONObject {
        return JSONObject().apply {
            put("latitude", spot.latitude)
            put("longitude", spot.longitude)
            put("timestampMs", spot.timestampMs)
            spot.accuracyM?.let { put("accuracyM", it.toDouble()) }
        }
    }

    const val MAX_BACKUP_BYTES = 10_000_000
}
