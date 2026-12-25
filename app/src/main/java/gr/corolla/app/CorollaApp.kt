package gr.corolla.app

import android.app.Application

class CorollaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NotificationHelper.ensureChannels(this)
        val appCtx = applicationContext
        PrefsRepository(appCtx).ensureDefaultsSeeded()
        MaintenanceAlarmScheduler.syncSchedule(appCtx)
        AppExecutors.io.execute {
            if (!TrackingState.current.serviceRunning) {
                if (PrefsRepository(appCtx).recoverInterruptedTripIfAny()) {
                    TrackingState.notifyDataChanged()
                }
            }
        }
    }
}
