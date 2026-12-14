package com.android.antiburn.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.android.antiburn.ui.coui.CouiApp
import com.android.antiburn.ui.miuix.MiuixApp
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

/**
 * ===================== UI 总入口：双 UI 枚举分发 =====================
 *
 * 功能层（MainActivity.kt）唯一调用的函数。与 KernelSU `MainActivity` 一致：
 * 把当前 [UiMode] 通过 [LocalUiMode] 提供给整棵 Compose 树，顶层按枚举选框架，
 * 二级页面在各自 Screen 文件里再次按 [LocalUiMode] 分发到 Coui / Miuix 实现。
 *
 * 两套框架都需要 [MiuixTheme]：Coui 分支的首页工作卡片按要求使用 MIUI 组件库
 * （`top.yukonga.miuix.kmp.basic.Card`），组件在消费处要能读到 Miuix 的配色与文字样式。
 */
@Composable
fun AntiburnUi(state: AbUiState, actions: AbUiActions) {
    val dark = isSystemInDarkTheme()
    MiuixTheme(colors = if (dark) darkColorScheme() else lightColorScheme()) {
        CompositionLocalProvider(LocalUiMode provides state.uiMode) {
            when (state.uiMode) {
                UiMode.Coui -> CouiApp(state, actions, dark)
                UiMode.Miuix -> MiuixApp(state, actions, dark)
            }
        }
    }
}
