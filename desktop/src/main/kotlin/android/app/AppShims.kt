@file:Suppress("unused", "UNUSED_PARAMETER")

package android.app

import android.content.Context
import android.view.Window

class NotificationChannel(val id: String, val name: CharSequence, val importance: Int) {
    var description: String = ""
    fun setShowBadge(showBadge: Boolean) {}
}

class NotificationManager {
    fun createNotificationChannel(channel: NotificationChannel) {}
    fun getNotificationChannel(channelId: String): NotificationChannel? = null
    fun notify(id: Int, notification: Any?) {}
    fun cancel(id: Int) {}

    companion object {
        const val IMPORTANCE_LOW = 2
        const val IMPORTANCE_DEFAULT = 3
    }
}

open class Activity : Context() {
    val window: Window = Window()
}
