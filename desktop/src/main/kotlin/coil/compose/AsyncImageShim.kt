@file:Suppress("unused")

package coil.compose

import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.DefaultAlpha
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import coil.request.ImageRequest

private fun unwrapModel(model: Any?): Any? = when (model) {
    is ImageRequest -> model.inner
    else -> model
}

@Composable
fun AsyncImage(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    placeholder: Painter? = null,
    error: Painter? = null,
    fallback: Painter? = null,
    alignment: Alignment = Alignment.Center,
    contentScale: ContentScale = ContentScale.Fit,
    alpha: Float = DefaultAlpha,
    colorFilter: ColorFilter? = null,
) {
    coil3.compose.AsyncImage(
        model = unwrapModel(model),
        contentDescription = contentDescription,
        modifier = modifier,
        placeholder = placeholder,
        error = error,
        fallback = fallback,
        alignment = alignment,
        contentScale = contentScale,
        alpha = alpha,
        colorFilter = colorFilter,
    )
}

@Composable
fun SubcomposeAsyncImage(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.Center,
    contentScale: ContentScale = ContentScale.Fit,
    alpha: Float = DefaultAlpha,
    colorFilter: ColorFilter? = null,
    loading: (@Composable coil3.compose.SubcomposeAsyncImageScope.(coil3.compose.AsyncImagePainter.State.Loading) -> Unit)? = null,
    success: (@Composable coil3.compose.SubcomposeAsyncImageScope.(coil3.compose.AsyncImagePainter.State.Success) -> Unit)? = null,
    error: (@Composable coil3.compose.SubcomposeAsyncImageScope.(coil3.compose.AsyncImagePainter.State.Error) -> Unit)? = null,
) {
    coil3.compose.SubcomposeAsyncImage(
        model = unwrapModel(model),
        contentDescription = contentDescription,
        modifier = modifier,
        alignment = alignment,
        contentScale = contentScale,
        alpha = alpha,
        colorFilter = colorFilter,
        loading = loading,
        success = success,
        error = error,
    )
}
