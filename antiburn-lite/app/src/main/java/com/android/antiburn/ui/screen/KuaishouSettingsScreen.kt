package com.android.antiburn.ui.screen

import androidx.compose.runtime.Composable
import com.android.antiburn.ui.AbUiActions
import com.android.antiburn.ui.AbUiState
import com.android.antiburn.ui.LocalUiMode
import com.android.antiburn.ui.UiMode
import com.android.antiburn.ui.coui.KuaishouSettingsCoui
import com.android.antiburn.ui.miuix.KuaishouSettingsMiuix

/**
 * 快手设置页二级页面的「枚举分发」入口。
 *
 * 仿 KernelSU `ui/screen/about/AboutScreen.kt`：状态与动作在入口收齐，
 * `when (LocalUiMode.current)` 只负责选实现，具体渲染各占一个文件：
 * [KuaishouSettingsCoui]（COUI / ColorOS）与 [KuaishouSettingsMiuix]（Miuix / MIUI）。
 */
@Composable
fun KuaishouSettingsScreen(state: AbUiState, actions: AbUiActions, dark: Boolean) {
    when (LocalUiMode.current) {
        UiMode.Coui -> KuaishouSettingsCoui(state, actions, dark)
        UiMode.Miuix -> KuaishouSettingsMiuix(state, actions)
    }
}
