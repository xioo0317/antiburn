package com.android.antiburn.ui.miuix

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.android.antiburn.HintBar
import com.android.antiburn.ui.AbCatalog
import com.android.antiburn.ui.AbIcons
import com.android.antiburn.ui.AbPage
import com.android.antiburn.ui.AbScopeMenuAction
import com.android.antiburn.ui.AbUiActions
import com.android.antiburn.ui.AbUiState
import com.android.antiburn.ui.component.WorkingStateCard
import com.android.antiburn.ui.pageTitle
import com.android.antiburn.ui.screen.AbSubPage
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference

/**
 * Miuix（MIUI / HyperOS 风格）界面入口。
 *
 * 与 KernelSU `MainActivity` 的 Miuix 分支同构：
 * - 顶栏用 Miuix `GlassTopAppBar`（progressiveBlur + backdrop），即图二那种模糊玻璃顶栏；
 * - 底栏用从 KSU 源码提取的 [FloatingBottomBar] 液态玻璃悬浮导航；
 * - 页面内容 layerBackdrop 到同一张 backdrop，弹出菜单/下拉复用（澎湃 4 观感）；
 * - 所有卡片、开关、下拉均取自上游 Miuix 组件库，二级页面走 [AbSubPage] 分发。
 */
@Composable
internal fun MiuixApp(state: AbUiState, actions: AbUiActions, dark: Boolean) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var page by rememberSaveable { mutableStateOf<String?>(null) }
    // 预测性返回手势：Compose BackHandler 自动接入 OnBackInvokedCallback，
    // 二级页面返回走系统预测性返回动画（Manifest 已开启 enableOnBackInvokedCallback）。
    BackHandler(enabled = page != null) { page = null }

    val scrollBehavior = MiuixScrollBehavior()
    val title = if (page == null) when (tab) {
        0 -> "首页"
        1 -> "功能"
        else -> "设置"
    } else pageTitle(page!!)

    val backdrop = rememberBlurBackdrop(state.enableBlur)
    val blurEnabled = state.enableBlur && isRuntimeShaderSupported()

    CompositionLocalProvider(LocalPageBackdrop provides backdrop) {
        Box(Modifier.fillMaxSize()) {
            Scaffold(
                modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
                topBar = {
                    GlassTopAppBar(
                        title = title,
                        largeTitle = title,
                        navigationIcon = {
                            if (page != null) {
                                GlassIconButton(onClick = { page = null }) {
                                    Icon(AbIcons.Back, contentDescription = "返回")
                                }
                            }
                        },
                        actions = {
                            GlassIconButton(onClick = {
                                actions.onScopeMenuAction(AbScopeMenuAction.RESTART_SCOPE_AND_INJECT)
                            }) {
                                Icon(AbIcons.More, contentDescription = "作用域操作")
                            }
                        },
                        backdrop = backdrop,
                        progressiveBlur = blurEnabled,
                        scrollBehavior = scrollBehavior,
                    )
                },
                bottomBar = {
                    if (page == null && backdrop != null) {
                        FloatingBottomBar(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                            selectedIndex = tab,
                            onSelected = { tab = it },
                            backdrop = backdrop,
                            tabsCount = 3,
                            isBlurEnabled = blurEnabled,
                        ) { activateTab ->
                            navItems.forEachIndexed { index, (label, icon) ->
                                FloatingBottomBarItem(
                                    selected = tab == index,
                                    onClick = { activateTab(index) },
                                ) {
                                    Icon(imageVector = icon, contentDescription = label)
                                    Text(text = label)
                                }
                            }
                        }
                    } else if (page == null) {
                        // 设备不支持 RuntimeShader：降级为普通文本导航也能切 tab。
                        Row(
                            Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            navItems.forEachIndexed { index, (label, _) ->
                                TextButton(text = label, onClick = { tab = index })
                            }
                        }
                    }
                },
                popupHost = {},
            ) { padding ->
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier),
                ) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        if (page == null) {
                            when (tab) {
                                0 -> MiuixHomePage(state, actions, dark) { page = it }
                                1 -> MiuixFeaturesPage(state, actions) { page = it }
                                else -> MiuixSettingsPage(state) { page = it }
                            }
                        } else {
                            AbSubPage(page!!, state, actions, dark) { page = it }
                        }
                    }
                    MiuixDialogs(state, actions)
                }
            }

            HintBar(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 20.dp)
                    .padding(bottom = if (page == null) 96.dp else 24.dp),
            )
        }
    }
}

private val navItems = listOf(
    "首页" to AbIcons.Home,
    "功能" to AbIcons.Feature,
    "设置" to AbIcons.Settings,
)

// ---------------------------------------------------------------- 首页

