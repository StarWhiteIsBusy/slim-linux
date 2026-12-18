@file:Suppress("unused")

package android.view

class Window {
    var statusBarColor: Int = 0
    var navigationBarColor: Int = 0
}

open class View(open val context: android.content.Context = android.content.Context()) {
    open val isInEditMode: Boolean = true
    open var width: Int = 1160
    open var height: Int = 780
    open var paddingLeft: Int = 0
    open var paddingTop: Int = 0
    open fun onDraw(canvas: android.graphics.Canvas) {}
    open fun invalidate() {}
}

object WindowManager {
    object LayoutParams {
        const val FLAG_KEEP_SCREEN_ON = 128
    }
}
