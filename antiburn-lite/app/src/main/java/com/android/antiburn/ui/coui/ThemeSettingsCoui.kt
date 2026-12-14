package com.android.antiburn.ui.coui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.android.antiburn.ui.AbIcons
import com.android.antiburn.ui.AbUiActions
import com.android.antiburn.ui.AbUiState
import com.android.antiburn.ui.ColorMode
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
 * 用 COUI `Group` + `Item` 做界面风格 / 主题模式 / 模糊开关的点选，
 * 与 Miuix 侧下拉等价；配色由顶层 AntiburnTheme 按 ColorMode 统一驱动，
 * 所以 Coui 侧选择的莫奈/深浅色同样立即生效。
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

    Group(title = "主题模式", footer = "莫奈取色需 Android 12+；不支持时自动降级为普通配色。", colors = colors) {
        val options = listOf(
            ColorMode.SYSTEM to "跟随系统",
            ColorMode.LIGHT to "浅色",
            ColorMode.DARK to "深色",
            ColorMode.MONET_SYSTEM to "莫奈 · 跟随系统",
            ColorMode.MONET_LIGHT to "莫奈 · 浅色",
            ColorMode.MONET_DARK to "莫奈 · 深色",
            ColorMode.DARK_AMOLED to "纯黑（AMOLED）",
        )
        options.forEachIndexed { i, (mode, label) ->
            if (i > 0) Divider()
            Item(
                onClick = { actions.onColorModeChange(mode) },
                title = { CouiText(text = label, kind = CouiTextKind.ItemTitle, color = colors.title) },
                trailing = {
                    if (state.colorMode == mode) {
                        Icon(AbIcons.Check, contentDescription = null, tint = colors.title, modifier = Modifier.size(20.dp))
                    }
                },
            )
        }
        Divider()
        Item(
            onClick = { actions.onEnableBlurChange(!state.enableBlur) },
            title = { CouiText(text = "模糊与液态玻璃", kind = CouiTextKind.ItemTitle, color = colors.title) },
            summary = {
                CouiText(
                    text = if (state.enableBlur) "已开启（不支持的设备自动降级）" else "已关闭",
                    kind = CouiTextKind.ItemSummary,
                    color = colors.summary,
                )
            },
            trailing = {
                if (state.enableBlur) {
                    Icon(AbIcons.Check, contentDescription = null, tint = colors.title, modifier = Modifier.size(20.dp))
                }
            },
        )
    }
}
