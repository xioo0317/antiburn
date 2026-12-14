package com.android.antiburn.ui.miuix

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.android.antiburn.ui.AbUiActions
import com.android.antiburn.ui.AbUiState
import com.android.antiburn.ui.ColorMode
import com.android.antiburn.ui.UiMode
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SliderDefaults
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.squircle.squircleBorder
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles
import kotlin.math.roundToInt

/**
 * 主题设置 · Miuix —— 照搬 KernelSU v3.3.2 `ColorPaletteScreenMiuix` 的布局：
 *  - 顶部两个「浅色 / 深色」渐变预览大卡（选中项描边，即参考图一）；
 *  - 跟随系统开关 + Monet 颜色开关；
 *  - 「界面」分组：模糊开关 + 界面缩放（带刻度滑块）；
 *  - 「导航」分组：底栏样式下拉（默认 / iOS 悬浮）。
 *
 * 所有选择通过 [AbUiActions] 落盘并立即重组生效；与 KSU 一样，配色由顶层 AntiburnTheme
 * (ThemeController) 统一驱动。本工程未引入 materialkolor，预览卡用与 KSU 相同的蓝渐变。
 */
@Composable
internal fun ThemeSettingsMiuix(state: AbUiState, actions: AbUiActions) {
    val backdrop = LocalPageBackdrop.current
    val isDark = state.colorMode.usesDarkColors()

    // 顶部：浅 / 深预览大卡（照 KSU ThemeModePreviews）。
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, top = 8.dp, end = 12.dp, bottom = 12.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ThemeModePreview(
            title = "浅色",
            dark = false,
            selected = !isDark,
            onClick = { actions.onColorModeChange(state.colorMode.toLight()) },
            modifier = Modifier.weight(1f),
        )
        ThemeModePreview(
            title = "深色",
            dark = true,
            selected = isDark,
            onClick = { actions.onColorModeChange(state.colorMode.toDark()) },
            modifier = Modifier.weight(1f),
        )
    }

    // 主题开关卡片：跟随系统 + Monet。
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        SwitchPreference(
            title = "跟随系统",
            checked = state.colorMode.isSystem,
            onCheckedChange = { follow ->
                actions.onColorModeChange(
                    if (follow) state.colorMode.toSystem()
                    else if (isDark) state.colorMode.toDark() else state.colorMode.toLight()
                )
            },
        )
        SwitchPreference(
            title = "启用 Monet 颜色",
            checked = state.colorMode.isMonet,
            onCheckedChange = { on ->
                actions.onColorModeChange(if (on) state.colorMode.toMonet() else state.colorMode.toNonMonetMode())
            },
        )
    }

    // 界面分组：模糊 + 缩放。
    SmallTitle(text = "界面")
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
        SwitchPreference(
            title = "模糊",
            summary = "启用顶栏和底栏的模糊效果",
            checked = state.enableBlur,
            onCheckedChange = actions.onEnableBlurChange,
        )
        var sliderValue by remember(state.pageScale) { mutableFloatStateOf(state.pageScale) }
        ArrowPreference(
            title = "界面缩放",
            summary = "调整全局显示比例",
            endActions = {
                Text(
                    text = "${(sliderValue * 100).roundToInt()}%",
                    color = colorScheme.onSurfaceVariantActions,
                    fontSize = textStyles.body2.fontSize,
                )
            },
            onClick = {},
            holdDownState = false,
            bottomAction = {
                Slider(
                    value = sliderValue,
                    onValueChange = { sliderValue = it },
                    onValueChangeFinished = { actions.onPageScaleChange(sliderValue) },
                    valueRange = 0.8f..1.1f,
                    showKeyPoints = true,
                    keyPoints = listOf(0.8f, 0.9f, 1f, 1.1f),
                    magnetThreshold = 0.01f,
                    hapticEffect = SliderDefaults.SliderHapticEffect.Step,
                )
            },
        )
    }

    // 导航分组：底栏样式（默认 / iOS 悬浮）。
    SmallTitle(text = "导航")
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
        GlassDropdownPreference(
            backdrop = backdrop,
            title = "悬浮底栏",
            items = listOf("默认", "iOS"),
            selectedIndex = if (state.enableFloatingBottomBar) 1 else 0,
            onSelectedIndexChange = { actions.onEnableFloatingBottomBarChange(it == 1) },
        )
    }

    // 双 UI 切换（本项目特有，保留在主题页末尾）。
    SmallTitle(text = "界面风格")
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
        GlassDropdownPreference(
            backdrop = backdrop,
            title = "界面风格",
            items = listOf("Coui（ColorOS 系统 UI）", "Miuix（MIUI 系统 UI）"),
            selectedIndex = if (state.uiMode == UiMode.Miuix) 1 else 0,
            onSelectedIndexChange = { index -> actions.onUiModeChange(if (index == 0) UiMode.Coui else UiMode.Miuix) },
        )
    }
}

