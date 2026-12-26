package gr.corolla.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

object NotificationHelper {

    const val CHANNEL_SERVICE = "corolla_tracking"
    const val CHANNEL_MAINTENANCE = "corolla_maintenance"
    const val NOTIF_ID_SERVICE = 1001

    private const val MAINTENANCE_ID_BASE = 100_000
    private const val CAR_ALERT_ID_BASE = 200_000
    private const val ID_BUCKET_SIZE = 100_000

    fun maintenanceNotifId(itemId: String, vehicleId: String? = null): Int {
        val scopedKey = if (vehicleId != null && vehicleId != DEFAULT_VEHICLE_ID) "${vehicleId}_$itemId" else itemId
        return MAINTENANCE_ID_BASE + ((scopedKey.hashCode() and 0x7FFFFFFF) % ID_BUCKET_SIZE)
    }

    fun carAlertNotifId(key: String, vehicleId: String? = null): Int {
        val scopedKey = if (vehicleId != null && vehicleId != DEFAULT_VEHICLE_ID) "${vehicleId}_$key" else key
        return CAR_ALERT_ID_BASE + ((scopedKey.hashCode() and 0x7FFFFFFF) % ID_BUCKET_SIZE)
    }

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val serviceChannel = NotificationChannel(
            CHANNEL_SERVICE,
            "Καταγραφή διαδρομής GPS",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Εμφανίζεται μόνο όσο οδηγείτε και καταγράφονται χιλιόμετρα GPS."
            setShowBadge(false)
        }

        val maintenanceChannel = NotificationChannel(
            CHANNEL_MAINTENANCE,
            "Ειδοποιήσεις συντήρησης & εγγράφων",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Ειδοποιεί για σέρβις, έλεγχο λαδιού, ελαστικά, ΚΤΕΟ και έγγραφα του οχήματός σας."
            enableVibration(true)
        }

        try {
            nm.createNotificationChannel(serviceChannel)
            nm.createNotificationChannel(maintenanceChannel)
        } catch (_: Throwable) {
        }
    }

    fun buildServiceNotification(
        context: Context,
        snapshot: TrackingSnapshot,
        odometerKm: Double
    ): Notification {
        ensureChannels(context)
        val (title, text) = MaintenanceEvaluator.formatServiceNotificationText(snapshot, odometerKm)

        return Notification.Builder(context, CHANNEL_SERVICE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(mainActivityPendingIntent(context, 10, autoStartDrive = false))
            .build()
    }

    fun notifyMaintenance(
        context: Context,
        eval: ItemEvaluation,
        isOverdue: Boolean,
        vehicleId: String? = null,
        vehiclePrefix: String? = null
    ): Boolean {
        val prefix = if (!vehiclePrefix.isNullOrBlank()) "[$vehiclePrefix] " else ""
        val title = if (isOverdue) {
            "${prefix}Εκπρόθεσμη συντήρηση: ${eval.item.name}"
        } else {
            "${prefix}Σύντομα συντήρηση: ${eval.item.name}"
        }
        val body = MaintenanceEvaluator.formatRemainingDetails(eval)
        return postMaintenanceAlert(
            context = context,
            notifId = maintenanceNotifId(eval.item.id, vehicleId),
            title = title,
            body = body,
            vehicleId = vehicleId
        )
    }

    fun notifyCarAlert(
        context: Context,
        key: String,
        title: String,
        body: String,
        vehicleId: String? = null,
        vehiclePrefix: String? = null
    ): Boolean {
        val prefix = if (!vehiclePrefix.isNullOrBlank()) "[$vehiclePrefix] " else ""
        return postMaintenanceAlert(
            context = context,
            notifId = carAlertNotifId(key, vehicleId),
            title = "$prefix$title",
            body = body,
            vehicleId = vehicleId
        )
    }

    private fun postMaintenanceAlert(
        context: Context,
        notifId: Int,
        title: String,
        body: String,
        vehicleId: String? = null
    ): Boolean {
        if (!PermissionHelper.hasNotificationPermission(context)) return false
        ensureChannels(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false

        val notification = Notification.Builder(context, CHANNEL_MAINTENANCE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setContentIntent(mainActivityPendingIntent(context, notifId, autoStartDrive = false, vehicleId = vehicleId))
            .build()

        return try {
            nm.notify(notifId, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    private fun mainActivityPendingIntent(
        context: Context,
        requestCode: Int,
        autoStartDrive: Boolean,
        vehicleId: String? = null
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (autoStartDrive) {
                putExtra(MainActivity.EXTRA_AUTO_START_DRIVE, true)
            }
            if (!vehicleId.isNullOrBlank()) {
                putExtra(MainActivity.EXTRA_VEHICLE_ID, vehicleId)
            }
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
