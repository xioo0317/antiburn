package com.android.antiburn.ui.miuix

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
import com.android.antiburn.ui.navigation.AbNavigator
import com.android.antiburn.ui.navigation.AbRoute
import com.android.antiburn.ui.navigation.LocalAbNavigator
import com.android.antiburn.ui.navigation.rememberAbNavigator
import com.android.antiburn.ui.pageTitle
import com.android.antiburn.ui.screen.AbSubPage
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.rememberNavSystemCornerRadius
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference

/**
 * Miuix（MIUI / HyperOS 4 风格）界面入口 —— 照 KernelSU v3.3.2 的主骨架。
 *
 * 与 KSU `MainActivity` 同构：
 * - 导航用 miuix-nav 的 [NavDisplay] + [AbNavigator.backStack]，二级页滑动返回走
 *   [NavSwipeDirection.LeftToRight]，系统返回由 NavDisplay 的 onBack 弹栈；
 * - 每个路由条目各自一个 Scaffold + [GlassTopAppBar]（progressiveBlur + backdrop + 折叠），
 *   对应 KSU 里每个 XxxScreen 自己的顶栏；
 * - 底栏两种样式：普通玻璃 [GlassNavigationBar]（KSU 默认）与从 KSU 源码提取的
 *   [FloatingBottomBar] 液态玻璃悬浮底栏（开关 enableFloatingBottomBar）；
 * - 页面内容 layerBackdrop 到同一张 backdrop，下拉菜单/顶栏复用模糊底图；
 * - 二级页面由 [AbSubPage] 再按 LocalUiMode 分发（本文件即 Miuix 实现侧）。
 */
@Composable
internal fun MiuixApp(state: AbUiState, actions: AbUiActions, dark: Boolean) {
    val navigator = rememberAbNavigator()
    val backdrop = rememberBlurBackdrop(state.enableBlur)
    val blurEnabled = state.enableBlur && isRuntimeShaderSupported()
    // KSU：enable_swipe_dismiss 默认 true，左滑返回上一页。
    val swipeDismiss = NavSwipeDirection.LeftToRight

    GlassMenuHost {
        Box(Modifier.fillMaxSize()) {
            CompositionLocalProvider(
                LocalAbNavigator provides navigator,
                LocalPageBackdrop provides backdrop,
            ) {
                NavDisplay(
                    backStack = navigator.backStack,
                    effects = NavDisplayEffects(cornerClipRadius = rememberNavSystemCornerRadius()),
                    onBack = { navigator.pop() },
                ) {
                    entry<AbRoute.Main>(swipeDismiss = NavSwipeDirection.None) {
                        MiuixMainEntry(state, actions, dark, backdrop, blurEnabled)
                    }
                    entry<AbRoute.Sub>(swipeDismiss = swipeDismiss) { route ->
                        MiuixSubEntry(route.page, state, actions, dark, backdrop, blurEnabled)
                    }
                }
            }

            // 全局弹窗：与路由无关，覆盖在最上层（与 KSU GlassModalFocusHost 同层）。
            MiuixDialogs(state, actions)

            HintBar(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 20.dp)
                    .padding(bottom = if (navigator.canGoBack) 24.dp else 96.dp),
            )
        }
    }
}

/** 右上角玻璃弹出菜单：照 KSU 图四，列出重启作用域 / 软重启 / 重启设备 / 恢复默认 / 卸载。 */
@Composable
private fun ScopeMenuButton(actions: AbUiActions) {
    GlassMenuButton(
        icon = AbIcons.More,
        contentDescription = "作用域操作",
    ) { dismiss ->
        val items = listOf(
            "重启作用域并重新注入" to AbScopeMenuAction.RESTART_SCOPE_AND_INJECT,
            "软重启" to AbScopeMenuAction.SOFT_REBOOT,
            "重启设备" to AbScopeMenuAction.REBOOT_DEVICE,
            "恢复默认设置" to AbScopeMenuAction.RESET_DEFAULTS,
            "卸载本模块" to AbScopeMenuAction.UNINSTALL,
        )
        items.forEach { (label, action) ->
            GlassMenuItem(text = label) {
                dismiss()
                actions.onScopeMenuAction(action)
            }
        }
    }
}

