package gr.corolla.app

import android.app.NotificationManager
import android.app.Service
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import java.util.UUID
import kotlin.math.roundToLong

class TrackingService : Service() {

    private lateinit var prefs: PrefsRepository
    private var locationManager: LocationManager? = null

    private val distanceFilter = DistanceFilter(
        maxAccuracyM = 40f,
        minMovementM = 20f,
        maxSpeedMps = 70.0,
        distanceMetersFn = { a, b ->
            val out = FloatArray(1)
            Location.distanceBetween(a.latitude, a.longitude, b.latitude, b.longitude, out)
            out[0]
        }
    )

    private var isForegroundPromoted = false
    private var btReceiverRegistered = false
    private var recordingVehicleId: String = DEFAULT_VEHICLE_ID
    private var btConnected = false
    private var manualDriving = false
    private var gpsActive = false
    private var currentTripKm = 0.0
    private var tripMaxSpeedKmh = 0.0
    private var tripSpeedLowKm = 0.0
    private var tripSpeedMidKm = 0.0
    private var tripSpeedHighKm = 0.0
    private var tripMovingSeconds = 0L
    private var lastAccuracyM: Float? = null
    private var customStatusOverride: String? = null
    private var driveStartTimeMs = 0L
    private var driveSource = "bluetooth"
    private var lastGoodLat: Double? = null
    private var lastGoodLon: Double? = null
    private var lastGoodAccM: Float? = null
    private var lastMaintenanceCheckMs = 0L
    private var lastMaintenanceCheckTripKm = 0.0
    private var lastCheckpointMs = 0L
    private var lastCheckpointTripKm = 0.0

    private fun activeRecPrefs(): PrefsRepository = prefs.forVehicle(recordingVehicleId)