@Composable
private fun MiuixHomePage(
    state: AbUiState,
    actions: AbUiActions,
    dark: Boolean,
    openPage: (String) -> Unit,
) {
    // 与 Coui 分支同一张卡：按需求「Coui 下工作卡片用 MIUI 组件库」，
    // 两套主题都由 Miuix Card 渲染（见 ui/component/WorkingStateCard.kt）。
    WorkingStateCard(state, dark)

    SmallTitle(text = "作用域")
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        ArrowPreference(
            title = if (state.scopeGranted) "推荐作用域已勾齐" else "缺少推荐作用域",
            summary = if (state.scopeGranted) state.scopeStatusLine else state.scopeMissing,
            onClick = actions.onApplyScope,
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        top.yukonga.miuix.kmp.basic.Button(
            modifier = Modifier.weight(1f), onClick = actions.onUploadLogs
        ) { Text("上传日志") }
        top.yukonga.miuix.kmp.basic.Button(
            modifier = Modifier.weight(1f), onClick = actions.onExportLogs
        ) { Text("导出日志") }
    }

    SmallTitle(text = "关于")
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        ArrowPreference(title = "关于", onClick = { openPage(AbPage.ABOUT) })
    }
}

// ---------------------------------------------------------------- 功能页

@Composable
private fun MiuixFeaturesPage(
    state: AbUiState,
    actions: AbUiActions,
    openPage: (String) -> Unit,
) {
    val c = state.config
    SmallTitle(text = "总开关")
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        SwitchPreference(
            checked = c.enableStatus,
            onCheckedChange = { actions.onConfigChange { s -> s.copy(enableStatus = it) } },
            title = "防烧屏总开关",
            summary = if (c.enableStatus) "已开启：按周期隐藏状态栏 / 导航栏" else "已关闭：所有保护暂停",
        )
    }

    SmallTitle(text = "应用设置")
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        val entries = listOf(
            Triple(AbPage.DOUYIN, "抖音", AbCatalog.douyin),
            Triple(AbPage.DRAMA, "红果短剧", AbCatalog.drama),
            Triple(AbPage.KUAISHOU, "快手", AbCatalog.kuaishou),
            Triple(AbPage.BILIBILI, "哔哩哔哩", AbCatalog.bilibili),
            Triple(AbPage.KAIROS, "火龙漫剧", AbCatalog.kairos),
            Triple(AbPage.HONGGUO_MIANJU, "红果免费漫剧", AbCatalog.hongguoMianju),
        )
        entries.forEach { (key, label, group) ->
            ArrowPreference(
                title = label,
                summary = if (group.specs.isEmpty()) "规则待适配"
                else "已开启 ${group.specs.count { it.get(state.config) }} / ${group.specs.size} 项",
                onClick = { openPage(key) },
            )
        }
    }

    SmallTitle(text = "快捷操作")
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        ArrowPreference(title = "四个 App 区域开关一键全开", onClick = actions.onEnableAll)
    }
    MiuixSpecGroup(AbCatalog.general, state, actions)
}

// ---------------------------------------------------------------- 设置页

@Composable
private fun MiuixSettingsPage(state: AbUiState, openPage: (String) -> Unit) {
    val c = state.config
    SmallTitle(text = "运行")
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        ArrowPreference(
            title = "运行周期",
            summary = "${c.hideSec}s 隐藏 / ${c.showSec}s 显示",
            onClick = { openPage(AbPage.CYCLE) },
        )
    }

    SmallTitle(text = "设置")
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        ArrowPreference(title = "通用辅助", onClick = { openPage(AbPage.GENERAL) })
        ArrowPreference(title = "注入状态与一键全开", onClick = { openPage(AbPage.INJECT) })
        ArrowPreference(title = "全部设置", onClick = { openPage(AbPage.ALL) })
        ArrowPreference(title = "主题设置", onClick = { openPage(AbPage.THEME) })
    }
}

// ---------------------------------------------------------------- 弹窗

/** 与 COUI 侧 AbDialogs 一一对应，用 Miuix 上游的 OverlayDialog 实现。 */
@Composable
private fun MiuixDialogs(state: AbUiState, actions: AbUiActions) {
    OverlayDialog(
        show = state.showUploadConsent,
        title = "上传诊断日志",
        summary = "将把本模块的诊断日志上传到开发者服务器用于排查问题。首次上传需要你的同意，不同意不会发起任何上传。",
        onDismissRequest = actions.onDenyUpload,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(text = "取消", onClick = actions.onDenyUpload)
            TextButton(text = "同意并上传", onClick = actions.onAgreeUpload)
        }
    }

    OverlayDialog(
        show = state.updateVersion != null,
        title = "发现新版本",
        summary = "v${state.updateVersion ?: ""} 已发布，可前往下载更新。",
        onDismissRequest = actions.onUpdateLater,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(text = "稍后", onClick = actions.onUpdateLater)
            TextButton(text = "移动云盘", onClick = actions.onUpdateCloud)
            TextButton(text = "GitHub 下载", onClick = actions.onUpdateGithub)
        }
    }

    OverlayDialog(
        show = state.showRootGuide,
        title = "Root 权限检测",
        summary = if (state.rootOk) "已获取 Root 权限，可以继续使用防止烧屏"
        else "防止烧屏必须获得 Root 权限。请在 Root 管理器中允许防止烧屏获取权限，然后重新检测。",
        onDismissRequest = actions.onExitRootGuide,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(text = "退出", onClick = actions.onExitRootGuide)
            TextButton(
                text = if (state.rootOk) "继续" else "重新检测",
                onClick = if (state.rootOk) actions.onContinueRootGuide else actions.onRetryRootDetect,
            )
        }
    }
}
