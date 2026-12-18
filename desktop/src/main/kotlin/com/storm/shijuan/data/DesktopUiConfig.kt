package com.storm.shijuan.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt

/**
 * 桌面端全局界面缩放与字体缩放配置：持久化保存并在主窗口与设置页面之间实时同步。
 */
object DesktopUiConfig {
    const val MIN_SCALE = 0.65f
    const val MAX_SCALE = 1.60f
    const val MIN_FONT_SCALE = 0.70f
    const val MAX_FONT_SCALE = 1.60f
    private const val PREF_SCALE = "desktop_ui_scale"
    private const val PREF_FONT_SCALE = "desktop_font_scale"
    private const val PREF_AUTO_NARROW = "desktop_auto_narrow_scale"

    @Volatile
    private var prefs: SharedPreferences? = null

    private var _uiScale by mutableFloatStateOf(1.0f)
    val uiScale: Float
        get() = _uiScale

    private var _fontScale by mutableFloatStateOf(1.0f)
    val fontScale: Float
        get() = _fontScale

    private var _autoNarrowScale by mutableStateOf(true)
    val autoNarrowScale: Boolean
        get() = _autoNarrowScale

    fun init(context: Context) {
        val sp = context.getSharedPreferences("shijuan", Context.MODE_PRIVATE)
        prefs = sp
        _uiScale = normalizeScale(sp.getFloat(PREF_SCALE, 1.0f))
        _fontScale = normalizeFontScale(sp.getFloat(PREF_FONT_SCALE, 1.0f))
        _autoNarrowScale = sp.getBoolean(PREF_AUTO_NARROW, true)
    }

    fun normalizeScale(value: Float): Float {
        val clamped = value.coerceIn(MIN_SCALE, MAX_SCALE)
        return (clamped * 20f).roundToInt() / 20f
    }

    fun normalizeFontScale(value: Float): Float {
        val clamped = value.coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE)
        return (clamped * 20f).roundToInt() / 20f
    }

    fun setUiScale(value: Float) {
        val norm = normalizeScale(value)
        _uiScale = norm
        prefs?.edit()?.putFloat(PREF_SCALE, norm)?.apply()
    }

    fun resetUiScale() {
        setUiScale(1.0f)
    }

    fun setFontScale(value: Float) {
        val norm = normalizeFontScale(value)
        _fontScale = norm
        prefs?.edit()?.putFloat(PREF_FONT_SCALE, norm)?.apply()
    }

    fun resetFontScale() {
        setFontScale(1.0f)
    }

    fun setAutoNarrowScale(enabled: Boolean) {
        _autoNarrowScale = enabled
        prefs?.edit()?.putBoolean(PREF_AUTO_NARROW, enabled)?.apply()
    }
}
