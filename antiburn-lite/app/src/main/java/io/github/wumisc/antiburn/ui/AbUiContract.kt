package io.github.wumisc.antiburn.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import io.github.wumisc.antiburn.AbState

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
)

data class AbUiActions(
    /** 统一的配置更新入口：传入 (旧状态) -> 新状态，避免连点互相覆盖 */
    val onConfigChange: ((AbState) -> AbState) -> Unit,
    val onRestartSystemUi: () -> Unit,
    val onUploadLogs: () -> Unit,
    val onAgreeUpload: () -> Unit,
    val onDenyUpload: () -> Unit,
    val onOpenUrl: (String) -> Unit,
    val onOpenList: () -> Unit,
    val onSelfCheck: () -> Unit,
    val onEnableAll: () -> Unit,
    val onExportLogs: () -> Unit,
    val onUpdateGithub: () -> Unit,
    val onUpdateCloud: () -> Unit,
    val onUpdateLater: () -> Unit,
)

/** 二级页面 key。UI 层内部导航用，不泄漏给功能层。 */
internal object AbPage {
    const val ENGINE = "engine"
    const val CYCLE = "cycle"
    const val LIST = "list"
    const val STATUS = "status"
    const val GENERAL = "general"
    const val DOUYIN = "douyin"
    const val DRAMA = "drama"
    const val KUAISHOU = "kuaishou"
    const val BILIBILI = "bilibili"
    const val INJECT = "inject"
    const val ALL = "all"
    const val LINKS = "links"
    const val SUGGEST = "suggest"
    const val THANKS = "thanks"
    const val DONATE = "donate"
}

internal fun pageTitle(page: String): String = when (page) {
    AbPage.ENGINE -> "运行引擎与适配"
    AbPage.CYCLE -> "运行周期"
    AbPage.LIST -> "生效名单"
    AbPage.STATUS -> "状态栏与导航栏"
    AbPage.GENERAL -> "通用辅助"
    AbPage.DOUYIN -> "抖音"
    AbPage.DRAMA -> "红果短剧"
    AbPage.KUAISHOU -> "快手"
    AbPage.BILIBILI -> "哔哩哔哩"
    AbPage.INJECT -> "注入状态"
    AbPage.ALL -> "全部设置"
    AbPage.LINKS -> "相关链接"
    AbPage.SUGGEST -> "功能建议"
    AbPage.THANKS -> "致谢名单"
    AbPage.DONATE -> "公益与捐赠"
    else -> "设置"
}

/** 单选弹窗的候选项：value 落盘，label 展示。 */
internal data class AbChoice(val value: String, val label: String, val summary: String = "")

internal val ENGINE_CHOICES = listOf(
    AbChoice("lsposed", "LSPosed 引擎", "在系统界面里 Hook，真隐藏 + 像素微移，需要 root"),
    AbChoice("overlay", "无障碍覆盖层", "免 root，用覆盖层盖黑固定区域"),
)

internal val UI_STYLE_CHOICES = listOf(
    AbChoice("hyperos", "小米 HyperOS"),
    AbChoice("magicos", "荣耀 MagicOS"),
    AbChoice("coloros", "OPPO ColorOS"),
    AbChoice("originos", "vivo OriginOS"),
    AbChoice("harmonyos", "华为 HarmonyOS"),
    AbChoice("flyme", "魅族 Flyme"),
    AbChoice("aosp", "原生 AOSP"),
)

internal val LIST_MODE_CHOICES = listOf(
    AbChoice("white", "白名单", "名单内应用前台时不干预"),
    AbChoice("black", "黑名单", "只有名单内应用才干预"),
    AbChoice("off", "不使用名单", "所有应用都干预"),
)

internal fun uiStyleLabel(value: String): String =
    UI_STYLE_CHOICES.firstOrNull { it.value == value }?.label ?: value

