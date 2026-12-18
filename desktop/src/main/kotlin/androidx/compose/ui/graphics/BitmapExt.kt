package androidx.compose.ui.graphics

import android.graphics.Bitmap

fun Bitmap.asImageBitmap(): ImageBitmap = ImageBitmap(width.coerceAtLeast(1), height.coerceAtLeast(1))
