package com.android.antiburn.ui.screen

import androidx.compose.runtime.Composable
import com.android.antiburn.ui.AbUiActions
import com.android.antiburn.ui.AbUiState
import com.android.antiburn.ui.LocalUiMode
import com.android.antiburn.ui.UiMode
import com.android.antiburn.ui.coui.ThemeSettingsCoui
import com.android.antiburn.ui.miuix.ThemeSettingsMiuix

/**
 * 主题设置（双 UI 切换）的分发入口。
 *
 * KernelSU 把「界面风格」下拉放在设置页 `SettingPagerMiuix` 的一张 Card 里；
 * 本项目按二级页面架构拆成独立页，但 MIUI 侧的写法与 KSU 相同
 * （Card + 下拉偏好 + ArrowPreference），见 [ThemeSettingsMiuix]。
 */
@Composable
fun ThemeSettingsScreen(state: AbUiState, actions: AbUiActions, dark: Boolean) {
    when (LocalUiMode.current) {
        UiMode.Coui -> ThemeSettingsCoui(state, actions, dark)
        UiMode.Miuix -> ThemeSettingsMiuix(state, actions)
    }
}
