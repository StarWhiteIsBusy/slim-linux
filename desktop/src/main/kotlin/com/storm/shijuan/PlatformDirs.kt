package com.storm.shijuan

import java.awt.FileDialog
import java.awt.Frame
import java.io.File

object PlatformDirs {
    private val home: File = File(System.getProperty("user.home") ?: ".")

    val configDir: File by lazy {
        val base = System.getenv("XDG_CONFIG_HOME")?.takeIf { it.isNotBlank() }?.let(::File)
            ?: File(home, ".config")
        File(base, "shijuan").apply { mkdirs() }
    }

    val dataDir: File by lazy {
        val base = System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }?.let(::File)
            ?: File(home, ".local/share")
        File(base, "shijuan").apply { mkdirs() }
    }

    val cacheDir: File by lazy {
        val base = System.getenv("XDG_CACHE_HOME")?.takeIf { it.isNotBlank() }?.let(::File)
            ?: File(home, ".cache")
        File(base, "shijuan").apply { mkdirs() }
    }

    val downloadsDir: File by lazy {
        File(home, "Downloads").takeIf { it.exists() || it.mkdirs() } ?: dataDir
    }

    fun openUrl(url: String) {
        runCatching {
            ProcessBuilder("xdg-open", url).start()
        }
    }

    fun pickOpenFile(title: String = "选择文件"): File? {
        // Try zenity or kdialog first for native Linux GTK/KDE file picker
        val zenity = runCatching {
            val p = ProcessBuilder("zenity", "--file-selection", "--title=$title").start()
            val out = p.inputStream.bufferedReader().readText().trim()
            if (p.waitFor() == 0 && out.isNotEmpty()) File(out) else null
        }.getOrNull()
        if (zenity != null) return zenity

        val kdialog = runCatching {
            val p = ProcessBuilder("kdialog", "--getopenfilename", home.absolutePath, "--title", title).start()
            val out = p.inputStream.bufferedReader().readText().trim()
            if (p.waitFor() == 0 && out.isNotEmpty()) File(out) else null
        }.getOrNull()
        if (kdialog != null) return kdialog

        // Fallback to AWT FileDialog
        return runCatching {
            val fd = FileDialog(null as Frame?, title, FileDialog.LOAD)
            fd.isVisible = true
            val dir = fd.directory
            val file = fd.file
            if (dir != null && file != null) File(dir, file) else null
        }.getOrNull()
    }

    fun pickSaveFile(defaultName: String, title: String = "保存文件"): File? {
        val zenity = runCatching {
            val p = ProcessBuilder(
                "zenity", "--file-selection", "--save", "--confirm-overwrite",
                "--filename=${File(downloadsDir, defaultName).absolutePath}",
                "--title=$title"
            ).start()
            val out = p.inputStream.bufferedReader().readText().trim()
            if (p.waitFor() == 0 && out.isNotEmpty()) File(out) else null
        }.getOrNull()
        if (zenity != null) return zenity

        val kdialog = runCatching {
            val p = ProcessBuilder(
                "kdialog", "--getsavefilename",
                File(downloadsDir, defaultName).absolutePath,
                "--title", title
            ).start()
            val out = p.inputStream.bufferedReader().readText().trim()
            if (p.waitFor() == 0 && out.isNotEmpty()) File(out) else null
        }.getOrNull()
        if (kdialog != null) return kdialog

        return runCatching {
            val fd = FileDialog(null as Frame?, title, FileDialog.SAVE)
            fd.file = defaultName
            fd.directory = downloadsDir.absolutePath
            fd.isVisible = true
            val dir = fd.directory
            val file = fd.file
            if (dir != null && file != null) File(dir, file) else null
        }.getOrNull()
    }
}
