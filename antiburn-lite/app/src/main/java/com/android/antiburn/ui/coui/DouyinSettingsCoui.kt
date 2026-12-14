package com.android.antiburn.ui.coui

import androidx.compose.runtime.Composable
import com.android.antiburn.ui.AbCatalog
import com.android.antiburn.ui.AbUiActions
import com.android.antiburn.ui.AbUiState
import com.itos.coui.layout.CouiPageDefaults

/** 抖音设置页 · COUI（ColorOS）实现。 */
@Composable
internal fun DouyinSettingsCoui(state: AbUiState, actions: AbUiActions, dark: Boolean) {
    SpecGroupView(
        group = AbCatalog.douyin,
        state = state,
        actions = actions,
        colors = CouiPageDefaults.themeColors(dark),
        dark = dark,
    )
}
