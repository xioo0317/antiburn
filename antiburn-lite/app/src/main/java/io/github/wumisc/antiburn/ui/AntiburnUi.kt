package io.github.wumisc.antiburn.ui

import android.os.Build
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.rememberScrollState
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
import io.github.wumisc.antiburn.HintBar
import io.github.wumisc.antiburn.UiPalette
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
    // 纯 UI 状态（导航 / 页面栈 / 弹窗）全部留在 UI 层，功能层完全不感知。
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var page by rememberSaveable { mutableStateOf<String?>(null) }
    var choice by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = page != null) { page = null }

    val colors = CouiPageDefaults.themeColors(dark)
    val navItems = remember {
        listOf(
            CouiNavigationItem("首页", AbIcons.Home),
            CouiNavigationItem("功能", AbIcons.Feature),
            CouiNavigationItem("关于", AbIcons.About),
        )
    }
    val title = if (page == null) {
        when (tab) {
            0 -> "防止烧屏"
            1 -> "功能"
            else -> "关于"
        }
    } else {
        pageTitle(page!!)
    }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = colors.background,
            topBar = {
                TopAppBar(
                    title = { M3Text(text = title, maxLines = 1) },
                    navigationIcon = {
                        if (page != null) {
                            IconButton(onClick = { page = null }) {
                                Icon(AbIcons.Back, contentDescription = "返回")
                            }
                        }
                    },
                    dark = dark,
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
        ) { padding ->
            // 普通 Column + 滚动时，padding / consumeWindowInsets 放在滚动之后。
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .couiVerticalScroll(rememberScrollState())
                    .padding(padding)
                    .consumeWindowInsets(padding)
                    .padding(bottom = CouiPageDefaults.groupSpacing),
            ) {
                if (page == null) {
                    when (tab) {
                        0 -> AbHomePage(state, actions, dark, colors, { page = it }, { choice = it })
                        1 -> AbFeaturesPage(state, actions, dark, colors) { page = it }
                        else -> AbAboutPage(actions, colors) { page = it }
                    }
                } else {
                    AbSubPage(page!!, state, actions, dark, colors) { choice = it }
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

// ---------------------------------------------------------------- 首页

@Composable
private fun AbHomePage(
    state: AbUiState,
    actions: AbUiActions,
    dark: Boolean,
    colors: CouiPageColors,
    openPage: (String) -> Unit,
    openChoice: (String) -> Unit,
) {
    val c = state.config

    Group(
        title = "总开关",
        colors = colors,
        footer = if (state.loaded) "改动会自动落盘，无需手动点保存。" else "正在读取配置…",
    ) {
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

    Group(
        title = "运行状态",
        colors = colors,
        footer = if (state.rootOk) "root 已授权，改动会写入系统配置。" else "未检测到 root：仍可保存到应用内配置。",
    ) {
        Item(title = { CouiText(text = state.status, kind = CouiTextKind.ItemTitle, color = colors.title) })
        Divider()
        Item(
            title = { CouiText(text = "写入状态", kind = CouiTextKind.ItemTitle, color = colors.title) },
            summary = {
                CouiText(
                    text = when {
                        state.restarting -> "正在重启系统界面…"
                        state.saving -> "正在写入配置…"
                        else -> "空闲 · 改动自动保存"
                    },
                    kind = CouiTextKind.ItemSummary,
                    color = colors.summary,
                )
            },
        )
    }

    ActionButtons(state, actions)

    Group(title = "运行方式", colors = colors) {
        ChoiceRow("运行引擎", engineLabel(c.engine), colors) { openChoice("engine") }
        Divider()
        ChoiceRow("界面适配方案", uiStyleLabel(c.uiStyle), colors) { openChoice("uiStyle") }
        Divider()
        ChoiceRow("生效名单模式", listModeLabel(c.listMode), colors) { openChoice("listMode") }
        Divider()
        ChoiceRow("运行周期", "${c.hideSec}s 隐藏 / ${c.showSec}s 显示", colors) { openPage(AbPage.CYCLE) }
    }

    Group(title = "设置入口", colors = colors) {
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

@Composable
private fun ActionButtons(state: AbUiState, actions: AbUiActions) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Button(
            modifier = Modifier.weight(1f),
            text = if (state.restarting) "重启中…" else "重启系统界面",
            onClick = actions.onRestartSystemUi,
            enabled = !state.restarting,
            style = CouiButtonStyle.Primary,
        )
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
    Group(
        title = "按应用设置",
        colors = colors,
        footer = "每个 App 的区域开关相互独立；「改了没反应」多数是对应开关没打开。",
    ) {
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

    Group(title = "快捷操作", colors = colors, footer = "一次性打开四个 App 的全部区域开关。") {
        Item(
            onClick = actions.onEnableAll,
            title = { CouiText(text = "四个 App 区域开关一键全开", kind = CouiTextKind.ItemTitle, color = colors.title) },
        )
    }

    SpecGroupView(AbCatalog.general, state, actions, colors, dark)
}

// ---------------------------------------------------------------- 关于页

@Composable
private fun AbAboutPage(actions: AbUiActions, colors: CouiPageColors, openPage: (String) -> Unit) {
    Group(title = "项目", colors = colors, footer = "防止烧屏 · 一个 LSPosed / 无障碍双引擎的防烧屏模块。") {
        val links = listOf(
            "项目主页" to "https://github.com/wumisc/antiburn",
            "发布页 / 下载更新" to "https://github.com/wumisc/antiburn/releases/latest",
            "提交 Issue" to "https://github.com/wumisc/antiburn/issues",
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

    Group(title = "更多", colors = colors) {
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
) {
    when (page) {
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
    Group(
        title = "注入状态",
        colors = colors,
        footer = "「改了没反应」时先确认 LSPosed 作用域已勾选本模块，再重启系统界面。",
    ) {
        Item(
            onClick = actions.onEnableAll,
            title = { CouiText(text = "四个 App 区域开关一键全开", kind = CouiTextKind.ItemTitle, color = colors.title) },
        )
        Divider()
        Item(
            onClick = actions.onRestartSystemUi,
            title = { CouiText(text = "重启系统界面", kind = CouiTextKind.ItemTitle, color = colors.title) },
            summary = { CouiText(text = "让 LSPosed 重新注入并读取新配置", kind = CouiTextKind.ItemSummary, color = colors.summary) },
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
