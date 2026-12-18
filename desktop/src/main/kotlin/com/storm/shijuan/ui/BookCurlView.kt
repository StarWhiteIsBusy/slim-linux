@file:Suppress("unused", "UNUSED_PARAMETER")

package com.storm.shijuan.ui

import android.content.Context
import android.graphics.Bitmap
import android.view.View
import androidx.compose.foundation.pager.PagerState
import androidx.compose.ui.graphics.Color

interface ReaderPagerHandle {
    val isScrollInProgress: Boolean
    val settledPage: Int
    suspend fun scrollToPage(page: Int)
    suspend fun animateScrollToPage(page: Int)
}

class PagerStateHandle(private val state: PagerState) : ReaderPagerHandle {
    override val isScrollInProgress: Boolean get() = state.isScrollInProgress
    override val settledPage: Int get() = state.settledPage
    override suspend fun scrollToPage(page: Int) {
        state.scrollToPage(page)
    }
    override suspend fun animateScrollToPage(page: Int) {
        state.animateScrollToPage(page)
    }
}

class BookCurlView(override val context: Context) : View(context) {
    var pageCount: Int = 0
    var totalPages: Int = 0
    var hasNextChapterPlaceholder: Boolean = false
    var curlEnabled: Boolean = false
    var bgColorInt: Int = 0xFFFFFFFF.toInt()
    var currentPage: Int = 0
    var backgroundColorValue: Color = Color.White
    var pageBitmapProvider: ((pageIndex: Int, width: Int, height: Int) -> Bitmap?)? = null
    var onPageChanged: ((Int) -> Unit)? = null
    var onPageSettled: ((Int) -> Unit)? = null
    var onNextChapterRequested: (() -> Unit)? = null
    var onPrevChapterRequested: (() -> Unit)? = null
    var onTapCenter: (() -> Unit)? = null
    var onCenterTap: (() -> Unit)? = null
    var onDoubleTap: (() -> Unit)? = null
    var onMiddleTap: ((Int, Float) -> Unit)? = null
    var onEdgeReach: ((isNext: Boolean) -> Unit)? = null

    val pagerHandle: ReaderPagerHandle = object : ReaderPagerHandle {
        override val isScrollInProgress: Boolean = false
        override val settledPage: Int get() = currentPage
        override suspend fun scrollToPage(page: Int) { jumpToPage(page) }
        override suspend fun animateScrollToPage(page: Int) { animateToPage(page) }
    }

    fun setBgColor(color: Color) {
        backgroundColorValue = color
    }

    fun setBgColor(colorInt: Int) {
        bgColorInt = colorInt
        backgroundColorValue = Color(colorInt)
    }

    fun jumpToPage(page: Int) {
        val maxIdx = (maxOf(pageCount, totalPages) - 1).coerceAtLeast(0)
        currentPage = page.coerceIn(0, maxIdx)
        onPageChanged?.invoke(currentPage)
        onPageSettled?.invoke(currentPage)
    }

    fun animateToPage(page: Int) {
        jumpToPage(page)
    }

    fun invalidatePageCache() {}
    fun invalidatePages() {}
}
