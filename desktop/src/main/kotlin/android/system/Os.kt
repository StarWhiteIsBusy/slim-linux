@file:Suppress("unused", "UNUSED_PARAMETER")

package android.system

import java.io.FileDescriptor

class StructStat(val st_size: Long = 0L, val st_mtime: Long = 0L)

object Os {
    fun fstat(fd: FileDescriptor): StructStat = StructStat()
    fun stat(path: String): StructStat {
        val f = java.io.File(path)
        return StructStat(f.length(), f.lastModified() / 1000L)
    }
    fun rename(oldPath: String, newPath: String) {
        java.io.File(oldPath).renameTo(java.io.File(newPath))
    }
}
