package com.android.antiburn.ui

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar as M3NavigationBar
import androidx.compose.material3.NavigationBarItem as M3NavigationBarItem
import androidx.compose.material3.Text as M3Text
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
import androidx.compose.ui.unit.dp
import com.itos.coui.button.Button
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.dialog.Dialog
import com.itos.coui.layout.CouiPageColors
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.layout.Item
import com.itos.coui.layout.Scaffold
import com.itos.coui.menu.CouiMenuDefaults
import com.itos.coui.menu.CouiMenuItem
import com.itos.coui.menu.Menu
import com.itos.coui.menu.ProvideCouiMenuBackdrop
import com.itos.coui.menu.rememberCouiWindowBackdrop
import com.itos.coui.navigation.CouiNavigationItem
import com.itos.coui.navigation.NavigationBar
import com.itos.coui.scroll.couiVerticalScroll
import com.itos.coui.slider.Slider
import com.itos.coui.switch.Switch
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.textfield.TextField
import com.itos.coui.theme.LocalCouiDarkTheme
import com.itos.coui.topappbar.TopAppBar
import com.android.antiburn.BuildConfig
import com.android.antiburn.HintBar
import com.android.antiburn.R
import com.android.antiburn.UiPalette
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.sp
import com.itos.coui.effect.LocalCouiContourGlowEnabled
import com.itos.coui.floatingactionbutton.CouiFabDefaults
import com.itos.coui.floatingactionbutton.Fab
import com.itos.coui.icons.CouiIcons
import com.itos.coui.theme.CouiTheme
import com.itos.coui.topappbar.CouiTopAppBarButtonDefaults
import com.itos.coui.topappbar.CouiTopAppBarDefaults
import com.itos.coui.topappbar.LargeTopAppBar
import com.itos.coui.topappbar.TopAppBarButton
import kotlin.math.roundToInt

/**
 * COUI-Kit 版界面入口。功能层唯一需要调用的就是这个函数。
 *
 * 接线遵循 skills/coui-kit/SKILL.md：
 * - 宿主已有 Material 3 主题 → 不在页面根部包 CouiTheme，改由 Application 里
 *   Coui.initialize(CouiMaterial3Style()) 桥接，COUI 组件在消费处读取 MaterialTheme。
 * - 正文背景源由 COUI Scaffold 自动提供（顶栏 / 底栏直接读 LocalCouiBackdrop）。
 * - 窗口背景源由 ProvideCouiMenuBackdrop 提供，Dialog 用 rememberCouiWindowBackdrop，禁止自采样。
 * - 独立深浅模式显式提供 LocalCouiDarkTheme。
 * - NavigationBar 要求 API 34+，低版本降级为宿主 M3 等价入口。
 */
@Composable
fun AntiburnUi(state: AbUiState, actions: AbUiActions) {
    val dark = isSystemInDarkTheme()
    MaterialTheme(colorScheme = UiPalette.scheme(dark)) {
        CompositionLocalProvider(LocalCouiDarkTheme provides dark) {
            ProvideCouiMenuBackdrop { windowModifier ->
                Box(Modifier.fillMaxSize().then(windowModifier)) {
                    AbContent(state, actions, dark)
                }
            }
        }
    }
}

