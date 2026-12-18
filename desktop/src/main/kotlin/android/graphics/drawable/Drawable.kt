@file:Suppress("unused", "UNUSED_PARAMETER")

package android.graphics.drawable

import android.graphics.Bitmap
import android.graphics.Canvas

open class Drawable(
    open val intrinsicWidth: Int = 64,
    open val intrinsicHeight: Int = 64,
) {
    open fun setBounds(left: Int, top: Int, right: Int, bottom: Int) {}
    open fun draw(canvas: Canvas) {}
}

class BitmapDrawable(val bitmap: Bitmap) : Drawable(bitmap.width, bitmap.height)
