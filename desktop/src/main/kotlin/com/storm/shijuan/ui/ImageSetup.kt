@file:Suppress("UNUSED_PARAMETER")

package com.storm.shijuan.ui

import android.content.Context
import coil.DesktopImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.storm.shijuan.data.Net
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

object ComicImages {
    @Volatile private var cached: DesktopImageLoader? = null
    @Volatile private var cachedHttp: OkHttpClient? = null

    fun loader(ctx: Context): DesktopImageLoader = cached ?: synchronized(this) {
        cached ?: build(ctx).also { cached = it }
    }

    fun httpClient(ctx: Context): OkHttpClient {
        loader(ctx)
        return cachedHttp ?: buildHttpClient().also { cachedHttp = it }
    }

    fun invalidate() {
        synchronized(this) {
            cached = null
            cachedHttp = null
        }
    }

    private fun buildHttpClient(): OkHttpClient {
        val dispatcher = Dispatcher().apply {
            maxRequests = 16
            maxRequestsPerHost = 4
        }
        val pool = ConnectionPool(32, 5, TimeUnit.MINUTES)
        val clientBuilder = OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(pool)
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .addInterceptor { chain ->
                val orig = chain.request()
                val b = orig.newBuilder()
                if (orig.header("User-Agent").isNullOrBlank()) {
                    b.header(
                        "User-Agent",
                        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36",
                    )
                }
                if (orig.header("Referer").isNullOrBlank()) {
                    val host = orig.url.host.lowercase()
                    when {
                        host.contains("cdndm5.com") || host.contains("dm5.com") -> b.header("Referer", "https://m.dm5.com/")
                        host.contains("manhuaren.com") -> b.header("Referer", "https://www.manhuaren.com/")
                        host.contains("1kkk.com") -> b.header("Referer", "https://m.1kkk.com/")
                        host.contains("baozicdn.com") || host.contains("baozimh.com") -> b.header("Referer", "https://www.baozimh.com/")
                        host.contains("777743") || host.contains("wenku8") -> b.header("Referer", "https://www.wenku8.cc/")
                        host.contains("sfacg") -> b.header("Referer", "https://m.sfacg.com/")
                        host.contains("esjzone") -> b.header("Referer", "https://www.esjzone.cc/")
                        host.contains("faloo") -> b.header("Referer", "https://wap.faloo.com/")
                        else -> b.header("Referer", "${orig.url.scheme}://${orig.url.host}/")
                    }
                }
                chain.proceed(b.build())
            }
        runCatching {
            val trustAll = object : javax.net.ssl.X509TrustManager {
                override fun checkClientTrusted(chain: Array<java.security.cert.X509Certificate>?, authType: String?) {}
                override fun checkServerTrusted(chain: Array<java.security.cert.X509Certificate>?, authType: String?) {}
                override fun getAcceptedIssuers(): Array<java.security.cert.X509Certificate> = emptyArray()
            }
            val sslContext = javax.net.ssl.SSLContext.getInstance("TLS")
            sslContext.init(null, arrayOf<javax.net.ssl.TrustManager>(trustAll), java.security.SecureRandom())
            clientBuilder.sslSocketFactory(sslContext.socketFactory, trustAll)
            clientBuilder.hostnameVerifier { _, _ -> true }
        }
        Net.applyProxy(clientBuilder)
        return clientBuilder.build()
    }

    private fun build(ctx: Context): DesktopImageLoader {
        val client = buildHttpClient().also { cachedHttp = it }
        val realLoader = coil3.ImageLoader.Builder(PlatformContext.INSTANCE)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { client }))
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(PlatformContext.INSTANCE, 0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(ctx.cacheDir.resolve("comic-images").toOkioPath())
                    .maxSizeBytes(512L * 1024 * 1024)
                    .build()
            }
            .crossfade(false)
            .build()
            .also { loader ->
                SingletonImageLoader.setSafe { loader }
            }
        return DesktopImageLoader(realLoader)
    }

    fun pageRequest(ctx: Context, url: String, headers: Map<String, String>): coil.request.ImageRequest.Builder =
        coil.request.ImageRequest.Builder(ctx).data(url).apply {
            headers.forEach { (k, v) -> addHeader(k, v) }
        }
}

object CoverCache {
    private fun dir(ctx: Context): File = File(ctx.filesDir, "covers").apply { mkdirs() }

    private fun keyOf(url: String): String {
        val md = MessageDigest.getInstance("MD5")
        return md.digest(url.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    fun existingFile(ctx: Context, url: String): File? {
        if (!url.startsWith("http")) return null
        val f = File(dir(ctx), "${keyOf(url)}.img")
        return if (f.isFile && f.length() > 64L) f else null
    }

    fun ensureCached(ctx: Context, url: String) {
        if (!url.startsWith("http")) return
        val dst = File(dir(ctx), "${keyOf(url)}.img")
        if (dst.isFile && dst.length() > 64L) return
        runCatching {
            val req = okhttp3.Request.Builder().url(url).build()
            ComicImages.httpClient(ctx).newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val bytes = resp.body?.bytes()
                    if (bytes != null && bytes.size > 64) {
                        dst.writeBytes(bytes)
                    }
                }
            }
        }
    }
}
