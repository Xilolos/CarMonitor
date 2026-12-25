package gr.corolla.app

import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import java.util.Locale

data class BtDeviceRowInfo(
    val name: String,
    val address: String,
    val typeLabel: String,
    val isConnected: Boolean,
    val isSelected: Boolean
)

object BluetoothHelper {

    private val GREEK_LOCALE = Locale("el", "GR")

    private val CAR_KEYWORDS = listOf(
        "car", "auto", "fm", "transmitter", "handsfree", "carkit", "car kit",
        "multimedia", "sync", "uconnect", "mycar", "carplay", "android auto",
        "toyota", "corolla", "yaris", "vw", "volkswagen", "bmw", "audi",
        "mercedes", "ford", "opel", "peugeot", "renault", "hyundai", "kia",
        "nissan", "honda", "mazda", "skoda", "seat", "fiat", "suzuki", "volvo", "tesla"
    )
    private val SPEAKER_KEYWORDS = listOf(
        "jbl", "speaker", "sound", "bose", "marshall", "anker", "boom", "srs", "audio", "harman"
    )
    private val HEADPHONE_KEYWORDS = listOf(
        "buds", "pods", "headphone", "headset", "ear", "sony wh", "sony wf"
    )

    fun parseConnectionEvent(action: String?, profileState: Int): Boolean? = when (action) {
        BluetoothDevice.ACTION_ACL_CONNECTED -> true
        BluetoothDevice.ACTION_ACL_DISCONNECTED -> false
        BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED,
        BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED ->
            if (profileState == BluetoothProfile.STATE_CONNECTED) true else null
        else -> null
    }

    fun classifyDeviceType(majorDeviceClass: Int, deviceClass: Int, name: String): String {
        return when (deviceClass) {
            0x0420 -> "Αυτοκίνητο"
            0x0408 -> "Αυτοκίνητο / Hands-Free"
            0x0418, 0x0404 -> "Ακουστικά"
            0x0414, 0x041C, 0x0428 -> "Ήχος / Ηχείο"
            else -> when (majorDeviceClass) {
                0x0400 -> classifyByName(name) ?: "Ήχος / Ηχείο"
                0x0700 -> "Ρολόι / Wearable"
                0x0200 -> "Τηλέφωνο"
                0x0100 -> "Υπολογιστής"
                else -> classifyByName(name) ?: "Bluetooth"
            }
        }
    }

    private fun classifyByName(name: String): String? {
        val lower = name.lowercase(Locale.ROOT)
        if (CAR_KEYWORDS.any { lower.contains(it) }) return "Αυτοκίνητο / FM"
        if (SPEAKER_KEYWORDS.any { lower.contains(it) }) return "Ήχος / Ηχείο"
        if (HEADPHONE_KEYWORDS.any { lower.contains(it) }) return "Ακουστικά"
        return null
    }

    fun sortDevices(devices: List<BtDeviceRowInfo>): List<BtDeviceRowInfo> {
        return devices.sortedWith(
            compareByDescending<BtDeviceRowInfo> { it.isConnected }
                .thenByDescending { it.isSelected }
                .thenBy { it.name.lowercase(GREEK_LOCALE) }
                .thenBy { it.address }
        )
    }

    fun getConnectedAddressesSync(
        btManager: BluetoothManager,
        bonded: Collection<BluetoothDevice>
    ): Set<String> {
        val result = HashSet<String>()
        for (profile in intArrayOf(BluetoothProfile.GATT, BluetoothProfile.GATT_SERVER)) {
            try {
                for (dev in btManager.getConnectedDevices(profile)) {
                    safeAddress(dev)?.let { result.add(it.uppercase(Locale.ROOT)) }
                }
            } catch (_: SecurityException) {
            } catch (_: Throwable) {
            }
        }
        for (dev in bonded) {
            try {
                val method = dev.javaClass.getMethod("isConnected")
                val connected = method.invoke(dev) as? Boolean
                if (connected == true) {
                    safeAddress(dev)?.let { result.add(it.uppercase(Locale.ROOT)) }
                }
            } catch (_: Throwable) {
            }
        }
        return result
    }

    fun buildDeviceList(
        bonded: Collection<BluetoothDevice>,
        connectedAddresses: Set<String>,
        selectedAddress: String?
    ): List<BtDeviceRowInfo> {
        val normalizedConnected = connectedAddresses.map { it.uppercase(Locale.ROOT) }.toSet()
        val rows = ArrayList<BtDeviceRowInfo>(bonded.size)
        for (dev in bonded) {
            val address = safeAddress(dev)?.uppercase(Locale.ROOT) ?: continue
            val name = safeName(dev)?.takeIf { it.isNotBlank() } ?: address
            val btClass = try {
                dev.bluetoothClass
            } catch (_: SecurityException) {
                null
            }
            val major = btClass?.majorDeviceClass ?: 0
            val deviceClass = btClass?.deviceClass ?: 0
            rows.add(
                BtDeviceRowInfo(
                    name = name,
                    address = address,
                    typeLabel = classifyDeviceType(major, deviceClass, name),
                    isConnected = address in normalizedConnected,
                    isSelected = selectedAddress != null && address.equals(selectedAddress, ignoreCase = true)
                )
            )
        }
        return sortDevices(rows)
    }

    fun queryActiveAudioProfilesAsync(
        context: Context,
        adapter: BluetoothAdapter,
        onExtraConnected: (Set<String>) -> Unit
    ) {
        val appCtx = context.applicationContext
        for (profile in intArrayOf(BluetoothProfile.A2DP, BluetoothProfile.HEADSET)) {
            try {
                if (adapter.getProfileConnectionState(profile) != BluetoothProfile.STATE_CONNECTED) {
                    continue
                }
                adapter.getProfileProxy(
                    appCtx,
                    object : BluetoothProfile.ServiceListener {
                        override fun onServiceConnected(p: Int, proxy: BluetoothProfile) {
                            val addrs = HashSet<String>()
                            try {
                                for (dev in proxy.connectedDevices) {
                                    safeAddress(dev)?.let { addrs.add(it.uppercase(Locale.ROOT)) }
                                }
                            } catch (_: SecurityException) {
                            } catch (_: Throwable) {
                            } finally {
                                try {
                                    adapter.closeProfileProxy(p, proxy)
                                } catch (_: Throwable) {
                                }
                            }
                            if (addrs.isNotEmpty()) {
                                onExtraConnected(addrs)
                            }
                        }

                        override fun onServiceDisconnected(p: Int) = Unit
                    },
                    profile
                )
            } catch (_: SecurityException) {
            } catch (_: Throwable) {
            }
        }
    }

    private fun safeName(device: BluetoothDevice): String? {
        return try {
            device.name
        } catch (_: SecurityException) {
            null
        }
    }

    private fun safeAddress(device: BluetoothDevice): String? {
        return try {
            device.address
        } catch (_: SecurityException) {
            null
        }
    }
}
