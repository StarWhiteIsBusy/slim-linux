@file:Suppress("unused", "UNUSED_PARAMETER")

package androidx.activity.result.contract

import android.net.Uri
import com.storm.shijuan.PlatformDirs

abstract class ActivityResultContract<I, O> {
    abstract fun executeDesktop(input: I): O
}

object ActivityResultContracts {
    class OpenDocument : ActivityResultContract<Array<String>, Uri?>() {
        override fun executeDesktop(input: Array<String>): Uri? {
            val file = PlatformDirs.pickOpenFile("选择文件")
            return file?.let { Uri.fromFile(it) }
        }
    }

    class CreateDocument(private val mimeType: String = "*/*") : ActivityResultContract<String, Uri?>() {
        override fun executeDesktop(input: String): Uri? {
            val file = PlatformDirs.pickSaveFile(input.ifBlank { "export" }, "保存文件")
            return file?.let { Uri.fromFile(it) }
        }
    }

    class GetContent : ActivityResultContract<String, Uri?>() {
        override fun executeDesktop(input: String): Uri? {
            val file = PlatformDirs.pickOpenFile("选择文件")
            return file?.let { Uri.fromFile(it) }
        }
    }

    class RequestPermission : ActivityResultContract<String, Boolean>() {
        override fun executeDesktop(input: String): Boolean = true
    }
}
