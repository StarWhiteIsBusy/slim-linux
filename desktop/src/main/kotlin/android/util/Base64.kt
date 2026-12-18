@file:Suppress("unused", "UNUSED_PARAMETER")

package android.util

import java.util.Base64 as JBase64

object Base64 {
    const val DEFAULT = 0
    const val NO_PADDING = 1
    const val NO_WRAP = 2
    const val CRLF = 4
    const val URL_SAFE = 8

    fun encodeToString(input: ByteArray, flags: Int): String =
        if ((flags and URL_SAFE) != 0) {
            JBase64.getUrlEncoder().encodeToString(input)
        } else {
            JBase64.getEncoder().encodeToString(input)
        }

    fun decode(str: String, flags: Int): ByteArray =
        if ((flags and URL_SAFE) != 0) {
            JBase64.getUrlDecoder().decode(str)
        } else {
            JBase64.getDecoder().decode(str)
        }

    fun decode(input: ByteArray, flags: Int): ByteArray =
        JBase64.getDecoder().decode(input)
}
