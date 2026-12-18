@file:Suppress("unused", "UNUSED_PARAMETER")

package androidx.core.app

import android.content.Context

object NotificationCompat {
    const val PRIORITY_DEFAULT = 0

    class Builder(val context: Context, val channelId: String) {
        fun setContentTitle(title: CharSequence?): Builder = this
        fun setContentText(text: CharSequence?): Builder = this
        fun setSmallIcon(icon: Int): Builder = this
        fun setProgress(max: Int, progress: Int, indeterminate: Boolean): Builder = this
        fun setOngoing(ongoing: Boolean): Builder = this
        fun setAutoCancel(autoCancel: Boolean): Builder = this
        fun setOnlyAlertOnce(onlyAlertOnce: Boolean): Builder = this
        fun setPriority(pri: Int): Builder = this
        fun build(): Any = Any()
    }
}
