@file:Suppress("unused", "UNUSED_PARAMETER")

package coil

import android.content.Context
import android.graphics.drawable.Drawable
import coil.request.SuccessResult as ShimSuccessResult
import coil3.SingletonImageLoader
import coil3.request.SuccessResult

class DesktopImageLoader(private val inner: coil3.ImageLoader) {
    fun enqueue(request: coil.request.ImageRequest): Any = inner.enqueue(request.inner)

    suspend fun execute(request: coil.request.ImageRequest): Any? {
        val res = inner.execute(request.inner)
        return if (res is SuccessResult) {
            ShimSuccessResult(Drawable(res.image.width.coerceAtLeast(1), res.image.height.coerceAtLeast(1)))
        } else null
    }
}

val Context.imageLoader: DesktopImageLoader
    get() = DesktopImageLoader(SingletonImageLoader.get(coil3.PlatformContext.INSTANCE))
