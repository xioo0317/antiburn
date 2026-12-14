package com.android.antiburn.ui.screen

import androidx.compose.runtime.Composable
import com.android.antiburn.ui.AbPage
import com.android.antiburn.ui.AbUiActions
import com.android.antiburn.ui.AbUiState

/**
 * 二级页面总分发（page key → 页面）。
 *
 * 与 KernelSU 的 `NavDisplay` 路由一致：这里只按 key 找到页面，页面内部再按
 * [com.android.antiburn.ui.LocalUiMode] 做「枚举分发」到 Coui / Miuix 两套实现。
 * 也就是说新增一个二级页 = 1 个分发文件 + 2 个实现文件（一个页面两份文件）。
 */
@Composable
fun AbSubPage(
    page: String,
    state: AbUiState,
    actions: AbUiActions,
    dark: Boolean,
    openPage: (String) -> Unit,
) {
    when (page) {
        AbPage.KUAISHOU -> KuaishouSettingsScreen(state, actions, dark)
        AbPage.DOUYIN -> DouyinSettingsScreen(state, actions, dark)
        AbPage.THEME -> ThemeSettingsScreen(state, actions, dark)
        else -> CommonSubPage(page, state, actions, dark, openPage)
    }
}
