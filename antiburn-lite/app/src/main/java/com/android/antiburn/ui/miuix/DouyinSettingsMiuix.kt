package com.android.antiburn.ui.miuix

import androidx.compose.runtime.Composable
import com.android.antiburn.ui.AbCatalog
import com.android.antiburn.ui.AbUiActions
import com.android.antiburn.ui.AbUiState

/** 抖音设置页 · Miuix（MIUI）实现，KSU 的 Card + SwitchPreference 结构。 */
@Composable
internal fun DouyinSettingsMiuix(state: AbUiState, actions: AbUiActions) {
    MiuixSpecGroup(AbCatalog.douyin, state, actions)
}
