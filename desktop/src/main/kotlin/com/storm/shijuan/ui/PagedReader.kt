package com.storm.shijuan.ui

import android.content.Context
import android.graphics.Canvas
import android.text.TextPaint
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.storm.shijuan.data.PAGE_MODE_CURL
import com.storm.shijuan.data.PAGE_MODE_MANGA
import com.storm.shijuan.data.ReaderPrefs
import kotlin.math.ceil

private fun imageReferer(url: String): String = when {
    url.contains("wenku8", ignoreCase = true) || url.contains("777743", ignoreCase = true) -> "https://www.wenku8.cc/"
    url.contains("sfacg", ignoreCase = true) -> "https://m.sfacg.com/"
    url.contains("esjzone", ignoreCase = true) -> "https://www.esjzone.cc/"
    url.contains("faloo", ignoreCase = true) -> "https://wap.faloo.com/"
    else -> ""
}

sealed class PageSlice {
    data class Text(val content: String, val showTitle: Boolean) : PageSlice()
    data class Image(val url: String) : PageSlice()
}

/** 分页结果：使用 Compose TextMeasurer 精确测量并切片，桌面端与渲染字体/行高完全一致 */
object TextPaginator {

    fun paginate(
        text: String,
        paint: TextPaint,
        width: Int,
        firstHeight: Int,
        otherHeight: Int,
        spacingMult: Float,
    ): List<Pair<Int, Int>> {
        if (text.isEmpty() || width <= 0) return listOf(0 to 0)
        val charWidth = (paint.textSize * 0.9f).coerceAtLeast(6f)
        val maxChars = (width / charWidth).toInt().coerceAtLeast(1)
        val lh = ceil(paint.textSize * spacingMult).toInt().coerceAtLeast(1)
        val pages = ArrayList<Pair<Int, Int>>()
        var start = 0
        while (start < text.length) {
            val limit = if (pages.isEmpty()) firstHeight else otherHeight
            val linesFit = (limit / lh).coerceAtLeast(1)
            val end = (start + linesFit * maxChars).coerceAtMost(text.length)
            pages.add(start to end)
            start = end
        }
        return pages.ifEmpty { listOf(0 to text.length) }
    }

    internal fun paginateWithMeasurer(
        text: String,
        measurer: TextMeasurer,
        style: TextStyle,
        widthPx: Int,
        firstHeightPx: Int,
        otherHeightPx: Int,
    ): List<Pair<Int, Int>> {
        if (text.isEmpty() || widthPx <= 0) return listOf(0 to 0)
        val layout = measurer.measure(
            text = AnnotatedString(text),
            style = style,
            constraints = Constraints(maxWidth = widthPx.coerceAtLeast(1)),
        )
        val pages = ArrayList<Pair<Int, Int>>()
        val total = layout.lineCount
        var line = 0
        while (line < total) {
            val limit = (if (pages.isEmpty()) firstHeightPx else otherHeightPx).toFloat()
            val top = layout.getLineTop(line)
            var end = line
            while (end < total && (layout.getLineBottom(end) - top) <= limit) {
                end++
            }
            if (end == line) end = line + 1
            val from = layout.getLineStart(line).coerceIn(0, text.length)
            val to = layout.getLineEnd(end - 1, visibleEnd = false).coerceIn(from, text.length)
            pages.add(from to to)
            line = end
        }
        return pages.ifEmpty { listOf(0 to text.length) }
    }

    /** 段落整理：按行拆段，去掉空行，可选首行缩进（插图标记行不加缩进） */
    fun normalize(text: String, indent: Boolean): String {
        val sb = StringBuilder()
        text.split("\n").forEach { raw ->
            val p = raw.trim()
            if (p.isNotEmpty()) {
                if (sb.isNotEmpty()) sb.append('\n')
                if (indent && !p.startsWith("<!--image-->")) sb.append("\u3000\u3000")
                sb.append(p)
            }
        }
        return sb.toString()
    }

