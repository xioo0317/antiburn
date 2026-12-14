package com.android.antiburn.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import com.android.antiburn.AbState

/**
 * ===================== UI / 功能分离契约 =====================
 *
 * 本包是「纯 UI 层」：只负责用 COUI-Kit 把界面画出来，不读写配置、不碰 root、
 * 不发起网络、不注册生命周期回调。所有业务能力都由功能层（MainActivity.kt）
 * 通过下面两个数据类喂进来：
 *
 * - [AbUiState]：功能层吐出的不可变状态快照，UI 只读。
 * - [AbUiActions]：功能层暴露的动作，UI 只调用（函数调用，不用 MVVM / UseCase）。
 *
 * 这样「大改 UI」只需要改本包，不必碰任何业务逻辑；反过来改业务逻辑也不用动 UI。
 */
data class AbUiState(
    val config: AbState,
    val status: String,
    val rootOk: Boolean,
    val saving: Boolean,
    val restarting: Boolean,
    val loaded: Boolean,
    val showUploadConsent: Boolean,
    val updateVersion: String?,
    // ---- v3.6.2 推荐作用域卡片（由 LspScope 只读自检驱动，UI 不碰 root / 数据库）----
    /** 作用域是否已勾齐：true=图二完成态，false=图一"缺少推荐作用域"警告态 */
    val scopeGranted: Boolean = false,
    /** 图一警告卡片副标题：缺失的作用域中文名，顿号分隔 */
    val scopeMissing: String = "",
    /** 图二完成态卡片副标题：LSPosed 已连接 · vX · Root 权限 · KernelSU */
    val scopeStatusLine: String = "",
    /** v3.7.0：首次启动 Root 检测引导弹窗是否显示（通过后永久不再弹） */
    val showRootGuide: Boolean = false,
    // ---- v3.7.3 关于页运行状态：真实版本信息（不枚举应用列表、不上传，全部只读自检）----
    /** 真实 LSP 管理器版本（如 2.3.1），由 PackageManager 读 org.lsposed.manager 得到 */
    val lspVersion: String = "",
    /** 真实 root 管理器全称（KernelSU / APatch / Magisk / Root） */
    val rootManager: String = "",
    // ---- 双 UI 架构：当前界面风格（Coui / Miuix），由功能层持久化 ----
    val uiMode: UiMode = UiMode.Coui,
    // ---- 主题：深浅色 + 莫奈取色（照 KSU ColorMode），由功能层持久化 ----
    val colorMode: ColorMode = ColorMode.SYSTEM,
    /** 模糊 / 液态玻璃开关（设备不支持 RuntimeShader 时自动降级为纯色）。 */
    val enableBlur: Boolean = true,
    /** 底栏样式：false=普通玻璃底栏（KSU 默认），true=液态玻璃悬浮底栏。 */
    val enableFloatingBottomBar: Boolean = false,
    /** 界面缩放比例（0.8f..1.1f），照 KSU page_scale。 */
    val pageScale: Float = 1f,
)

/**
 * 右上角"作用域菜单"的动作。参考应用（同为 COUI-Kit）把高危操作集中在一个下拉菜单里，
 * 这里照搬：重启作用域是主项，点它顺带重新注入；其余为软重启 / 重启设备 / 恢复默认 / 卸载。
 * UI 只把枚举交给功能层，具体 su 命令、重启、卸载全在功能层，不混写。
 */
enum class AbScopeMenuAction {
    /** 重启作用域，并顺带强制停止目标 App 让 LSPosed 重新注入 */
    RESTART_SCOPE_AND_INJECT,
    SOFT_REBOOT,
    REBOOT_DEVICE,
    RESET_DEFAULTS,
    UNINSTALL,
}