@Composable
private fun AbContent(state: AbUiState, actions: AbUiActions, dark: Boolean) {
    // 纯 UI 状态（导航 / 页面栈 / 弹窗 / 悬浮球位置）全部留在 UI 层，功能层完全不感知。
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var page by rememberSaveable { mutableStateOf<String?>(null) }
    var choice by rememberSaveable { mutableStateOf<String?>(null) }
    var ballX by rememberSaveable { mutableFloatStateOf(0f) }
    var ballY by rememberSaveable { mutableFloatStateOf(0f) }
    BackHandler(enabled = page != null) { page = null }

    val colors = CouiPageDefaults.themeColors(dark)
    val density = LocalDensity.current
    val navItems = remember {
        listOf(
            CouiNavigationItem("首页", AbIcons.Home),
            CouiNavigationItem("功能", AbIcons.Feature),
            // v3.7.2：原「关于」tab 改为「设置」，承载原首页的全部设置项。
            // 新的「关于」页从首页卡片按钮进入（二级页）。
            CouiNavigationItem("设置", AbIcons.Settings),
        )
    }
    val title = if (page == null) {
        when (tab) {
            0 -> "首页"
            1 -> "功能"
            else -> "设置"
        }
    } else {
        pageTitle(page!!)
    }

    // 折叠大标题：换 tab / 换二级页重建滚动状态，避免沿用上一页的滚动位置与折叠量。
    val scrollState = remember(tab, page) { ScrollState(0) }
    // COUI 17.0.0 的公开重载只收 canScroll；本页非常驻搜索，读正文滚动范围即可。
    val behavior = CouiTopAppBarDefaults.exitUntilCollapsedScrollBehavior(
        canScroll = { scrollState.maxValue > 0 },
    )

    // 可拖拽的圆形液态玻璃返回键只在二级页出现；位置保存在 UI 层，旋转后不丢。
    val backBall: (@Composable BoxScope.() -> Unit)? = if (page != null) {
        {
            DraggableLiquidBackBall(
                dark = dark,
                colors = colors,
                offsetX = ballX,
                offsetY = ballY,
                onMove = { x, y -> ballX = x; ballY = y },
                onBack = { page = null },
            )
        }
    } else null

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize().nestedScroll(behavior.nestedScrollConnection),
            containerColor = colors.background,
            topBar = {
                LargeTopAppBar(
                    title = { M3Text(text = title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = {
                        if (page != null) {
                            LiquidBackButton(dark = dark, colors = colors) { page = null }
                        }
                    },
                    actions = {
                        // 参考图右上角圆形按钮：点开 COUI Menu 下拉，集中放作用域/重启类高危操作。
                        ScopeOverflowMenu(actions, dark, colors)
                    },
                    scrollBehavior = behavior,
                    dark = dark,
                    colors = CouiTopAppBarDefaults.colors(dark = dark),
                )
            },
            bottomBar = {
                if (page == null) {
                    if (Build.VERSION.SDK_INT >= 34) {
                        NavigationBar(
                            items = navItems,
                            selectedIndex = tab,
                            onSelection = { tab = it },
                            dark = dark,
                        )
                    } else {
                        // SKILL.md：API 34 以下必须保留宿主等价入口，不能直调 COUI NavigationBar。
                        FallbackNavigationBar(navItems, tab) { tab = it }
                    }
                }
            },
            floatingActionButton = backBall,
        ) { padding ->
            // 折叠栏收起后的顶部留白由 behavior.state.contentPadding 补偿；
            // 普通 Column + 滚动时，padding / consumeWindowInsets 放在滚动之后。
            val contentPadding = remember(behavior, padding, density) {
                behavior.state.contentPadding(padding, density)
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .couiVerticalScroll(scrollState)
                    .padding(contentPadding)
                    .consumeWindowInsets(padding)
                    .padding(bottom = CouiPageDefaults.groupSpacing),
            ) {
                if (page == null) {
                    when (tab) {
                        0 -> AbHomePage(state, actions, colors, { page = it })
                        1 -> AbFeaturesPage(state, actions, dark, colors) { page = it }
                        // v3.7.2：第三个 tab 由「关于」改「设置」，承载原首页全部设置项。
                        else -> AbSettingsPage(state, actions, dark, colors, { page = it }, { choice = it })
                    }
                } else {
                    AbSubPage(page!!, state, actions, dark, colors, { choice = it }, { page = it })
                }
            }
        }

        // 弹窗常驻在组合中，靠 visible 控制显隐（SKILL.md：禁止外包 if，否则丢退场动画）。
        AbDialogs(state, actions, dark, choice) { choice = null }

        HintBar(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 20.dp)
                .padding(bottom = if (page == null) 96.dp else 24.dp),
        )
    }
}

// ---------------------------------------------------------------- 运行状态卡片（KernelSU 图一两态）

/**
 * v3.7.4：首页顶部运行状态卡，按 KernelSU 图一重写成「工作中 / 未工作」两态。
 *
 * <p>视觉参照图一（浅绿底 + 大号粗体状态字 + 右侧绿色对勾圆章），但全部用 COUI 的
 * 平滑超椭圆 [CouiPageDefaults.shape] 与 [CouiPageColors] 配色实现，不搬 MIUI 原生控件。
 * 用户明确「只分工作中 / 未工作、不显示版本」，所以卡内只有状态字 + 一行引擎说明，
 * 没有版本号。工作中需要同时满足：配置已加载、Root 已授权、作用域已勾齐、总开关打开。</p>
 */
@Composable
private fun WorkingStateCard(state: AbUiState, colors: CouiPageColors) {
    val dark = isSystemInDarkTheme()
    val working = state.loaded && state.rootOk && state.scopeGranted && state.config.enableStatus

    // 工作中：浅绿底 + 深绿字 + 绿色对勾圆章；未工作：中性底 + 常规字 + 灰色警示圆章。
    val cardBg = if (working) {
        if (dark) Color(0xFF1E3A2B) else Color(0xFFE3F5EA)
    } else {
        if (dark) Color(0xFF2C2C2E) else colors.card
    }
    val titleColor = if (working) {
        if (dark) Color(0xFFB6EBCC) else Color(0xFF14532D)
    } else {
        colors.title
    }
    val summaryColor = if (working) {
        if (dark) Color(0xFF8FC8A8) else Color(0xFF2F7A4F)
    } else {
        colors.summary
    }
    val badgeColor = if (working) Color(0xFF2FB96B) else colors.disabled

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = CouiPageDefaults.horizontalMargin, vertical = CouiPageDefaults.groupSpacing)
            .height(112.dp)
            .clip(CouiPageDefaults.shape)
            .background(cardBg),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CouiPageDefaults.rowPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                M3Text(
                    text = if (working) "工作中" else "未工作",
                    color = titleColor,
                    fontWeight = FontWeight.Bold,
                    fontSize = 24.sp,
                    maxLines = 1,
                )
                Spacer(Modifier.height(4.dp))
                CouiText(
                    text = if (working) {
                        "${engineLabel(state.config.engine)} · 保护运行中"
                    } else {
                        "请检查 Root、LSPosed 作用域与总开关"
                    },
                    kind = CouiTextKind.ItemSummary,
                    color = summaryColor,
                )
            }
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(badgeColor),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (working) AbIcons.Check else AbIcons.Warning,
                    contentDescription = if (working) "工作中" else "未工作",
                    tint = Color.White,
                    modifier = Modifier.size(34.dp),
                )
            }
        }
    }
}