    internal fun paginateBlocksWithMeasurer(
        text: String,
        measurer: TextMeasurer,
        style: TextStyle,
        widthPx: Int,
        firstHeightPx: Int,
        otherHeightPx: Int,
    ): List<PageSlice> {
        if (text.isBlank() || widthPx <= 0) return listOf(PageSlice.Text("", true))
        val imgRegex = Regex("<!--image-->([\\s\\S]*?)<!--image-->")
        val matches = imgRegex.findAll(text).toList()
        if (matches.isEmpty()) {
            val ranges = paginateWithMeasurer(text, measurer, style, widthPx, firstHeightPx, otherHeightPx)
            return ranges.mapIndexed { i, (from, to) ->
                val slice = text.substring(from.coerceIn(0, text.length), to.coerceIn(from, text.length)).trim('\n')
                PageSlice.Text(slice, i == 0)
            }
        }

        val slices = ArrayList<PageSlice>()
        var lastIdx = 0
        var isFirst = true

        for (match in matches) {
            val textBefore = text.substring(lastIdx, match.range.first).trim()
            if (textBefore.isNotEmpty()) {
                val fH = if (isFirst) firstHeightPx else otherHeightPx
                val ranges = paginateWithMeasurer(textBefore, measurer, style, widthPx, fH, otherHeightPx)
                for ((from, to) in ranges) {
                    val slice = textBefore.substring(from.coerceIn(0, textBefore.length), to.coerceIn(from, textBefore.length)).trim('\n')
                    slices.add(PageSlice.Text(slice, isFirst))
                    isFirst = false
                }
            }
            val imgUrl = match.groupValues[1].trim()
            if (imgUrl.isNotEmpty()) {
                slices.add(PageSlice.Image(imgUrl))
                isFirst = false
            }
            lastIdx = match.range.last + 1
        }

        if (lastIdx < text.length) {
            val remaining = text.substring(lastIdx).trim()
            if (remaining.isNotEmpty()) {
                val fH = if (isFirst) firstHeightPx else otherHeightPx
                val ranges = paginateWithMeasurer(remaining, measurer, style, widthPx, fH, otherHeightPx)
                for ((from, to) in ranges) {
                    val slice = remaining.substring(from.coerceIn(0, remaining.length), to.coerceIn(from, remaining.length)).trim('\n')
                    slices.add(PageSlice.Text(slice, isFirst))
                    isFirst = false
                }
            }
        }

        return slices.ifEmpty { listOf(PageSlice.Text("", true)) }
    }
}

/**
 * 桌面端原生 Compose 分页阅读区：使用 TextMeasurer 精准分页 + Text 原生绘制正文，
 * 避免 AndroidView/StaticLayout 空实现导致的章节空白问题。
 */