data class AbUiActions(
    /** 统一的配置更新入口：传入 (旧状态) -> 新状态，避免连点互相覆盖 */
    val onConfigChange: ((AbState) -> AbState) -> Unit,
    val onUploadLogs: () -> Unit,
    val onAgreeUpload: () -> Unit,
    val onDenyUpload: () -> Unit,
    val onOpenUrl: (String) -> Unit,
    val onEnableAll: () -> Unit,
    val onExportLogs: () -> Unit,
    val onUpdateGithub: () -> Unit,
    val onUpdateCloud: () -> Unit,
    val onUpdateLater: () -> Unit,
    // ---- v3.6.2 作用域卡片 / 右上角菜单 ----
    /** 图一卡片"申请推荐作用域"：打开 LSPosed 作用域设置 + 重新自检 */
    val onApplyScope: () -> Unit,
    /** 右上角菜单统一分发：UI 只传枚举，功能层按动作执行 su / 重启 / 卸载 */
    val onScopeMenuAction: (AbScopeMenuAction) -> Unit,
    // ---- v3.7.0 首次 Root 检测引导弹窗 ----
    /** 图二「重新检测」：重跑 root 检测 */
    val onRetryRootDetect: () -> Unit,
    /** 图三「继续」：通过引导，永久不再弹 */
    val onContinueRootGuide: () -> Unit,
    /** 「退出」：关闭引导并退出应用 */
    val onExitRootGuide: () -> Unit,
    // ---- v3.8.18 调试页：选应用抓取节点树 ----
    /** 选应用：写 tree_dump_target + root 跳转该应用触发抓树；传应用拼名（douyin/...） */
    val onCaptureTree: (String) -> Unit,
    /** 停止抓取：清空 tree_dump_target */
    val onStopCaptureTree: () -> Unit,
    // ---- 双 UI 架构：切换界面风格（UI 只传枚举，落盘由功能层负责）----
    val onUiModeChange: (UiMode) -> Unit,
    // ---- 主题：切换配色模式 / 模糊开关（UI 只传值，落盘由功能层负责）----
    val onColorModeChange: (ColorMode) -> Unit,
    val onEnableBlurChange: (Boolean) -> Unit,
    val onEnableFloatingBottomBarChange: (Boolean) -> Unit,
    val onPageScaleChange: (Float) -> Unit,
)

/** 二级页面 key。UI 层内部导航用，不泄漏给功能层。 */
internal object AbPage {
    /** v3.7.2：关于页，从首页卡片入口进入的二级页（图二样式） */
    const val ABOUT = "about"
    const val CYCLE = "cycle"
    const val GENERAL = "general"
    const val DOUYIN = "douyin"
    const val DRAMA = "drama"
    const val KUAISHOU = "kuaishou"
    const val BILIBILI = "bilibili"
    /** v3.8.8：火龙免费漫剧（com.tencent.kairos）单开的设置页，规则待后续适配。 */
    const val KAIROS = "kairos"
    /** v3.8.18：红果免费漫剧（com.kylin.read）单开的设置页，规则待后续适配。 */
    const val HONGGUO_MIANJU = "hongguo_mianju"
    /** v3.8.18：开发者调试页——选应用抓取节点树。 */
    const val DEBUG = "debug"
    /** 双 UI 架构：主题设置（界面风格切换），照搬 KernelSU 设置页的界面风格项。 */
    const val THEME = "theme"
    const val INJECT = "inject"
    const val ALL = "all"
    const val LINKS = "links"
    const val SUGGEST = "suggest"
    const val THANKS = "thanks"
    const val DONATE = "donate"
}

internal fun pageTitle(page: String): String = when (page) {
    AbPage.ABOUT -> "关于"
    AbPage.CYCLE -> "运行周期"
    AbPage.GENERAL -> "通用辅助"
    AbPage.DOUYIN -> "抖音"
    AbPage.DRAMA -> "红果短剧"
    AbPage.KUAISHOU -> "快手"
    AbPage.BILIBILI -> "哔哩哔哩"
    AbPage.KAIROS -> "火龙漫剧"
    AbPage.HONGGUO_MIANJU -> "红果免费漫剧"
    AbPage.DEBUG -> "节点树抓取（调试）"
    AbPage.THEME -> "主题设置"
    AbPage.INJECT -> "注入状态"
    AbPage.ALL -> "全部设置"
    AbPage.LINKS -> "相关链接"
    AbPage.SUGGEST -> "功能建议"
    AbPage.THANKS -> "致谢名单"
    AbPage.DONATE -> "公益与捐赠"
    else -> "设置"
}

/**
 * 数据驱动的开关描述。UI 层只负责渲染，真正的值来自 [AbUiState.config]，
 * 改动一律走 [AbUiActions.onConfigChange] 回到功能层落盘。
 */
