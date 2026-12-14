package com.android.antiburn.ui.screen

import androidx.compose.runtime.Composable
import com.android.antiburn.ui.AbUiActions
import com.android.antiburn.ui.AbUiState
import com.android.antiburn.ui.LocalUiMode
import com.android.antiburn.ui.UiMode
import com.android.antiburn.ui.coui.DouyinSettingsCoui
import com.android.antiburn.ui.miuix.DouyinSettingsMiuix

/**
 * 抖音设置页二级页面的「枚举分发」入口，与 [KuaishouSettingsScreen] 同构。
 * 一个二级页面两份实现文件：[DouyinSettingsCoui] / [DouyinSettingsMiuix]。
 */
@Composable
fun DouyinSettingsScreen(state: AbUiState, actions: AbUiActions, dark: Boolean) {
    when (LocalUiMode.current) {
        UiMode.Coui -> DouyinSettingsCoui(state, actions, dark)
        UiMode.Miuix -> DouyinSettingsMiuix(state, actions)
    }
}
