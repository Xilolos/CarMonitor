package gr.corolla.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class MaintenanceAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        MaintenanceChecker.checkAndNotify(context)
    }
}