@Composable
fun PagedChapter(
    bodyText: String,
    title: String,
    prefs: ReaderPrefs,
    colors: ReaderTheme,
    modifier: Modifier = Modifier,
    initialPage: Int = 0,
    hasNextChapter: Boolean,
    onPagerReady: (ReaderPagerHandle, Int) -> Unit,
    onPageChanged: (Int) -> Unit,
    onNextChapter: () -> Unit,
    onImageClick: (String) -> Unit = {},
    onPagesContent: (List<String>) -> Unit = {},
    onCenterTap: () -> Unit = {},
) {
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val wPx = with(density) { maxWidth.toPx() }.toInt()
        val hPx = with(density) { maxHeight.toPx() }.toInt()
        val textMeasurer = rememberTextMeasurer()

        val themeStyle = LocalAppThemeStyle.current
        val readerFontFamily = if (themeStyle == AppThemeStyle.MiuiX) MiSansFontFamily else GoogleSansFontFamily

        val bodyStyle = remember(prefs.fontSize, prefs.lineHeight, colors.text, readerFontFamily) {
            TextStyle(
                fontFamily = readerFontFamily,
                fontSize = prefs.fontSize.sp,
                lineHeight = (prefs.fontSize * prefs.lineHeight).sp,
                color = colors.text,
            )
        }
        val titleStyle = remember(prefs.fontSize, colors.text, readerFontFamily) {
            TextStyle(
                fontFamily = readerFontFamily,
                fontSize = (prefs.fontSize + 3).sp,
                lineHeight = ((prefs.fontSize + 3) * 1.3f).sp,
                fontWeight = FontWeight.Bold,
                color = colors.text,
            )
        }
        val gapDp = 22.dp
        val gapPx = with(density) { gapDp.toPx() }.toInt()
        val bottomPadPx = with(density) { 4.dp.toPx() }.toInt()

        val titleHPx = remember(title, wPx, titleStyle, gapPx) {
            if (title.isBlank() || wPx <= 0) 0
            else textMeasurer.measure(
                text = AnnotatedString(title),
                style = titleStyle,
                constraints = Constraints(maxWidth = wPx.coerceAtLeast(1)),
            ).size.height + gapPx
        }

        val pages = remember(bodyText, wPx, hPx, bodyStyle, titleHPx, bottomPadPx, density.fontScale) {
            if (bodyText.isBlank() || wPx <= 0 || hPx <= 0) {
                listOf(PageSlice.Text("", true))
            } else {
                TextPaginator.paginateBlocksWithMeasurer(
                    text = bodyText,
                    measurer = textMeasurer,
                    style = bodyStyle,
                    widthPx = wPx,
                    firstHeightPx = (hPx - titleHPx - bottomPadPx).coerceAtLeast(60),
                    otherHeightPx = (hPx - bottomPadPx).coerceAtLeast(60),
                )
            }
        }

        val einkMode = LocalEinkMode.current
        val isMangaRtl = prefs.pageMode == PAGE_MODE_MANGA

        key(wPx, hPx, bodyText, title, isMangaRtl, prefs.fontSize, prefs.lineHeight, density.fontScale) {
            val pager = rememberPagerState(initialPage = initialPage.coerceIn(0, pages.lastIndex)) {
                pages.size + if (hasNextChapter) 1 else 0
            }
            val reportPage = rememberUpdatedState(onPageChanged)
            val nextChapter = rememberUpdatedState(onNextChapter)
            LaunchedEffect(pager, pages.size, hasNextChapter) {
                onPagerReady(PagerStateHandle(pager), pages.size)
                onPagesContent(pages.map { if (it is PageSlice.Text) it.content else "" })
                snapshotFlow { pager.settledPage }.collect { page ->
                    if (hasNextChapter && page == pages.size) {
                        nextChapter.value()
                    } else {
                        reportPage.value(page.coerceIn(0, pages.lastIndex))
                    }
                }
            }

            HorizontalPager(
                state = pager,
                reverseLayout = isMangaRtl,
                flingBehavior = PagerDefaults.flingBehavior(
                    pager,
                    pagerSnapDistance = PagerSnapDistance.atMost(1),
                    snapAnimationSpec = spring(
                        dampingRatio = 0.92f,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                ),
                beyondViewportPageCount = 1,
                modifier = Modifier.fillMaxSize(),
            ) { i ->
                val page = pages.getOrNull(i)
                Box(
                    Modifier
                        .fillMaxSize()
                        .then(
                            if (einkMode) Modifier
                            else Modifier.pageTurnEffect(
                                pagerState = pager,
                                page = i,
                                pageMode = prefs.pageMode,
                                bgColor = colors.bg,
                            )
                        )
                ) {
                    when (page) {
                        is PageSlice.Text -> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                if (page.showTitle && title.isNotBlank()) {
                                    Text(
                                        text = title,
                                        style = titleStyle,
                                        modifier = Modifier.padding(bottom = gapDp),
                                    )
                                }
                                Text(
                                    text = page.content,
                                    style = bodyStyle,
                                )
                            }
                        }
                        is PageSlice.Image -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 8.dp, vertical = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(LocalContext.current)
                                        .data(page.url.trim())
                                        .addHeader("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/122.0.0.0 Mobile Safari/537.36")
                                        .addHeader("Referer", imageReferer(page.url))
                                        .crossfade(!einkMode)
                                        .build(),
                                    contentDescription = "插图",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onImageClick(page.url) },
                                )
                            }
                        }
                        null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("下一章", color = colors.text.copy(alpha = 0.55f))
                        }
                    }
                }
            }
        }
    }
}

/**
 * 翻书动画修饰符：
 * - PAGE_MODE_SLIDE (1): 原生左右平推
 * - PAGE_MODE_MANGA (2): 日漫翻书（配合 reverseLayout = true 从右向左翻，带书脊阴影与轻微纸张景深）
 * - PAGE_MODE_CURL (3): 仿真翻书（3D 书脊翻折 + 下层投射阴影）
 */
