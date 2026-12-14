package com.android.antiburn.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.android.antiburn.ui.coui.CouiApp
import com.android.antiburn.ui.miuix.MiuixApp

/**
 * ===================== UI 总入口：双 UI 枚举分发 =====================
 *
 * 功能层（MainActivity.kt）唯一调用的函数。与 KernelSU `MainActivity` 一致：
 * 把当前 [UiMode] 与 [ColorMode] 通过 CompositionLocal 提供给整棵 Compose 树，
 * 顶层按枚举选框架，二级页面在各自 Screen 文件里再次按 [LocalUiMode] 分发。
 *
 * 主题配色交给 [AntiburnTheme]（Miuix ThemeController）：深浅色与莫奈取色
 * 由 ColorMode 统一驱动；Coui / Miuix 两分支只消费最终算出的 [dark] 布尔值。
 */
@Composable
fun AntiburnUi(state: AbUiState, actions: AbUiActions) {
    val systemDark = isSystemInDarkTheme()
    val dark = state.colorMode.isDark || (state.colorMode.isSystem && systemDark)

    AntiburnTheme(colorMode = state.colorMode) {
        // 界面缩放（照 KSU MainActivity 的 LocalDensity provides Density(...)）。
        val systemDensity = LocalDensity.current
        val density = remember(systemDensity, state.pageScale) {
            Density(systemDensity.density * state.pageScale, systemDensity.fontScale)
        }
        CompositionLocalProvider(
            LocalUiMode provides state.uiMode,
            LocalColorMode provides state.colorMode.value,
            LocalDensity provides density,
        ) {
            when (state.uiMode) {
                UiMode.Coui -> CouiApp(state, actions, dark)
                UiMode.Miuix -> MiuixApp(state, actions, dark)
            }
        }
    }
}
