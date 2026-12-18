@file:Suppress("unused", "UNUSED_PARAMETER")

package android.content

import android.content.pm.PackageManager
import android.content.res.AssetManager
import android.net.Uri
import com.storm.shijuan.PlatformDirs
import org.json.JSONArray
import org.json.JSONObject
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap

open class Context {
    val applicationContext: Context get() = this
    val filesDir: File get() = PlatformDirs.dataDir
    val cacheDir: File get() = PlatformDirs.cacheDir
    val assets: AssetManager get() = AssetManager()
    val contentResolver: ContentResolver get() = ContentResolver()
    val packageName: String get() = "com.storm.shijuan"
    val packageManager: PackageManager get() = PackageManager()
    val applicationInfo: android.content.pm.ApplicationInfo get() = android.content.pm.ApplicationInfo()
    val mainExecutor: java.util.concurrent.Executor get() = java.util.concurrent.Executor { it.run() }

    fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
        DesktopSharedPreferences.get(name)

    fun getSystemService(name: String): Any? = when (name) {
        CLIPBOARD_SERVICE -> ClipboardManager()
        NOTIFICATION_SERVICE -> android.app.NotificationManager()
        VIBRATOR_SERVICE -> android.os.Vibrator()
        VIBRATOR_MANAGER_SERVICE -> android.os.VibratorManager()
        else -> null
    }

    fun getExternalFilesDir(type: String?): File =
        File(PlatformDirs.dataDir, type ?: "external").apply { mkdirs() }

    fun startActivity(intent: Intent) {
        val uriStr = intent.data?.toString()
        if (!uriStr.isNullOrBlank()) {
            PlatformDirs.openUrl(uriStr)
        }
    }

    fun checkSelfPermission(permission: String): Int = PackageManager.PERMISSION_GRANTED
    fun registerReceiver(receiver: BroadcastReceiver?, filter: IntentFilter): Intent? = null
    fun unregisterReceiver(receiver: BroadcastReceiver?) {}

    companion object {
        const val MODE_PRIVATE = 0
        const val CLIPBOARD_SERVICE = "clipboard"
        const val NOTIFICATION_SERVICE = "notification"
        const val AUDIO_SERVICE = "audio"
        const val CONNECTIVITY_SERVICE = "connectivity"
        const val VIBRATOR_SERVICE = "vibrator"
        const val VIBRATOR_MANAGER_SERVICE = "vibrator_manager"
    }
}

interface SharedPreferences {
    fun getString(key: String, defValue: String?): String?
    fun getInt(key: String, defValue: Int): Int
    fun getLong(key: String, defValue: Long): Long
    fun getFloat(key: String, defValue: Float): Float
    fun getBoolean(key: String, defValue: Boolean): Boolean
    fun getStringSet(key: String, defValues: Set<String>?): Set<String>?
    fun contains(key: String): Boolean
    val all: Map<String, *>
    fun edit(): Editor

    interface Editor {
        fun putString(key: String, value: String?): Editor
        fun putInt(key: String, value: Int): Editor
        fun putLong(key: String, value: Long): Editor
        fun putFloat(key: String, value: Float): Editor
        fun putBoolean(key: String, value: Boolean): Editor
        fun putStringSet(key: String, values: Set<String>?): Editor
        fun remove(key: String): Editor
        fun clear(): Editor
        fun apply()
        fun commit(): Boolean
    }
}

object DesktopSharedPreferences {
    private val instances = ConcurrentHashMap<String, JsonSharedPreferences>()

    fun get(name: String): SharedPreferences =
        instances.getOrPut(name) {
            JsonSharedPreferences(File(PlatformDirs.configDir, "$name.json"))
        }

    class JsonSharedPreferences(private val file: File) : SharedPreferences {
        private val lock = Any()
        private val data = ConcurrentHashMap<String, Any>()

        init {
            load()
        }

        private fun load() {
            if (!file.exists()) return
            runCatching {
                val root = JSONObject(file.readText(Charsets.UTF_8))
                for (key in root.keys()) {
                    val obj = root.optJSONObject(key)
                    if (obj != null) {
                        val type = obj.optString("t")
                        when (type) {
                            "s" -> data[key] = obj.optString("v")
                            "i" -> data[key] = obj.optInt("v")
                            "l" -> data[key] = obj.optLong("v")
                            "f" -> data[key] = obj.optDouble("v").toFloat()
                            "b" -> data[key] = obj.optBoolean("v")
                            "ss" -> {
                                val arr = obj.optJSONArray("v") ?: JSONArray()
                                val set = LinkedHashSet<String>()
                                for (idx in 0 until arr.length()) set.add(arr.optString(idx))
                                data[key] = set
                            }
                        }
                    } else {
                        data[key] = root.get(key)
                    }
                }
            }
        }