// ---------------------------------------------------------------- 推荐作用域卡片 / 右上角菜单

/**
 * 首页作用域卡片，两种形态：
 * - 未勾齐（图一）：橙色警告三角 + "缺少推荐作用域" + 缺失应用名，分割线后是"申请推荐作用域 >"入口。
 * - 已勾齐（图二）：变成普通单行 Item，副标题显示 "LSPosed 已连接 · vX · Root 权限 · KernelSU"。
 * 状态全部来自 [AbUiState]，点击交给 [AbUiActions]，本函数不跑 su、不读配置。
 */
@Composable
private fun ScopeCard(
    state: AbUiState,
    actions: AbUiActions,
    colors: CouiPageColors,
) {
    if (state.scopeGranted) {
        Group(colors = colors) {
            Item(
                onClick = actions.onApplyScope,
                title = { CouiText(text = "申请推荐作用域", kind = CouiTextKind.ItemTitle, color = colors.title) },
                summary = {
                    CouiText(
                        text = state.scopeStatusLine,
                        kind = CouiTextKind.ItemSummary,
                        color = colors.summary,
                    )
                },
                trailing = {
                    Icon(AbIcons.Chevron, contentDescription = null, tint = colors.summary, modifier = Modifier.size(20.dp))
                },
            )
        }
    } else {
        Group(colors = colors) {
            Item(
                icon = {
                    Icon(
                        AbIcons.Warning,
                        contentDescription = "警告",
                        tint = Color(0xFFE8892B),
                        modifier = Modifier.size(28.dp),
                    )
                },
                title = { CouiText(text = "缺少推荐作用域", kind = CouiTextKind.ItemTitle, color = colors.title) },
                summary = {
                    CouiText(
                        text = state.scopeMissing.ifEmpty { "正在检测缺失的作用域…" },
                        kind = CouiTextKind.ItemSummary,
                        color = colors.summary,
                    )
                },
            )
            Divider()
            Item(
                onClick = actions.onApplyScope,
                title = { CouiText(text = "申请推荐作用域", kind = CouiTextKind.ItemTitle, color = colors.title) },
                trailing = {
                    Icon(AbIcons.Chevron, contentDescription = null, tint = colors.summary, modifier = Modifier.size(20.dp))
                },
            )
        }
    }
}

/**
 * 右上角圆形按钮 + COUI Menu 下拉（图三）。菜单项文字色按参考图还原：
 * 普通项是危险操作(红)，最后"清理并卸载"用 selected 取主色(绿)。
 * Menu 常驻组合、expanded 控制显隐；窗口背景源由根部 ProvideCouiMenuBackdrop 提供。
 */
@Composable
private fun ScopeOverflowMenu(
    actions: AbUiActions,
    dark: Boolean,
    colors: CouiPageColors,
) {
    var expanded by remember { mutableStateOf(false) }
    val items = remember {
        listOf(
            CouiMenuItem(AbScopeMenuAction.RESTART_SCOPE_AND_INJECT, "重启作用域", icon = AbIcons.Refresh),
            CouiMenuItem(AbScopeMenuAction.SOFT_REBOOT, "软重启", icon = AbIcons.Restore),
            CouiMenuItem(AbScopeMenuAction.REBOOT_DEVICE, "重启设备", icon = AbIcons.Power),
            CouiMenuItem(AbScopeMenuAction.RESET_DEFAULTS, "恢复全部默认设置", icon = AbIcons.Restore),
            CouiMenuItem(AbScopeMenuAction.UNINSTALL, "清理并卸载", icon = AbIcons.Delete, selected = true),
        )
    }
    // 危险操作整体红字；selected 项(卸载)用绿色主色做区分，贴近参考图。
    val menuStyle = CouiMenuDefaults.style(dark = dark).let { base ->
        base.copy(
            colors = base.colors.copy(
                primary = Color(0xFF2E9E63),
                onSurface = if (dark) Color(0xFFF08A82) else Color(0xFFC5342B),
                onSurfaceVariant = if (dark) Color(0xFFF08A82) else Color(0xFFC5342B),
            )
        )
    }
    // overlays.md「按钮菜单」范式：Box 只包单个按钮，Menu 并列，省略 anchor。
    Box {
        if (Build.VERSION.SDK_INT >= 34) {
            TopAppBarButton(
                onClick = { expanded = true },
                style = CouiTopAppBarButtonDefaults.style(dark = dark),
                themeTint = CouiTheme.materialTintFor(dark),
            ) {
                Icon(AbIcons.More, contentDescription = "作用域操作", tint = colors.title, modifier = Modifier.size(22.dp))
            }
        } else {
            IconButton(onClick = { expanded = true }) {
                Icon(AbIcons.More, contentDescription = "作用域操作", tint = colors.title)
            }
        }
        Menu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            items = items,
            onItemClick = { item ->
                expanded = false
                actions.onScopeMenuAction(item.value)
            },
            style = menuStyle,
            offset = DpOffset(0.dp, 4.dp),
        )
    }
}

