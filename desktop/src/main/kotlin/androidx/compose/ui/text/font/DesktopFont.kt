package androidx.compose.ui.text.font

import com.storm.shijuan.R
import androidx.compose.ui.text.platform.Font as PlatformFont

fun Font(
    resId: Int,
    weight: FontWeight = FontWeight.Normal,
    style: FontStyle = FontStyle.Normal,
): Font {
    val path = R.resourcePath(resId)
    val bytes = path?.let { R::class.java.classLoader.getResourceAsStream(it)?.readBytes() }
    return if (bytes != null) {
        PlatformFont(identity = path, data = bytes, weight = weight, style = style)
    } else {
        PlatformFont(identity = "fallback-$resId", data = ByteArray(0), weight = weight, style = style)
    }
}
