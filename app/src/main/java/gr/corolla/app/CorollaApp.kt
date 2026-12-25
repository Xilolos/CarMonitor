package gr.corolla.app

import android.app.Application

class CorollaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NotificationHelper.ensureChannels(this)
        PrefsRepository(this).ensureDefaultsSeeded()
        MaintenanceAlarmScheduler.syncSchedule(this)
    }
}