// ---------------------------------------------------------------- 首页

@Composable
private fun AbHomePage(
    state: AbUiState,
    actions: AbUiActions,
    colors: CouiPageColors,
    openPage: (String) -> Unit,
) {
    // v3.7.4：首页只保留运行状态卡、作用域卡片、操作按钮与「关于」入口。
    // 运行状态卡按 KernelSU 图一重写成「工作中 / 未工作」两态，用 COUI 形状与配色实现，
    // 不搬 MIUI 原生控件；分组小字与「写入状态」按用户要求去掉。
    WorkingStateCard(state, colors)

    // 借鉴参考应用的"推荐作用域"卡片：缺作用域时橙色警告(图一)，勾齐后变完成态(图二)。
    ScopeCard(state, actions, colors)

    ActionButtons(actions)

    // v3.7.2：关于入口从底部导航挪到首页卡片按钮。
    Group(colors = colors) {
        Item(
            onClick = { openPage(AbPage.ABOUT) },
            title = { CouiText(text = "关于", kind = CouiTextKind.ItemTitle, color = colors.title) },
            trailing = { Icon(AbIcons.Chevron, contentDescription = null, modifier = Modifier.size(20.dp)) },
        )
    }
}

@Composable
private fun ActionButtons(actions: AbUiActions) {
    // v3.7.2：去除「重启系统界面」按钮（右上角菜单已有全局重启），只留上传/导出日志。
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Button(modifier = Modifier.weight(1f), text = "上传日志", onClick = actions.onUploadLogs)
        Button(modifier = Modifier.weight(1f), text = "导出日志", onClick = actions.onExportLogs)
    }
}

// ---------------------------------------------------------------- 功能页

@Composable
private fun AbFeaturesPage(
    state: AbUiState,
    actions: AbUiActions,
    dark: Boolean,
    colors: CouiPageColors,
    openPage: (String) -> Unit,
) {
    // v3.7.2：总开关从首页移到功能页；分组小字按要求去除。
    val c = state.config
    Group(colors = colors) {
        Item(
            onClick = { actions.onConfigChange { s -> s.copy(enableStatus = !s.enableStatus) } },
            title = { CouiText(text = "防烧屏总开关", kind = CouiTextKind.ItemTitle, color = colors.title) },
            summary = {
                CouiText(
                    text = if (c.enableStatus) "已开启：按周期隐藏状态栏 / 导航栏" else "已关闭：所有保护暂停",
                    kind = CouiTextKind.ItemSummary,
                    color = colors.summary,
                )
            },
            trailing = { Switch(checked = c.enableStatus, onCheckedChange = null, dark = dark) },
        )
    }

    Group(colors = colors) {
        val entries = listOf(
            Triple(AbPage.DOUYIN, "抖音", AbCatalog.douyin),
            Triple(AbPage.DRAMA, "红果短剧", AbCatalog.drama),
            Triple(AbPage.KUAISHOU, "快手", AbCatalog.kuaishou),
            Triple(AbPage.BILIBILI, "哔哩哔哩", AbCatalog.bilibili),
        )
        entries.forEachIndexed { i, (key, label, group) ->
            if (i > 0) Divider()
            Item(
                onClick = { openPage(key) },
                title = { CouiText(text = label, kind = CouiTextKind.ItemTitle, color = colors.title) },
                summary = {
                    CouiText(
                        text = "已开启 ${group.specs.count { it.get(state.config) }} / ${group.specs.size} 项",
                        kind = CouiTextKind.ItemSummary,
                        color = colors.summary,
                    )
                },
                trailing = { Icon(AbIcons.Chevron, contentDescription = null, modifier = Modifier.size(20.dp)) },
            )
        }
    }

    Group(colors = colors) {
        Item(
            onClick = actions.onEnableAll,
            title = { CouiText(text = "四个 App 区域开关一键全开", kind = CouiTextKind.ItemTitle, color = colors.title) },
        )
    }

    SpecGroupView(AbCatalog.general, state, actions, colors, dark)
}

// ---------------------------------------------------------------- 设置页（原「关于」tab，承载原首页全部设置）

