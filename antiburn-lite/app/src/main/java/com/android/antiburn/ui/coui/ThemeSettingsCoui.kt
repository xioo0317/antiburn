package com.android.antiburn.ui.coui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.android.antiburn.ui.AbIcons
import com.android.antiburn.ui.AbUiActions
import com.android.antiburn.ui.AbUiState
import com.android.antiburn.ui.UiMode
import com.itos.coui.layout.CouiPageColors
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.layout.Item
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText

/**
 * 主题设置 · COUI（ColorOS）实现。
 *
 * Coui 侧没有现成的下拉偏好组件，先用原生 COUI `Group` + `Item` 做两态选择，
 * 与 MIUI 侧的 KSU 下拉等价；这版只求可用，后续再按 COUI 规范细化。
 */
@Composable
internal fun ThemeSettingsCoui(state: AbUiState, actions: AbUiActions, dark: Boolean) {
    val colors: CouiPageColors = CouiPageDefaults.themeColors(dark)
    Group(title = "界面风格", footer = "切换后立即生效；设置保存在应用内，不影响 Hook 侧配置。", colors = colors) {
        val modes = listOf(UiMode.Coui to "Coui（ColorOS 系统 UI）", UiMode.Miuix to "Miuix（MIUI 系统 UI）")
        modes.forEachIndexed { i, (mode, label) ->
            if (i > 0) Divider()
            Item(
                onClick = { actions.onUiModeChange(mode) },
                title = { CouiText(text = label, kind = CouiTextKind.ItemTitle, color = colors.title) },
                summary = {
                    CouiText(
                        text = if (state.uiMode == mode) "当前使用" else "点击切换",
                        kind = CouiTextKind.ItemSummary,
                        color = colors.summary,
                    )
                },
                trailing = {
                    if (state.uiMode == mode) {
                        Icon(AbIcons.Check, contentDescription = null, tint = colors.title, modifier = Modifier.size(20.dp))
                    }
                },
            )
        }
    }

    Group(title = "主题", colors = colors) {
        Item(
            title = { CouiText(text = "深浅色跟随系统", kind = CouiTextKind.ItemTitle, color = colors.title) },
            summary = {
                CouiText(
                    text = "COUI 配色由 UiPalette 与 LocalCouiDarkTheme 提供",
                    kind = CouiTextKind.ItemSummary,
                    color = colors.summary,
                )
            },
        )
    }
}