/** 浅 / 深预览大卡：照 KSU ThemeModePreview + ThemeModeIllustration（蓝渐变 + 两块面板 + 选中描边）。 */
@Composable
private fun ThemeModePreview(
    title: String,
    dark: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = colorScheme.primary
    Card(
        modifier = modifier.selectable(
            selected = selected,
            interactionSource = null,
            indication = null,
            role = Role.RadioButton,
            onClick = onClick,
        ),
        cornerRadius = 26.dp,
        insideMargin = PaddingValues(bottom = 6.dp),
        colors = CardDefaults.defaultColors(color = Color.Transparent),
    ) {
        ThemeModeIllustration(
            dark = dark,
            modifier = Modifier
                .fillMaxWidth()
                .squircleBorder(3.dp, if (selected) accent else Color.Transparent, 26.dp)
                .padding(6.dp),
        )
        Text(
            text = title,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            color = if (selected) accent else colorScheme.onSurfaceSecondary,
            style = textStyles.body2,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ThemeModeIllustration(dark: Boolean, modifier: Modifier = Modifier) {
    val gradient = remember { Brush.verticalGradient(listOf(Color(0xFF406EFF), Color(0xFF55B9FA))) }
    val panelColor = if (dark) Color.Black.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.2f)
    val lineColor = if (dark) Color.White.copy(alpha = 0.35f) else Color(0xFF285ABC).copy(alpha = 0.6f)
    Canvas(
        modifier = modifier
            .aspectRatio(1f)
            .squircleClip(20.dp),
    ) {
        drawRect(brush = gradient)
        val unitX = size.width / 680f
        val unitY = size.height / 680f
        val cornerUnit = minOf(unitX, unitY)
        repeat(2) { panel ->
            val top = 148f + 208f * panel
            drawRoundRect(
                color = panelColor,
                topLeft = Offset(48f * unitX, top * unitY),
                size = Size(584f * unitX, 176f * unitY),
                cornerRadius = CornerRadius(44f * cornerUnit),
            )
            repeat(2) { line ->
                drawRoundRect(
                    color = lineColor,
                    topLeft = Offset(112f * unitX, (top + 52f + 48f * line) * unitY),
                    size = Size((if (line == 0) 460f else 312f) * unitX, 24f * unitY),
                    cornerRadius = CornerRadius(12f * cornerUnit),
                )
            }
        }
    }
}

/** ColorMode -> 浅/深/跟随/Monet 的映射（保留 Monet 属性，只切明暗）。 */
private fun ColorMode.toLight(): ColorMode = when (this) {
    ColorMode.DARK, ColorMode.DARK_AMOLED, ColorMode.MONET_DARK, ColorMode.MONET_SYSTEM -> ColorMode.MONET_LIGHT.takeIf { isMonet } ?: ColorMode.LIGHT
    ColorMode.MONET_LIGHT -> ColorMode.MONET_LIGHT
    else -> ColorMode.LIGHT
}

private fun ColorMode.toDark(): ColorMode = when (this) {
    ColorMode.LIGHT, ColorMode.SYSTEM, ColorMode.MONET_LIGHT, ColorMode.MONET_SYSTEM -> ColorMode.MONET_DARK.takeIf { isMonet } ?: ColorMode.DARK
    ColorMode.MONET_DARK, ColorMode.DARK_AMOLED -> ColorMode.MONET_DARK
    else -> ColorMode.DARK
}

private fun ColorMode.toSystem(): ColorMode = if (isMonet) ColorMode.MONET_SYSTEM else ColorMode.SYSTEM

private fun ColorMode.toMonet(): ColorMode = when (this) {
    ColorMode.SYSTEM -> ColorMode.MONET_SYSTEM
    ColorMode.LIGHT -> ColorMode.MONET_LIGHT
    ColorMode.DARK, ColorMode.DARK_AMOLED -> ColorMode.MONET_DARK
    else -> this
}

@Composable
private fun ColorMode.usesDarkColors(): Boolean = isDark || (isSystem && isSystemInDarkTheme())