@Composable
private fun AbSettingsPage(
    state: AbUiState,
    actions: AbUiActions,
    dark: Boolean,
    colors: CouiPageColors,
    openPage: (String) -> Unit,
    openChoice: (String) -> Unit,
) {
    val c = state.config
    // v3.7.2：原首页的「运行方式」+「设置入口」整体搬到这里；分组小字按要求去除。
    Group(colors = colors) {
        ChoiceRow("运行引擎", engineLabel(c.engine), colors) { openChoice("engine") }
        Divider()
        ChoiceRow("界面适配方案", uiStyleLabel(c.uiStyle), colors) { openChoice("uiStyle") }
        Divider()
        ChoiceRow("生效名单模式", listModeLabel(c.listMode), colors) { openChoice("listMode") }
        Divider()
        ChoiceRow("运行周期", "${c.hideSec}s 隐藏 / ${c.showSec}s 显示", colors) { openPage(AbPage.CYCLE) }
    }

    Group(colors = colors) {
        val entries = listOf(
            AbPage.STATUS to "状态栏与导航栏",
            AbPage.GENERAL to "通用辅助",
            AbPage.LIST to "生效名单",
            AbPage.INJECT to "注入状态与一键全开",
            AbPage.ALL to "全部设置",
        )
        entries.forEachIndexed { i, (key, label) ->
            if (i > 0) Divider()
            Item(
                onClick = { openPage(key) },
                title = { CouiText(text = label, kind = CouiTextKind.ItemTitle, color = colors.title) },
                trailing = { Icon(AbIcons.Chevron, contentDescription = null, modifier = Modifier.size(20.dp)) },
            )
        }
    }
}

// ---------------------------------------------------------------- 关于页（图二样式，首页卡片入口的二级页）

@Composable
private fun AboutBrandHeader(colors: CouiPageColors) {
    // 图二：居中的圆角图标 + 应用名 + 版本号。
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // v3.7.3 闪退修复：R.mipmap.ic_launcher 在 API 26+ 是 adaptive-icon（mipmap-anydpi-v26），
        // Compose 的 painterResource 只支持 VectorDrawable / PNG / JPG / WEBP，加载
        // AdaptiveIconDrawable 会抛 IllegalArgumentException，进入关于页即闪退。
        // 这里改用 drawable-nodpi 里的普通 PNG（ic_launcher_fg），不经过自适应图标解析。
        Image(
            painter = painterResource(R.drawable.ic_launcher_fg),
            contentDescription = null,
            modifier = Modifier
                .size(96.dp)
                .clip(RoundedCornerShape(22.dp)),
        )
        Spacer(Modifier.height(12.dp))
        CouiText(text = "防止烧屏", kind = CouiTextKind.ItemTitle, color = colors.title)
        Spacer(Modifier.height(4.dp))
        CouiText(text = "版本 v${BuildConfig.VERSION_NAME}", kind = CouiTextKind.ItemSummary, color = colors.summary)
    }
}

