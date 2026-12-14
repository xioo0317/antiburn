package com.android.antiburn.ui.screen

import androidx.compose.runtime.Composable
import com.android.antiburn.ui.AbUiActions
import com.android.antiburn.ui.AbUiState
import com.android.antiburn.ui.LocalUiMode
import com.android.antiburn.ui.UiMode
import com.android.antiburn.ui.coui.CommonSubPageCoui
import com.android.antiburn.ui.miuix.CommonSubPageMiuix

/** 其余二级页面的统一枚举分发入口（关于 / 运行周期 / 注入 / 调试 / 说明 / 通用规格组）。 */
@Composable
fun CommonSubPage(
    page: String,
    state: AbUiState,
    actions: AbUiActions,
    dark: Boolean,
    openPage: (String) -> Unit,
) {
    when (LocalUiMode.current) {
        UiMode.Coui -> CommonSubPageCoui(page, state, actions, dark, openPage)
        UiMode.Miuix -> CommonSubPageMiuix(page, state, actions, openPage)
    }
}
