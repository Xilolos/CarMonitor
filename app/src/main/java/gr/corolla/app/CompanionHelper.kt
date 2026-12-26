package gr.corolla.app

import android.companion.CompanionDeviceManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.util.Locale

object CompanionHelper {

    fun isSupported(context: Context): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_COMPANION_DEVICE_SETUP)
    }

    fun isDeviceAssociated(context: Context, address: String?): Boolean {
        if (!isSupported(context) || address.isNullOrBlank()) return false
        val cdm = context.getSystemService(Context.COMPANION_DEVICE_SERVICE) as? CompanionDeviceManager
            ?: return false
        val normalized = address.uppercase(Locale.ROOT)
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                cdm.myAssociations.any {
                    it.deviceMacAddress?.toString()?.uppercase(Locale.ROOT) == normalized
                }
            } else {
                @Suppress("DEPRECATION")
                cdm.associations.any { it.uppercase(Locale.ROOT) == normalized }
            }
        } catch (_: Throwable) {
            false
        }
    }

    fun startObserving(context: Context, address: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !isSupported(context)) return false
        val cdm = context.getSystemService(Context.COMPANION_DEVICE_SERVICE) as? CompanionDeviceManager
            ?: return false
        return try {
            cdm.startObservingDevicePresence(address.uppercase(Locale.ROOT))
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun stopObservingAll(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !isSupported(context)) return
        val cdm = context.getSystemService(Context.COMPANION_DEVICE_SERVICE) as? CompanionDeviceManager
            ?: return
        try {
            val addresses: List<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                cdm.myAssociations.mapNotNull { it.deviceMacAddress?.toString() }
            } else {
                @Suppress("DEPRECATION")
                cdm.associations
            }
            for (addr in addresses) {
                try {
                    cdm.stopObservingDevicePresence(addr.uppercase(Locale.ROOT))
                } catch (_: Throwable) {
                }
            }
        } catch (_: Throwable) {
        }
    }

    fun syncObservation(context: Context) {
        if (!isSupported(context)) return
        val prefs = PrefsRepository(context)
        val desiredAddrs = HashSet<String>()
        for (vId in prefs.getAllVehicleIds()) {
            val vPrefs = prefs.forVehicle(vId)
            val addr = vPrefs.getCarBtAddress()?.uppercase(Locale.ROOT)
            if (vPrefs.isTrackingEnabled() && !addr.isNullOrBlank() && isDeviceAssociated(context, addr)) {
                desiredAddrs.add(addr)
            }
        }
        val cdm = context.getSystemService(Context.COMPANION_DEVICE_SERVICE) as? CompanionDeviceManager ?: return
        val associatedAddresses: List<String> = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                cdm.myAssociations.mapNotNull { it.deviceMacAddress?.toString()?.uppercase(Locale.ROOT) }
            } else {
                @Suppress("DEPRECATION")
                cdm.associations.map { it.uppercase(Locale.ROOT) }
            }
        } catch (_: Throwable) {
            emptyList()
        }
        for (addr in associatedAddresses) {
            if (addr in desiredAddrs) {
                startObserving(context, addr)
            } else {
                try {
                    cdm.stopObservingDevicePresence(addr)
                } catch (_: Throwable) {
                }
            }
        }
    }
}
