package com.android.antiburn.ui.coui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.android.antiburn.ui.AbCatalog
import com.android.antiburn.ui.AbIcons
import com.android.antiburn.ui.AbPage
import com.android.antiburn.ui.AbUiActions
import com.android.antiburn.ui.AbUiState
import com.android.antiburn.ui.pageTitle
import com.itos.coui.layout.CouiPageColors
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.layout.Item
import com.itos.coui.slider.Slider
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import kotlin.math.roundToInt

/** 其余二级页面 · COUI（ColorOS）实现，原来都堆在 AntiburnUi.kt 里，本轮按双 UI 架构拆出。 */
@Composable
internal fun CommonSubPageCoui(
    page: String,
    state: AbUiState,
    actions: AbUiActions,
    dark: Boolean,
    openPage: (String) -> Unit,
) {
    val colors = CouiPageDefaults.themeColors(dark)
    when (page) {
        AbPage.ABOUT -> AbAboutPage(state, actions, colors, openPage)
        AbPage.CYCLE -> CycleGroup(state, actions, colors, dark)
        AbPage.INJECT -> InjectGroup(actions, colors)
        AbPage.DEBUG -> TreeDumpDebugGroup(actions, colors)
        AbPage.LINKS, AbPage.SUGGEST, AbPage.THANKS, AbPage.DONATE -> InfoGroup(page, actions, colors)
        else -> AbCatalog.groups(page).forEach {
            SpecGroupView(it, state, actions, colors, dark)
        }
    }
}

@Composable
private fun CycleGroup(
    state: AbUiState,
    actions: AbUiActions,
    colors: CouiPageColors,
    dark: Boolean,
) {
    var hide by remember(state.config.hideSec) { mutableStateOf(state.config.hideSec.toFloat()) }
    var show by remember(state.config.showSec) { mutableStateOf(state.config.showSec.toFloat()) }
    Group(
        title = "运行周期",
        colors = colors,
        footer = "松手后才写入配置，滑动过程中不会反复落盘。",
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            CouiText(text = "隐藏 ${hide.roundToInt()} 秒", kind = CouiTextKind.ItemTitle, color = colors.title)
            Slider(
                value = hide,
                onValueChange = { hide = it },
                valueRange = 5f..120f,
                steps = 22,
                showTickMarks = true,
                dark = dark,
                onValueChangeFinished = {
                    actions.onConfigChange { s -> s.copy(hideSec = hide.roundToInt()) }
                },
            )
            Spacer(Modifier.height(12.dp))
            CouiText(text = "显示 ${show.roundToInt()} 秒", kind = CouiTextKind.ItemTitle, color = colors.title)
            Slider(
                value = show,
                onValueChange = { show = it },
                valueRange = 5f..120f,
                steps = 22,
                showTickMarks = true,
                dark = dark,
                onValueChangeFinished = {
                    actions.onConfigChange { s -> s.copy(showSec = show.roundToInt()) }
                },
            )
        }
    }
}

@Composable
private fun InjectGroup(actions: AbUiActions, colors: CouiPageColors) {
    Group(colors = colors) {
        Item(
            onClick = actions.onEnableAll,
            title = { CouiText(text = "四个 App 区域开关一键全开", kind = CouiTextKind.ItemTitle, color = colors.title) },
        )
        Divider()
        Item(
            onClick = actions.onUploadLogs,
            title = { CouiText(text = "上传诊断日志", kind = CouiTextKind.ItemTitle, color = colors.title) },
        )
    }
}

/** v3.8.18 开发者调试页：列出六目标应用，点选后写 tree_dump_target 并 root 跳转该 App。 */
@Composable
private fun TreeDumpDebugGroup(actions: AbUiActions, colors: CouiPageColors) {
    val apps = listOf(
        "douyin" to "抖音",
        "kuaishou" to "快手",
        "bilibili" to "哔哩哔哩",
        "hongguoduanju" to "红果短剧",
        "huolong" to "火龙漫剧",
        "hongguomianju" to "红果免费漫剧",
    )
    Group(
        title = "节点树抓取（调试）",
        colors = colors,
        footer = "点选应用后会自动跳转到该 App，请切到想隐藏的页面；约 1 秒后抓到最新节点树，"
                + "生成 <应用拼名>.log（如 kuaishou.log）。抓取期间再次点选可覆盖；"
                + "hook 进程无权直接写文件，日志由本 App 代写，请到「导出日志」或目录查看。",
    ) {
        apps.forEachIndexed { i, (pinyin, label) ->
            if (i > 0) Divider()
            Item(
                onClick = { actions.onCaptureTree(pinyin) },
                title = { CouiText(text = "抓取 $label", kind = CouiTextKind.ItemTitle, color = colors.title) },
                summary = {
                    CouiText(
                        text = "跳转并抓取 → $pinyin.log",
                        kind = CouiTextKind.ItemSummary,
                        color = colors.summary,
                    )
                },
                trailing = { Icon(AbIcons.Chevron, contentDescription = null, modifier = Modifier.size(20.dp)) },
            )
        }
        Divider()
        Item(
            onClick = { actions.onStopCaptureTree() },
            title = { CouiText(text = "停止抓取", kind = CouiTextKind.ItemTitle, color = colors.title) },
            summary = {
                CouiText(
                    text = "清空目标，已注入的 App 不再写树日志",
                    kind = CouiTextKind.ItemSummary,
                    color = colors.summary,
                )
            },
        )
    }
}

@Composable
private fun InfoGroup(page: String, actions: AbUiActions, colors: CouiPageColors) {
    val links: List<Pair<String, String>> = when (page) {
        AbPage.LINKS -> listOf(
            "项目主页" to "https://github.com/wumisc/antiburn",
            "发布页" to "https://github.com/wumisc/antiburn/releases/latest",
            "COUI-Kit" to "https://github.com/ItosEO/COUI-Kit",
            "Miuix（MIUI 组件库上游）" to "https://github.com/compose-miuix-ui/miuix",
        )
        AbPage.SUGGEST -> listOf("提交功能建议" to "https://github.com/wumisc/antiburn/issues")
        else -> emptyList()
    }
    Group(
        title = pageTitle(page),
        colors = colors,
        footer = when (page) {
            AbPage.THANKS -> "感谢所有提交反馈、日志与规则的朋友。"
            AbPage.DONATE -> "公益信息与捐赠入口见项目主页。"
            else -> null
        },
    ) {
        if (links.isEmpty()) {
            Item(
                title = { CouiText(text = pageTitle(page), kind = CouiTextKind.ItemTitle, color = colors.title) },
                summary = {
                    CouiText(
                        text = "相关内容请前往项目主页查看，感谢支持。",
                        kind = CouiTextKind.ItemSummary,
                        color = colors.summary,
                    )
                },
            )
        } else {
            links.forEachIndexed { i, (label, url) ->
                if (i > 0) Divider()
                Item(
                    onClick = { actions.onOpenUrl(url) },
                    title = { CouiText(text = label, kind = CouiTextKind.ItemTitle, color = colors.title) },
                    summary = { CouiText(text = url, kind = CouiTextKind.ItemSummary, color = colors.summary) },
                    trailing = { Icon(AbIcons.Chevron, contentDescription = null, modifier = Modifier.size(20.dp)) },
                )
            }
        }
    }
}