internal data class BoolSpec(
    val title: String,
    val summary: String = "",
    val get: (AbState) -> Boolean,
    val set: (AbState, Boolean) -> AbState,
)

internal data class SpecGroup(
    val title: String,
    val footer: String? = null,
    val specs: List<BoolSpec>,
)

/** 全部配置项目录：新增开关只在这里加一行，UI 不用改。 */
internal object AbCatalog {

    val general = SpecGroup(
        title = "通用辅助",
        specs = listOf(
            BoolSpec("悬浮球", "显示悬浮控制球", { it.enableBall }, { s, v -> s.copy(enableBall = v) }),
            BoolSpec("诊断日志", "记录命中判定与注入自检，便于排查", { it.enableLog }, { s, v -> s.copy(enableLog = v) }),
            BoolSpec("深色跟随", "系统深色时把目标 App 换成深色主题（需勾选 LSPosed 作用域）", { it.eyeDarkFollow }, { s, v -> s.copy(eyeDarkFollow = v) }),
            BoolSpec("快手左上角圆点兜底", "按形态遮掉左上角静止小圆点", { it.ksDotGuard }, { s, v -> s.copy(ksDotGuard = v) }),
            BoolSpec("直播区域保护", "对直播播放页固定区域做保护", { it.enableLive }, { s, v -> s.copy(enableLive = v) }),
        ),
    )

    val douyin = SpecGroup(
        title = "抖音",
        footer = "按区域精准隐藏静止控件，需把抖音勾进 LSPosed 作用域。",
        specs = listOf(
            BoolSpec("顶部区域", "", { it.enableDouyinTop }, { s, v -> s.copy(enableDouyinTop = v) }),
            BoolSpec("底部区域", "", { it.enableDouyinBottom }, { s, v -> s.copy(enableDouyinBottom = v) }),
            BoolSpec("点赞按钮", "", { it.enableDouyinLike }, { s, v -> s.copy(enableDouyinLike = v) }),
            BoolSpec("右侧按钮列", "", { it.enableDouyinRt }, { s, v -> s.copy(enableDouyinRt = v) }),
            BoolSpec("左侧按钮列", "", { it.enableDouyinLt }, { s, v -> s.copy(enableDouyinLt = v) }),
            BoolSpec("右下角静音喇叭", "纯图形无文字，单独开关", { it.enableDyMute }, { s, v -> s.copy(enableDyMute = v) }),
            BoolSpec("直播圈选内容", "四图圈选内容定向隐藏", { it.enableDyLiveHits }, { s, v -> s.copy(enableDyLiveHits = v) }),
        ),
    )

    val drama = SpecGroup(
        title = "红果短剧",
        footer = "红果免费漫剧（com.kylin.read）已独立成页，见功能页；其隐藏规则待后续版本适配。",
        specs = listOf(
            BoolSpec("顶部区域", "", { it.enableDramaTop }, { s, v -> s.copy(enableDramaTop = v) }),
            BoolSpec("底部区域", "", { it.enableDramaBottom }, { s, v -> s.copy(enableDramaBottom = v) }),
            BoolSpec("点赞按钮", "", { it.enableDramaLike }, { s, v -> s.copy(enableDramaLike = v) }),
            BoolSpec("右侧按钮列", "", { it.enableDramaRt }, { s, v -> s.copy(enableDramaRt = v) }),
            BoolSpec("左侧按钮列", "", { it.enableDramaLt }, { s, v -> s.copy(enableDramaLt = v) }),
            BoolSpec("「左滑查看详情」引导条", "右侧中部长期静止的半透明白字", { it.enableDramaSwipe }, { s, v -> s.copy(enableDramaSwipe = v) }),
            BoolSpec("圈选内容定向隐藏", "", { it.enableDramaInfoHits }, { s, v -> s.copy(enableDramaInfoHits = v) }),
        ),
    )

