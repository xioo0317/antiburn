package com.android.antiburn.ui.miuix

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.android.antiburn.ui.AbUiActions
import com.android.antiburn.ui.AbUiState
import com.android.antiburn.ui.UiMode
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference

/**
 * 主题设置 · Miuix（MIUI）实现 —— 照搬 KernelSU `SettingPagerMiuix` 主题段。
 *
 * KSU 原文（manager/app/.../ui/screen/settings/SettingsMiuix.kt）：
 * ```
 * Card {
 *     GlassDropdownPreference(
 *         title = stringResource(R.string.settings_ui_mode),
 *         summary = stringResource(R.string.settings_ui_mode_summary),
 *         items = UiMode.entries.map { it.name },
 *         selectedIndex = if (uiState.uiMode == UiMode.Material.value) 1 else 0,
 *         onSelectedIndexChange = actions.onSetUiModeIndex
 *     )
 *     ArrowPreference(
 *         title = stringResource(R.string.settings_theme),
 *         summary = stringResource(R.string.settings_theme_summary),
 *         onClick = actions.onOpenTheme
 *     )
 * }
 * ```
 * 这里把 `Miuix / Material` 换成 `Miuix / Coui`，下拉用同属上游组件库、
 * 不依赖玻璃 backdrop 的 [OverlayDropdownPreference]，其余结构完全一致。
 */
@Composable
internal fun ThemeSettingsMiuix(state: AbUiState, actions: AbUiActions) {
    Column {
        SmallTitle(text = "界面风格")
        Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            OverlayDropdownPreference(
                items = listOf("Coui（ColorOS 系统 UI）", "Miuix（MIUI 系统 UI）"),
                selectedIndex = if (state.uiMode == UiMode.Miuix) 1 else 0,
                title = "界面风格",
                summary = "切换后立即生效；设置保存在应用内，不影响 Hook 侧配置",
                onSelectedIndexChange = { index ->
                    actions.onUiModeChange(if (index == 0) UiMode.Coui else UiMode.Miuix)
                },
            )
            ArrowPreference(
                title = "主题",
                summary = "深浅色跟随系统；Miuix 主题配色由上游 Miuix 组件库提供",
            )
        }

        SmallTitle(text = "组件库")
        MiuixInfoCard(
            title = "Miuix · 上游引入",
            summary = "compose-miuix-ui/miuix，Maven Central 工件 top.yukonga.miuix.kmp:*:0.9.5-rc06。"
                    + "首页工作状态卡与各设置页均由该组件库渲染。",
        )
    }
}