    private val btReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent?) {
            val action = intent?.action ?: return
            when (action) {
                BluetoothDevice.ACTION_ACL_CONNECTED -> {
                    val device = extractBluetoothDevice(intent) ?: return
                    val addr = safeDeviceAddress(device) ?: return
                    val targetAddress = activeRecPrefs().getCarBtAddress() ?: return
                    if (!addr.equals(targetAddress, ignoreCase = true)) return

                    btConnected = true
                    updateStateAndNotification()
                }

                BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED,
                BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED -> {
                    val state = intent.getIntExtra(BluetoothProfile.EXTRA_STATE, BluetoothProfile.STATE_DISCONNECTED)
                    if (state != BluetoothProfile.STATE_CONNECTED) return
                    val device = extractBluetoothDevice(intent) ?: return
                    val addr = safeDeviceAddress(device) ?: return
                    val targetAddress = activeRecPrefs().getCarBtAddress() ?: return
                    if (!addr.equals(targetAddress, ignoreCase = true)) return

                    btConnected = true
                    updateStateAndNotification()
                }

                BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    val device = extractBluetoothDevice(intent) ?: return
                    val addr = safeDeviceAddress(device) ?: return
                    val targetAddress = activeRecPrefs().getCarBtAddress() ?: return
                    if (!addr.equals(targetAddress, ignoreCase = true)) return

                    handleBluetoothDisconnected()
                }

                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                    if (state == BluetoothAdapter.STATE_OFF || state == BluetoothAdapter.STATE_TURNING_OFF) {
                        handleBluetoothDisconnected()
                    }
                }
            }
        }
    }

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            if (!gpsActive) return
            if (location.hasAccuracy()) {
                lastAccuracyM = location.accuracy
                if (location.accuracy <= 40f) {
                    lastGoodLat = location.latitude
                    lastGoodLon = location.longitude
                    lastGoodAccM = location.accuracy
                }
            }
            customStatusOverride = null

            val fix = GpsFix(
                latitude = location.latitude,
                longitude = location.longitude,
                accuracyM = if (location.hasAccuracy()) location.accuracy else Float.MAX_VALUE,
                hasAccuracy = location.hasAccuracy(),
                speedMps = if (location.hasSpeed()) location.speed else 0f,
                hasSpeed = location.hasSpeed(),
                timestampMs = location.time,
                elapsedNanos = location.elapsedRealtimeNanos
            )

            val prevFix = distanceFilter.lastAccepted
            val deltaKm = distanceFilter.onFix(fix)
            if (fix.hasAccuracy && fix.accuracyM <= 40f && fix.hasSpeed && fix.speedMps > 0f) {
                val gpsKmh = fix.speedMps * 3.6
                if (gpsKmh in 0.0..220.0 && gpsKmh > tripMaxSpeedKmh) {
                    tripMaxSpeedKmh = gpsKmh
                }
            }
            if (deltaKm > 0.0) {
                val dtSec = if (prevFix != null) {
                    if (fix.elapsedNanos > 0L && prevFix.elapsedNanos > 0L) {
                        (fix.elapsedNanos - prevFix.elapsedNanos) / 1_000_000_000.0
                    } else {
                        (fix.timestampMs - prevFix.timestampMs) / 1000.0
                    }
                } else {
                    0.0
                }
                val segKmh = if (fix.hasSpeed && fix.speedMps > 0.5f && fix.speedMps * 3.6 < 220.0) {
                    fix.speedMps * 3.6
                } else if (dtSec > 0.0) {
                    (deltaKm / (dtSec / 3600.0)).coerceIn(0.0, 220.0)
                } else {
                    0.0
                }
                if (dtSec >= 2.0 && segKmh > tripMaxSpeedKmh && segKmh < 220.0) {
                    tripMaxSpeedKmh = segKmh
                }
                when (MaintenanceEvaluator.classifySpeedZone(segKmh)) {
                    TripSpeedZone.LOW -> tripSpeedLowKm += deltaKm
                    TripSpeedZone.MID -> tripSpeedMidKm += deltaKm
                    TripSpeedZone.HIGH -> tripSpeedHighKm += deltaKm
                }
                if (dtSec in 0.5..120.0) {
                    tripMovingSeconds += dtSec.roundToLong()
                } else if (dtSec > 120.0 && segKmh >= 5.0) {
                    val estimatedMoveSec = ((deltaKm / segKmh) * 3600.0).roundToLong()
                    tripMovingSeconds += estimatedMoveSec.coerceIn(1L, dtSec.roundToLong())
                }

                val updatedOdo = activeRecPrefs().addOdometerDelta(deltaKm)
                currentTripKm += deltaKm
                if (prefs.getActiveVehicleId() == recordingVehicleId) {
                    TrackingState.notifyOdometerChanged(updatedOdo)
                }

                val nowMs = System.currentTimeMillis()
                if (nowMs - lastMaintenanceCheckMs >= MAINTENANCE_CHECK_INTERVAL_MS ||
                    currentTripKm - lastMaintenanceCheckTripKm >= MAINTENANCE_CHECK_DELTA_KM
                ) {
                    lastMaintenanceCheckMs = nowMs
                    lastMaintenanceCheckTripKm = currentTripKm
                    val appCtx = applicationContext
                    AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(appCtx) }
                }

                if (nowMs - lastCheckpointMs >= CHECKPOINT_INTERVAL_MS ||
                    currentTripKm - lastCheckpointTripKm >= CHECKPOINT_DELTA_KM
                ) {
                    lastCheckpointMs = nowMs
                    lastCheckpointTripKm = currentTripKm
                    saveCheckpointAsync(nowMs)
                }
            }
            updateStateAndNotification()
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {
            // Kept for API 29 compatibility to avoid AbstractMethodError on older frameworks.
        }

        override fun onProviderEnabled(provider: String) {
            if (provider == LocationManager.GPS_PROVIDER) {
                customStatusOverride = null
                updateStateAndNotification()
            }
        }

        override fun onProviderDisabled(provider: String) {
            if (provider == LocationManager.GPS_PROVIDER && gpsActive) {
                customStatusOverride = "Ενεργοποιήστε το GPS του κινητού"
                updateStateAndNotification()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = PrefsRepository(this)
        prefs.ensureDefaultsSeeded()
        locationManager = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        NotificationHelper.ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_STOP_DRIVE

        if (action == ACTION_STOP_DRIVE) {
            stopAndShutdown()
            return START_NOT_STICKY
        }

        if (action == ACTION_BT_DISCONNECTED) {
            if (!isForegroundPromoted) {
                stopSelf()
                return START_NOT_STICKY
            }
            handleBluetoothDisconnected()
            return START_NOT_STICKY
        }

        if (!PermissionHelper.hasAnyLocation(this)) {
            TrackingState.updateSnapshot(
                TrackingSnapshot(
                    serviceRunning = false,
                    statusMessage = "Λείπει η άδεια τοποθεσίας"
                )
            )
            stopSelf()
            return START_NOT_STICKY
        }

        val requestedVehicleId = intent?.getStringExtra(EXTRA_VEHICLE_ID)?.takeIf { it.isNotBlank() }
        if (!gpsActive && requestedVehicleId != null) {
            recordingVehicleId = requestedVehicleId
        } else if (!gpsActive) {
            recordingVehicleId = prefs.getActiveVehicleId()
        }

        if (!promoteToForeground()) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (!PermissionHelper.hasFineLocation(this)) {
            TrackingState.updateSnapshot(
                TrackingSnapshot(
                    serviceRunning = false,
                    statusMessage = "Απαιτείται ακριβής τοποθεσία (GPS), όχι κατά προσέγγιση"
                )
            )
            stopSelf()
            return START_NOT_STICKY
        }

        registerBtReceiverIfNeeded()

        when (action) {
            ACTION_BT_DRIVE_START -> {
                btConnected = true
                customStatusOverride = null
                prefs.setLastAutoStartIssue(null)
                startGpsIfNeeded(resetTripIfInactive = true)
                val appCtx = applicationContext
                AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(appCtx) }
                updateStateAndNotification()
            }

            ACTION_MANUAL_START -> {
                manualDriving = true
                customStatusOverride = null
                startGpsIfNeeded(resetTripIfInactive = true)
                val appCtx = applicationContext
                AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(appCtx) }
                updateStateAndNotification()
            }
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopGps()
        unregisterBtReceiverSafely()
        TrackingState.updateSnapshot(
            TrackingSnapshot(
                serviceRunning = false,
                btConnected = false,
                manualDriving = false,
                gpsActive = false,
                currentTripKm = 0.0,
                lastAccuracyM = null,
                statusMessage = idleMessage()
            )
        )
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun handleBluetoothDisconnected() {
        btConnected = false
        if (!manualDriving) {
            stopAndShutdown()
        } else {
            updateStateAndNotification()
        }
    }

    private fun stopAndShutdown() {
        manualDriving = false
        btConnected = false
        stopGps()
        stopSelf()
    }

    private fun promoteToForeground(): Boolean {
        val snapshot = buildSnapshot()
        val notification = NotificationHelper.buildServiceNotification(
            this,
            snapshot,
            activeRecPrefs().getOdometerKm()
        )
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NotificationHelper.NOTIF_ID_SERVICE,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                )
            } else {
                startForeground(NotificationHelper.NOTIF_ID_SERVICE, notification)
            }
            isForegroundPromoted = true
            true
        } catch (_: Throwable) {
            val reason = CarConnectionHandler.diagnoseAutoStartBlockReason(this)
            prefs.setLastAutoStartIssue(reason)
            TrackingState.updateSnapshot(
                TrackingSnapshot(
                    serviceRunning = false,
                    statusMessage = reason
                )
            )
            false
        }
    }

    private fun registerBtReceiverIfNeeded() {
        if (btReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(btReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(btReceiver, filter)
            }
            btReceiverRegistered = true
        } catch (_: Exception) {
            btReceiverRegistered = false
        }
    }

    private fun unregisterBtReceiverSafely() {
        if (!btReceiverRegistered) return
        try {
            unregisterReceiver(btReceiver)
        } catch (_: IllegalArgumentException) {
        } finally {
            btReceiverRegistered = false
        }
    }

    private fun startGpsIfNeeded(resetTripIfInactive: Boolean) {
        if (gpsActive) return
        val lm = locationManager
        if (lm == null) {
            customStatusOverride = "Το GPS δεν είναι διαθέσιμο στη συσκευή"
            return
        }
        if (!PermissionHelper.hasFineLocation(this)) {
            customStatusOverride = "Λείπει η άδεια ακριβούς τοποθεσίας"
            return
        }
        if (resetTripIfInactive) {
            currentTripKm = 0.0
            tripMaxSpeedKmh = 0.0
            tripSpeedLowKm = 0.0
            tripSpeedMidKm = 0.0
            tripSpeedHighKm = 0.0
            tripMovingSeconds = 0L
            lastAccuracyM = null
            driveStartTimeMs = System.currentTimeMillis()
            driveSource = if (btConnected) "bluetooth" else "manual"
            lastGoodLat = null
            lastGoodLon = null
            lastGoodAccM = null
            lastMaintenanceCheckMs = 0L
            lastMaintenanceCheckTripKm = 0.0
            lastCheckpointMs = System.currentTimeMillis()
            lastCheckpointTripKm = 0.0
        }
        distanceFilter.reset()

        try {
            lm.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                GPS_MIN_TIME_MS,
                0f,
                locationListener,
                Looper.getMainLooper()
            )
            gpsActive = true
            val gpsOn = try {
                lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
            } catch (_: Exception) {
                true
            }
            customStatusOverride = if (!gpsOn) "Ενεργοποιήστε το GPS του κινητού" else null
        } catch (_: SecurityException) {
            gpsActive = false
            customStatusOverride = "Απορρίφθηκε η πρόσβαση στο GPS"
        } catch (_: IllegalArgumentException) {
            gpsActive = false
            customStatusOverride = "Ο δέκτης GPS δεν βρέθηκε"
        }
    }

    private fun stopGps() {
        val wasActive = gpsActive
        if (gpsActive) {
            try {
                locationManager?.removeUpdates(locationListener)
            } catch (_: Exception) {
            }
        }
        if (wasActive) {
            var dataChanged = false
            val lat = lastGoodLat
            val lon = lastGoodLon
            val recPrefs = activeRecPrefs()
            if (lat != null && lon != null) {
                recPrefs.setParkingSpot(
                    ParkingSpot(
                        latitude = lat,
                        longitude = lon,
                        timestampMs = System.currentTimeMillis(),
                        accuracyM = lastGoodAccM
                    )
                )
                dataChanged = true
            }
            if (currentTripKm >= 0.1 && driveStartTimeMs > 0L) {
                recPrefs.addTrip(
                    TripRecord(
                        id = UUID.randomUUID().toString(),
                        startTimeMs = driveStartTimeMs,
                        endTimeMs = System.currentTimeMillis(),
                        distanceKm = currentTripKm,
                        source = driveSource,
                        maxSpeedKmh = tripMaxSpeedKmh,
                        speedLowKm = tripSpeedLowKm,
                        speedMidKm = tripSpeedMidKm,
                        speedHighKm = tripSpeedHighKm,
                        movingSeconds = tripMovingSeconds
                    )
                )
                dataChanged = true
            }
            if (dataChanged) {
                TrackingState.notifyDataChanged()
            }
            val appCtx = applicationContext
            AppExecutors.io.execute {
                PrefsRepository(appCtx).saveActiveTripCheckpoint(null)
            }
        }
        gpsActive = false
        distanceFilter.reset()
        tripMaxSpeedKmh = 0.0
        tripSpeedLowKm = 0.0
        tripSpeedMidKm = 0.0
        tripSpeedHighKm = 0.0
        tripMovingSeconds = 0L
        lastAccuracyM = null
        driveStartTimeMs = 0L
        lastGoodLat = null
        lastGoodLon = null
        lastGoodAccM = null
        lastMaintenanceCheckMs = 0L
        lastMaintenanceCheckTripKm = 0.0
        lastCheckpointMs = 0L
        lastCheckpointTripKm = 0.0
    }

    private fun saveCheckpointAsync(nowMs: Long) {
        if (driveStartTimeMs <= 0L) return
        val checkpoint = ActiveTripCheckpoint(
            startTimeMs = driveStartTimeMs,
            lastUpdateMs = nowMs,
            distanceKm = currentTripKm,
            source = driveSource,
            maxSpeedKmh = tripMaxSpeedKmh,
            speedLowKm = tripSpeedLowKm,
            speedMidKm = tripSpeedMidKm,
            speedHighKm = tripSpeedHighKm,
            movingSeconds = tripMovingSeconds,
            lastLat = lastGoodLat,
            lastLon = lastGoodLon,
            lastAccM = lastGoodAccM,
            vehicleId = recordingVehicleId
        )
        val appCtx = applicationContext
        AppExecutors.io.execute {
            PrefsRepository(appCtx).saveActiveTripCheckpoint(checkpoint)
        }
    }

    private fun idleMessage(): String {
        val recPrefs = activeRecPrefs()
        val btName = recPrefs.getCarBtName()
        val carName = recPrefs.getVehicleProfile().resolvedDisplayName()
        return when {
            !recPrefs.isTrackingEnabled() -> "Ανενεργό (0% μπαταρία)"
            recPrefs.getCarBtAddress() == null -> "Σε αναμονή — επιλέξτε συσκευή Bluetooth"
            else -> "Κοιμάται (0% μπαταρία) • Ξυπνάει με ${btName ?: carName}"
        }
    }

    private fun buildSnapshot(): TrackingSnapshot {
        val recPrefs = activeRecPrefs()
        val btName = recPrefs.getCarBtName()
        val carName = recPrefs.getVehicleProfile().resolvedDisplayName()
        val msg = customStatusOverride ?: when {
            gpsActive && btConnected -> "[$carName] Συνδεδεμένο με ${btName ?: carName} • Καταγραφή GPS"
            gpsActive && manualDriving -> "[$carName] Χειροκίνητη καταγραφή GPS ενεργή"
            else -> idleMessage()
        }
        return TrackingSnapshot(
            serviceRunning = true,
            btConnected = btConnected,
            manualDriving = manualDriving,
            gpsActive = gpsActive,
            currentTripKm = currentTripKm,
            lastAccuracyM = lastAccuracyM,
            statusMessage = msg,
            recordingVehicleId = recordingVehicleId,
            recordingVehicleName = carName
        )
    }

    private fun updateStateAndNotification() {
        val snapshot = buildSnapshot()
        TrackingState.updateSnapshot(snapshot)
        if (isForegroundPromoted) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            try {
                nm?.notify(
                    NotificationHelper.NOTIF_ID_SERVICE,
                    NotificationHelper.buildServiceNotification(this, snapshot, activeRecPrefs().getOdometerKm())
                )
            } catch (_: SecurityException) {
            }
        }
    }

    private fun extractBluetoothDevice(intent: Intent): BluetoothDevice? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
    }

    private fun safeDeviceAddress(device: BluetoothDevice): String? {
        return try {
            device.address
        } catch (_: SecurityException) {
            null
        }
    }

    companion object {
        const val ACTION_BT_DRIVE_START = "gr.corolla.app.ACTION_BT_DRIVE_START"
        const val ACTION_MANUAL_START = "gr.corolla.app.ACTION_MANUAL_START"
        const val ACTION_BT_DISCONNECTED = "gr.corolla.app.ACTION_BT_DISCONNECTED"
        const val ACTION_STOP_DRIVE = "gr.corolla.app.ACTION_STOP_DRIVE"
        const val EXTRA_VEHICLE_ID = "gr.corolla.app.EXTRA_VEHICLE_ID"

        private const val GPS_MIN_TIME_MS = 3000L
        private const val MAINTENANCE_CHECK_INTERVAL_MS = 60_000L
        private const val MAINTENANCE_CHECK_DELTA_KM = 1.0
        private const val CHECKPOINT_INTERVAL_MS = 30_000L
        private const val CHECKPOINT_DELTA_KM = 0.5

        fun startSafely(context: Context, action: String, vehicleId: String? = null): Boolean {
            if (!PermissionHelper.hasFineLocation(context)) {
                return false
            }
            val intent = Intent(context, TrackingService::class.java).apply {
                this.action = action
                if (!vehicleId.isNullOrBlank()) {
                    putExtra(EXTRA_VEHICLE_ID, vehicleId)
                }
            }
            return try {
                context.startForegroundService(intent)
                true
            } catch (_: Throwable) {
                false
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, TrackingService::class.java))
            } catch (_: Exception) {
            }
        }
    }
}
