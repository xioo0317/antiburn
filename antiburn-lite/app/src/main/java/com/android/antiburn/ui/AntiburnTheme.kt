package com.android.antiburn.ui

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowInsetsControllerCompat
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

/**
 * 全局主题入口 —— 与 KernelSU `theme/MiuixTheme.kt` 同构。
 *
 * 用 Miuix 上游的 [ThemeController] 统一驱动深浅色与莫奈取色：
 * - 普通三态走 lightColorScheme / darkColorScheme；
 * - 莫奈三态走 Miuix 内置的 platformDynamicColors（Android 12+ 从壁纸取种子色），
 *   不需要额外的 materialkolor 依赖；
 * - AMOLED 在莫奈深色基础上由 Miuix 的主题控制器处理，这里只负责映射模式。
 *
 * 同时把状态栏/导航栏图标颜色跟随明暗，避免深色下状态栏图标看不清。
 */
@Composable
fun AntiburnTheme(colorMode: ColorMode, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val dark = colorMode.isDark || (colorMode.isSystem && systemDark)

    val schemeMode = when (colorMode) {
        ColorMode.SYSTEM -> ColorSchemeMode.System
        ColorMode.LIGHT -> ColorSchemeMode.Light
        ColorMode.DARK -> ColorSchemeMode.Dark
        ColorMode.MONET_SYSTEM -> ColorSchemeMode.MonetSystem
        ColorMode.MONET_LIGHT -> ColorSchemeMode.MonetLight
        ColorMode.MONET_DARK, ColorMode.DARK_AMOLED -> ColorSchemeMode.MonetDark
    }

    val controller = remember(colorMode, dark) {
        ThemeController(
            colorSchemeMode = schemeMode,
            isDark = dark,
        )
    }

    // 状态栏 / 导航条图标明暗跟随主题（KSU MiuixKernelSUTheme 里的 LaunchedEffect）。
    androidx.compose.runtime.LaunchedEffect(dark) {
        val window = (context as? Activity)?.window ?: return@LaunchedEffect
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }

    MiuixTheme(controller = controller) {
        content()
    }
}
