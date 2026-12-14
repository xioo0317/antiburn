package com.android.antiburn.ui.coui

import androidx.compose.runtime.Composable
import com.android.antiburn.ui.AbCatalog
import com.android.antiburn.ui.AbUiActions
import com.android.antiburn.ui.AbUiState
import com.itos.coui.layout.CouiPageDefaults

/** 快手设置页 · COUI（ColorOS）实现：复用数据驱动目录 [AbCatalog.kuaishou]。 */
@Composable
internal fun KuaishouSettingsCoui(state: AbUiState, actions: AbUiActions, dark: Boolean) {
    SpecGroupView(
        group = AbCatalog.kuaishou,
        state = state,
        actions = actions,
        colors = CouiPageDefaults.themeColors(dark),
        dark = dark,
    )
}
