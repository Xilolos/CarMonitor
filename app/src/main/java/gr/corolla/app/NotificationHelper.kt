package gr.corolla.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon

object NotificationHelper {

    const val CHANNEL_SERVICE = "corolla_tracking"
    const val CHANNEL_MAINTENANCE = "corolla_maintenance"
    const val CHANNEL_DRIVE_WAKE = "corolla_drive_wake"
    const val NOTIF_ID_SERVICE = 1001
    const val NOTIF_ID_DRIVE_PROMPT = 1003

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
            description = "Ειδοποιεί για σέρβις, έλεγχο λαδιού, ελαστικά, ΚΤΕΟ και έγγραφα της Corolla."
            enableVibration(true)
        }

        val driveWakeChannel = NotificationChannel(
            CHANNEL_DRIVE_WAKE,
            "Σύνδεση Bluetooth αυτοκινήτου",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Ξυπνάει με ειδοποίηση 1 πατήματος μόλις συνδεθεί το Bluetooth της Corolla."
            enableVibration(true)
        }

        try {
            nm.createNotificationChannel(serviceChannel)
            nm.createNotificationChannel(maintenanceChannel)
            nm.createNotificationChannel(driveWakeChannel)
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

    fun notifyDrivePrompt(context: Context, carName: String): Boolean {
        if (!PermissionHelper.hasNotificationPermission(context)) return false
        ensureChannels(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false

        val pi = mainActivityPendingIntent(context, NOTIF_ID_DRIVE_PROMPT, autoStartDrive = true)
        val title = "Συνδέθηκε η Corolla ($carName)"
        val body = "Πατήστε για έναρξη μέτρησης GPS. Κλείνει αυτόματα όταν σβήσετε το αυτοκίνητο."
        val startAction = Notification.Action.Builder(
            Icon.createWithResource(context, R.drawable.ic_notification),
            "Έναρξη GPS",
            pi
        ).build()

        val notification = Notification.Builder(context, CHANNEL_DRIVE_WAKE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_NAVIGATION)
            .setContentIntent(pi)
            .addAction(startAction)
            .build()

        return try {
            nm.notify(NOTIF_ID_DRIVE_PROMPT, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun cancelDrivePrompt(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        try {
            nm.cancel(NOTIF_ID_DRIVE_PROMPT)
        } catch (_: Throwable) {
        }
    }

    fun notifyMaintenance(
        context: Context,
        eval: ItemEvaluation,
        isOverdue: Boolean
    ): Boolean {
        val title = if (isOverdue) {
            "Εκπρόθεσμη συντήρηση: ${eval.item.name}"
        } else {
            "Σύντομα συντήρηση: ${eval.item.name}"
        }
        val body = MaintenanceEvaluator.formatRemainingDetails(eval)
        return postMaintenanceAlert(
            context = context,
            notifId = 2000 + ((eval.item.id.hashCode() and 0x7FFFFFFF) % 100000),
            title = title,
            body = body
        )
    }

    fun notifyCarAlert(
        context: Context,
        key: String,
        title: String,
        body: String
    ): Boolean {
        val notifId = 3000 + ((key.hashCode() and 0x7FFFFFFF) % 100000)
        return postMaintenanceAlert(context, notifId, title, body)
    }

    private fun postMaintenanceAlert(
        context: Context,
        notifId: Int,
        title: String,
        body: String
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
            .setContentIntent(mainActivityPendingIntent(context, notifId, autoStartDrive = false))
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
        autoStartDrive: Boolean
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (autoStartDrive) {
                putExtra(MainActivity.EXTRA_AUTO_START_DRIVE, true)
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
