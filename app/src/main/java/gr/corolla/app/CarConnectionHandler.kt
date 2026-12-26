package gr.corolla.app

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Locale

object CarConnectionHandler {

    fun buildAutoStartBlockReason(
        hasFineLocation: Boolean,
        hasBackgroundLocation: Boolean,
        isIgnoringBatteryOpt: Boolean,
        sdkInt: Int
    ): String = when {
        !hasFineLocation ->
            "Λείπει η άδεια ακριβούς τοποθεσίας (GPS)."
        sdkInt >= 34 && !hasBackgroundLocation ->
            "Στο Android 14+ απαιτείται Τοποθεσία «Να επιτρέπεται πάντα» για αυτόματη έναρξη χωρίς πάτημα."
        !isIgnoringBatteryOpt ->
            "Το σύστημα περιόρισε το παρασκήνιο. Πατήστε «Μπαταρία: Χωρίς περιορισμό»."
        else ->
            "Το Android μπλόκαρε την αυτόματη εκκίνηση GPS. Ελέγξτε «Τοποθεσία Πάντα» και «Μπαταρία: Χωρίς περιορισμό»."
    }

    fun diagnoseAutoStartBlockReason(context: Context): String {
        return buildAutoStartBlockReason(
            hasFineLocation = PermissionHelper.hasFineLocation(context),
            hasBackgroundLocation = PermissionHelper.hasBackgroundLocation(context),
            isIgnoringBatteryOpt = PermissionHelper.isIgnoringBatteryOptimizations(context),
            sdkInt = Build.VERSION.SDK_INT
        )
    }

    fun onCarConnected(context: Context, deviceAddress: String?) {
        val prefs = PrefsRepository(context)
        prefs.ensureDefaultsSeeded()
        val matchedId = prefs.findVehicleIdByBluetoothAddress(deviceAddress) ?: return

        val prevActive = prefs.getActiveVehicleId()
        val switched = prevActive != matchedId
        if (switched) {
            prefs.setActiveVehicleId(matchedId)
        }

        if (TrackingState.current.gpsActive && TrackingState.current.recordingVehicleId == matchedId) {
            prefs.setLastAutoStartIssue(null)
            val appCtx = context.applicationContext
            AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(appCtx) }
            if (switched) TrackingState.notifyDataChanged()
            return
        }

        // Claim the background FGS start window immediately before secondary work.
        if (PermissionHelper.hasFineLocation(context)) {
            val started = TrackingService.startSafely(context, TrackingService.ACTION_BT_DRIVE_START, vehicleId = matchedId)
            if (started) {
                prefs.setLastAutoStartIssue(null)
            } else {
                prefs.setLastAutoStartIssue(diagnoseAutoStartBlockReason(context))
            }
        } else {
            prefs.setLastAutoStartIssue(diagnoseAutoStartBlockReason(context))
        }

        if (switched) TrackingState.notifyDataChanged()
        val appCtx = context.applicationContext
        AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(appCtx) }
    }

    fun startIfCarAlreadyConnected(context: Context) {
        val prefs = PrefsRepository(context)
        prefs.ensureDefaultsSeeded()
        val targets = prefs.getAllVehicleIds().mapNotNull { vId ->
            val vPrefs = prefs.forVehicle(vId)
            val addr = vPrefs.getCarBtAddress()?.uppercase(Locale.ROOT)
            if (vPrefs.isTrackingEnabled() && !addr.isNullOrBlank()) vId to addr else null
        }
        if (targets.isEmpty()) return
        if (TrackingState.current.gpsActive) return
        if (!PermissionHelper.hasFineLocation(context) || !PermissionHelper.hasBluetoothConnect(context)) return

        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager ?: return
        val adapter = btManager.adapter ?: return
        val enabled = try {
            adapter.isEnabled
        } catch (_: Throwable) {
            false
        }
        if (!enabled) return

        val bonded: Collection<BluetoothDevice> = try {
            adapter.bondedDevices ?: emptySet()
        } catch (_: SecurityException) {
            return
        }

        val syncConnected = BluetoothHelper.getConnectedAddressesSync(btManager, bonded)
        targets.firstOrNull { (_, addr) -> addr in syncConnected }?.let { (_, addr) ->
            onCarConnected(context, addr)
            return
        }

        val appCtx = context.applicationContext
        BluetoothHelper.queryActiveAudioProfilesAsync(appCtx, adapter) { extraConnected ->
            targets.firstOrNull { (_, addr) -> addr in extraConnected }?.let { (_, addr) ->
                onCarConnected(appCtx, addr)
            }
        }
    }

    fun onCarDisconnected(context: Context, deviceAddress: String?) {
        if (deviceAddress.isNullOrBlank()) return
        val prefs = PrefsRepository(context)
        val recId = TrackingState.current.recordingVehicleId ?: prefs.getActiveVehicleId()
        val targetAddress = prefs.forVehicle(recId).getCarBtAddress() ?: return
        if (!deviceAddress.equals(targetAddress, ignoreCase = true)) {
            return
        }

        if (TrackingState.current.serviceRunning) {
            try {
                context.startService(
                    Intent(context, TrackingService::class.java).setAction(
                        TrackingService.ACTION_BT_DISCONNECTED
                    )
                )
            } catch (_: Throwable) {
                if (!TrackingState.current.manualDriving) {
                    TrackingService.stop(context)
                }
            }
        }
    }
}
