package android.net

import java.io.File

class Uri(private val raw: String) {
    val scheme: String?
        get() = runCatching { java.net.URI(raw).scheme }.getOrNull()

    val path: String?
        get() = runCatching {
            if (raw.startsWith("file://")) java.net.URI(raw).path else raw
        }.getOrNull()

    val lastPathSegment: String?
        get() = path?.let { File(it).name }

    override fun toString(): String = raw

    companion object {
        fun parse(uriString: String): Uri = Uri(uriString)
        fun fromFile(file: File): Uri = Uri(file.toURI().toString())
    }
}
