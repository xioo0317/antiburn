package com.android.antiburn.ui.miuix

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.android.antiburn.BuildConfig
import com.android.antiburn.ui.AbCatalog
import com.android.antiburn.ui.AbPage
import com.android.antiburn.ui.AbUiActions
import com.android.antiburn.ui.AbUiState
import com.android.antiburn.ui.pageTitle
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

/**
 * 其余二级页面 · Miuix（MIUI）实现。
 *
 * 按 KSU 的 Miuix 页面写法组织：`SmallTitle` + `Card` + `ArrowPreference` /
 * `SwitchPreference` / `Slider`，功能项与 COUI 侧一一对应，动作全部走 [AbUiActions]。
 */
@Composable
internal fun CommonSubPageMiuix(
    page: String,
    state: AbUiState,
    actions: AbUiActions,
    openPage: (String) -> Unit,
) {
    when (page) {
        AbPage.ABOUT -> AboutMiuix(state, openPage)
        AbPage.CYCLE -> CycleMiuix(state, actions)
        AbPage.INJECT -> InjectMiuix(actions)
        AbPage.DEBUG -> DebugMiuix(actions)
        AbPage.LINKS, AbPage.SUGGEST, AbPage.THANKS, AbPage.DONATE -> InfoMiuix(page, actions)
        else -> AbCatalog.groups(page).forEach { MiuixSpecGroup(it, state, actions) }
    }
}

@Composable
private fun AboutMiuix(state: AbUiState, openPage: (String) -> Unit) {
    SmallTitle(text = "关于")
    MiuixInfoCard(
        title = "防烧屏 · Antiburn",
        summary = "版本 v${BuildConfig.VERSION_NAME}（vc${BuildConfig.VERSION_CODE}）· LSPosed / Xposed 模块",
    )
    MiuixInfoCard(
        title = if (state.rootOk) "Root 已授权" else "Root 未授权",
        summary = state.scopeStatusLine.ifEmpty { "运行状态：" + state.status },
    )
    MiuixInfoCard(
        title = "组件库",
        summary = "Coui：COUI-Kit 17.0.0；Miuix：compose-miuix-ui/miuix 0.9.5-rc06。"
                + "KernelSU 的双 UI 枚举分发架构，本项目改为 Coui / Miuix 切换。",
    )
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        ArrowPreference(title = "致谢名单", onClick = { openPage(AbPage.THANKS) })
    }
}

@Composable
private fun CycleMiuix(state: AbUiState, actions: AbUiActions) {
    var hide by remember(state.config.hideSec) { mutableFloatStateOf(state.config.hideSec.toFloat()) }
    var show by remember(state.config.showSec) { mutableFloatStateOf(state.config.showSec.toFloat()) }
    SmallTitle(text = "运行周期")
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(text = "隐藏 ${hide.roundToInt()} 秒", color = MiuixTheme.colorScheme.onSurface)
            Slider(
                value = hide,
                onValueChange = { hide = it },
                valueRange = 5f..120f,
                steps = 22,
                onValueChangeFinished = {
                    actions.onConfigChange { s -> s.copy(hideSec = hide.roundToInt()) }
                },
            )
            Text(text = "显示 ${show.roundToInt()} 秒", color = MiuixTheme.colorScheme.onSurface)
            Slider(
                value = show,
                onValueChange = { show = it },
                valueRange = 5f..120f,
                steps = 22,
                onValueChangeFinished = {
                    actions.onConfigChange { s -> s.copy(showSec = show.roundToInt()) }
                },
            )
        }
    }
}

@Composable
private fun InjectMiuix(actions: AbUiActions) {
    SmallTitle(text = "注入状态")
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        ArrowPreference(
            title = "四个 App 区域开关一键全开",
            onClick = actions.onEnableAll,
        )
        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
        ArrowPreference(
            title = "上传诊断日志",
            onClick = actions.onUploadLogs,
        )
    }
}

@Composable
private fun DebugMiuix(actions: AbUiActions) {
    val apps = listOf(
        "douyin" to "抖音",
        "kuaishou" to "快手",
        "bilibili" to "哔哩哔哩",
        "hongguoduanju" to "红果短剧",
        "huolong" to "火龙漫剧",
        "hongguomianju" to "红果免费漫剧",
    )
    SmallTitle(text = "节点树抓取（调试）")
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        apps.forEachIndexed { i, (pinyin, label) ->
            if (i > 0) HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
            ArrowPreference(
                title = "抓取 $label",
                summary = "跳转并抓取 → $pinyin.log",
                onClick = { actions.onCaptureTree(pinyin) },
            )
        }
        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
        ArrowPreference(
            title = "停止抓取",
            summary = "清空目标，已注入的 App 不再写树日志",
            onClick = actions.onStopCaptureTree,
        )
    }
}

@Composable
private fun InfoMiuix(page: String, actions: AbUiActions) {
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
    SmallTitle(text = pageTitle(page))
    if (links.isEmpty()) {
        MiuixInfoCard(title = pageTitle(page), summary = "相关内容请前往项目主页查看，感谢支持。")
    } else {
        Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            links.forEachIndexed { i, (label, url) ->
                if (i > 0) HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                ArrowPreference(title = label, summary = url, onClick = { actions.onOpenUrl(url) })
            }
        }
    }
}
