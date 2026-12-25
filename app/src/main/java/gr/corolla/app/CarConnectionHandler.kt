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
        if (!prefs.isTrackingEnabled()) return

        val targetAddress = prefs.getCarBtAddress() ?: return
        if (deviceAddress.isNullOrBlank() || !deviceAddress.equals(targetAddress, ignoreCase = true)) {
            return
        }

        if (TrackingState.current.gpsActive) {
            NotificationHelper.cancelDrivePrompt(context)
            prefs.setLastAutoStartIssue(null)
            MaintenanceChecker.checkAndNotify(context)
            return
        }

        // Claim the background FGS start window immediately before secondary work.
        NotificationHelper.cancelDrivePrompt(context)
        if (PermissionHelper.hasFineLocation(context)) {
            val started = TrackingService.startSafely(context, TrackingService.ACTION_BT_DRIVE_START)
            if (started) {
                prefs.setLastAutoStartIssue(null)
            } else {
                prefs.setLastAutoStartIssue(diagnoseAutoStartBlockReason(context))
            }
        } else {
            prefs.setLastAutoStartIssue(diagnoseAutoStartBlockReason(context))
        }

        MaintenanceChecker.checkAndNotify(context)
    }

    fun startIfCarAlreadyConnected(context: Context) {
        val prefs = PrefsRepository(context)
        prefs.ensureDefaultsSeeded()
        if (!prefs.isTrackingEnabled()) return
        val targetAddress = prefs.getCarBtAddress()?.uppercase(Locale.ROOT) ?: return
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
        if (targetAddress in syncConnected) {
            onCarConnected(context, targetAddress)
            return
        }

        val appCtx = context.applicationContext
        BluetoothHelper.queryActiveAudioProfilesAsync(appCtx, adapter) { extraConnected ->
            if (targetAddress in extraConnected) {
                onCarConnected(appCtx, targetAddress)
            }
        }
    }

    fun onCarDisconnected(context: Context, deviceAddress: String?) {
        val prefs = PrefsRepository(context)
        val targetAddress = prefs.getCarBtAddress() ?: return
        if (deviceAddress.isNullOrBlank() || !deviceAddress.equals(targetAddress, ignoreCase = true)) {
            return
        }

        NotificationHelper.cancelDrivePrompt(context)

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