// ---------------------------------------------------------------- 主条目（首页/功能/设置 tab）

@Composable
private fun MiuixMainEntry(
    state: AbUiState,
    actions: AbUiActions,
    dark: Boolean,
    backdrop: LayerBackdrop?,
    blurEnabled: Boolean,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val navigator = LocalAbNavigator.current
    val scrollBehavior = MiuixScrollBehavior()
    val title = when (tab) {
        0 -> "首页"
        1 -> "功能"
        else -> "设置"
    }
    val openPage: (String) -> Unit = { navigator.push(AbRoute.Sub(it)) }

    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            GlassTopAppBar(
                title = title,
                largeTitle = title,
                actions = { ScopeMenuButton(actions) },
                backdrop = backdrop,
                progressiveBlur = blurEnabled,
                scrollBehavior = scrollBehavior,
            )
        },
        bottomBar = {
            MiuixBottomBar(tab, state, blurEnabled, backdrop) { tab = it }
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
                when (tab) {
                    0 -> MiuixHomePage(state, actions, dark, openPage)
                    1 -> MiuixFeaturesPage(state, actions, openPage)
                    else -> MiuixSettingsPage(state, openPage)
                }
            }
        }
    }
}

/** 底栏双样式：KSU 默认普通玻璃导航；开关打开时用从 KSU 提取的液态玻璃悬浮底栏。 */
@Composable
private fun MiuixBottomBar(
    selected: Int,
    state: AbUiState,
    blurEnabled: Boolean,
    backdrop: LayerBackdrop?,
    onSelect: (Int) -> Unit,
) {
    if (state.enableFloatingBottomBar && backdrop != null) {
        FloatingBottomBar(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            selectedIndex = selected,
            onSelected = onSelect,
            backdrop = backdrop,
            tabsCount = navItems.size,
            isBlurEnabled = blurEnabled,
        ) { activateTab ->
            navItems.forEachIndexed { index, (label, icon) ->
                FloatingBottomBarItem(
                    selected = selected == index,
                    onClick = { activateTab(index) },
                ) {
                    Icon(imageVector = icon, contentDescription = label)
                    Text(text = label)
                }
            }
        }
    } else if (backdrop != null) {
        // KSU 默认：普通玻璃导航条（图三底部那种）。
        GlassNavigationBar(
            items = navItems.map { (label, icon) ->
                GlassNavigationItem(icon = icon, label = label, contentDescription = label)
            },
            selectedIndex = selected,
            onSelect = onSelect,
            backdrop = backdrop,
        )
    } else {
        // 设备不支持 RuntimeShader：降级为普通文本导航也能切 tab。
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            navItems.forEachIndexed { index, (label, _) ->
                TextButton(text = label, onClick = { onSelect(index) })
            }
        }
    }
}

/** 二级页入口：通过 LocalAbNavigator 压栈，标题/返回/右上角菜单各自一份。 */
@Composable
private fun MiuixSubEntry(
    page: String,
    state: AbUiState,
    actions: AbUiActions,
    dark: Boolean,
    backdrop: LayerBackdrop?,
    blurEnabled: Boolean,
) {
    val navigator = LocalAbNavigator.current
    val openPage: (String) -> Unit = { navigator.push(AbRoute.Sub(it)) }
    val scrollBehavior = MiuixScrollBehavior()
    val title = pageTitle(page)

    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            GlassTopAppBar(
                title = title,
                largeTitle = title,
                navigationIcon = {
                    GlassIconButton(onClick = { navigator.pop() }) {
                        Icon(AbIcons.Back, contentDescription = "返回")
                    }
                },
                actions = { ScopeMenuButton(actions) },
                backdrop = backdrop,
                progressiveBlur = blurEnabled,
                scrollBehavior = scrollBehavior,
            )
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
                AbSubPage(page, state, actions, dark, openPage)
            }
        }
    }
}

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

private val navItems = listOf(
    "首页" to AbIcons.Home,
    "功能" to AbIcons.Feature,
    "设置" to AbIcons.Settings,
)
