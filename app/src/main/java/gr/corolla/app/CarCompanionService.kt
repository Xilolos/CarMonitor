package gr.corolla.app

import android.companion.AssociationInfo
import android.companion.CompanionDeviceService
import android.os.Build
import java.util.Locale

class CarCompanionService : CompanionDeviceService() {

    override fun onDeviceAppeared(associationInfo: AssociationInfo) {
        val mac = associationInfo.deviceMacAddress?.toString()?.uppercase(Locale.ROOT)
        CarConnectionHandler.onCarConnected(this, mac)
    }

    override fun onDeviceDisappeared(associationInfo: AssociationInfo) {
        val mac = associationInfo.deviceMacAddress?.toString()?.uppercase(Locale.ROOT)
        CarConnectionHandler.onCarDisconnected(this, mac)
    }

    @Deprecated("Deprecated in API 33")
    override fun onDeviceAppeared(address: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            CarConnectionHandler.onCarConnected(this, address.uppercase(Locale.ROOT))
        }
    }

    @Deprecated("Deprecated in API 33")
    override fun onDeviceDisappeared(address: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            CarConnectionHandler.onCarDisconnected(this, address.uppercase(Locale.ROOT))
        }
    }
}
