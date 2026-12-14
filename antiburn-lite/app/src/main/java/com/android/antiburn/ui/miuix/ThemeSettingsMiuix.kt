package com.android.antiburn.ui.miuix

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.android.antiburn.ui.AbUiActions
import com.android.antiburn.ui.AbUiState
import com.android.antiburn.ui.ColorMode
import com.android.antiburn.ui.UiMode
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference

/**
 * 主题设置 · Miuix（MIUI / HyperOS 4 风格）实现 —— 照搬 KernelSU 设置页 + 取色页。
 *
 * - 界面风格、主题模式用 [GlassDropdownPreference]（澎湃 4 玻璃下拉 + 选中蓝勾），
 *   与 KSU `SettingsMiuix` / `ColorPaletteScreenMiuix` 同款；
 * - backdrop 来自 [LocalPageBackdrop]，下拉弹出时与页面共用同一张模糊底图；
 * - 深浅色六档 + 模糊开关，主题配色由顶层 AntiburnTheme(ThemeController) 统一生效。
 */
@Composable
internal fun ThemeSettingsMiuix(state: AbUiState, actions: AbUiActions) {
    val backdrop = LocalPageBackdrop.current

    SmallTitle(text = "界面风格")
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        GlassDropdownPreference(
            backdrop = backdrop,
            title = "界面风格",
            summary = "切换后立即生效；设置保存在应用内，不影响 Hook 侧配置",
            items = listOf("Coui（ColorOS 系统 UI）", "Miuix（MIUI 系统 UI）"),
            selectedIndex = if (state.uiMode == UiMode.Miuix) 1 else 0,
            onSelectedIndexChange = { index ->
                actions.onUiModeChange(if (index == 0) UiMode.Coui else UiMode.Miuix)
            },
        )
    }

    SmallTitle(text = "主题")
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        GlassDropdownPreference(
            backdrop = backdrop,
            title = "主题模式",
            summary = "深浅色与莫奈取色（Android 12+ 从壁纸取色）",
            items = themeModeLabels,
            selectedIndex = themeModeValues.indexOf(state.colorMode).coerceAtLeast(0),
            onSelectedIndexChange = { index ->
                actions.onColorModeChange(themeModeValues[index])
            },
        )
        SwitchPreference(
            title = "模糊与液态玻璃",
            summary = "顶栏 / 底栏毛玻璃效果；不支持的设备自动降级为纯色",
            checked = state.enableBlur,
            onCheckedChange = actions.onEnableBlurChange,
        )
    }

    SmallTitle(text = "组件库")
    MiuixInfoCard(
        title = "Miuix · KSU 提取组件",
        summary = "顶栏、液态玻璃底栏与下拉菜单从 KernelSU 源码提取；"
                + "Miuix 上游组件库 compose-miuix-ui/miuix 0.9.5-rc06 作底座。",
    )
}

private val themeModeValues = listOf(
    ColorMode.SYSTEM,
    ColorMode.LIGHT,
    ColorMode.DARK,
    ColorMode.MONET_SYSTEM,
    ColorMode.MONET_LIGHT,
    ColorMode.MONET_DARK,
    ColorMode.DARK_AMOLED,
)

private val themeModeLabels = listOf(
    "跟随系统",
    "浅色",
    "深色",
    "莫奈 · 跟随系统",
    "莫奈 · 浅色",
    "莫奈 · 深色",
    "纯黑（AMOLED）",
)
