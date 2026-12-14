package com.android.antiburn.ui.coui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.android.antiburn.ui.AbIcons
import com.android.antiburn.ui.AbUiActions
import com.android.antiburn.ui.AbUiState
import com.android.antiburn.ui.SpecGroup
import com.itos.coui.layout.CouiPageColors
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.layout.Item
import com.itos.coui.switch.Switch
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText

/** COUI 主题下渲染一份 [SpecGroup]（数据驱动开关目录）。 */
@Composable
internal fun SpecGroupView(
    group: SpecGroup,
    state: AbUiState,
    actions: AbUiActions,
    colors: CouiPageColors,
    dark: Boolean,
) {
    Group(title = group.title, footer = group.footer, colors = colors) {
        group.specs.forEachIndexed { i, spec ->
            if (i > 0) Divider()
            val checked = spec.get(state.config)
            Item(
                onClick = { actions.onConfigChange { s -> spec.set(s, !spec.get(s)) } },
                title = { CouiText(text = spec.title, kind = CouiTextKind.ItemTitle, color = colors.title) },
                summary = if (spec.summary.isEmpty()) null else {
                    { CouiText(text = spec.summary, kind = CouiTextKind.ItemSummary, color = colors.summary) }
                },
                trailing = { Switch(checked = checked, onCheckedChange = null, dark = dark) },
            )
        }
    }
}

/** COUI 主题下的一行「标题 → 当前值 >」入口。 */
@Composable
internal fun ChoiceRow(
    title: String,
    value: String,
    colors: CouiPageColors,
    onClick: () -> Unit,
) {
    Item(
        onClick = onClick,
        title = { CouiText(text = title, kind = CouiTextKind.ItemTitle, color = colors.title) },
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CouiText(text = value, kind = CouiTextKind.ItemValue, color = colors.summary)
                Icon(AbIcons.Chevron, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        },
    )
}
