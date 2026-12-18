@file:Suppress("unused", "UNUSED_PARAMETER")

package coil.request

enum class CachePolicy(val readEnabled: Boolean, val writeEnabled: Boolean) {
    ENABLED(true, true),
    READ_ONLY(true, false),
    WRITE_ONLY(false, true),
    DISABLED(false, false);

    fun toCoil3(): coil3.request.CachePolicy = when (this) {
        ENABLED -> coil3.request.CachePolicy.ENABLED
        READ_ONLY -> coil3.request.CachePolicy.READ_ONLY
        WRITE_ONLY -> coil3.request.CachePolicy.WRITE_ONLY
        DISABLED -> coil3.request.CachePolicy.DISABLED
    }
}

class SuccessResult(val drawable: android.graphics.drawable.Drawable)

class ImageRequest internal constructor(val inner: coil3.request.ImageRequest) {
    class Builder(context: android.content.Context) {
        private val b = coil3.request.ImageRequest.Builder(coil3.PlatformContext.INSTANCE)

        fun data(data: Any?): Builder = apply { b.data(data) }
        fun size(width: Int, height: Int): Builder = apply { b.size(width, height) }
        fun scale(scale: coil.size.Scale): Builder = apply {}
        fun allowHardware(enable: Boolean): Builder = apply {}
        fun diskCacheKey(key: String?): Builder = apply { b.diskCacheKey(key) }
        fun crossfade(enable: Boolean): Builder = apply {}
        fun diskCachePolicy(policy: CachePolicy): Builder = apply { b.diskCachePolicy(policy.toCoil3()) }
        fun memoryCachePolicy(policy: CachePolicy): Builder = apply { b.memoryCachePolicy(policy.toCoil3()) }
        fun networkCachePolicy(policy: CachePolicy): Builder = apply { b.networkCachePolicy(policy.toCoil3()) }
        fun addHeader(name: String, value: String): Builder = apply {}
        fun setHeader(name: String, value: String): Builder = apply {}
        fun build(): ImageRequest = ImageRequest(b.build())
    }
}
