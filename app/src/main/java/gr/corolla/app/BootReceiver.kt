package gr.corolla.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }

        val prefs = PrefsRepository(context)
        prefs.ensureDefaultsSeeded()
        MaintenanceAlarmScheduler.syncSchedule(context)
        MaintenanceChecker.checkAndNotify(context)
        if (!prefs.isTrackingEnabled()) {
            return
        }

        CompanionHelper.syncObservation(context)
        CarConnectionHandler.startIfCarAlreadyConnected(context)
    }
}