    val kuaishou = SpecGroup(
        title = "快手",
        specs = listOf(
            BoolSpec("快手总开关", "", { it.enableKuaishou }, { s, v -> s.copy(enableKuaishou = v) }),
            BoolSpec("右侧区域", "", { it.enableKsRight }, { s, v -> s.copy(enableKsRight = v) }),
            BoolSpec("顶部区域", "", { it.enableKsTop }, { s, v -> s.copy(enableKsTop = v) }),
            BoolSpec("底部区域", "", { it.enableKsBottom }, { s, v -> s.copy(enableKsBottom = v) }),
            BoolSpec("角落按钮", "", { it.enableKsCorner }, { s, v -> s.copy(enableKsCorner = v) }),
            BoolSpec("直播圈选内容", "", { it.enableKsLiveHits }, { s, v -> s.copy(enableKsLiveHits = v) }),
            BoolSpec("feed 圈选内容", "", { it.enableKsFeedHits }, { s, v -> s.copy(enableKsFeedHits = v) }),
            BoolSpec("视频介绍", "作品描述行；按 element_caption_label 精确匹配", { it.enableKsIntro }, { s, v -> s.copy(enableKsIntro = v) }),
            BoolSpec("点赞", "隐藏测试；按 like_icon 精确匹配，看不见但点得到", { it.enableKsLike }, { s, v -> s.copy(enableKsLike = v) }),
            BoolSpec("快捷设置", "音量加 / 减同时按下可唤出设置（快手内生效）", { it.enableKsQuickSettings }, { s, v -> s.copy(enableKsQuickSettings = v) }),
            // v3.8.10：隐藏底部「我」tab 试验——按抓树几何命中右下角导航项，GONE 隐藏，可随时关掉还原。
            BoolSpec("全屏去黑条（测试）", "整条底部导航 GONE + 视频铺满到屏幕底，试验引擎，可关掉还原", { it.enableKsHideNavMine }, { s, v -> s.copy(enableKsHideNavMine = v) }),
            BoolSpec("红包", "贴左/右缘的正方形挂件（约 81dp、可点击、无文字）整棵子树隐藏，可关掉还原", { it.enableKsHideRedPacket }, { s, v -> s.copy(enableKsHideRedPacket = v) }),
            BoolSpec("右侧互动栏", "整条隐藏右侧操作栏（点赞/评论/收藏/分享/私聊/头像，按 group_right_action_bar_root_layout 命中），可关掉还原", { it.enableKsHideShare }, { s, v -> s.copy(enableKsHideShare = v) }),
            BoolSpec("精选顶栏", "隐藏精选页顶部整条（按 featured_milano_front_view 命中，整棵子树），可关掉还原", { it.enableKsHideTopBar }, { s, v -> s.copy(enableKsHideTopBar = v) }),
            BoolSpec("底部字幕", "", { it.enableBottomCaption }, { s, v -> s.copy(enableBottomCaption = v) }),
            BoolSpec("右侧操作栏", "", { it.enableRightActions }, { s, v -> s.copy(enableRightActions = v) }),
            BoolSpec("红点", "", { it.enableRedDot }, { s, v -> s.copy(enableRedDot = v) }),
        ),
    )

    val bilibili = SpecGroup(
        title = "哔哩哔哩",
        specs = listOf(
            BoolSpec("B站总开关", "", { it.enableBilibili }, { s, v -> s.copy(enableBilibili = v) }),
            BoolSpec("右侧区域", "", { it.enableBiliRight }, { s, v -> s.copy(enableBiliRight = v) }),
            BoolSpec("顶部区域", "", { it.enableBiliTop }, { s, v -> s.copy(enableBiliTop = v) }),
            BoolSpec("底部区域", "", { it.enableBiliBottom }, { s, v -> s.copy(enableBiliBottom = v) }),
            BoolSpec("角落按钮", "", { it.enableBiliCorner }, { s, v -> s.copy(enableBiliCorner = v) }),
        ),
    )

    /**
     * v3.8.8：火龙漫剧单开的设置页。本轮只建页面与作用域，不写任何隐藏规则
     * （不新增 AbState 开关、不新增 VideoApps.Kind、不动四个拼音 Hook），
     * 规则由后续版本适配。specs 为空时功能页显示「规则待适配」。
     */
    val kairos = SpecGroup(
        title = "火龙漫剧",
        footer = "应用包名 com.tencent.kairos（火龙免费漫剧）。作用域已加入推荐清单，"
                + "请在 LSPosed 里勾选后强行停止该 App 再打开；隐藏规则待后续版本适配。",
        specs = emptyList(),
    )

