@file:Suppress("unused", "UNUSED_PARAMETER")

package android.widget

import android.content.Context

object Toast {
    const val LENGTH_SHORT = 0
    const val LENGTH_LONG = 1

    class ToastHandle(private val text: CharSequence) {
        fun show() {
            println("[Toast] $text")
        }
    }

    fun makeText(context: Context, text: CharSequence, duration: Int): ToastHandle =
        ToastHandle(text)
}
