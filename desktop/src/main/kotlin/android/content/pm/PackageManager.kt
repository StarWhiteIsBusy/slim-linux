@file:Suppress("unused", "UNUSED_PARAMETER")

package android.content.pm

import android.graphics.drawable.Drawable

class ApplicationInfo {
    var packageName: String = "com.storm.shijuan"
}

class PackageManager {
    fun getApplicationIcon(info: ApplicationInfo): Drawable = Drawable()

    companion object {
        const val PERMISSION_GRANTED = 0
    }
}

object ServiceInfo {
    const val FOREGROUND_SERVICE_TYPE_DATA_SYNC = 1
    const val FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK = 2
}
