package androidx.compose.ui.platform

import android.content.Context
import android.view.View
import androidx.compose.runtime.staticCompositionLocalOf

data class DesktopConfiguration(
    val screenWidthDp: Int = 1160,
    val screenHeightDp: Int = 780,
)

val LocalContext = staticCompositionLocalOf<Context> { Context() }
val LocalView = staticCompositionLocalOf<View> { View() }
val LocalConfiguration = staticCompositionLocalOf<DesktopConfiguration> { DesktopConfiguration() }
