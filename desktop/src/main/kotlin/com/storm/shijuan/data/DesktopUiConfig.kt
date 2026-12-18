package com.storm.shijuan.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt

/**
 * 桌面端模拟设备尺寸预设（支持手机与平板）。
 */
data class SimDevicePreset(
    val id: String,
    val label: String,
    val category: String,
    val width: Int,
    val height: Int,
)

/**
 * 桌面端全局界面缩放、字体缩放与 Win+F 三档窗口切换配置：
 * 持久化保存并在主窗口、设置页面与 Niri 快捷键脚本之间实时同步。
 */
object DesktopUiConfig {
    const val MIN_SCALE = 0.65f
    const val MAX_SCALE = 1.60f
    const val MIN_FONT_SCALE = 0.70f
    const val MAX_FONT_SCALE = 1.60f

    const val MIN_SIM_WIDTH = 280
    const val MAX_SIM_WIDTH = 2400
    const val MIN_SIM_HEIGHT = 400
    const val MAX_SIM_HEIGHT = 1600
    const val CUSTOM_PRESET_ID = "custom"

    val SIM_DEVICE_PRESETS: List<SimDevicePreset> = listOf(
        SimDevicePreset("phone_compact", "小屏手机", "手机", 375, 812),
        SimDevicePreset("phone_standard", "标准手机", "手机", 412, 915),
        SimDevicePreset("phone_large", "大屏手机", "手机", 440, 956),
        SimDevicePreset("tablet_portrait", "竖屏平板", "平板", 768, 1024),
        SimDevicePreset("tablet_landscape", "横屏平板", "平板", 1080, 760),
        SimDevicePreset("tablet_large", "大屏平板", "平板", 1180, 820),
    )

    private const val PREF_SCALE = "desktop_ui_scale"
    private const val PREF_FONT_SCALE = "desktop_font_scale"
    private const val PREF_AUTO_NARROW = "desktop_auto_narrow_scale"
    private const val PREF_WIN_F_CYCLE = "desktop_win_f_cycle_enabled"
    private const val PREF_SIM_PRESET = "desktop_sim_preset"
    private const val PREF_SIM_WIDTH = "desktop_sim_width"
    private const val PREF_SIM_HEIGHT = "desktop_sim_height"

    @Volatile
    private var prefs: SharedPreferences? = null

    /** 由主窗口注册：当用户在设置中点「保存并应用」时立即切换到模拟尺寸。 */
    @Volatile
    var onApplySimWindowMode: (() -> Unit)? = null

    private var _uiScale by mutableFloatStateOf(1.0f)
    val uiScale: Float
        get() = _uiScale

    private var _fontScale by mutableFloatStateOf(1.0f)
    val fontScale: Float
        get() = _fontScale

    private var _autoNarrowScale by mutableStateOf(true)
    val autoNarrowScale: Boolean
        get() = _autoNarrowScale

    private var _winFCycleEnabled by mutableStateOf(true)
    val winFCycleEnabled: Boolean
        get() = _winFCycleEnabled

    private var _simPreset by mutableStateOf("phone_standard")
    val simPreset: String
        get() = _simPreset

    private var _simWidth by mutableIntStateOf(412)
    val simWidth: Int
        get() = _simWidth

    private var _simHeight by mutableIntStateOf(915)
    val simHeight: Int
        get() = _simHeight

    fun init(context: Context) {
        val sp = context.getSharedPreferences("shijuan", Context.MODE_PRIVATE)
        prefs = sp
        _uiScale = normalizeScale(sp.getFloat(PREF_SCALE, 1.0f))
        _fontScale = normalizeFontScale(sp.getFloat(PREF_FONT_SCALE, 1.0f))
        _autoNarrowScale = sp.getBoolean(PREF_AUTO_NARROW, true)
        _winFCycleEnabled = sp.getBoolean(PREF_WIN_F_CYCLE, true)
        val savedPreset = sp.getString(PREF_SIM_PRESET, "phone_standard") ?: "phone_standard"
        val matched = SIM_DEVICE_PRESETS.firstOrNull { it.id == savedPreset }
        if (matched != null) {
            _simPreset = matched.id
            _simWidth = matched.width
            _simHeight = matched.height
        } else {
            _simPreset = CUSTOM_PRESET_ID
            _simWidth = sp.getInt(PREF_SIM_WIDTH, 412).coerceIn(MIN_SIM_WIDTH, MAX_SIM_WIDTH)
            _simHeight = sp.getInt(PREF_SIM_HEIGHT, 915).coerceIn(MIN_SIM_HEIGHT, MAX_SIM_HEIGHT)
        }
        // 确保首次启动时也将默认键写入 shijuan.json，供外部脚本读取
        if (!sp.contains(PREF_WIN_F_CYCLE) || !sp.contains(PREF_SIM_WIDTH) || !sp.contains(PREF_SIM_HEIGHT)) {
            sp.edit()
                .putBoolean(PREF_WIN_F_CYCLE, _winFCycleEnabled)
                .putString(PREF_SIM_PRESET, _simPreset)
                .putInt(PREF_SIM_WIDTH, _simWidth)
                .putInt(PREF_SIM_HEIGHT, _simHeight)
                .apply()
        }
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

    fun setWinFCycleEnabled(enabled: Boolean) {
        _winFCycleEnabled = enabled
        prefs?.edit()?.putBoolean(PREF_WIN_F_CYCLE, enabled)?.apply()
    }

    fun selectSimPreset(preset: SimDevicePreset) {
        _simPreset = preset.id
        _simWidth = preset.width
        _simHeight = preset.height
        prefs?.edit()
            ?.putString(PREF_SIM_PRESET, preset.id)
            ?.putInt(PREF_SIM_WIDTH, preset.width)
            ?.putInt(PREF_SIM_HEIGHT, preset.height)
            ?.apply()
    }

    fun setCustomSimSize(width: Int, height: Int) {
        val w = width.coerceIn(MIN_SIM_WIDTH, MAX_SIM_WIDTH)
        val h = height.coerceIn(MIN_SIM_HEIGHT, MAX_SIM_HEIGHT)
        val matched = SIM_DEVICE_PRESETS.firstOrNull { it.width == w && it.height == h }
        val presetId = matched?.id ?: CUSTOM_PRESET_ID
        _simPreset = presetId
        _simWidth = w
        _simHeight = h
        prefs?.edit()
            ?.putString(PREF_SIM_PRESET, presetId)
            ?.putInt(PREF_SIM_WIDTH, w)
            ?.putInt(PREF_SIM_HEIGHT, h)
            ?.apply()
    }

    fun simSizeDisplayText(): String {
        val preset = SIM_DEVICE_PRESETS.firstOrNull { it.id == _simPreset }
        val label = preset?.label ?: if (_simWidth >= 600) "自定义平板" else "自定义手机"
        return "$label ($_simWidth × $_simHeight)"
    }
}