        private fun persist() {
            synchronized(lock) {
                runCatching {
                    file.parentFile?.mkdirs()
                    val root = JSONObject()
                    for ((k, v) in data) {
                        val entry = JSONObject()
                        when (v) {
                            is String -> { entry.put("t", "s"); entry.put("v", v) }
                            is Int -> { entry.put("t", "i"); entry.put("v", v) }
                            is Long -> { entry.put("t", "l"); entry.put("v", v) }
                            is Float -> { entry.put("t", "f"); entry.put("v", v.toDouble()) }
                            is Boolean -> { entry.put("t", "b"); entry.put("v", v) }
                            is Set<*> -> {
                                entry.put("t", "ss")
                                val arr = JSONArray()
                                v.forEach { if (it != null) arr.put(it.toString()) }
                                entry.put("v", arr)
                            }
                            else -> { entry.put("t", "s"); entry.put("v", v.toString()) }
                        }
                        root.put(k, entry)
                    }
                    val tmp = File(file.parentFile, "${file.name}.tmp")
                    tmp.writeText(root.toString(), Charsets.UTF_8)
                    tmp.renameTo(file)
                }
            }
        }

        override fun getString(key: String, defValue: String?): String? =
            (data[key] as? String) ?: defValue

        override fun getInt(key: String, defValue: Int): Int =
            (data[key] as? Number)?.toInt() ?: defValue

        override fun getLong(key: String, defValue: Long): Long =
            (data[key] as? Number)?.toLong() ?: defValue

        override fun getFloat(key: String, defValue: Float): Float =
            (data[key] as? Number)?.toFloat() ?: defValue

        override fun getBoolean(key: String, defValue: Boolean): Boolean =
            (data[key] as? Boolean) ?: defValue

        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String, defValues: Set<String>?): Set<String>? =
            (data[key] as? Set<String>) ?: defValues

        override fun contains(key: String): Boolean = data.containsKey(key)
        override val all: Map<String, *> get() = HashMap(data)

        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val pending = HashMap<String, Any?>()
            private var clearAll = false

            override fun putString(key: String, value: String?) = apply { pending[key] = value }
            override fun putInt(key: String, value: Int) = apply { pending[key] = value }
            override fun putLong(key: String, value: Long) = apply { pending[key] = value }
            override fun putFloat(key: String, value: Float) = apply { pending[key] = value }
            override fun putBoolean(key: String, value: Boolean) = apply { pending[key] = value }
            override fun putStringSet(key: String, values: Set<String>?) = apply {
                pending[key] = values?.let { LinkedHashSet(it) }
            }
            override fun remove(key: String) = apply { pending[key] = null }
            override fun clear() = apply { clearAll = true; pending.clear() }

            override fun apply() { commit() }

            override fun commit(): Boolean {
                synchronized(lock) {
                    if (clearAll) data.clear()
                    for ((k, v) in pending) {
                        if (v == null) data.remove(k) else data[k] = v
                    }
                }
                persist()
                return true
            }
        }
    }
}

class ContentResolver {
    fun openInputStream(uri: Uri): InputStream? = runCatching {
        val f = File(uri.path ?: uri.toString())
        if (f.exists()) f.inputStream() else java.net.URI(uri.toString()).toURL().openStream()
    }.getOrNull()

    fun openOutputStream(uri: Uri): OutputStream? = runCatching {
        val f = File(uri.path ?: uri.toString())
        f.parentFile?.mkdirs()
        f.outputStream()
    }.getOrNull()

    fun takePersistableUriPermission(uri: Uri, modeFlags: Int) {}
    fun query(uri: Uri, projection: Array<String>?, selection: String?, selectionArgs: Array<String>?, sortOrder: String?): android.database.Cursor? = null
}

class Intent(var action: String? = null, var data: Uri? = null) {
    constructor(context: Context, cls: Class<*>) : this()

    fun addFlags(flags: Int): Intent = this
    fun setData(data: Uri?): Intent = apply { this.data = data }
    fun putExtra(name: String, value: String?): Intent = this
    fun putExtra(name: String, value: Int): Intent = this
    fun putExtra(name: String, value: Boolean): Intent = this

    companion object {
        const val ACTION_VIEW = "android.intent.action.VIEW"
        const val FLAG_ACTIVITY_NEW_TASK = 1
        const val FLAG_GRANT_READ_URI_PERMISSION = 1
    }
}

class IntentFilter(vararg actions: String) {
    fun addAction(action: String) {}
}

abstract class BroadcastReceiver {
    abstract fun onReceive(context: Context?, intent: Intent?)
}

class ClipData(val text: CharSequence) {
    class Item(val text: CharSequence?) {
        fun coerceToText(context: Context): CharSequence = text ?: ""
    }
    val itemCount: Int get() = 1
    fun getItemAt(index: Int): Item = Item(text)

    companion object {
        fun newPlainText(label: CharSequence?, text: CharSequence?): ClipData = ClipData(text ?: "")
    }
}

class ClipboardManager {
    fun setPrimaryClip(clip: ClipData) {
        runCatching {
            val selection = StringSelection(clip.text.toString())
            Toolkit.getDefaultToolkit().systemClipboard.setContents(selection, selection)
        }
    }

    val primaryClip: ClipData?
        get() = runCatching {
            val text = Toolkit.getDefaultToolkit().systemClipboard.getData(DataFlavor.stringFlavor) as? String
            text?.let { ClipData(it) }
        }.getOrNull()
}