internal fun engineLabel(value: String): String =
    ENGINE_CHOICES.firstOrNull { it.value == value }?.label ?: value

internal fun listModeLabel(value: String): String =
    LIST_MODE_CHOICES.firstOrNull { it.value == value }?.label ?: value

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

    val statusBar = SpecGroup(
        title = "状态栏与导航栏",
        footer = "「常隐」仅对 LSPosed 引擎生效；覆盖层引擎按自身遮盖规则处理。",
        specs = listOf(
            BoolSpec("隐藏状态栏", "总闸打开后按周期隐藏状态栏", { it.enableStatusBar }, { s, v -> s.copy(enableStatusBar = v) }),
            BoolSpec("隐藏导航栏", "按周期隐藏导航栏 / 手势条", { it.enableNav }, { s, v -> s.copy(enableNav = v) }),
            BoolSpec("状态栏常隐", "不参与藏/显周期，一直保持隐藏", { it.statusBarAlwaysHide }, { s, v -> s.copy(statusBarAlwaysHide = v) }),
            BoolSpec("导航栏常隐", "不参与藏/显周期，一直保持隐藏", { it.navBarAlwaysHide }, { s, v -> s.copy(navBarAlwaysHide = v) }),
            BoolSpec("隐藏左侧时间", "隐藏状态栏时连时间一起清", { it.statusClockOn }, { s, v -> s.copy(statusClockOn = v) }),
            BoolSpec("隐藏右侧图标", "隐藏信号 / 网络 / 电量", { it.statusIconsOn }, { s, v -> s.copy(statusIconsOn = v) }),
            BoolSpec("连通知图标一起隐藏", "常驻通知图标也一起透明", { it.statusNotifyHide }, { s, v -> s.copy(statusNotifyHide = v) }),
            BoolSpec("深色跟随", "系统深色时把目标 App 换成深色主题（需勾选 LSPosed 作用域）", { it.eyeDarkFollow }, { s, v -> s.copy(eyeDarkFollow = v) }),
        ),
    )

    val general = SpecGroup(
        title = "通用辅助",
        footer = "覆盖层相关开关只在「无障碍覆盖层」引擎下生效。",
        specs = listOf(
            BoolSpec("悬浮诗词", "在状态栏区域显示自定义文字", { it.enablePoem }, { s, v -> s.copy(enablePoem = v) }),
            BoolSpec("悬浮球", "显示悬浮控制球", { it.enableBall }, { s, v -> s.copy(enableBall = v) }),
            BoolSpec("诊断日志", "记录命中判定与注入自检，便于排查", { it.enableLog }, { s, v -> s.copy(enableLog = v) }),
            BoolSpec("应用内遮盖", "覆盖层引擎下对固定区域做周期遮盖", { it.enableAppOverlay }, { s, v -> s.copy(enableAppOverlay = v) }),
            BoolSpec("通知弹出时让开", "有通知横幅时顶部区域暂时不遮", { it.enableA11yYieldNotify }, { s, v -> s.copy(enableA11yYieldNotify = v) }),
            BoolSpec("超级岛联动", "焦点通知出现时隐藏状态栏静态图标", { it.enableIslandLink }, { s, v -> s.copy(enableIslandLink = v) }),
            BoolSpec("系统歌词联动", "状态栏歌词不随静态图标一起隐藏", { it.enableLyricLink }, { s, v -> s.copy(enableLyricLink = v) }),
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

    fun groups(page: String): List<SpecGroup> = when (page) {
        AbPage.STATUS -> listOf(statusBar)
        AbPage.GENERAL -> listOf(general)
        AbPage.DOUYIN -> listOf(douyin)
        AbPage.DRAMA -> listOf(drama)
        AbPage.KUAISHOU -> listOf(kuaishou)
        AbPage.BILIBILI -> listOf(bilibili)
        AbPage.ALL -> listOf(statusBar, general, douyin, drama, kuaishou, bilibili)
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
