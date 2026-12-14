package com.android.antiburn.ui

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * 主题配色模式 —— 照搬 KernelSU `theme/Theme.kt` 的 ColorMode。
 *
 * 0..2 是普通配色（跟随系统 / 强制浅色 / 强制深色），
 * 3..5 是莫奈取色（Material You，从壁纸提取种子色），
 * 6 是 AMOLED 纯黑（在莫奈深色基础上把背景压成纯黑）。
 * 用 value 持久化而不是枚举序号，避免升级插入新值后串色。
 */
enum class ColorMode(val value: Int) {
    SYSTEM(0),
    LIGHT(1),
    DARK(2),
    MONET_SYSTEM(3),
    MONET_LIGHT(4),
    MONET_DARK(5),
    DARK_AMOLED(6);

    companion object {
        fun fromValue(value: Int): ColorMode = entries.find { it.value == value } ?: SYSTEM
    }

    val isSystem: Boolean get() = value == 0 || value == 3
    val isDark: Boolean get() = value == 2 || value == 5 || value == 6
    val isAmoled: Boolean get() = value == 6
    val isMonet: Boolean get() = value >= 3

    /** 关掉莫奈：莫奈三态退回对应普通三态。 */
    fun toNonMonetMode(): ColorMode = when (this) {
        MONET_SYSTEM -> SYSTEM
        MONET_LIGHT -> LIGHT
        MONET_DARK, DARK_AMOLED -> DARK
        else -> this
    }

    /** 打开莫奈：普通三态升到莫奈三态。 */
    fun toMonetMode(): ColorMode = when (this) {
        SYSTEM -> MONET_SYSTEM
        LIGHT -> MONET_LIGHT
        DARK -> DARK
        else -> this
    }
}

/** 当前 ColorMode 供整棵 Compose 树读取（MiuixBlurSupport.isInDarkTheme 依赖）。 */
val LocalColorMode = staticCompositionLocalOf { ColorMode.SYSTEM.value }

/** 主题模式持久化。与 [UiModeStore] 同库不同键，不进 antiburn.conf（Hook 侧零影响）。 */
object ThemeStore {
    private const val PREF = "antiburn_ui"
    private const val KEY_COLOR_MODE = "color_mode"
    private const val KEY_ENABLE_BLUR = "enable_blur"
    private const val KEY_FLOATING_BOTTOM_BAR = "floating_bottom_bar"
    private const val KEY_PAGE_SCALE = "page_scale"

    fun getColorMode(context: Context): ColorMode =
        ColorMode.fromValue(
            context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getInt(KEY_COLOR_MODE, ColorMode.SYSTEM.value)
        )

    fun setColorMode(context: Context, mode: ColorMode) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit().putInt(KEY_COLOR_MODE, mode.value).apply()
    }

    /** 模糊/液态玻璃开关，默认开启（设备不支持 RuntimeShader 时自动降级为纯色）。 */
    fun getEnableBlur(context: Context): Boolean =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLE_BLUR, true)

    fun setEnableBlur(context: Context, enable: Boolean) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLE_BLUR, enable).apply()
    }

    /** 悬浮底栏样式：false=普通玻璃底栏（KSU 默认），true=液态玻璃悬浮底栏（iOS 风格）。 */
    fun getEnableFloatingBottomBar(context: Context): Boolean =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .getBoolean(KEY_FLOATING_BOTTOM_BAR, false)

    fun setEnableFloatingBottomBar(context: Context, enable: Boolean) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_FLOATING_BOTTOM_BAR, enable).apply()
    }

    /** 界面缩放比例（0.8f..1.1f，默认 1f），照 KSU page_scale。 */
    fun getPageScale(context: Context): Float =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .getFloat(KEY_PAGE_SCALE, 1f)

    fun setPageScale(context: Context, scale: Float) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit().putFloat(KEY_PAGE_SCALE, scale).apply()
    }
}
