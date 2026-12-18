package com.storm.shijuan.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.storm.shijuan.PlatformDirs
import com.storm.shijuan.data.Net
import com.storm.shijuan.data.Store
import java.net.URI

@Composable
fun CloudflareVerifyDialog(
    url: String = "https://www.wenku8.cc",
    sourceName: String = "轻小说文库",
    store: Store,
    onDismiss: () -> Unit,
    onVerified: () -> Unit,
) {
    var cookieInput by remember { mutableStateOf("") }
    val host = remember(url) { runCatching { URI(url).host }.getOrNull() ?: "wenku8.cc" }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$sourceName · Cloudflare 验证") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Linux 桌面版请点击下方按钮在系统浏览器中完成验证，然后将浏览器中的 Cookie（包含 cf_clearance）粘贴到此处：",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedButton(
                    onClick = { PlatformDirs.openUrl(url) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("在浏览器中打开 $host")
                }
                OutlinedTextField(
                    value = cookieInput,
                    onValueChange = { cookieInput = it },
                    label = { Text("Cookie 字符串 (如 cf_clearance=...)") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 4,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val raw = cookieInput.trim()
                    if (raw.isNotEmpty()) {
                        Net.syncCookies(host, raw)
                        store.saveHostCookies(host, raw)
                        if (host.contains("wenku8")) {
                            listOf("wenku8.cc", "www.wenku8.cc", "wenku8.net", "www.wenku8.net").forEach { h ->
                                Net.syncCookies(h, raw)
                                store.saveHostCookies(h, raw)
                            }
                        }
                        onVerified()
                    }
                },
                enabled = cookieInput.isNotBlank(),
            ) {
                Text("保存并继续")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
