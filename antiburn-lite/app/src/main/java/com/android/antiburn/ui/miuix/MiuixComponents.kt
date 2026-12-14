package com.android.antiburn.ui.miuix

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.antiburn.ui.AbUiActions
import com.android.antiburn.ui.AbUiState
import com.android.antiburn.ui.SpecGroup
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Miuix 主题下渲染一份 [SpecGroup]（数据驱动开关目录）。
 *
 * 结构照搬 KernelSU `SettingPagerMiuix`：`SmallTitle` 作分组标题，
 * `Card { SwitchPreference... }` 作分组容器，行间 `HorizontalDivider`。
 * 项目里所有「开关型」二级页（快手 / 抖音 / 通用辅助 / 全部设置…）都复用它。
 */
@Composable
internal fun MiuixSpecGroup(group: SpecGroup, state: AbUiState, actions: AbUiActions) {
    Column {
        SmallTitle(text = group.title)
        Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            if (group.specs.isEmpty()) {
                Text(
                    text = "规则待适配",
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(16.dp),
                )
            } else {
                group.specs.forEachIndexed { i, spec ->
                    if (i > 0) HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SwitchPreference(
                        checked = spec.get(state.config),
                        onCheckedChange = { checked ->
                            actions.onConfigChange { s -> spec.set(s, checked) }
                        },
                        title = spec.title,
                        summary = spec.summary.ifEmpty { null },
                    )
                }
            }
        }
        group.footer?.let {
            Text(
                text = it,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
            )
        }
    }
}

/** Miuix 主题下的一张说明卡（无开关的纯信息页）。 */
@Composable
internal fun MiuixInfoCard(title: String, summary: String? = null) {
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
        Text(text = title, color = MiuixTheme.colorScheme.onSurface, modifier = Modifier.padding(16.dp))
        if (!summary.isNullOrEmpty()) {
            Text(
                text = summary,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                fontSize = 12.sp,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            )
        }
    }
}