    /** v3.8.18：红果免费漫剧单开页。只建页面与作用域说明，隐藏规则待后续适配。 */
    val hongguoMianju = SpecGroup(
        title = "红果免费漫剧",
        footer = "应用包名 com.kylin.read（红果免费漫剧）。作用域已加入推荐清单，"
                + "请在 LSPosed 里勾选后强行停止该 App 再打开；隐藏规则待后续版本适配。",
        specs = emptyList(),
    )

    fun groups(page: String): List<SpecGroup> = when (page) {
        AbPage.GENERAL -> listOf(general)
        AbPage.DOUYIN -> listOf(douyin)
        AbPage.DRAMA -> listOf(drama)
        AbPage.KUAISHOU -> listOf(kuaishou)
        AbPage.BILIBILI -> listOf(bilibili)
        AbPage.KAIROS -> listOf(kairos)
        AbPage.HONGGUO_MIANJU -> listOf(hongguoMianju)
        // 「全部设置」只聚合已有开关的分组，纯说明页不重复铺一遍。
        AbPage.ALL -> listOf(general, douyin, drama, kuaishou, bilibili)
        else -> emptyList()
    }
}

/** 自造矢量图标，避免引入额外图标库；沿用原工程 ImageVector.Builder 写法。 */
internal object AbIcons {
    val Home: ImageVector by lazy { build("home", PATH_HOME) }
    val Feature: ImageVector by lazy { build("feature", PATH_FEATURE) }
    val About: ImageVector by lazy { build("about", PATH_ABOUT) }
    val Back: ImageVector by lazy { build("back", PATH_BACK) }
    val Check: ImageVector by lazy { build("check", PATH_CHECK) }
    val Chevron: ImageVector by lazy { build("chevron", PATH_CHEVRON) }
    /** 作用域卡片橙色警告三角（图一） */
    val Warning: ImageVector by lazy { build("warning", PATH_WARNING) }
    /** 右上角作用域菜单触发按钮：三个点竖排 more */
    val More: ImageVector by lazy { build("more", PATH_MORE) }
    /** 菜单项图标：重启 / 电源 / 还原 / 删除 / 作用域 */
    val Refresh: ImageVector by lazy { build("refresh", PATH_REFRESH) }
    val Power: ImageVector by lazy { build("power", PATH_POWER) }
    val Restore: ImageVector by lazy { build("restore", PATH_RESTORE) }
    val Delete: ImageVector by lazy { build("delete", PATH_DELETE) }
    val Layers: ImageVector by lazy { build("layers", PATH_LAYERS) }
    /** v3.7.2：底部导航「设置」tab（齿轮） */
    val Settings: ImageVector by lazy { build("settings", PATH_SETTINGS) }

    private fun build(name: String, pathData: String): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).addPath(
            pathData = PathParser().parsePathString(pathData).toNodes(),
            fill = SolidColor(Color.Black),
        ).build()
}

