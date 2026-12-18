@file:Suppress("unused")

package android.content.res

import java.io.FileNotFoundException
import java.io.InputStream

class AssetManager {
    fun open(fileName: String): InputStream {
        val cl = AssetManager::class.java.classLoader
        return cl.getResourceAsStream(fileName)
            ?: throw FileNotFoundException("Asset not found: $fileName")
    }
}
