@file:Suppress("unused", "UNUSED_PARAMETER")

package android.os

import com.storm.shijuan.PlatformDirs
import java.io.File
import javax.swing.SwingUtilities

object Build {
    val MODEL: String = "Linux Desktop"
    val MANUFACTURER: String = "Linux"
    val DEVICE: String = System.getProperty("os.arch") ?: "x86_64"

    object VERSION {
        const val SDK_INT: Int = 35
        val RELEASE: String = System.getProperty("os.version") ?: "Linux"
    }

    object VERSION_CODES {
        const val O = 26
        const val P = 28
        const val Q = 29
        const val R = 30
        const val S = 31
        const val TIRAMISU = 33
        const val UPSIDE_DOWN_CAKE = 34
    }
}

object Environment {
    const val DIRECTORY_DOWNLOADS = "Downloads"
    fun getExternalStoragePublicDirectory(type: String): File = PlatformDirs.downloadsDir
}

class Looper {
    companion object {
        fun getMainLooper(): Looper = Looper()
    }
}

class Handler(val looper: Looper = Looper.getMainLooper()) {
    fun post(r: Runnable): Boolean {
        SwingUtilities.invokeLater(r)
        return true
    }

    fun postDelayed(r: Runnable, delayMillis: Long): Boolean {
        val timer = javax.swing.Timer(delayMillis.toInt().coerceAtLeast(1)) { r.run() }
        timer.isRepeats = false
        timer.start()
        return true
    }

    fun removeCallbacksAndMessages(token: Any?) {}
}

object SystemClock {
    fun elapsedRealtime(): Long = System.nanoTime() / 1_000_000L
    fun uptimeMillis(): Long = System.nanoTime() / 1_000_000L
}