fun Modifier.pageTurnEffect(
    pagerState: PagerState,
    page: Int,
    pageMode: Int,
    bgColor: Color,
): Modifier = when (pageMode) {
    PAGE_MODE_CURL -> {
        val pageOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
        this
            .zIndex(if (pageOffset >= 0f) 1f - pageOffset.coerceIn(0f, 1f) else 0f)
            .background(bgColor)
            .graphicsLayer {
                when {
                    pageOffset < -1f || pageOffset > 1f -> alpha = 0f
                    pageOffset >= 0f -> translationX = 0f
                    else -> translationX = pageOffset * size.width
                }
            }
            .drawWithContent {
                drawContent()
                if (pageOffset in 0.001f..1f) {
                    val edgeWidth = (size.width * 0.05f).coerceAtLeast(12f)
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.28f)),
                            startX = (size.width - edgeWidth).coerceAtLeast(0f),
                            endX = size.width,
                        ),
                        topLeft = Offset((size.width - edgeWidth).coerceAtLeast(0f), 0f),
                        size = Size(edgeWidth, size.height),
                    )
                } else if (pageOffset in -1f..-0.001f) {
                    val progress = (-pageOffset).coerceIn(0f, 1f)
                    drawRect(color = Color.Black.copy(alpha = 0.25f * progress))
                }
            }
    }

    PAGE_MODE_MANGA -> {
        val pageOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
        this
            .graphicsLayer {
                if (pageOffset in 0f..1f) {
                    val scale = 1f - 0.035f * pageOffset
                    scaleX = scale
                    scaleY = scale
                    alpha = 1f - 0.12f * pageOffset
                }
            }
            .drawWithContent {
                drawContent()
                if (pageOffset in 0.001f..1f) {
                    val spineW = (size.width * 0.06f).coerceAtLeast(12f)
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.20f * pageOffset)),
                            startX = (size.width - spineW).coerceAtLeast(0f),
                            endX = size.width,
                        ),
                        topLeft = Offset((size.width - spineW).coerceAtLeast(0f), 0f),
                        size = Size(spineW, size.height),
                    )
                }
            }
    }

    else -> this
}

