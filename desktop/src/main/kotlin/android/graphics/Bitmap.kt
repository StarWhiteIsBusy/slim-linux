@file:Suppress("unused", "UNUSED_PARAMETER")

package android.graphics

import java.io.File
import javax.imageio.ImageIO

class Bitmap(val width: Int = 1, val height: Int = 1) {
    enum class Config { ARGB_8888, RGB_565, HARDWARE }
    val config: Config = Config.ARGB_8888
    val isRecycled: Boolean = false
    fun recycle() {}
    fun copy(config: Config, isMutable: Boolean): Bitmap = Bitmap(width, height)
    companion object {
        fun createBitmap(width: Int, height: Int, config: Config = Config.ARGB_8888): Bitmap = Bitmap(width, height)
    }
}

object BitmapFactory {
    class Options {
        var inJustDecodeBounds: Boolean = false
        var outWidth: Int = 0
        var outHeight: Int = 0
        var inSampleSize: Int = 1
    }

    fun decodeFile(pathName: String, opts: Options? = null): Bitmap? {
        return runCatching {
            val img = ImageIO.read(File(pathName)) ?: return null
            opts?.outWidth = img.width
            opts?.outHeight = img.height
            if (opts?.inJustDecodeBounds == true) null else Bitmap(img.width, img.height)
        }.getOrNull()
    }
}

class Rect(var left: Int = 0, var top: Int = 0, var right: Int = 0, var bottom: Int = 0) {
    fun width(): Int = right - left
    fun height(): Int = bottom - top
}

class RectF(var left: Float = 0f, var top: Float = 0f, var right: Float = 0f, var bottom: Float = 0f) {
    fun width(): Float = right - left
    fun height(): Float = bottom - top
}

class Path {
    enum class Direction { CW, CCW }
    fun addRoundRect(rect: RectF, rx: Float, ry: Float, dir: Direction) {}
    fun reset() {}
}

open class Paint(flags: Int = 0) {
    enum class Align { LEFT, CENTER, RIGHT }
    enum class Style { FILL, STROKE, FILL_AND_STROKE }

    var color: Int = 0
    var textSize: Float = 14f
    var typeface: Typeface? = null
    var textAlign: Align = Align.LEFT
    var style: Style = Style.FILL
    var strokeWidth: Float = 1f
    var isAntiAlias: Boolean = true
    var alpha: Int = 255

    fun measureText(text: String): Float = text.length * textSize * 0.55f

    companion object {
        const val ANTI_ALIAS_FLAG = 1
        const val FILTER_BITMAP_FLAG = 2
    }
}

class Canvas(val bitmap: Bitmap? = null) {
    fun drawColor(color: Int) {}
    fun drawText(text: String, x: Float, y: Float, paint: Paint) {}
    fun drawLine(startX: Float, startY: Float, stopX: Float, stopY: Float, paint: Paint) {}
    fun drawRect(left: Float, top: Float, right: Float, bottom: Float, paint: Paint) {}
    fun drawRoundRect(rect: RectF, rx: Float, ry: Float, paint: Paint) {}
    fun drawBitmap(bitmap: Bitmap, src: Rect?, dst: RectF, paint: Paint?) {}
    fun drawBitmap(bitmap: Bitmap, src: Rect?, dst: Rect, paint: Paint?) {}
    fun clipPath(path: Path): Boolean = true
    fun translate(dx: Float, dy: Float) {}
    fun save(): Int = 0
    fun restore() {}
}

class Typeface {
    companion object {
        const val NORMAL = 0
        const val BOLD = 1
        const val ITALIC = 2
        val DEFAULT = Typeface()
        val DEFAULT_BOLD = Typeface()
        val SANS_SERIF = Typeface()
        val SERIF = Typeface()
        val MONOSPACE = Typeface()

        fun create(familyName: String?, style: Int): Typeface = Typeface()
        fun create(family: Typeface?, style: Int): Typeface = Typeface()
    }
}
