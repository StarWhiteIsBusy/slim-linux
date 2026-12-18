@file:Suppress("unused", "UNUSED_PARAMETER")

package android.provider

object OpenableColumns {
    const val DISPLAY_NAME = "_display_name"
    const val SIZE = "_size"
}

object Settings {
    object Secure {
        fun getString(resolver: android.content.ContentResolver, name: String): String = "linux-desktop"
        const val ANDROID_ID = "android_id"
    }
}
