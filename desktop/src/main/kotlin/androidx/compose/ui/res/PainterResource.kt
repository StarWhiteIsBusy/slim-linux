package androidx.compose.ui.res

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.storm.shijuan.R
import org.jetbrains.skia.Image as SkiaImage

@Composable
fun painterResource(id: Int): Painter {
    return remember(id) {
        val path = R.resourcePath(id)
        val bytes = path?.let { R::class.java.classLoader.getResourceAsStream(it)?.readBytes() }
        if (bytes != null) {
            runCatching {
                val img = SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap()
                BitmapPainter(img)
            }.getOrElse { ColorPainter(Color.Transparent) }
        } else {
            ColorPainter(Color.Transparent)
        }
    }
}
