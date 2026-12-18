@file:Suppress("unused", "UNUSED_PARAMETER")

package android.webkit

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import java.util.concurrent.ConcurrentHashMap

object CookieManager {
    private val cookies = ConcurrentHashMap<String, String>()
    fun getInstance(): CookieManager = this
    fun setAcceptCookie(accept: Boolean) {}
    fun setAcceptThirdPartyCookies(webview: WebView, accept: Boolean) {}
    fun getCookie(url: String?): String? = url?.let { cookies[it] }
    fun setCookie(url: String?, value: String?) {
        if (url != null && value != null) cookies[url] = value
    }
    fun flush() {}
}

interface WebResourceRequest {
    val url: Uri
}

class WebSettings {
    var javaScriptEnabled: Boolean = false
    var domStorageEnabled: Boolean = false
    var userAgentString: String = ""
    var loadsImagesAutomatically: Boolean = true
    var blockNetworkImage: Boolean = false
}

open class WebViewClient {
    open fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = false
    open fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {}
    open fun onPageFinished(view: WebView?, url: String?) {}
}

class WebView(val context: Context) {
    val settings: WebSettings = WebSettings()
    var webViewClient: WebViewClient = WebViewClient()
    fun loadUrl(url: String) {}
    fun evaluateJavascript(script: String, resultCallback: ((String?) -> Unit)?) {
        resultCallback?.invoke(null)
    }
    fun stopLoading() {}
    fun destroy() {}
}