private const val PATH_HOME = "M10,20v-6h4v6h5v-8h3L12,3 2,12h3v8z"
private const val PATH_FEATURE = "M3,13h8L11,3 3,3v10zM3,21h8v-6L3,15v6zM13,21h8L21,11h-8v10zM13,3v6h8L21,3h-8z"
private const val PATH_ABOUT = "M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2zM13,17h-2v-6h2v6zM13,9h-2L11,7h2v2z"
private const val PATH_BACK = "M20,11H7.83l5.59,-5.59L12,4l-8,8 8,8 1.41,-1.41L7.83,13H20v-2z"
private const val PATH_CHECK = "M9,16.17L4.83,12l-1.42,1.41L9,19 21,7l-1.41,-1.41z"
private const val PATH_CHEVRON = "M10,6L8.59,7.41 13.17,12l-4.58,4.59L10,18l6,-6z"
private const val PATH_WARNING = "M1,21h22L12,2 1,21zM13,18h-2v-2h2v2zM13,14h-2L11,9h2v5z"
private const val PATH_MORE = "M12,8c1.1,0 2,-0.9 2,-2s-0.9,-2 -2,-2 -2,0.9 -2,2 0.9,2 2,2zM12,10c-1.1,0 -2,0.9 -2,2s0.9,2 2,2 2,-0.9 2,-2 -0.9,-2 -2,-2zM12,16c-1.1,0 -2,0.9 -2,2s0.9,2 2,2 2,-0.9 2,-2 -0.9,-2 -2,-2z"
private const val PATH_REFRESH = "M17.65,6.35C16.2,4.9 14.21,4 12,4c-4.42,0 -7.99,3.58 -7.99,8s3.57,8 7.99,8c3.73,0 6.84,-2.55 7.73,-6h-2.08c-0.82,2.33 -3.04,4 -5.65,4 -3.31,0 -6,-2.69 -6,-6s2.69,-6 6,-6c1.66,0 3.14,0.69 4.22,1.78L13,11h7V4l-2.35,2.35z"
private const val PATH_POWER = "M16.01,7L16,3h-2v4h-4V3H8v4.01C5.79,7.91 4.51,10.14 5.05,12.42l0.72,3.03C6.36,17.86 8.36,20 12,20s5.64,-2.14 6.23,-4.55l0.72,-3.03C19.49,10.14 18.21,7.91 16.01,7zM12,18c-2.92,0 -4.49,-1.35 -4.82,-2.95l-0.72,-3.03C6.19,10.35 7.57,9 9.5,9h5c1.93,0 3.31,1.35 3.04,3.02l-0.72,3.03C16.49,16.65 14.92,18 12,18z"
private const val PATH_RESTORE = "M13,3c-4.97,0 -9,4.03 -9,9H1l3.89,3.89 0.07,0.14L9,12H6c0,-3.87 3.13,-7 7,-7s7,3.13 7,7 -3.13,7 -7,7c-1.93,0 -3.68,-0.79 -4.94,-2.06l-1.42,1.42C8.27,19.99 10.51,21 13,21c4.97,0 9,-4.03 9,-9s-4.03,-9 -9,-9zM12,8v5l4.28,2.54 0.72,-1.21 -3.5,-2.08V8H12z"
private const val PATH_DELETE = "M6,19c0,1.1 0.9,2 2,2h8c1.1,0 2,-0.9 2,-2V7H6v12zM19,4h-3.5l-1,-1h-5l-1,1H5v2h14V4z"
private const val PATH_LAYERS = "M11.99,18.54l-7.37,-5.73L3,14.07l9,7 9,-7 -1.63,-1.27 -7.38,5.74zM12,16l7.36,-5.73L21,9l-9,-7 -9,7 1.63,1.27L12,16z"
private const val PATH_SETTINGS = "M19.14,12.94c0.04,-0.3 0.06,-0.61 0.06,-0.94s-0.02,-0.64 -0.06,-0.94l2.03,-1.58c0.18,-0.14 0.23,-0.39 0.12,-0.59l-1.92,-3.32c-0.12,-0.22 -0.37,-0.29 -0.59,-0.22l-2.39,0.96c-0.5,-0.38 -1.03,-0.7 -1.62,-0.94L14.4,2.81c-0.04,-0.24 -0.24,-0.41 -0.48,-0.41h-3.84c-0.24,0 -0.43,0.17 -0.47,0.41L9.25,5.35C8.66,5.59 8.12,5.92 7.63,6.29L5.24,5.33c-0.22,-0.08 -0.47,0 -0.59,0.22L2.73,8.87c-0.11,0.2 -0.06,0.45 0.12,0.59l2.03,1.58C4.84,11.36 4.8,11.69 4.8,12s0.02,0.64 0.06,0.94l-2.03,1.58c-0.18,0.14 -0.23,0.39 -0.12,0.59l1.92,3.32c0.12,0.22 0.37,0.29 0.59,0.22l2.39,-0.96c0.5,0.38 1.03,0.7 1.62,0.94l0.36,2.54c0.05,0.24 0.24,0.41 0.48,0.41h3.84c0.24,0 0.43,-0.17 0.47,-0.41l0.36,-2.54c0.59,-0.24 1.13,-0.56 1.62,-0.94l2.39,0.96c0.22,0.08 0.47,0 0.59,-0.22l1.92,-3.32c0.11,-0.2 0.06,-0.45 -0.12,-0.59l-2.03,-1.58zM12,15.6c-1.98,0 -3.6,-1.62 -3.6,-3.6s1.62,-3.6 3.6,-3.6 3.6,1.62 3.6,3.6 -1.62,3.6 -3.6,3.6z"