/**
 * 翻页方式多选项（支持 4 种以上模式自适应换行，避免窄弹窗溢出）
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> PageTurnModeGrid(
    items: List<Pair<T, String>>,
    selectedItem: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isMiuix = LocalAppThemeStyle.current == AppThemeStyle.MiuiX
    val isMd2 = LocalMd2Mode.current
    val outerShape = if (isMd2) RoundedCornerShape(4.dp) else RoundedCornerShape(16.dp)
    val itemShape = if (isMd2) RoundedCornerShape(2.dp) else RoundedCornerShape(12.dp)
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .clip(outerShape)
            .background(
                if (isMd2) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f)
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
            )
            .then(
                if (isMd2) Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, outerShape)
                else Modifier
            )
            .padding(if (isMd2) 3.dp else 4.dp),
        horizontalArrangement = Arrangement.spacedBy(if (isMd2) 3.dp else 4.dp),
        verticalArrangement = Arrangement.spacedBy(if (isMd2) 3.dp else 4.dp),
        maxItemsInEachRow = 4,
    ) {
        items.forEach { (key, label) ->
            val isSelected = selectedItem == key
            val pillBg = when {
                !isSelected -> Color.Transparent
                isMiuix -> MaterialTheme.colorScheme.surface
                else -> MaterialTheme.colorScheme.primary
            }
            val textColor = when {
                isSelected && isMiuix -> MaterialTheme.colorScheme.primary
                isSelected -> MaterialTheme.colorScheme.onPrimary
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(itemShape)
                    .then(
                        if (isSelected && isMiuix) {
                            Modifier.shadow(1.5.dp, itemShape)
                        } else Modifier
                    )
                    .background(pillBg)
                    .clickable { onSelect(key) }
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = textColor,
                    maxLines = 1,
                )
            }
        }
    }
}

internal fun renderImagePageToBitmap(
    url: String,
    headers: Map<String, String>,
    width: Int,
    height: Int,
    bgColorInt: Int,
    textColorInt: Int,
    paddingX: Float,
    paddingY: Float,
    cornerRadiusPx: Float,
    placeholderText: String,
    failedText: String,
    imageLoader: CurlBitmapLoader,
    onImageReady: () -> Unit,
): android.graphics.Bitmap? {
    if (width <= 0 || height <= 0) return null
    val pageBmp = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = Canvas(pageBmp)
    canvas.drawColor(bgColorInt)

    val clean = url.trim()
    val loaded = imageLoader.getCached(clean, width, height)
    if (loaded != null && !loaded.isRecycled) {
        val availW = (width - paddingX * 2f).coerceAtLeast(1f)
        val availH = (height - paddingY * 2f).coerceAtLeast(1f)
        val scale = minOf(availW / loaded.width.coerceAtLeast(1), availH / loaded.height.coerceAtLeast(1))
        val drawW = loaded.width * scale
        val drawH = loaded.height * scale
        val left = (width - drawW) * 0.5f
        val top = (height - drawH) * 0.5f
        val dst = android.graphics.RectF(left, top, left + drawW, top + drawH)
        val imgPaint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG or android.graphics.Paint.ANTI_ALIAS_FLAG)
        if (cornerRadiusPx > 0.5f) {
            val path = android.graphics.Path().apply {
                addRoundRect(dst, cornerRadiusPx, cornerRadiusPx, android.graphics.Path.Direction.CW)
            }
            canvas.save()
            canvas.clipPath(path)
            canvas.drawBitmap(loaded, null, dst, imgPaint)
            canvas.restore()
        } else {
            canvas.drawBitmap(loaded, null, dst, imgPaint)
        }
        return pageBmp
    }

    val isFailed = imageLoader.isFailed(clean, width, height)
    if (!isFailed) {
        imageLoader.request(clean, width, height, headers, onImageReady)
    }
    val msg = if (isFailed) failedText else placeholderText
    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = textColorInt
        alpha = 155
        textSize = (width * 0.036f).coerceIn(28f, 44f)
        textAlign = android.graphics.Paint.Align.CENTER
    }
    canvas.drawText(msg, width * 0.5f, height * 0.5f, p)
    return pageBmp
}

internal class CurlBitmapLoader(
    private val context: Context,
    private val scope: kotlinx.coroutines.CoroutineScope,
    maxEntries: Int = 10,
) {
    private val cache = object : android.util.LruCache<String, android.graphics.Bitmap>(maxEntries) {}
    private val inFlight = java.util.Collections.synchronizedSet(HashSet<String>())
    private val failed = java.util.Collections.synchronizedSet(HashSet<String>())

    private fun keyOf(url: String, w: Int, h: Int): String = "$url|${w}x$h"

    fun getCached(url: String, width: Int, height: Int): android.graphics.Bitmap? {
        val clean = url.trim()
        if (clean.isEmpty() || width <= 0 || height <= 0) return null
        val key = keyOf(clean, width, height)
        val bmp = cache.get(key) ?: return null
        return if (bmp.isRecycled) {
            cache.remove(key)
            null
        } else {
            bmp
        }
    }

    fun isFailed(url: String, width: Int, height: Int): Boolean =
        failed.contains(keyOf(url.trim(), width, height))

    fun retry(url: String, width: Int, height: Int, headers: Map<String, String>, onReady: () -> Unit) {
        failed.remove(keyOf(url.trim(), width, height))
        request(url, width, height, headers, onReady)
    }

    fun request(
        url: String,
        width: Int,
        height: Int,
        headers: Map<String, String>,
        onReady: () -> Unit,
    ) {
        val clean = url.trim()
        if (clean.isEmpty() || width <= 0 || height <= 0) return
        val key = keyOf(clean, width, height)
        if (getCached(clean, width, height) != null || failed.contains(key)) return
        if (!inFlight.add(key)) return

        scope.launch {
            try {
                val reqBuilder = if (headers.isEmpty()) {
                    ImageRequest.Builder(context)
                        .data(clean)
                        .addHeader(
                            "User-Agent",
                            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/122.0.0.0 Mobile Safari/537.36",
                        )
                        .apply {
                            val ref = imageReferer(clean)
                            if (ref.isNotBlank()) addHeader("Referer", ref)
                        }
                } else {
                    ComicImages.pageRequest(context, clean, headers)
                }
                val request = reqBuilder
                    .size(width.coerceAtLeast(1), height.coerceAtLeast(1))
                    .scale(coil.size.Scale.FIT)
                    .allowHardware(false)
                    .build()

                val result = ComicImages.loader(context).execute(request)
                val drawable = (result as? coil.request.SuccessResult)?.drawable
                val bmp = drawableToSoftwareBitmap(drawable)
                if (bmp != null && !bmp.isRecycled) {
                    failed.remove(key)
                    cache.put(key, bmp)
                } else {
                    failed.add(key)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Throwable) {
                failed.add(key)
            } finally {
                inFlight.remove(key)
            }
            onReady()
        }
    }

    private fun drawableToSoftwareBitmap(drawable: android.graphics.drawable.Drawable?): android.graphics.Bitmap? {
        if (drawable == null) return null
        if (drawable is android.graphics.drawable.BitmapDrawable) {
            val b = drawable.bitmap
            if (b != null && !b.isRecycled) {
                if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O ||
                    b.config != android.graphics.Bitmap.Config.HARDWARE
                ) {
                    return b
                }
                return b.copy(android.graphics.Bitmap.Config.ARGB_8888, false)
            }
        }
        val w = drawable.intrinsicWidth.coerceAtLeast(1)
        val h = drawable.intrinsicHeight.coerceAtLeast(1)
        val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, w, h)
        drawable.draw(canvas)
        return bmp
    }
}
