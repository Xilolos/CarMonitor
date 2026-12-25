package gr.corolla.app

import android.os.Handler
import android.os.Looper
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

object AppExecutors {
    val io: ExecutorService = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "CarMonitor-IO").apply { isDaemon = true }
    }

    private val mainHandler = Handler(Looper.getMainLooper())

    fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }
}