@Composable
private fun AbAboutPage(
    state: AbUiState,
    actions: AbUiActions,
    colors: CouiPageColors,
    openPage: (String) -> Unit,
) {
    // 图二「关于」页：品牌头 + 运行状态 / 项目与社区 / 协议与说明 / 开源项目四组。
    AboutBrandHeader(colors)

    // v3.7.3：运行状态——申请推荐作用域入口 + 真实 LSP 版本 + 真实 root 管理器全称。
    // 数值全部来自功能层只读自检（AbUiState），UI 不跑 su、不读 PackageManager。
    Group(title = "运行状态", colors = colors) {
        Item(
            onClick = actions.onApplyScope,
            title = { CouiText(text = "申请推荐作用域", kind = CouiTextKind.ItemTitle, color = colors.title) },
            summary = {
                CouiText(
                    text = if (state.scopeGranted) "推荐作用域已全部授权" else state.scopeMissing,
                    kind = CouiTextKind.ItemSummary,
                    color = colors.summary,
                )
            },
            trailing = { Icon(AbIcons.Chevron, contentDescription = null, modifier = Modifier.size(20.dp)) },
        )
        Divider()
        Item(
            title = { CouiText(text = "LSPosed已连接", kind = CouiTextKind.ItemTitle, color = colors.title) },
            trailing = {
                CouiText(
                    text = if (state.lspVersion.isEmpty()) "未检测到" else "v${state.lspVersion}",
                    kind = CouiTextKind.ItemValue,
                    color = colors.summary,
                )
            },
        )
        Divider()
        Item(
            title = { CouiText(text = "Root权限", kind = CouiTextKind.ItemTitle, color = colors.title) },
            trailing = {
                CouiText(
                    text = state.rootManager.ifEmpty { "未检测到" },
                    kind = CouiTextKind.ItemValue,
                    color = colors.summary,
                )
            },
        )
    }

    Group(title = "项目与社区", colors = colors) {
        val links = listOf(
            "GitHub" to "https://github.com/xioo0317/antiburn",
            "发布页 / 下载更新" to "https://github.com/xioo0317/antiburn/releases/latest",
            "提交 Issue" to "https://github.com/xioo0317/antiburn/issues",
        )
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

    Group(title = "协议与说明", colors = colors) {
        val entries = listOf(
            AbPage.SUGGEST to "功能建议",
            AbPage.THANKS to "致谢名单",
            AbPage.DONATE to "公益与捐赠",
            AbPage.LINKS to "相关链接",
        )
        entries.forEachIndexed { i, (key, label) ->
            if (i > 0) Divider()
            Item(
                onClick = { openPage(key) },
                title = { CouiText(text = label, kind = CouiTextKind.ItemTitle, color = colors.title) },
                trailing = { Icon(AbIcons.Chevron, contentDescription = null, modifier = Modifier.size(20.dp)) },
            )
        }
    }

    Group(title = "开源项目", colors = colors) {
        // 本模块真实依赖（与 build.gradle 一致），右侧显示各自的开源协议。
        val libs = listOf(
            "COUI-Kit" to "MPL 2.0",
            "libxposed" to "Apache 2.0",
            "Shizuku" to "Apache 2.0",
            "kotlinx.coroutines" to "Apache 2.0",
            "Jetpack Compose" to "Apache 2.0",
        )
        libs.forEachIndexed { i, (name, license) ->
            if (i > 0) Divider()
            Item(
                title = { CouiText(text = name, kind = CouiTextKind.ItemTitle, color = colors.title) },
                trailing = { CouiText(text = license, kind = CouiTextKind.ItemSummary, color = colors.summary) },
            )
        }
    }
}

// ---------------------------------------------------------------- 二级页

@Composable
private fun AbSubPage(
    page: String,
    state: AbUiState,
    actions: AbUiActions,
    dark: Boolean,
    colors: CouiPageColors,
    openChoice: (String) -> Unit,
    openPage: (String) -> Unit,
) {
    when (page) {
        AbPage.ABOUT -> AbAboutPage(state, actions, colors, openPage)
        AbPage.CYCLE -> CycleGroup(state, actions, colors, dark)
        AbPage.LIST -> ListGroup(state, actions, colors, dark, openChoice)
        AbPage.INJECT -> InjectGroup(actions, colors)
        AbPage.LINKS, AbPage.SUGGEST, AbPage.THANKS, AbPage.DONATE -> InfoGroup(page, actions, colors)
        else -> AbCatalog.groups(page).forEach { SpecGroupView(it, state, actions, colors, dark) }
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
private fun ListGroup(
    state: AbUiState,
    actions: AbUiActions,
    colors: CouiPageColors,
    dark: Boolean,
    openChoice: (String) -> Unit,
) {
    val c = state.config
    val isBlack = c.listMode == "black"
    var draft by rememberSaveable(c.listMode) {
        mutableStateOf(if (isBlack) c.blackList else c.whiteList)
    }
    Group(
        title = "生效名单",
        colors = colors,
        footer = "可直接填包名（逗号 / 换行分隔），也可打开应用选择页勾选。",
    ) {
        ChoiceRow("名单模式", listModeLabel(c.listMode), colors) { openChoice("listMode") }
        Divider()
        Column(Modifier.padding(16.dp)) {
            TextField(
                value = draft,
                onValueChange = { draft = it },
                maxLines = 6,
                title = "名单内容",
                placeholder = "com.example.app, com.example.other",
                dark = dark,
            )
            Spacer(Modifier.height(8.dp))
            Button(
                text = "保存名单",
                onClick = {
                    actions.onConfigChange { s ->
                        if (s.listMode == "black") s.copy(blackList = draft) else s.copy(whiteList = draft)
                    }
                },
                style = CouiButtonStyle.Primary,
            )
        }
        Divider()
        Item(
            onClick = actions.onOpenList,
            title = { CouiText(text = "打开应用选择页", kind = CouiTextKind.ItemTitle, color = colors.title) },
            trailing = { Icon(AbIcons.Chevron, contentDescription = null, modifier = Modifier.size(20.dp)) },
        )
        Divider()
        Item(
            onClick = actions.onSelfCheck,
            title = { CouiText(text = "名单生效自检", kind = CouiTextKind.ItemTitle, color = colors.title) },
            summary = { CouiText(text = "读取磁盘配置并说明命中判定方式", kind = CouiTextKind.ItemSummary, color = colors.summary) },
        )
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

@Composable
private fun InfoGroup(page: String, actions: AbUiActions, colors: CouiPageColors) {
    val links: List<Pair<String, String>> = when (page) {
        AbPage.LINKS -> listOf(
            "项目主页" to "https://github.com/wumisc/antiburn",
            "发布页" to "https://github.com/wumisc/antiburn/releases/latest",
            "COUI-Kit" to "https://github.com/ItosEO/COUI-Kit",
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

// ---------------------------------------------------------------- 通用组件

@Composable
private fun SpecGroupView(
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

@Composable
private fun ChoiceRow(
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

/** API 34 以下的底栏降级入口：保留宿主 M3 等价导航，不直调 COUI NavigationBar。 */
@Composable
private fun FallbackNavigationBar(
    items: List<CouiNavigationItem>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    M3NavigationBar {
        items.forEachIndexed { i, item ->
            M3NavigationBarItem(
                selected = selected == i,
                onClick = { onSelect(i) },
                icon = { Icon(item.icon, contentDescription = item.title) },
                label = { M3Text(text = item.title, maxLines = 1) },
            )
        }
    }
}

// ---------------------------------------------------------------- 弹窗

@Composable
private fun AbDialogs(
    state: AbUiState,
    actions: AbUiActions,
    dark: Boolean,
    choice: String?,
    onCloseChoice: () -> Unit,
) {
    val backdrop = rememberCouiWindowBackdrop()
    val material = if (CouiDialogDefaults.isMaterialSupported() && backdrop != null) {
        CouiDialogDefaults.material(dark)
    } else {
        null
    }

    AbChoiceDialog(
        visible = choice == "engine",
        title = "运行引擎",
        choices = ENGINE_CHOICES,
        selectedValue = state.config.engine,
        onSelect = { actions.onConfigChange { s -> s.copy(engine = it) } },
        onDismiss = onCloseChoice,
        dark = dark,
    )
    AbChoiceDialog(
        visible = choice == "uiStyle",
        title = "界面适配方案",
        choices = UI_STYLE_CHOICES,
        selectedValue = state.config.uiStyle,
        onSelect = { actions.onConfigChange { s -> s.copy(uiStyle = it) } },
        onDismiss = onCloseChoice,
        dark = dark,
    )
    AbChoiceDialog(
        visible = choice == "listMode",
        title = "生效名单模式",
        choices = LIST_MODE_CHOICES,
        selectedValue = state.config.listMode,
        onSelect = { actions.onConfigChange { s -> s.copy(listMode = it) } },
        onDismiss = onCloseChoice,
        dark = dark,
    )

    // 上传日志同意：Dialog 常驻并传 visible，由库保留退场窗口。
    Dialog(
        visible = state.showUploadConsent,
        onDismissRequest = actions.onDenyUpload,
        confirmAction = CouiDialogAction(text = "同意并上传", onClick = actions.onAgreeUpload),
        dismissAction = CouiDialogAction(text = "取消", onClick = actions.onDenyUpload),
        dark = dark,
        title = "上传诊断日志",
        message = "将把本模块的诊断日志上传到开发者服务器用于排查问题。首次上传需要你的同意，不同意不会发起任何上传。",
        backdrop = backdrop,
        material = material,
    )

    // 正式版更新提示（两个渠道 + 稍后）。
    Dialog(
        visible = state.updateVersion != null,
        onDismissRequest = actions.onUpdateLater,
        confirmAction = CouiDialogAction(text = "GitHub 下载", onClick = actions.onUpdateGithub),
        neutralAction = CouiDialogAction(text = "移动云盘", onClick = actions.onUpdateCloud),
        dismissAction = CouiDialogAction(text = "稍后", onClick = actions.onUpdateLater),
        dark = dark,
        title = "发现新版本",
        message = "v${state.updateVersion ?: ""} 已发布，可前往下载更新。",
        backdrop = backdrop,
        material = material,
    )

    // v3.7.0 首次 Root 检测引导（图二/图三）：失败态「退出 / 重新检测」，
    // 成功态「退出 / 继续」。通过一次后功能层写标记，之后不再弹。
    Dialog(
        visible = state.showRootGuide,
        onDismissRequest = actions.onExitRootGuide,
        confirmAction = if (state.rootOk) {
            CouiDialogAction(text = "继续", onClick = actions.onContinueRootGuide)
        } else {
            CouiDialogAction(text = "重新检测", onClick = actions.onRetryRootDetect)
        },
        dismissAction = CouiDialogAction(text = "退出", onClick = actions.onExitRootGuide),
        dark = dark,
        title = "Root 权限检测",
        message = if (state.rootOk) {
            "已获取 Root 权限，可以继续使用防止烧屏"
        } else {
            "防止烧屏必须获得 Root 权限。请在 Root 管理器中允许防止烧屏获取权限，然后重新检测。"
        },
        backdrop = backdrop,
        material = material,
    )
}

@Composable
private fun AbChoiceDialog(
    visible: Boolean,
    title: String,
    choices: List<AbChoice>,
    selectedValue: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    dark: Boolean,
) {
    val backdrop = rememberCouiWindowBackdrop()
    val material = if (CouiDialogDefaults.isMaterialSupported() && backdrop != null) {
        CouiDialogDefaults.material(dark)
    } else {
        null
    }
    Dialog(
        visible = visible,
        onDismissRequest = onDismiss,
        confirmAction = CouiDialogAction(text = "关闭", onClick = onDismiss),
        dark = dark,
        title = title,
        backdrop = backdrop,
        material = material,
    ) {
        val colors = CouiPageDefaults.themeColors(dark)
        choices.forEachIndexed { i, c ->
            if (i > 0) Divider()
            Item(
                onClick = { onSelect(c.value); onDismiss() },
                title = { CouiText(text = c.label, kind = CouiTextKind.ItemTitle, color = colors.title) },
                summary = if (c.summary.isEmpty()) null else {
                    { CouiText(text = c.summary, kind = CouiTextKind.ItemSummary, color = colors.summary) }
                },
                trailing = {
                    if (c.value == selectedValue) {
                        Icon(
                            AbIcons.Check,
                            contentDescription = "已选中",
                            tint = colors.accent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                },
            )
        }
    }
}

// ---------------------------------------------------------------- 折叠标题 / 液态玻璃返回键

/**
 * 顶栏圆形液态玻璃返回键：COUI TopAppBarButton（API 34+），本身带 COUI 的
 * 按压缩放、点触光与拖拽越过触摸阈值后的跟手形变。API 34 以下退回宿主 M3 入口。
 */
@Composable
private fun LiquidBackButton(dark: Boolean, colors: CouiPageColors, onBack: () -> Unit) {
    if (Build.VERSION.SDK_INT >= 34) {
        TopAppBarButton(
            onClick = onBack,
            style = CouiTopAppBarButtonDefaults.style(dark = dark),
            themeTint = CouiTheme.materialTintFor(dark),
        ) {
            Icon(
                CouiIcons.Filled.Back,
                contentDescription = "返回",
                tint = colors.title,
                modifier = Modifier.size(24.dp),
            )
        }
    } else {
        IconButton(onClick = onBack) {
            Icon(AbIcons.Back, contentDescription = "返回", tint = colors.title)
        }
    }
}

/**
 * 可拖拽的圆形液态玻璃返回球：放在 COUI Scaffold 的 floatingActionButton 槽位，
 * 由 Scaffold 提供不含按钮自身的正文背景源。视觉用 COUI Fab（API 34+ 浮动材质），
 * 低版本用等价的纯色圆形按钮；位置、拖拽与点击都由外层手势统一接管。
 */
@Composable
private fun BoxScope.DraggableLiquidBackBall(
    dark: Boolean,
    colors: CouiPageColors,
    offsetX: Float,
    offsetY: Float,
    onMove: (Float, Float) -> Unit,
    onBack: () -> Unit,
) {
    val density = LocalDensity.current
    // pointerInput(Unit) 不会因重组重启，用 updated state 保证手势内读到最新位置。
    val currentX by rememberUpdatedState(offsetX)
    val currentY by rememberUpdatedState(offsetY)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val sizePx = with(density) { 56.dp.toPx() }
        val marginPx = with(density) { 16.dp.toPx() }
        val minX = with(density) { -(maxWidth.toPx() - sizePx - marginPx * 2).coerceAtLeast(0f) }
        val minY = with(density) { -(maxHeight.toPx() - sizePx - marginPx * 2).coerceAtLeast(0f) }
        val x = offsetX.coerceIn(minX, 0f)
        val y = offsetY.coerceIn(minY, 0f)
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                .padding(16.dp)
                .backBallGestures(
                    onDelta = { dx, dy ->
                        onMove(
                            (currentX + dx).coerceIn(minX, 0f),
                            (currentY + dy).coerceIn(minY, 0f),
                        )
                    },
                    onTap = onBack,
                ),
        ) {
            if (Build.VERSION.SDK_INT >= 34) {
                val c = colors.accent
                Fab(
                    onClick = {}, // 轻触由外层手势统一处理，避免拖拽误触发返回
                    dark = dark,
                    shape = CouiFabDefaults.circleShape,
                    material = CouiFabDefaults.material(c, dark),
                    shadow = CouiFabDefaults.shadow(
                        c, density.density, LocalCouiContourGlowEnabled.current,
                    ),
                ) {
                    Icon(
                        CouiIcons.Filled.Back,
                        contentDescription = "返回",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp),
                    )
                }
            } else {
                Box(
                    modifier = Modifier.size(56.dp).clip(CircleShape).background(colors.accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        CouiIcons.Filled.Back,
                        contentDescription = "返回",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}

/** 轻触返回；按住越过系统触摸阈值后按帧累计位移，把球拖到视口内任意位置。 */
private fun Modifier.backBallGestures(
    onDelta: (Float, Float) -> Unit,
    onTap: () -> Unit,
): Modifier = pointerInput(Unit) {
    val slop = viewConfiguration.touchSlop
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var started = false
        var last = down.position
        var released = false
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            val pos = change.position
            if (!started) {
                val dx = pos.x - down.position.x
                val dy = pos.y - down.position.y
                if (dx * dx + dy * dy >= slop * slop) {
                    started = true
                    onDelta(dx, dy)
                }
            } else {
                onDelta(pos.x - last.x, pos.y - last.y)
            }
            last = pos
            if (!change.pressed) {
                released = true
                break
            }
        }
        if (!started && released) onTap()
    }
}
