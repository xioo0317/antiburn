package com.android.antiburn.ui.miuix

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import com.android.antiburn.ui.LocalColorMode
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 从 KernelSU 提取的玻璃/液态玻璃组件在 Antiburn 侧的本地支撑。
 *
 * KSU 源码里 FloatingBottomBar / GlassListMenu / liquid 组件依赖三个 KSU 内部符号：
 * - `LocalPageBackdrop`：当前页面的 LayerBackdrop，供弹出菜单/底栏复用同一张模糊底图；
 * - `isInDarkTheme()`：按 ColorMode（含 MONET_*）判断深色，而不是只看系统；
 * - `rememberBlurBackdrop(enable)`：仅在支持 RuntimeShader（Android 12+）时创建 backdrop。
 *
 * 这里用本工程的 [LocalColorMode] 与 Miuix 主题色等价实现，组件源码本身原样保留。
 */

/** 页面级模糊底图，与 KSU `me.weishu.kernelsu.ui.util.LocalPageBackdrop` 等价。 */
val LocalPageBackdrop = compositionLocalOf<LayerBackdrop?> { null }

/**
 * 按本工程的 ColorMode 判断深色，与 KSU `theme.isInDarkTheme()` 等价。
 * 1/4=强制浅色，2/5/6=强制深色，其余（0/3 跟随系统）读系统设置。
 */
@Composable
@ReadOnlyComposable
fun isInDarkTheme(): Boolean = when (LocalColorMode.current) {
    1, 4 -> false
    2, 5, 6 -> true
    else -> isSystemInDarkTheme()
}

/**
 * 仅当开启模糊且设备支持 RuntimeShader 时创建 backdrop，与 KSU `rememberBlurBackdrop` 等价。
 * 不支持时返回 null，调用方据此降级为纯色（不会崩）。
 */
@Composable
fun rememberBlurBackdrop(enableBlur: Boolean): LayerBackdrop? {
    if (!enableBlur || !isRuntimeShaderSupported()) return null
    return rememberLayerBackdrop(backgroundColor = MiuixTheme.colorScheme.background)
}

/** 供 Coui 分支卡片等使用的背景色兜底（Miuix surface）。 */
@Composable
@ReadOnlyComposable
internal fun miuixSurface(): Color = MiuixTheme.colorScheme.surface
