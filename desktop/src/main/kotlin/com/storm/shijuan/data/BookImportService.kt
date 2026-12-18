@file:Suppress("UNUSED_PARAMETER")

package com.storm.shijuan.data

import android.content.Context

class BookImportService {
    companion object {
        fun start(context: Context, fileName: String, progress: Int, stage: String) {
            DevLog.d("Import", "开始导入 $fileName ($progress%): $stage")
        }

        fun updateProgress(context: Context, fileName: String, progress: Int, stage: String) {
            DevLog.d("Import", "导入进度 $fileName ($progress%): $stage")
        }

        fun notifyComplete(context: Context, fileName: String, label: String) {
            DevLog.d("Import", "导入完成 $fileName: $label")
            runCatching {
                ProcessBuilder("notify-send", "拾卷 - 导入完成", "$fileName ($label)").start()
            }
        }

        fun notifyError(context: Context, fileName: String, errorMessage: String) {
            DevLog.e("Import", "导入失败 $fileName: $errorMessage")
            runCatching {
                ProcessBuilder("notify-send", "拾卷 - 导入失败", "$fileName: $errorMessage").start()
            }
        }

        fun stop(context: Context) {}
    }
}
