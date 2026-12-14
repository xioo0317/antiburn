package com.android.antiburn.ui.miuix

import androidx.compose.runtime.Composable
import com.android.antiburn.ui.AbCatalog
import com.android.antiburn.ui.AbUiActions
import com.android.antiburn.ui.AbUiState

/**
 * 快手设置页 · Miuix（MIUI）实现。
 *
 * 照 KSU 的 `SettingPagerMiuix` / `AppProfileConfigMiuix` 写法：
 * `SmallTitle` 分组标题 + `Card { SwitchPreference(...) }` 承载开关，
 * 开关数据仍来自 [AbCatalog.kuaishou]，改动统一回 [AbUiActions.onConfigChange]。
 */
@Composable
internal fun KuaishouSettingsMiuix(state: AbUiState, actions: AbUiActions) {
    MiuixSpecGroup(AbCatalog.kuaishou, state, actions)
}
