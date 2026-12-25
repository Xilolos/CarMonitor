package gr.corolla.app

import android.os.Handler
import android.os.Looper
import java.util.concurrent.CopyOnWriteArraySet

object TrackingState {

    interface Listener {
        fun onStateChanged(snapshot: TrackingSnapshot)
        fun onOdometerUpdated(odometerKm: Double)
        fun onDataChanged() {}
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArraySet<Listener>()

    @Volatile
    var current: TrackingSnapshot = TrackingSnapshot()
        private set

    @Volatile
    var isUiForeground: Boolean = false

    fun addListener(listener: Listener) {
        listeners.add(listener)
    }

    fun removeListener(listener: Listener) {
        listeners.remove(listener)
    }

    fun updateSnapshot(snapshot: TrackingSnapshot) {
        current = snapshot
        mainHandler.post {
            for (l in listeners) {
                l.onStateChanged(snapshot)
            }
        }
    }

    fun notifyOdometerChanged(odometerKm: Double) {
        mainHandler.post {
            for (l in listeners) {
                l.onOdometerUpdated(odometerKm)
            }
        }
    }

    fun notifyDataChanged() {
        mainHandler.post {
            for (l in listeners) {
                l.onDataChanged()
            }
        }
    }
}
