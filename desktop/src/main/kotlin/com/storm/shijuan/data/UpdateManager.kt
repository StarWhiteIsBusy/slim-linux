@file:Suppress("UNUSED_PARAMETER")

package com.storm.shijuan.data

import android.content.Context
import com.storm.shijuan.BuildConfig
import com.storm.shijuan.PlatformDirs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.File
import java.util.concurrent.TimeUnit

data class ReleaseInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val changelog: String,
    val downloadUrl: String,
    val hasUpdate: Boolean,
)

/**
 * Linux 桌面端更新检查器：
 * 与 Android 端严格隔离，仅识别 `linux-v*` 标签或附带 `.deb`/`.AppImage`/Linux 归档的 Release。
 */
object UpdateManager {
    private const val GITHUB_RELEASES_API = "https://api.github.com/repos/stormsnow2233/slim/releases?per_page=20"
    private const val GITHUB_RELEASES_PAGE = "https://github.com/stormsnow2233/slim/releases"
    private val VERSION_NUM_REGEX = Regex("""(\d+(?:\.\d+)+)""")

    internal val GITHUB_PROXY_PREFIXES = listOf(
        "https://edgeone.gh-proxy.org/",
        "https://cdn.gh-proxy.org/",
        "https://gh-proxy.com/",
        "https://ghfast.top/",
        "https://hk.gh-proxy.org/",
        "https://ghproxy.net/",
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private fun isLinuxRelease(tagName: String, assets: JSONArray?): Boolean {
        if (tagName.contains("linux", ignoreCase = true)) return true
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val name = assets.optJSONObject(i)?.optString("name").orEmpty().lowercase()
                if (name.endsWith(".deb") || name.endsWith(".appimage") ||
                    (name.contains("linux") && (name.endsWith(".tar.gz") || name.endsWith(".tar.xz") || name.endsWith(".zip")))
                ) {
                    return true
                }
            }
        }
        return false
    }

    private fun pickLinuxDownloadUrl(assets: JSONArray?, fallbackHtmlUrl: String): String {
        if (assets != null) {
            var fallbackLinuxUrl = ""
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name").lowercase()
                val url = asset.optString("browser_download_url")
                if (url.isBlank()) continue
                if (name.endsWith(".appimage") || name.endsWith(".deb")) {
                    return url
                }
                if (fallbackLinuxUrl.isBlank() && name.contains("linux") &&
                    (name.endsWith(".tar.gz") || name.endsWith(".tar.xz") || name.endsWith(".zip"))
                ) {
                    fallbackLinuxUrl = url
                }
            }
            if (fallbackLinuxUrl.isNotBlank()) return fallbackLinuxUrl
        }
        return fallbackHtmlUrl.ifBlank { GITHUB_RELEASES_PAGE }
    }

    private fun extractVersion(tagName: String): String =
        VERSION_NUM_REGEX.find(tagName)?.groupValues?.getOrNull(1)
            ?: tagName.removePrefix("linux-").removePrefix("v").removePrefix("V").trim()

    suspend fun checkUpdate(currentVersion: String = BuildConfig.VERSION_NAME): Result<ReleaseInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url(GITHUB_RELEASES_API)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "Shijuan-Linux/${BuildConfig.VERSION_NAME}")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    val arr = JSONArray(resp.body?.string().orEmpty())
                    for (idx in 0 until arr.length()) {
                        val json = arr.optJSONObject(idx) ?: continue
                        if (json.optBoolean("draft") || json.optBoolean("prerelease")) continue
                        val tag = json.optString("tag_name").trim()
                        val assets = json.optJSONArray("assets")
                        if (tag.isBlank() || !isLinuxRelease(tag, assets)) continue

                        val ver = extractVersion(tag)
                        val title = json.optString("name").ifBlank { tag }
                        val body = json.optString("body")
                        val htmlUrl = json.optString("html_url", GITHUB_RELEASES_PAGE)
                        val downloadUrl = pickLinuxDownloadUrl(assets, htmlUrl)
                        return@runCatching ReleaseInfo(
                            tagName = tag,
                            versionName = ver,
                            title = title,
                            changelog = body,
                            downloadUrl = downloadUrl,
                            hasUpdate = isNewer(ver, currentVersion),
                        )
                    }
                    // 仓库尚未发布 Linux 发行版时，不误报 Android APK 更新
                    ReleaseInfo(
                        tagName = "linux-v$currentVersion",
                        versionName = currentVersion,
                        title = "拾卷 Linux v$currentVersion",
                        changelog = "",
                        downloadUrl = GITHUB_RELEASES_PAGE,
                        hasUpdate = false,
                    )
                }
            }
        }

    fun isNewer(v1: String, v2: String): Boolean {
        val p1 = v1.removePrefix("linux-").removePrefix("v").split(".").map { it.toIntOrNull() ?: 0 }
        val p2 = v2.removePrefix("linux-").removePrefix("v").split(".").map { it.toIntOrNull() ?: 0 }
        val n = maxOf(p1.size, p2.size)
        for (i in 0 until n) {
            val a = p1.getOrElse(i) { 0 }
            val b = p2.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    suspend fun downloadApk(
        ctx: Context,
        url: String,
        onStatus: (String) -> Unit = {},
        onProgress: (Long, Long) -> Unit = { _, _ -> },
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            onStatus("正在打开浏览器下载页面...")
            PlatformDirs.openUrl(url.ifBlank { GITHUB_RELEASES_PAGE })
            onProgress(100L, 100L)
            File(PlatformDirs.downloadsDir, "shijuan-linux-release")
        }
    }

    fun installApk(ctx: Context, apkFile: File) {
        val target = apkFile.path.takeIf { it.startsWith("http://") || it.startsWith("https://") }
            ?: GITHUB_RELEASES_PAGE
        PlatformDirs.openUrl(target)
    }
}
