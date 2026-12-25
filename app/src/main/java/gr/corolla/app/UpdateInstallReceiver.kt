package gr.corolla.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.widget.Toast

class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val rawConfirm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                } ?: return
                val cleanFlags = rawConfirm.flags and (
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                        Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                        Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
                    ).inv()
                rawConfirm.flags = cleanFlags or Intent.FLAG_ACTIVITY_NEW_TASK
                try {
                    context.startActivity(rawConfirm)
                } catch (_: Throwable) {
                    Toast.makeText(context, "Δεν άνοιξε το παράθυρο εγκατάστασης ενημέρωσης.", Toast.LENGTH_LONG).show()
                }
            }

            PackageInstaller.STATUS_SUCCESS -> {
                Toast.makeText(context, "Η ενημέρωση εγκαταστάθηκε επιτυχώς!", Toast.LENGTH_LONG).show()
            }

            PackageInstaller.STATUS_FAILURE_CONFLICT -> {
                Toast.makeText(
                    context,
                    "Ασυμβατότητα υπογραφής APK — απεγκαταστήστε την παλιά έκδοση ή κατεβάστε από το ίδιο κανάλι.",
                    Toast.LENGTH_LONG
                ).show()
            }

            PackageInstaller.STATUS_FAILURE_STORAGE -> {
                Toast.makeText(context, "Δεν υπάρχει αρκετός χώρος αποθήκευσης για την ενημέρωση.", Toast.LENGTH_LONG).show()
            }

            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                Toast.makeText(context, "Η εγκατάσταση ακυρώθηκε.", Toast.LENGTH_SHORT).show()
            }

            else -> {
                Toast.makeText(context, "Αποτυχία εγκατάστασης ενημέρωσης.", Toast.LENGTH_LONG).show()
            }
        }
    }
}
