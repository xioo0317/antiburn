package com.android.antiburn

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.android.antiburn.ui.AbScopeMenuAction
import com.android.antiburn.ui.AbUiActions
import com.android.antiburn.ui.AbUiState
import com.android.antiburn.ui.AntiburnUi
import com.android.antiburn.ui.ColorMode
import com.android.antiburn.ui.ThemeStore
import com.android.antiburn.ui.UiMode
import com.android.antiburn.ui.UiModeStore

/**
 * 设置页注入状态轮询间隔（v3.0.10 P2）：新鲜度以 24h 为粒度，15s 刷新对判定无实质影响。
 * 仅在设置页前台的 LaunchedEffect 中使用，降低协程唤醒频率。
 */
private const val STATUS_REFRESH_MS = 15_000L

/**
 * 防止烧屏 · v2.0 起
 *
 * v2.7.8：功能页由两列磁贴 + 五个横向 tab 改为单行列表，五个分类各进
 *       一个二级菜单；关于页新增「功能建议」二级页与 GitHub 提交按钮。
 *
 * v1.8：功能页改为磁贴式开关，抖音 / 红果分别独立成一张磁贴页；
 *       保存条新增「重启系统界面」，改完一键让 SystemUI 重新注入生效。
 *
 * 上一轮修复（保存相关）：
 *  - 新增明确的「保存设置」按钮 + 保存状态/未保存改动提示，不再只能靠开关隐式保存；
 *  - 所有改动走 700ms 防抖 + 单一写入任务，滑动条不再每帧 fork 一次 su 覆盖同一文件；
 *  - 保存结果区分「root 写入成功 / 仅应用内镜像 / 彻底失败」，失败时明确提示而不是静默；
 *  - 保存时保留 conf 里的未知 key 与注释，不再整表重建把 enable_icon 等设置抹掉；
 *  - custom_poems 多行文本编码为单行，不再把 conf 切成非法行；新增可编辑输入框；
 *  - 白名单支持直接填包名（选择页失败时仍可保存），切换 Tab 不再丢弃未保存的改动。
 */
// v3.0.12 P2：首页四入口对应的二级菜单 key（与 feat-* 平级的内部导航契约）。
// 用 const val 而非散落字面量：SubPageHost 的 title/content 两处分支各引用同一常量，
// 避免拼写漂移，也便于静态审计按标识符计数。
private const val PAGE_HOME_ENGINE = "home-engine"
private const val PAGE_HOME_INJECT = "home-inject"
private const val PAGE_HOME_LIST = "home-list"
private const val PAGE_HOME_ALL = "home-all"

/**
 * v3.8.0：厂商 UI 适配方案整体移除，只保留 ColorOS 配色。
 * conf 里的 ui_style 键仍按旧规则读取并归一，避免升级后旧配置解析失败。
 */
private fun detectedUiStyle(): String = "coloros"


data class AbState(
    val enableStatus: Boolean = true,
    val enableNav: Boolean = false,
    /**
     * 像素偏移（AOSP BurnInProtection 同思路的温和模式）。
     * v2.6.5 起内置常开：界面不再暴露开关，load() 固定 true、Hook 侧解析也固定 true。
     * 字段与 Saver 索引保留，仅为兼容老配置与 Bundle 恢复，用户无需再操心它。
     */
    val enableShift: Boolean = true,
    /** 状态栏图标单独开关（与 enable_status 分离，供只想隐藏图标不想隐藏整栏的用户用） */
    val enableIcon: Boolean = false,
    /**
     * 状态栏隐藏开关（默认开，与 v2.7 之前「总闸一开状态栏必隐藏」行为一致）。
     *
     * <p>v2.7 删掉「状态栏图标」磁贴时把「状态栏能不能单独关」这件事一起删了，
     * 只留下总闸。于是用户在总闸打开后无论怎么调，状态栏都会跟着隐藏，
     * 表现为「状态栏和导航栏一起消失，单独开关无效」。这里补一个独立开关，
     * 键名与 enable_icon 分开：后者是历史死字段，旧配置里普遍是 0，
     * 直接复用会让所有老用户升级后状态栏突然不再隐藏。</p>
     */
    val enableStatusBar: Boolean = true,
    /**
     * v3.4.27：状态栏常隐，不参与藏/显周期。
     *
     * <p>周期设计的前提是「用户偶尔要看时间」。但确实有一类用户（导航栏常驻、
     * 长期看日志、桌面时钟代替状态栏）只想让那一块一直黑着，每 30 秒闪回来一次
     * 反而更烦。这里给一个独立开关：打开后相位短路成「永远该藏」，关掉立刻回到周期。
     * 只作用于状态栏，导航栏不受影响；只对 LSPosed 引擎生效（overlay 引擎是盖黑，
     * 常黑会连带遮住顶部通知区，收益小于代价）。</p>
     */
    val statusBarAlwaysHide: Boolean = false,
    /**
     * v3.4.30：导航栏常隐，不参与藏/显周期。
     * 手势条 / 三键导航常年不动，是屏幕上最稳定的发光区；打开后显示相位里恢复完
     * 立刻又压回透明（同一帧，不闪）。只对 LSPosed 引擎生效。
     */
    val navBarAlwaysHide: Boolean = false,
    /** v3.4.32：快手左上角小圆点按形态兜底遮掉（不等真名），默认开。 */
    val ksDotGuard: Boolean = true,
    /** v3.0.20：隐藏状态栏时连左侧时间一起清；关掉则只清右侧图标。缺键按 true。 */
    val statusClockOn: Boolean = true,
    /** v3.0.20：隐藏状态栏时清右侧信号/网络/电量；缺键按 true。 */
    val statusIconsOn: Boolean = true,
    /**
     * v3.5.4：连通知图标一起隐藏（缺键按 false）。
     *
     * <p>第三方常驻通知图标落在左侧通知图标区，旧语义无条件保留。HyperOS 上即使
     * 关掉系统的「显示通知图标」，这些也照旧常亮；打开后通知区一起透明，
     * 只留正在显示的 heads-up 横幅。</p>
     */
    val statusNotifyHide: Boolean = false,
    /**
     * v3.5.9 深色跟随：系统是深色时把目标 App 换成深色主题，白底变黑底、图片保持原色。
     *
     * <p>缺键按 true。只在用户把 App 勾进 LSPosed 作用域后才可能生效 ——
     * 界面必须如实说明这一点，不能让用户以为打开开关就全局变黑。</p>
     */
    val eyeDarkFollow: Boolean = true,
    /**
     * 目标 UI 适配方案：hyperos / magicos / coloros / originos / harmonyos / flyme / aosp。
     * 决定 Hook 侧用哪套「胶囊保护区 + 导航栏结构」配置，见 profiles/ 与 Config.uiStyle。
     * 默认值改为按机型识别（v2.7.4）：魅族机器首次打开就是 Flyme，不必自己找。
     */
    val uiStyle: String = detectedUiStyle(),
    val enablePoem: Boolean = false,
    val enableBall: Boolean = true,
    val enableLog: Boolean = false,
    /**
     * v3.0.16：无障碍模式的应用内遮盖，默认开。
     *
     * <p>仅 overlay（无障碍）引擎生效：免 root 没有位置微移，周期遮盖是保护
     * 抖音/红果/快手/B站固定区域的唯一通道。LSPosed 引擎下 Hook 侧仍不铺黑，
     * 所以这里默认 true 不会让 LSPosed 用户看到黑块。</p>
     */
    val enableAppOverlay: Boolean = true,
    /** v3.2.2：无障碍模式下通知弹出时顶部区让开（默认开）。 */
    val enableA11yYieldNotify: Boolean = true,
    /** v3.2.7：超级岛 / 焦点通知联动（出现岛时隐藏状态栏静态图标，岛消失后恢复）。 */
    val enableIslandLink: Boolean = true,
    // v3.2.8：系统级歌词联动（HyperLyric / SuperLyric 的状态栏歌词不随静态图标一起隐藏）
    val enableLyricLink: Boolean = true,
    /** v2.8.6：SystemUI 覆盖层同上，恒 false。 */
    val enableSysOverlay: Boolean = false,
    val enableDouyinTop: Boolean = false,
    val enableDouyinBottom: Boolean = false,
    val enableDouyinLike: Boolean = false,
    val enableDouyinRt: Boolean = false,
    val enableDouyinLt: Boolean = false,
    val enableLive: Boolean = true,
    val enableDramaTop: Boolean = false,
    val enableDramaBottom: Boolean = false,
    val enableDramaLike: Boolean = false,
    val enableDramaRt: Boolean = false,
    val enableDramaLt: Boolean = false,
    /**
     * 红果短剧播放页右侧中部那条竖排「左滑查看详情 «」引导文字。
     * 它是长期静止的半透明白字，容易烧屏；与顶部/底部/右侧按钮列/角落按钮
     * 都不重合，只能按文案识别后单独隐藏。默认关闭，老配置缺键行为不变。
     */
    val enableDramaSwipe: Boolean = false,
    /** v2.6.8 快手 / 哔哩哔哩：每个 App 一个总开关，默认关 */
    val enableKuaishou: Boolean = false,
    val enableBilibili: Boolean = false,
    /** v2.7.0 快手独立四区域开关（与 B站完全独立，互不影响），默认关 */
    val enableKsRight: Boolean = false,
    val enableKsTop: Boolean = false,
    val enableKsBottom: Boolean = false,
    val enableKsCorner: Boolean = false,
    /** v2.7.0 哔哩哔哩独立四区域开关，默认关 */
    val enableBiliRight: Boolean = false,
    val enableBiliTop: Boolean = false,
    val enableBiliBottom: Boolean = false,
    val enableBiliCorner: Boolean = false,
    /** v3.0.6：三处精准隐藏开关，默认 false（纯加性，不动任何旧键/索引/默认值） */
    val enableBottomCaption: Boolean = false,
    val enableRightActions: Boolean = false,
    val enableRedDot: Boolean = false,
    // v3.0.7：四图圈选内容定向隐藏，默认 false（纯加性，不动任何旧键/索引/默认值）
    val enableKsLiveHits: Boolean = false,
    val enableDyLiveHits: Boolean = false,
    val enableKsFeedHits: Boolean = false,
    val enableDramaInfoHits: Boolean = false,
    /** v3.4.24：抖音右下角静音喇叭，纯图形无文字，单独一个开关。 */
    val enableDyMute: Boolean = false,
    /** v3.7.8：快手「视频介绍」（element_caption_label）独立开关，规则在 KuaishouHook。 */
    val enableKsIntro: Boolean = false,
    /** v3.7.8：快手「点赞」隐藏测试开关（like_icon 幽灵隐藏），默认关。 */
    val enableKsLike: Boolean = false,
    /** v3.8.1：快手「快捷设置」开关，音量加/减同时按下唤出面板。 */
    val enableKsQuickSettings: Boolean = false,
    /** v3.8.10：快手「隐藏底部我 tab」试验开关（GONE 右下角「我」导航项），默认关。 */
    val enableKsHideNavMine: Boolean = false,
    /** v3.8.18：快手「红包」挂件隐藏（几何命中贴边正方形，整棵子树 GONE），默认关。 */
    val enableKsHideRedPacket: Boolean = false,
    /** v3.8.19/20：快手「右侧互动栏」隐藏（按右侧操作栏根容器 id 命中，整条 GONE），默认关。 */
    val enableKsHideShare: Boolean = false,
    /** v3.8.22：快手「精选顶栏」隐藏（按 featured_milano_front_view id 命中，整棵 GONE），默认关。 */
    val enableKsHideTopBar: Boolean = false,
    val hideSec: Int = 30,
    val showSec: Int = 10,
    val customPoems: String = "",
    /** v3.8.0：生效名单已删，字段与 Saver 索引位保留，仅为兼容旧配置与 Bundle 恢复 */
    val listMode: String = ConfStore.MODE_WHITE,
    /** 旧白名单文本（不再有消费方） */
    val whiteList: String = "",
    /** 旧黑名单文本（不再有消费方） */
    val blackList: String = "",
    /** v3.8.0：运行引擎已删，字段与 Saver 索引位保留仅为兼容旧配置。 */
    val engine: String = ConfStore.ENGINE_LSPOSED,
) {
    /** 当前模式对应的那份名单文本，UI 的输入框与卡片都读它 */
    val activeList: String
        get() = if (listMode == ConfStore.MODE_BLACK) blackList else whiteList
}

/** 改动后延迟写盘：合并连续点击，短时间内退出由 MainActivity.onStop 强制补齐 */
private const val SAVE_DEBOUNCE_MS = 700L

/** 保存 UI 状态，避免旋转/深浅色切换时丢掉尚未落盘的改动。 */
private val AbStateSaver = listSaver(
    save = { s: AbState ->
        listOf<Any>(
            s.enableStatus, s.enableNav, s.enablePoem, s.enableBall, s.enableLog,
            s.enableDouyinTop, s.enableDouyinBottom, s.enableDouyinLike,
            s.enableDouyinRt, s.enableDouyinLt, s.enableLive,
            s.enableDramaTop, s.enableDramaBottom, s.enableDramaLike,
            s.enableDramaRt, s.enableDramaLt,
            s.hideSec, s.showSec, s.customPoems, s.whiteList,
            s.enableShift, s.enableIcon, s.uiStyle, s.listMode, s.blackList,
            // v2.6：运行引擎。索引由 25 增到 26。
            s.engine,
            // v2.6.4：状态栏独立开关。索引 26。
            s.enableStatusBar,
            // v2.6.6：红果「左滑查看详情」引导条开关。索引 27（追加在末尾，不动旧索引）。
            s.enableDramaSwipe,
            // v2.6.8：快手 / B站 六个开关。索引 28..33 追加在末尾，旧索引一律不动。
            s.enableKuaishou, s.enableBilibili,
            s.enableKsRight, s.enableKsTop,
            s.enableKsBottom, s.enableKsCorner,
            s.enableBiliRight, s.enableBiliTop,
            s.enableBiliBottom, s.enableBiliCorner,
            // v2.8.2：应用内区域兜底。索引 38，追加在末尾不动旧索引。
            s.enableAppOverlay,
            s.enableSysOverlay,
            // v3.0.6：索引 40/41/42，纯追加不动旧索引 0-39。
            s.enableBottomCaption, s.enableRightActions, s.enableRedDot,
            // v3.0.7：索引 43/44/45/46，纯追加不动旧索引 0-42。
            s.enableKsLiveHits, s.enableDyLiveHits,
            s.enableKsFeedHits, s.enableDramaInfoHits,
            // v3.0.20：索引 47/48，状态栏左右两侧独立开关。
            s.statusClockOn, s.statusIconsOn,
            // v3.2.2：索引 49，无障碍通知让开（旧存档缺项时 restore 取默认 true）
            s.enableA11yYieldNotify, s.enableIslandLink,
            // v3.2.8：索引 51，系统级歌词联动
            s.enableLyricLink,
            // v3.4.24：索引 52，抖音静音喇叭
            s.enableDyMute,
            // v3.4.27：索引 53，状态栏常隐
            s.statusBarAlwaysHide,
            // v3.4.30：索引 54，导航栏常隐
            s.navBarAlwaysHide,
            // v3.4.32：索引 55，左上角圆点补遮
            s.ksDotGuard,
            // v3.5.4：索引 56，连通知图标一起隐藏
            s.statusNotifyHide,
            // v3.5.9：索引 57，深色跟随
            s.eyeDarkFollow,
            // v3.7.8：索引 58/59，快手视频介绍 / 点赞，纯追加不动旧索引
            s.enableKsIntro, s.enableKsLike,
            // v3.8.1：索引 60，纯追加不动旧索引
            s.enableKsQuickSettings,
            // v3.8.10：索引 61，纯追加不动旧索引
            s.enableKsHideNavMine,
            // v3.8.18：索引 62，纯追加不动旧索引
            s.enableKsHideRedPacket,
            // v3.8.19：索引 63，纯追加不动旧索引
            s.enableKsHideShare,
            // v3.8.22：索引 64，纯追加不动旧索引
            s.enableKsHideTopBar,
        )
    },
    restore = { l: List<Any> ->
        if (l.size < 23) {
            null
        } else {
            // v2.5：跨版本升级时 Bundle 里的元素类型可能变化，旧版无条件 as
            // 会直接 ClassCastException 崩溃；逐项用 as? + 默认值兜底。
            // v2.8：末尾新增 listMode / blackList，条数由 23 增到 25。
            // 用 getOrNull 而不是直接下标，v2.7 存的 23 项 Bundle 仍能恢复
            // （索引 19 在旧版就是名单文本，语义正好对应 whiteList），
            // 新增字段取默认值，不会整体丢状态。
            fun Bool(i: Int, def: Boolean = false) = l.getOrNull(i) as? Boolean ?: def
            fun Intv(i: Int, def: Int) = l.getOrNull(i) as? Int ?: def
            fun Str(i: Int, def: String = "") = l.getOrNull(i) as? String ?: def
            AbState(
                enableStatus = Bool(0, true),
                enableNav = Bool(1),
                enablePoem = Bool(2),
                enableBall = Bool(3, true),
                enableLog = Bool(4),
                enableDouyinTop = Bool(5),
                enableDouyinBottom = Bool(6),
                enableDouyinLike = Bool(7),
                enableDouyinRt = Bool(8),
                enableDouyinLt = Bool(9),
                enableLive = Bool(10, true),
                enableDramaTop = Bool(11),
                enableDramaBottom = Bool(12),
                enableDramaLike = Bool(13),
                enableDramaRt = Bool(14),
                enableDramaLt = Bool(15),
                hideSec = Intv(16, 30),
                showSec = Intv(17, 10),
                customPoems = Str(18),
                whiteList = Str(19),
                enableShift = Bool(20, true),
                enableIcon = Bool(21),
                uiStyle = Str(22, detectedUiStyle()),
                listMode = ConfStore.normMode(Str(23)),
                blackList = Str(24),
                // v2.6 新增：旧 Bundle 只有 25 项，getOrNull 会返回 null → 取默认值
                engine = ConfStore.normEngine(Str(25, ConfStore.ENGINE_LSPOSED)),
                // v2.6.4 新增：默认 true，与「总闸开则状态栏隐藏」的历史行为一致
                enableStatusBar = Bool(26, true),
                // v2.6.6 新增：默认 false，旧 Bundle 只有 27 项时 getOrNull 取默认值
                enableDramaSwipe = Bool(27),
                // v2.6.8 新增：六个开关默认 false；旧 Bundle 缺项由 getOrNull 兜底，
                // 不插队、不改旧索引，升级后旋转屏幕不会串位。
                enableKuaishou = Bool(28),
                enableBilibili = Bool(29),
                enableKsRight = Bool(30),
                enableKsTop = Bool(31),
                enableKsBottom = Bool(32),
                enableKsCorner = Bool(33),
                enableBiliRight = Bool(34),
                enableBiliTop = Bool(35),
                enableBiliBottom = Bool(36),
                enableBiliCorner = Bool(37),
                // v3.0.16：旧 Bundle 缺这项时按开——仅 overlay 引擎生效，不会误铺黑
                enableAppOverlay = Bool(38, true),
                enableSysOverlay = Bool(39, false),
                // v3.0.6：旧 Bundle 缺这三项时 getOrNull 兜底 false，开关默认关。
                enableBottomCaption = Bool(40),
                enableRightActions = Bool(41),
                enableRedDot = Bool(42),
                // v3.0.7：旧 Bundle 缺这四项时 getOrNull 兜底 false，开关默认关。
                enableKsLiveHits = Bool(43),
                enableDyLiveHits = Bool(44),
                enableKsFeedHits = Bool(45),
                enableDramaInfoHits = Bool(46),
                statusClockOn = Bool(47, true),
                statusIconsOn = Bool(48, true),
                // v3.2.2：无障碍通知让开，缺键按开（否则老用户升级后横幅继续被盖）
                enableA11yYieldNotify = Bool(49, true),
                enableIslandLink = Bool(50, true),
                enableLyricLink = Bool(51, true),
                // v3.4.24：索引 52
                enableDyMute = Bool(52),
                // v3.4.27：索引 53
                statusBarAlwaysHide = Bool(53),
                // v3.4.30：索引 54
                navBarAlwaysHide = Bool(54),
                // v3.5.4：索引 56，连通知图标一起隐藏（缺项按 false，老存档行为不变）
                statusNotifyHide = Bool(56, false),
                // v3.4.32：索引 55
                ksDotGuard = Bool(55),
                // v3.5.9：索引 57，深色跟随（缺项按 true）
                eyeDarkFollow = Bool(57, true),
                // v3.7.8：索引 58/59，旧 Bundle 缺项由 getOrNull 兜底 false
                enableKsIntro = Bool(58),
                enableKsLike = Bool(59),
                // v3.8.1：索引 60
                enableKsQuickSettings = Bool(60),
                // v3.8.10：索引 61，旧 Bundle 缺项兜底 false
                enableKsHideNavMine = Bool(61),
                // v3.8.18：索引 62，旧 Bundle 缺项兜底 false
                enableKsHideRedPacket = Bool(62),
                // v3.8.19：索引 63，旧 Bundle 缺项兜底 false
                enableKsHideShare = Bool(63),
                // v3.8.22：索引 64，旧 Bundle 缺项兜底 false
                enableKsHideTopBar = Bool(64),
            )
        }
    },
)

/** 读/写 antiburn.conf：统一走 ConfStore（应用内镜像 + root 原子写） */
object AbConf {
    private fun i(v: String?, def: Int): Int = v?.trim()?.toIntOrNull() ?: def
    private fun b(v: String?, def: Boolean = false): Boolean = if (v == null) def else v.trim() == "1"

    /**
     * v2.7.1 迁移优先级：独立键一旦存在就以其为准，旧共用键仅在新键缺失时兜底。
     * 不能用「新值 || 旧值」：旧值 1 会让用户永远无法把新开关关成 0，并在保存回读时
     * 被误报成「已被其它入口改写」。
     */
    private fun migratedB(map: Map<String, String>, key: String, legacy: String): Boolean =
        if (map.containsKey(key)) b(map[key]) else b(map[legacy])

    /** v3.8.0：只保留 ColorOS 一套配色，旧 conf 的 ui_style 一律归一到 coloros。 */
    fun normUiStyle(v: String?): String = "coloros"


    /**
     * 名单文本归一：换行 / 中英文逗号 / 分号都当分隔符，去空白去重后按英文逗号拼回。
     * 与 ConfStore.parseWhitelist 同一套规则。直接拿输入框原文做 diff / 落盘会出两个真问题：
     *  - 用户敲一个结尾逗号，回读被归一化 → 误报「已被其它入口改写」，逗号还会被吞掉；
     *  - 粘贴多行时换行被原样写进 conf，整行变成没有 '=' 的非法行，此后每次保存都失败。
     */
    fun canonList(text: String): String = ConfStore.parseWhitelist(text).joinToString(",")

    fun load(): AbState {
        // conf 与镜像都读不到 → 用类默认值（enableStatus/enableLive 为 true），
        // 旧版这里会把缺失 key 一律解析成 false，一进页面就把总开关显示成"已关闭"。
        val conf = ConfStore.read() ?: return AbState()
        val map = mutableMapOf<String, String>()
        for (line in conf.split("\n")) {
            val t = line.trim()
            if (t.isEmpty() || t.startsWith("#")) continue
            val idx = t.indexOf('=')
            if (idx < 0) continue
            map[t.substring(0, idx).trim()] = t.substring(idx + 1).trim()
        }
        val lists = ConfStore.readLists(conf)
        return AbState(
            enableStatus = b(map["enable_status"], true),
            enableNav = b(map["enable_navigation"]),
            // v2.6.5：像素微移改为内置常开，界面不再暴露开关。固定 true 而不是读 map，
            // 是为了让「老配置里曾把它关成 0」的用户升级后也自动拉回开，不必找不到入口去恢复。
            // Hook 侧 Config.parse 同样固定 true；这里保留字段只为兼容 Bundle 与落盘审计。
            enableShift = true,
            enableIcon = b(map["enable_icon"]),
            // 缺失键按 true：v2.6.3 及以前的配置没有这个键，升级后行为必须保持不变
            enableStatusBar = b(map["enable_status_bar"], true),
            // v3.4.27：缺键默认 false，老配置升级后仍是纯周期
            statusBarAlwaysHide = b(map["status_bar_always"], false),
            // v3.4.30：同上
            navBarAlwaysHide = b(map["nav_bar_always"], false),
            // v3.4.32：缺键默认开，老配置升级后也能直接生效
            ksDotGuard = b(map["ks_dot_guard"], true),
            statusClockOn = b(map["status_clock_on"], true),
            statusIconsOn = b(map["status_icons_on"], true),
            // v2.7.4：缺键时按机型识别（魅族 → flyme），已有键一律以用户选择为准
            uiStyle = if (map.containsKey("ui_style")) normUiStyle(map["ui_style"]) else detectedUiStyle(),
            // 诗句功能已下线（Hook 侧实现同步移除）：界面无入口、消费端已删，
            // 这里固定 false，避免老配置里的 enable_poem=1 被读进来再写回去。
            enablePoem = false,
            enableBall = b(map["enable_ball"], true),
            enableLog = b(map["enable_log"]),
            // v3.0.16：缺键默认开（免 root 开箱可用）；LSPosed 引擎由服务端拦掉，不铺黑
            enableAppOverlay = b(map["enable_app_overlay"], true),
            // v3.2.2：缺键默认开
            enableA11yYieldNotify = b(map["enable_a11y_yield_notify"], true),
            enableIslandLink = b(map["enable_island_link"], true),
            enableLyricLink = b(map["enable_lyric_link"], true),
            enableSysOverlay = false,
            enableDouyinTop = b(map["enable_douyin_top"]),
            enableDouyinBottom = b(map["enable_douyin_bottom"]),
            enableDouyinLike = b(map["enable_douyin_like"]),
            enableDouyinRt = b(map["enable_douyin_right_top"]),
            enableDouyinLt = b(map["enable_douyin_left_top"]),
            enableLive = b(map["enable_live"], true),
            enableDramaTop = b(map["enable_drama_top"]),
            enableDramaBottom = b(map["enable_drama_bottom"]),
            enableDramaLike = b(map["enable_drama_like"]),
            enableDramaRt = b(map["enable_drama_right_top"]),
            enableDramaLt = b(map["enable_drama_left_top"]),
            enableDramaSwipe = b(map["enable_drama_swipe"]),
            enableKuaishou = b(map["enable_kuaishou"]),
            enableBilibili = b(map["enable_bilibili"]),
            // v2.7.1：新独立键优先；只有新键缺失时才迁移旧共用键，允许用户正常关闭
            enableKsRight = migratedB(map, "enable_ks_right", "enable_video_right"),
            enableKsTop = migratedB(map, "enable_ks_top", "enable_video_top"),
            enableKsBottom = migratedB(map, "enable_ks_bottom", "enable_video_bottom"),
            enableKsCorner = migratedB(map, "enable_ks_corner", "enable_video_corner"),
            enableBiliRight = migratedB(map, "enable_bili_right", "enable_video_right"),
            // v3.4.43：B站 顶 / 底 / 角落恢复入口，读盘沿用各自的键（缺键时回落到老共用键）。
            enableBiliTop = migratedB(map, "enable_bili_top", "enable_video_top"),
            enableBiliBottom = migratedB(map, "enable_bili_bottom", "enable_video_bottom"),
            enableBiliCorner = migratedB(map, "enable_bili_corner", "enable_video_corner"),
            // v3.0.6：新键缺失取默认 false（老配置升级后三功能全关，行为不变）
            enableBottomCaption = b(map["enable_bottom_caption"]),
            enableRightActions = b(map["enable_right_actions"]),
            enableRedDot = b(map["enable_red_dot"]),
            // v3.0.7：新键缺失取默认 false（老配置升级后四功能全关，行为不变）
            enableKsLiveHits = b(map["enable_ks_live_hits"]),
            enableDyLiveHits = b(map["enable_dy_live_hits"]),
            enableKsFeedHits = b(map["enable_ks_feed_hits"]),
            enableDramaInfoHits = b(map["enable_drama_info_hits"]),
            // v3.4.24：缺键默认 false，老配置升级后行为不变
            enableDyMute = b(map["enable_dy_mute"]),
            // v3.7.8：快手两个专属开关，缺键默认 false
            enableKsIntro = b(map["enable_ks_intro"]),
            enableKsLike = b(map["enable_ks_like"]),
            enableKsQuickSettings = b(map["enable_ks_quick_settings"]),
            // v3.8.10：缺键默认 false，老配置升级后行为不变
            enableKsHideNavMine = b(map["enable_ks_hide_nav_mine"]),
            // v3.8.18：红包挂件隐藏，缺键默认 false
            enableKsHideRedPacket = b(map["enable_ks_hide_red_packet"]),
            // v3.8.19：分享按钮隐藏，缺键默认 false
            enableKsHideShare = b(map["enable_ks_hide_share"]),
            // v3.8.22：精选顶栏隐藏，缺键默认 false
            enableKsHideTopBar = b(map["enable_ks_hide_top_bar"]),
            hideSec = i(map["hide_duration"], 30),
            showSec = i(map["show_duration"], 10),
            customPoems = "",
            // 模式与两份名单统一由 ConfStore.readLists 解析：迁移规则（旧别名
            // blacklist 其实是白名单）只写一份，UI 与 Hook 不会各读各的。
            listMode = lists.mode,
            whiteList = lists.white.joinToString(","),
            blackList = lists.black.joinToString(","),
            // 缺 engine 键的旧配置按 lsposed 解释（normEngine 兜底），升级后行为不变
            engine = ConfStore.normEngine(map["engine"]),
        )
    }

    /** 重建 conf 全文并原子写入，返回 ConfStore.WRITE_* 状态码 */
    fun save(s: AbState): Int {
        // 以默认配置打底，再叠加现有 conf 的键值 —— 保留未知 key，避免"保存一次丢一批设置"
        val lines = LinkedHashMap<String, String>()
        for (line in ConfStore.defaultContent().split("\n")) {
            val idx = line.indexOf('=')
            if (idx > 0) lines[line.substring(0, idx).trim()] = line.substring(idx + 1).trim()
        }
        val comments = mutableListOf<String>()
        val current = ConfStore.read()
        if (current != null) {
            for (line in current.split("\n")) {
                val t = line.trim()
                if (t.isEmpty()) continue
                if (t.startsWith("#")) {
                    comments.add(line)
                    continue
                }
                val idx = t.indexOf('=')
                if (idx < 0) continue // 丢弃旧版多行诗句留下的非法行
                lines[t.substring(0, idx).trim()] = t.substring(idx + 1).trim()
            }
        }
        lines["enable_status"] = if (s.enableStatus) "1" else "0"
        // s.enableShift 恒为 true（load 固定、界面无入口），因此恒写 1：
        // 老配置里遗留的 enable_shift=0 在任意一次保存后即被纠正。
        lines["enable_shift"] = if (s.enableShift) "1" else "0"
        lines["enable_icon"] = if (s.enableIcon) "1" else "0"
        lines["enable_status_bar"] = if (s.enableStatusBar) "1" else "0"
        lines["status_bar_always"] = if (s.statusBarAlwaysHide) "1" else "0"
        lines["nav_bar_always"] = if (s.navBarAlwaysHide) "1" else "0"
        lines["ks_dot_guard"] = if (s.ksDotGuard) "1" else "0"
        lines["status_clock_on"] = if (s.statusClockOn) "1" else "0"
        lines["status_icons_on"] = if (s.statusIconsOn) "1" else "0"
        lines["status_notify_hide"] = if (s.statusNotifyHide) "1" else "0"
        lines["eye_dark_follow"] = if (s.eyeDarkFollow) "1" else "0"
        lines["ui_style"] = normUiStyle(s.uiStyle)
        lines["enable_navigation"] = if (s.enableNav) "1" else "0"
        // 字段恒为 false（load 已固定），因此这里恒写 0：老配置里的 1
        // 在任意一次保存后即被清零，下游也已无消费者。
        lines["enable_poem"] = if (s.enablePoem) "1" else "0"
        lines["enable_ball"] = if (s.enableBall) "1" else "0"
        lines["enable_log"] = if (s.enableLog) "1" else "0"
        // v2.8.6：这两个键保留写盘只为一个目的 —— 每个配置项都有明确落点，审计时
        // 能一眼看出「通道已废弃」而不是「漏写了」。字段本身恒 false（fromMap 强制、
        // AbState 默认 false、Saver 默认 false 三条路都是 false），所以这里恒写 0。
        lines["enable_app_overlay"] = if (s.enableAppOverlay) "1" else "0"
        lines["enable_a11y_yield_notify"] = if (s.enableA11yYieldNotify) "1" else "0"
        lines["enable_island_link"] = if (s.enableIslandLink) "1" else "0"
        lines["enable_lyric_link"] = if (s.enableLyricLink) "1" else "0"
        lines["enable_sys_overlay"] = if (s.enableSysOverlay) "1" else "0"
        lines["enable_douyin_top"] = if (s.enableDouyinTop) "1" else "0"
        lines["enable_douyin_bottom"] = if (s.enableDouyinBottom) "1" else "0"
        lines["enable_douyin_like"] = if (s.enableDouyinLike) "1" else "0"
        lines["enable_douyin_right_top"] = if (s.enableDouyinRt) "1" else "0"
        lines["enable_douyin_left_top"] = if (s.enableDouyinLt) "1" else "0"
        lines["enable_live"] = if (s.enableLive) "1" else "0"
        lines["enable_drama_top"] = if (s.enableDramaTop) "1" else "0"
        lines["enable_drama_bottom"] = if (s.enableDramaBottom) "1" else "0"
        lines["enable_drama_like"] = if (s.enableDramaLike) "1" else "0"
        lines["enable_drama_right_top"] = if (s.enableDramaRt) "1" else "0"
        lines["enable_drama_left_top"] = if (s.enableDramaLt) "1" else "0"
        lines["enable_drama_swipe"] = if (s.enableDramaSwipe) "1" else "0"
        lines["enable_kuaishou"] = if (s.enableKuaishou) "1" else "0"
        lines["enable_bilibili"] = if (s.enableBilibili) "1" else "0"
        lines["enable_ks_right"] = if (s.enableKsRight) "1" else "0"
        lines["enable_ks_top"] = if (s.enableKsTop) "1" else "0"
        lines["enable_ks_bottom"] = if (s.enableKsBottom) "1" else "0"
        lines["enable_ks_corner"] = if (s.enableKsCorner) "1" else "0"
        lines["enable_bili_right"] = if (s.enableBiliRight) "1" else "0"
        lines["enable_bili_top"] = if (s.enableBiliTop) "1" else "0"
        lines["enable_bili_bottom"] = if (s.enableBiliBottom) "1" else "0"
        lines["enable_bili_corner"] = if (s.enableBiliCorner) "1" else "0"
        lines["enable_bottom_caption"] = if (s.enableBottomCaption) "1" else "0"
        lines["enable_right_actions"] = if (s.enableRightActions) "1" else "0"
        lines["enable_red_dot"] = if (s.enableRedDot) "1" else "0"
        // v3.0.7：四键与 backend §6.1 逐字对齐，纯追加
        lines["enable_ks_live_hits"] = if (s.enableKsLiveHits) "1" else "0"
        lines["enable_dy_live_hits"] = if (s.enableDyLiveHits) "1" else "0"
        lines["enable_ks_feed_hits"] = if (s.enableKsFeedHits) "1" else "0"
        lines["enable_drama_info_hits"] = if (s.enableDramaInfoHits) "1" else "0"
        // v3.4.24：抖音静音喇叭
        lines["enable_dy_mute"] = if (s.enableDyMute) "1" else "0"
        // v3.7.8：快手视频介绍 / 点赞
        lines["enable_ks_intro"] = if (s.enableKsIntro) "1" else "0"
        lines["enable_ks_like"] = if (s.enableKsLike) "1" else "0"
        lines["enable_ks_quick_settings"] = if (s.enableKsQuickSettings) "1" else "0"
        lines["enable_ks_hide_nav_mine"] = if (s.enableKsHideNavMine) "1" else "0"
        // v3.8.18：红包挂件隐藏
        lines["enable_ks_hide_red_packet"] = if (s.enableKsHideRedPacket) "1" else "0"
        // v3.8.19：快手互动按钮隐藏
        lines["enable_ks_hide_share"] = if (s.enableKsHideShare) "1" else "0"
        // v3.8.22：快手精选顶栏隐藏
        lines["enable_ks_hide_top_bar"] = if (s.enableKsHideTopBar) "1" else "0"
        lines["hide_duration"] = s.hideSec.coerceIn(5, 3600).toString()
        lines["show_duration"] = s.showSec.coerceIn(1, 3600).toString()
        // 多行文本必须编码成单行，否则后面的 key 会被挤成非法行、配置解析错乱
        lines["custom_poems"] = ConfStore.encodeValue(s.customPoems)
        lines["list_mode"] = s.listMode
        lines["whitelist"] = canonList(s.whiteList)
        lines["blacklist"] = canonList(s.blackList)
        lines["engine"] = ConfStore.normEngine(s.engine)
        // 供 Hook 侧识别混装（App 已升级、SystemUI 仍跑旧 dex）
        lines["app_ver"] = BuildConfig.VERSION_NAME

        val sb = StringBuilder()
        for (c in comments) sb.append(c).append('\n')
        for ((k, v) in lines) sb.append(k).append('=').append(v).append('\n')
        return ConfStore.writeEx(sb.toString())
    }

    /**
     * 只把「相对上次成功保存的状态真正变化」的字段写回磁盘。
     *
     * 旧版 save() 拿内存里的 AbState 整表重建 conf：只要 App 还停在后台没被回收，
     * 用户从快捷磁贴改了 enable_status，再回 App 点任意一个开关保存，
     * 就会用旧快照把磁贴刚写的值覆盖回去 —— 表现就是「这个开关保存不住」。
     * 改成字段级 diff 后，没动过的键一律不碰，磁贴 / 其它入口的改动不会被回滚。
     */
    fun saveDiff(old: AbState, new: AbState): Int = applyDiff(diffOf(old, new))

    /**
     * 计算「相对上次成功保存真正变化」的字段。
     *
     * 抽出来是为了让保存与回读校验用同一份 key 集合：写完拿这份 m 去磁盘逐个核对，
     * 才能真正证明「这几个键确实落盘了」，而不是只看写入函数有没有抛异常。
     */
    fun diffOf(old: AbState, new: AbState): LinkedHashMap<String, String> {
        val m = LinkedHashMap<String, String>()
        fun putB(key: String, a: Boolean, b: Boolean) {
            if (a != b) m[key] = if (b) "1" else "0"
        }
        putB("enable_status", old.enableStatus, new.enableStatus)
        // 恒 true，不会产生 diff；保留这一行让「字段 → 落盘」审计仍成立。
        putB("enable_shift", old.enableShift, new.enableShift)
        putB("enable_icon", old.enableIcon, new.enableIcon)
        putB("enable_status_bar", old.enableStatusBar, new.enableStatusBar)
        putB("status_bar_always", old.statusBarAlwaysHide, new.statusBarAlwaysHide)
        putB("nav_bar_always", old.navBarAlwaysHide, new.navBarAlwaysHide)
        putB("ks_dot_guard", old.ksDotGuard, new.ksDotGuard)
        putB("status_clock_on", old.statusClockOn, new.statusClockOn)
        putB("status_icons_on", old.statusIconsOn, new.statusIconsOn)
        putB("status_notify_hide", old.statusNotifyHide, new.statusNotifyHide)
        putB("eye_dark_follow", old.eyeDarkFollow, new.eyeDarkFollow)
        if (old.uiStyle != new.uiStyle) m["ui_style"] = normUiStyle(new.uiStyle)
        putB("enable_navigation", old.enableNav, new.enableNav)
        // 诗句字段恒为 false（功能已下线），此行使字段与 conf 的写入路径保持完整，
        // 实际不会产生 diff；删掉会让「字段→落盘」审计失去依据。
        putB("enable_poem", old.enablePoem, new.enablePoem)
        putB("enable_ball", old.enableBall, new.enableBall)
        putB("enable_log", old.enableLog, new.enableLog)
        putB("enable_app_overlay", old.enableAppOverlay, new.enableAppOverlay)
        putB("enable_a11y_yield_notify", old.enableA11yYieldNotify, new.enableA11yYieldNotify)
        putB("enable_island_link", old.enableIslandLink, new.enableIslandLink)
        putB("enable_lyric_link", old.enableLyricLink, new.enableLyricLink)
        putB("enable_sys_overlay", old.enableSysOverlay, new.enableSysOverlay)
        putB("enable_douyin_top", old.enableDouyinTop, new.enableDouyinTop)
        putB("enable_douyin_bottom", old.enableDouyinBottom, new.enableDouyinBottom)
        putB("enable_douyin_like", old.enableDouyinLike, new.enableDouyinLike)
        putB("enable_douyin_right_top", old.enableDouyinRt, new.enableDouyinRt)
        putB("enable_douyin_left_top", old.enableDouyinLt, new.enableDouyinLt)
        putB("enable_live", old.enableLive, new.enableLive)
        putB("enable_drama_top", old.enableDramaTop, new.enableDramaTop)
        putB("enable_drama_bottom", old.enableDramaBottom, new.enableDramaBottom)
        putB("enable_drama_like", old.enableDramaLike, new.enableDramaLike)
        putB("enable_drama_right_top", old.enableDramaRt, new.enableDramaRt)
        putB("enable_drama_left_top", old.enableDramaLt, new.enableDramaLt)
        putB("enable_drama_swipe", old.enableDramaSwipe, new.enableDramaSwipe)
        putB("enable_kuaishou", old.enableKuaishou, new.enableKuaishou)
        putB("enable_bilibili", old.enableBilibili, new.enableBilibili)
        putB("enable_ks_right", old.enableKsRight, new.enableKsRight)
        putB("enable_ks_top", old.enableKsTop, new.enableKsTop)
        putB("enable_ks_bottom", old.enableKsBottom, new.enableKsBottom)
        putB("enable_ks_corner", old.enableKsCorner, new.enableKsCorner)
        putB("enable_bili_right", old.enableBiliRight, new.enableBiliRight)
        putB("enable_bili_top", old.enableBiliTop, new.enableBiliTop)
        putB("enable_bili_bottom", old.enableBiliBottom, new.enableBiliBottom)
        putB("enable_bili_corner", old.enableBiliCorner, new.enableBiliCorner)
        putB("enable_bottom_caption", old.enableBottomCaption, new.enableBottomCaption)
        putB("enable_right_actions", old.enableRightActions, new.enableRightActions)
        putB("enable_red_dot", old.enableRedDot, new.enableRedDot)
        // v3.0.7：diffOf 与 save 共用同一份 key 集合，保证回读校验覆盖新键
        putB("enable_ks_live_hits", old.enableKsLiveHits, new.enableKsLiveHits)
        putB("enable_dy_live_hits", old.enableDyLiveHits, new.enableDyLiveHits)
        putB("enable_ks_feed_hits", old.enableKsFeedHits, new.enableKsFeedHits)
        putB("enable_drama_info_hits", old.enableDramaInfoHits, new.enableDramaInfoHits)
        putB("enable_dy_mute", old.enableDyMute, new.enableDyMute)
        // v3.7.8：diffOf 与 save 共用同一份 key 集合
        putB("enable_ks_intro", old.enableKsIntro, new.enableKsIntro)
        putB("enable_ks_like", old.enableKsLike, new.enableKsLike)
        // v3.8.1
        putB("enable_ks_quick_settings", old.enableKsQuickSettings, new.enableKsQuickSettings)
        // v3.8.10
        putB("enable_ks_hide_nav_mine", old.enableKsHideNavMine, new.enableKsHideNavMine)
        // v3.8.18
        putB("enable_ks_hide_red_packet", old.enableKsHideRedPacket, new.enableKsHideRedPacket)
        // v3.8.19
        putB("enable_ks_hide_share", old.enableKsHideShare, new.enableKsHideShare)
        // v3.8.22
        putB("enable_ks_hide_top_bar", old.enableKsHideTopBar, new.enableKsHideTopBar)
        if (old.hideSec != new.hideSec) m["hide_duration"] = new.hideSec.coerceIn(5, 3600).toString()
        if (old.showSec != new.showSec) m["show_duration"] = new.showSec.coerceIn(1, 3600).toString()
        if (old.customPoems != new.customPoems) {
            m["custom_poems"] = ConfStore.encodeValue(new.customPoems)
        }
        // 按归一后的集合比较：只差一个结尾逗号 / 一个换行不算改动，也不写脏值
        if (canonList(old.whiteList) != canonList(new.whiteList)) {
            m["whitelist"] = canonList(new.whiteList)
        }
        if (canonList(old.blackList) != canonList(new.blackList)) {
            m["blacklist"] = canonList(new.blackList)
        }
        if (old.listMode != new.listMode) {
            m["list_mode"] = ConfStore.normMode(new.listMode)
            // 切模式必须与两份名单同批落盘：Hook 侧一旦看到 list_mode 就把它当成
            // 完整快照（目标名单缺键即视为空），只写模式键会把当前名单清空。
            m["whitelist"] = canonList(new.whiteList)
            m["blacklist"] = canonList(new.blackList)
        }
        // 引擎切换是「开关语义级」的改动：Hook 侧看到 overlay 就整体让位，
        // 遮盖引擎看到 lsposed 就不接管，因此必须单独落盘，不能和别的键合并省略。
        if (ConfStore.normEngine(old.engine) != ConfStore.normEngine(new.engine)) {
            m["engine"] = ConfStore.normEngine(new.engine)
        }
        return m
    }

    /** 把 diff 落到磁盘。名单三键由 diffOf 保证同批提交，这里无需再删旧别名。 */
    fun applyDiff(m: Map<String, String>): Int {
        if (m.isEmpty()) return ConfStore.WRITE_OK
        // 每次落盘都带上写入方版本。Hook 侧拿它与自己 dex 里内联的版本比对：
        // 不一致说明「App 已升级、SystemUI 还在跑旧版 Hook」，此时新增配置键会被
        // 旧代码静默忽略，表现为「开关点了没反应」。旧版 Hook 不认识这个键，
        // 走 default 分支丢弃，不影响向下兼容。
        val withVer = LinkedHashMap(m)
        withVer["app_ver"] = BuildConfig.VERSION_NAME
        val r = ConfStore.updateEx(withVer)
        return r
    }
}

class MainActivity : ComponentActivity() {
    /** 由 Compose 侧注入：把 700ms 防抖窗口里还没写完的改动立刻落盘。 */
    internal var flushPending: (() -> Unit)? = null

    /**
     * v3.4.7：系统栏图标明暗。
     *
     * <p>只在主题里写 windowLightStatusBar 不够稳：这个模块自己就是被 Hook 的对象之一，
     * 个别 ROM 会在 Activity 可见后按系统默认刷一遍图标色，结果浅色页面上仍是白图标。
     * 这里按 dark 显式设 APPEARANCE_LIGHT_STATUS_BARS / LIGHT_NAVIGATION_BARS，
     * 与 Compose 用的 isSystemInDarkTheme() 同一个判定源，不会出现「界面深、图标也深」。</p>
     */
    private fun applySystemBarAppearance(dark: Boolean) {
        try {
            val ctl = window.insetsController ?: return
            val light = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            ctl.setSystemBarsAppearance(if (dark) 0 else light, light)
        } catch (ignored: Throwable) {
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ConfStore.init(this)
        // v3.2.7：升级即重建 —— 旧配置（含已废弃的键）与旧日志一律不带过来。
        // v3.2.15：清空动作已前移到 AbApplication（装完不打开模块也能触发），这里只负责
        // 复用同一入口（幂等）并把「已清空」这件事用一次性标记提示给用户。
        run {
            val meta = getSharedPreferences("antiburn_meta", MODE_PRIVATE)
            val pendingToast = meta.getBoolean("cleared_pending", false)
            if (pendingToast) {
                meta.edit().putBoolean("cleared_pending", false).apply()
                Hints.show(this, "v" + BuildConfig.VERSION_NAME + "：配置已保留，旧日志已清空")
            }
            Thread {
                try { ConfStore.clearLogsIfUpgraded(this) } catch (t: Throwable) { }
            }.start()
        }
        setContent { BurnInProtectApp() }
        // v3.4.7：状态栏 / 导航栏图标明暗跟主题走。主题属性只能管启动那一帧，
        // 部分 ROM（含 HyperOS）在 Activity 起来后会重新按系统默认刷一遍，
        // 所以这里再显式设一次，保证「浅色界面 = 深色图标」。
        applySystemBarAppearance(
            (resources.configuration.uiMode and
                    android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                    android.content.res.Configuration.UI_MODE_NIGHT_YES
        )
        // v3.0.11 P2：冷启动时按 prefs 真值对本任务栈幂等生效（onResume 亦会再校正一次）。
        applyRecentsVisibility(this)
        // v3.2.14：打开模块就把日志补到最新，不必再点「日志」按钮等 toast。
        // 只补镜像里还没进公开日志的行，没新行时是一次空读；全程无提示。
        Thread {
            try { ConfStore.autoSyncLog() } catch (t: Throwable) { }
        }.start()
    }

    override fun onStop() {
        // 点完开关立刻返回 / 切到桌面时，Compose 的防抖协程会被取消，
        // 改动永远写不进磁盘 —— 这里在页面离开前强制补一次保存。
        flushPending?.invoke()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        // v3.0.11 P2：启动/回到前台时读 prefs 真值，对本任务栈幂等生效。
        // 顶层 Composable（AboutPage）也复用同一实现，见文件顶层 applyRecentsVisibility。
        applyRecentsVisibility(this)
    }
}

// v3.0.11 P2：文件顶层私有函数（MainActivity 之后、AboutPage 之前）。
// 统一契约见 changes/20261120-applyRecentsVisibility契约统一.md：
// 仅对本任务栈标记 excludeFromRecents，接收 Context 以便顶层 Composable 调用。
// 每次读 prefs 真值；用 AppTask + taskId 精确匹配，不用 finishAndRemoveTask()。
private fun applyRecentsVisibility(context: Context) {
    val on = AppVisibilityStore.isHideRecents(context)
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return
    val activity = context as? Activity ?: return
    val taskId = activity.taskId
    for (t in am.appTasks) {
        if (t.taskInfo?.id == taskId) {
            t.setExcludeFromRecents(on) // API 21+；minSdk 33
            break
        }
    }
}

/**
 * v2.2：这里原本有个进程级 SaveScope，用来把「700ms 防抖后的异步写」从
 * composition 生命周期里救出来。现在保存是点击即同步落盘，异步窗口已经不存在，
 * 作用域、互斥量、在途计数一并移除 —— 保留它们只会让下一次改动误以为还有异步路径。
 */

@Composable
private fun BurnInProtectApp() {
    val dark = isSystemInDarkTheme()
    // v2.6：全 App 统一配色，深色正文恒为浅色，不再出现深色模式黑字。
    val scheme = UiPalette.scheme(dark)

    // 导航、页面栈、选中 tab 等纯 UI 状态一律移到 ui/ 包；
    // 功能层只保留协程作用域（保存 / 重启 / 上传 / 自检都要用）。
    val scope = rememberCoroutineScope()
    // 旋转/深浅色切换后保留未落盘的改动
    var state by rememberSaveable(stateSaver = AbStateSaver) { mutableStateOf(AbState()) }
    var savedState by rememberSaveable(stateSaver = AbStateSaver) { mutableStateOf(AbState()) }
    var status by rememberSaveable { mutableStateOf("正在读取配置…") }
    var rootOk by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var restarting by remember { mutableStateOf(false) }
    // v3.2.38：上传日志同意弹窗。首次同意后记住；未同意绝不发起上传。
    var showUploadConsent by remember { mutableStateOf(false) }
    // v3.4.21：启动时静默查一次正式版更新，只有远端更新才弹；网络失败不提示。
    var updateInfo by remember { mutableStateOf<UpdateChecker.Info?>(null) }
    // v3.6.2：推荐作用域卡片（LspScope 只读自检驱动）。UI 只显示，不跑 su / 不读数据库。
    var scopeGranted by remember { mutableStateOf(false) }
    var scopeMissing by remember { mutableStateOf("") }
    var scopeStatusLine by remember { mutableStateOf("正在检测作用域…") }
    // v3.7.3：关于页运行状态——真实 LSP 管理器版本 / 真实 root 管理器全称（只读自检，不枚举应用列表）
    var lspVersion by remember { mutableStateOf("") }
    var rootManager by remember { mutableStateOf("") }
    // v3.7.0：首次启动的 Root 权限引导检测弹窗（图二/图三）。
    // 通过一次后写 root_guide_done 标记，之后即使取消 root 授权也不再弹。
    var showRootGuide by remember { mutableStateOf(false) }
    // 尚未落盘的最新状态；Activity onStop 时用它补一次
    var pendingSave by remember { mutableStateOf<AbState?>(null) }
    // v2.7.4：配置还没加载完时用户点过的改动，按「增量」记录。
    // 旧版把「默认值 + 这一处改动」整份塞进 pendingSave，加载完成后按全字段 diff 回写，
    // 等于用默认值把用户磁盘上的配置全部冲掉（ui_style、名单、周期、各开关一起没）。
    // 这里只记函数，加载完在磁盘状态上重放，用户点哪改哪。
    val pendingOps = remember { mutableStateListOf<(AbState) -> AbState>() }
    // loaded 不能用 rememberSaveable：进程被系统回收后重建时，saveable 会把 loaded 恢复成 true，
    // 于是永远不再读盘，界面展示的是被杀之前的内存快照（可能根本没保存成功）。
    var loaded by remember { mutableStateOf(false) }

    val context = LocalContext.current

    // 双 UI 架构：界面风格是纯应用设置（SharedPreferences），与 Hook 侧 antiburn.conf 无关。
    // 功能层只持有枚举，UI 通过 LocalUiMode 读取并分发；切一次立即重组整棵树。
    var uiMode by remember { mutableStateOf(UiModeStore.get(context)) }
    // 主题配色 / 模糊开关：纯应用设置（SharedPreferences），与 Hook 侧 antiburn.conf 无关。
    var colorMode by remember { mutableStateOf(ThemeStore.getColorMode(context)) }
    var enableBlur by remember { mutableStateOf(ThemeStore.getEnableBlur(context)) }
    var enableFloatingBottomBar by remember { mutableStateOf(ThemeStore.getEnableFloatingBottomBar(context)) }
    var pageScale by remember { mutableStateOf(ThemeStore.getPageScale(context)) }

    /** 打开外部链接（项目地址 / 开源项目致敬名单），失败时给出明确提示而不是静默无反应。 */
    val openUrl: (String) -> Unit = { url ->
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (t: Throwable) {
            Hints.show(context, "无法打开链接，请检查是否安装了浏览器")
        }
    }

    // v3.4.21：启动后静默查一次（24h 节流，挪到协程里，网络慢也不挡界面）。
    // 只有远端版本号更高才设 updateInfo，由上面的更新弹窗接管；失败 / 已是最新一律无感。
    LaunchedEffect(Unit) {
        val r = withContext(Dispatchers.IO) {
            runCatching { UpdateChecker.check(context, false) }.getOrNull()
        }
        if (r?.info != null) updateInfo = r.info
    }

    fun clock(): String =
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())

    /**
     * 保存：点击即同步落盘，写完立刻回读校验。
     *
     * 旧实现把写入推迟 700ms（防抖），而 HyperOS 在 onStop 后会很快冻结后台进程，
     * 推迟的那次写入经常还没执行、进程就没了 —— 表现就是「提示已保存，重开又是关闭」。
     * 配置只有 1~2KB，同步写 + fsync 约 1~3ms，这点开销换「点了就一定存住」。
     *
     * 写完用同一份 diff 回读比对：只有磁盘上确实是新值才提示成功，不再谎报。
     */
    fun commit(target: AbState) {
        pendingSave = target
        // v2.5：配置加载协程（含 su）可能要几秒，期间 savedState 还是默认值。
        // 旧版无守卫，用户此时点开关写入后会被 LaunchedEffect 的加载结果覆盖，
        // 表现就是「点了没反应 / 开关回滚」。现在先存进 pendingSave，加载完补写。
        if (!loaded) return
        if (target == savedState) {
            pendingSave = null
            return
        }
        val diff = AbConf.diffOf(savedState, target)
        if (diff.isEmpty()) {
            // 只有名单文本的写法差异（结尾逗号、空格、换行）不算改动：不必重写文件。
            // 旧版这里会照写一次 + 回读一次，用户每敲一个字符就 fsync 一遍。
            savedState = target
            pendingSave = null
            status = "已保存 · " + clock()
            return
        }
        saving = true
        var result = ConfStore.WRITE_FAILED
        var bad: Set<String> = diff.keys
        try {
            var attempt = 0
            // 最多两次：目录刚被重建、存储瞬时不可用这类错误，重试一次通常就能过
            while (attempt < 2) {
                if (attempt > 0) android.os.SystemClock.sleep(80L)
                result = AbConf.applyDiff(diff)
                bad = if (result == ConfStore.WRITE_FAILED) diff.keys else ConfStore.verify(diff)
                if (result != ConfStore.WRITE_FAILED && bad.isEmpty()) break
                attempt++
            }
        } catch (t: Throwable) {
            result = ConfStore.WRITE_FAILED
            bad = diff.keys
        } finally {
            saving = false
        }
        if (result != ConfStore.WRITE_FAILED && bad.isEmpty()) {
            // 关键：写完把整份配置重新读回来，让界面显示的就是磁盘上的真值。
            // 这样即使有别的入口（磁贴 / 白名单页 / 旧进程）把值改回去，界面也立刻如实反映，
            // 不会再出现「开关看着是开的、下次打开又变回关」这种没人说得清的状态。
            val disk = try {
                AbConf.load()
            } catch (t: Throwable) {
                null
            }
            if (disk != null && disk != target) {
                // 只把「本次真正写下去的键」算进偏差。名单文本经过 trim / 去重后回读
                // 可能与输入框原文不完全一致（例如用户多打了一个逗号），这不是覆盖，
                // 按整份状态比较会误报「已被其它入口改写」。其它入口改的键也不该报警，
                // 直接以磁盘为准刷新界面即可。
                val drift = AbConf.diffOf(disk, target).keys.filter { it in diff.keys }
                // 名单文本以输入框为准，不做整体回灌：磁盘上是归一化后的值，
                // 回灌会把用户刚敲的逗号 / 换行吞掉，多包名根本敲不完。
                // 其余字段仍以磁盘为准，保证「界面显示的就是真值」。
                state = disk.copy(whiteList = target.whiteList, blackList = target.blackList)
                savedState = disk
                pendingSave = null
                if (drift.isNotEmpty()) {
                    status = "未完全生效：" + drift.take(3).joinToString("、") + " 已被其它入口改写"
                    Hints.show(context, status)
                    ConfStore.appendAudit(
                        "SAVE-DRIFT want_status=" + target.enableStatus + " disk_status=" + disk.enableStatus
                                + " keys=" + drift,
                    )
                    return
                }
            }
            if (disk != null) {
                state = disk
                savedState = disk
            } else {
                savedState = target
            }
            if (pendingSave == target) pendingSave = null
            status = "已保存 · " + clock()
            // v3.4.34：这里原本再写一条「SAVE ok … keys=[…]」，与 ConfStore.writeEx 打的
            // 「WRITE ok rev=… ch=[…]」是同一事务的两句废话，真机日志里成对出现，
            // 用户连点几个开关就是二十多行。底层那条已带 rev + 变更明细，
            // 界面层只在「回读发现偏差」时补 SAVE-DRIFT（见上）。
        } else {
            status = "保存失败：" + bad.take(3).joinToString("、") + " 未能落盘，请检查 root 与存储"
            Hints.show(context, status)
        }
    }

    // 页面离开（onStop）时立刻补一次保存，不再依赖 700ms 防抖能等到
    val hostActivity = context as? MainActivity
    SideEffect {
        if (hostActivity != null) {
            hostActivity.flushPending = {
                val pending = pendingSave
                if (pending != null && pending != savedState) {
                    commit(pending)
                }
            }
        }
    }

    // v3.8.3：快捷设置面板在另一个窗口用 AbConf.applyDiff 直接写盘，
    // 回到设置界面时重新读一次，避免应用设置还停在面板改动前的旧值。
    val pendingNow by rememberUpdatedState(pendingSave)
    DisposableEffect(hostActivity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && pendingNow == null) {
                scope.launch {
                    val fresh = withContext(Dispatchers.IO) { AbConf.load() }
                    state = fresh
                    savedState = fresh
                }
            }
        }
        hostActivity?.lifecycle?.addObserver(observer)
        onDispose { hostActivity?.lifecycle?.removeObserver(observer) }
    }

    // 函数式更新：回调里读到的永远是最新 state，同一重组内连点多个开关行不会互相覆盖
    val onStateChange: ((AbState) -> AbState) -> Unit = { update ->
        val newState = update(state)
        state = newState
        if (!loaded) {
            // 还没读到磁盘：只记录这一处改动，绝不能拿默认值整份回写
            pendingOps.add(update)
            pendingSave = newState
        } else {
            commit(newState)
        }
    }

    // v3.0.12 P2：「四个 App 全开」原内联于 HomeTilePage 调用的 onEnableAll 实参，
    // 随注入状态卡迁入 home-inject 二级页，提取为具名 val 逐字保留逻辑（G7 保存路径不变）。
    val onEnableAll: () -> Unit = {
        // 四个 App 的区域开关一次性打开。默认值全是关的，
        // 用户只说「快手没反应」时，最可能的原因不是规则坏了，
        // 而是那个 App 的开关压根没开过。
        onStateChange { s ->
            s.copy(
                enableDouyinTop = true, enableDouyinBottom = true,
                enableDouyinLike = true, enableDouyinRt = true,
                enableDouyinLt = true,
                enableDramaTop = true, enableDramaLike = true,
                enableDramaRt = true, enableDramaLt = true,
                enableDramaSwipe = true,
                enableKuaishou = true, enableKsRight = true,
                enableKsTop = true, enableKsBottom = true,
                enableKsCorner = true,
                enableBilibili = true, enableBiliRight = true,
                // v3.4.43：一键全开连 B站 顶 / 底 / 角落一起开
                enableBiliTop = true, enableBiliBottom = true,
                enableBiliCorner = true,
            )
        }
    }

    // 每次 Activity 重建都重新读盘（loaded 不再参与 saveable），
    // 读之前先等进行中的保存任务归零，避免 onStop 补存还没写完就读到旧值。
    LaunchedEffect(Unit) {
        if (loaded) return@LaunchedEffect
        val pair = withContext(Dispatchers.IO) {
            // 先把日志目录准备好：Android 11+ 只能在 su 下建 /sdcard/Android/ 子目录，
            // 建好并放开权限后，SystemUI 才能把诊断日志直接写进用户能看到的路径。
            ConfStore.prepareSharedDirs()
            // v2.8.3：启动即写一次自检（SELF + A11Y）。
            // 用户抓日志基本是直接拷文件、不点「导出日志」，自检必须落在启动路径上才有用。
            ConfStore.logSelfCheck(context)
            // v2.8.5：只读查询 LSPosed 作用域。作用域没勾，注入与位置微移都不会发生，
            // 这是「改什么都没反应」最前面那道门。v2.8.4 用 sqlite3 命令行读，
            // 而真机根本没有 sqlite3，这行日志一直停在 sqlite3=missing；
            // 现在改成 root 复制 + 系统 SQLiteDatabase 读，结果里直接列出缺哪几个包。
            ConfStore.logLine(LspScope.ensure(context))
            AbConf.load() to ConfStore.hasRoot()
        }
        // 加载窗口内用户点过的开关：在磁盘状态上按顺序重放，再一次性落盘。
        // 这样既不会丢用户的点击，也不会用默认值覆盖已有配置。
        var merged = pair.first
        for (op in pendingOps.toList()) merged = op(merged)
        pendingOps.clear()
        state = merged
        savedState = pair.first
        rootOk = pair.second
        status = if (pair.second) "配置已读取 · root 已授权"
        else "配置已读取 · 未检测到 root（仍可保存到应用内配置）"
        loaded = true
        // v3.7.0：首次启动弹 Root 检测引导；已通过过（root_guide_done）则永不再弹。
        val guideDone = try {
            context.getSharedPreferences("antiburn_app", Context.MODE_PRIVATE)
                .getBoolean("root_guide_done", false)
        } catch (_: Throwable) { false }
        if (!guideDone) showRootGuide = true
        if (merged != pair.first) {
            pendingSave = merged
            commit(merged)
        } else {
            pendingSave = null
        }
    }

    /** 把兜底目录里的日志汇总到用户指定目录，便于直接用文件管理器 / 电脑取走 */
    fun exportLogs() {
        scope.launch {
            val out = withContext(Dispatchers.IO) {
                ConfStore.prepareSharedDirs()
                ConfStore.exportLogs()
            }
            status = if (out.isNotBlank()) "日志已就绪 · " + clock()
            else "还没有日志：请先打开「诊断日志」，让模块跑一个周期再导出"
            Hints.show(context, status + "，日志目录 " + ConfStore.LOG_DIR)
        }
    }

    /** 应用拼名 → 主包名（与 VideoApps.treeLogName 同一口径）。 */
    fun treeDumpPackage(pinyin: String): String? = when (pinyin) {
        "douyin" -> "com.ss.android.ugc.aweme"
        "kuaishou" -> "com.smile.gifmaker"
        "bilibili" -> "tv.danmaku.bili"
        "hongguoduanju" -> "com.phoenix.read"
        "huolong" -> "com.tencent.kairos"
        "hongguomianju" -> "com.kylin.read"
        else -> null
    }

    /**
     * 取目标 App 的 launcher Activity。用 monkey 作为 am start -n 拿不到类名时的兜底，
     * 这里返回空串时让 am start 失败、由 || monkey 分支接手；能解析到就优先精确启动。
     */
    fun launcherOf(pkg: String): String {
        return try {
            val pm = context.packageManager
            val intent = pm.getLaunchIntentForPackage(pkg)
            intent?.component?.className ?: ""
        } catch (t: Throwable) {
            ""
        }
    }

    /**
     * v3.8.18 调试页：选应用拼名 → 写 tree_dump_target → root 跳转目标 App 触发抓树。
     * 抓树本身由 hook 进程完成、经 ConfigProvider 回写由 App 进程落盘 <拼名>.log。
     * 这里只负责「设目标 + 拉起应用」，全部放 IO 线程不挡界面。
     */
    fun captureTree(pinyin: String) {
        scope.launch {
            val pkg = treeDumpPackage(pinyin)
            if (pkg == null) {
                status = "未知应用：$pinyin"
                Hints.show(context, status)
                return@launch
            }
            val result = withContext(Dispatchers.IO) {
                // 1) 写目标（update 会同步镜像，provider 立刻能读到）
                ConfStore.update("tree_dump_target", pinyin)
                // 2) root 跳转目标 App（shell uid 发起，不弹「跳转确认」）。
                //    能解析到 launcher 就 am start 精确拉起；否则 monkey 按包名拉起。
                val launcher = launcherOf(pkg)
                val cmd = if (launcher.isNotEmpty()) {
                    "am start -n $pkg/$launcher --activity-clear-task --activity-single-top" +
                        " || monkey -p $pkg -c android.intent.category.LAUNCHER 1"
                } else {
                    "monkey -p $pkg -c android.intent.category.LAUNCHER 1"
                }
                ConfStore.execSu(cmd)
            }
            status = if (result) "已跳转，正在抓取 $pinyin 节点树…" else "跳转失败：请确认 root 已授权"
            Hints.show(context, status)
        }
    }

    /** 停止抓取：清空目标，已注入的 App 下次 reload 后不再写树日志。 */
    fun stopCaptureTree() {
        scope.launch {
            val ok = withContext(Dispatchers.IO) { ConfStore.update("tree_dump_target", "") }
            status = if (ok) "已停止抓取" else "停止失败：请确认 root 已授权"
            Hints.show(context, status)
        }
    }

    fun doUpload() {
        scope.launch {
            val msg = withContext(Dispatchers.IO) { LogUploader.uploadBlocking(context) }
            status = msg
            // v3.4.24：失败信息已经写在首页顶部状态行里，再弹一个浮层只会压在公益卡片上
            //（用户截图：浮层正好盖住走失儿童条目）。只有成功/需要引导的提示才弹。
            if (!msg.startsWith("上传失败")) {
                Hints.show(context, msg)
            }
        }
    }

    /** v3.2.38：首页「上传日志」入口。未同意先弹确认；同意过则直接上传。 */
    fun uploadLogs() {
        if (!LogUploader.hasConsent(context)) {
            showUploadConsent = true
            return
        }
        doUpload()
    }

    // ---- v3.6.2 推荐作用域卡片 / 右上角菜单动作（全部留在功能层，UI 只传枚举）----

    /**
     * 重跑一次作用域自检，回填卡片三态。
     * v3.7.0：优先用 LSPosed 官方 getScope()（框架渠道，不读本机应用列表）；
     * 框架不支持/未绑定时回退到旧的数据库自检。两路都放到 IO 线程，不挡界面。
     */
    suspend fun refreshScopeCard() {
        // v3.7.3：card + 真实 LSP 版本 + 真实 root 管理器一次算完，避免重复跑 su / PackageManager。
        val result = withContext(Dispatchers.IO) {
            try {
                // 等一小会儿让 Application 里注册的 service 绑定回调到达
                LspServiceBridge.awaitService(1200L)
                val root = ConfStore.hasRoot()
                // 官方渠道优先
                val official = LspServiceBridge.currentScope()
                val officialCard = LspScope.officialScopeCardInfo(
                    context, official, root, BuildConfig.VERSION_NAME,
                    LspServiceBridge.frameworkLabel()
                )
                val card = if (officialCard != null) {
                    officialCard
                } else {
                    LspScope.invalidateEnsure()
                    LspScope.scopeCardInfo(context, root, BuildConfig.VERSION_NAME)
                }
                // 真实版本：LSP 管理器 versionName（如 2.3.1）+ root 管理器全称（KernelSU/APatch/Magisk）
                val ver = LspScope.lspManagerVersion(context) ?: ""
                val mgr = if (root) LspScope.rootManagerName() else "未授权 Root"
                Triple(card, ver, mgr)
            } catch (t: Throwable) {
                null
            }
        }
        if (result != null) {
            val (card, ver, mgr) = result
            scopeGranted = card[0] == "1"
            scopeMissing = card[1]
            scopeStatusLine = card[2]
            lspVersion = ver
            rootManager = mgr
        }
    }

    // 启动时静默自检一次：勾齐则首页显示图二完成态，缺则显示图一警告态。
    LaunchedEffect(Unit) { refreshScopeCard() }

    /** 把包名映射到应用组中文名，用于按组去重（与 LspScope.zhCard 同口径）。
     *  v3.8.8：系统界面与两个新增漫剧 App 各占独立一组，避免 distinctBy 把它们合并漏掉。 */
    fun groupNameOf(pkg: String): String = when {
        pkg.contains("aweme") -> "抖音"
        pkg.contains("phoenix.read") -> "红果短剧"
        pkg.contains("gifmaker") || pkg.contains("kuaishou") -> "快手"
        pkg.contains("bili") -> "哔哩哔哩"
        pkg == "com.android.systemui" -> "系统界面"
        pkg.startsWith("com.kylin.read") -> "红果免费漫剧"
        pkg.startsWith("com.tencent.kairos") -> "火龙漫剧"
        else -> ""
    }

    /**
     * 图一"申请推荐作用域"：走 LSPosed 官方作用域请求（requestScope），
     * 让框架弹「作用域请求 / 允许·拒绝·不再询问」通知；用户同意后回调刷新卡片。
     * 框架不支持（非 API 102 / service 未绑定）时回退打开 LSPosed 模块作用域页。
     */
    fun applyScope() {
        scope.launch {
            val official = withContext(Dispatchers.IO) { LspServiceBridge.awaitService(1200L) }
            if (official != null) {
                // v3.7.1：只对「本机已安装且未授权」的应用组发起请求，
                // 未安装的包（例如没下哔哩哔哩）不弹请求、也不算缺失。
                val granted = withContext(Dispatchers.IO) { LspServiceBridge.currentScope() } ?: emptyList()
                val missingPkgs = withContext(Dispatchers.IO) {
                    val grantedNames = granted.mapNotNull { groupNameOf(it) }.toSet()
                    LspScope.installedDeclaredScope(context)
                        .filter { groupNameOf(it) !in grantedNames }
                        // 每组只取一个代表包，避免一次弹十几条请求
                        .distinctBy { groupNameOf(it) }
                }
                if (missingPkgs.isNotEmpty()) {
                    val submitted = LspServiceBridge.requestScope(
                        missingPkgs,
                        onApproved = { approved ->
                            Hints.show(context, "已允许 ${approved.size} 个作用域，正在刷新…")
                            scope.launch {
                                delay(600L)
                                refreshScopeCard()
                            }
                        },
                        onFailed = { msg ->
                            Hints.show(context, "作用域请求未通过：$msg，可在 LSPosed 里手动勾选")
                            scope.launch { refreshScopeCard() }
                        },
                    )
                    if (submitted) {
                        Hints.show(context, "已向 LSPosed 发起作用域请求，请在通知里点「允许」")
                        return@launch
                    }
                } else {
                    Hints.show(context, "推荐作用域已全部授权")
                    return@launch
                }
            }
            // 回退：官方 API 不可用，打开 LSPosed 模块作用域页手动勾选
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW).apply {
                    setClassName("org.lsposed.manager", "org.lsposed.manager.ui.activity.AppHelperActivity")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            } catch (t: Throwable) {
                Hints.show(context, "请在 LSPosed → 模块 → 防止烧屏 → 作用域 勾选四个视频 App")
            }
            refreshScopeCard()
        }
    }

    // ---- v3.7.0 首次 Root 检测引导弹窗动作（图二/图三）----

    /** 记录引导已通过，之后永不再弹。 */
    fun markRootGuideDone() {
        try {
            context.getSharedPreferences("antiburn_app", Context.MODE_PRIVATE)
                .edit().putBoolean("root_guide_done", true).apply()
        } catch (_: Throwable) {
        }
    }

    /** 图二「重新检测」：重跑一次 hasRoot()，刷新 rootOk。 */
    fun retryRootDetect() {
        scope.launch {
            val ok = withContext(Dispatchers.IO) { ConfStore.hasRoot() }
            rootOk = ok
            status = if (ok) "已获取 Root 权限，可以继续使用防止烧屏"
            else "尚未获取 Root 权限，请在 Root 管理器中允许防止烧屏"
        }
    }

    /** 图三「继续」：写通过标记并关闭引导。 */
    fun continueFromRootGuide() {
        markRootGuideDone()
        showRootGuide = false
    }

    /** 图二/图三「退出」：也写标记（避免每次启动都弹），然后结束 Activity。 */
    fun exitFromRootGuide() {
        markRootGuideDone()
        showRootGuide = false
        (context as? Activity)?.finish()
    }

    /** 右上角菜单统一分发：su / 重启 / 恢复默认 / 卸载 都在这里，UI 不碰这些。 */
    fun onScopeMenu(a: AbScopeMenuAction) {
        when (a) {
            AbScopeMenuAction.RESTART_SCOPE_AND_INJECT -> {
                // "重启作用域 + 顺带注入"：全开四个 App 区域开关 → 强停目标 App，
                // 下次打开会被 LSPosed 重新注入 → 刷新作用域卡片。
                // v3.8.0：SystemUI 已不在作用域内，不再重启系统界面。
                onEnableAll()
                scope.launch {
                    withContext(Dispatchers.IO) {
                        val pkgs = listOf(
                            "com.ss.android.ugc.aweme", "com.phoenix.read",
                            "com.smile.gifmaker", "tv.danmaku.bili",
                        )
                        ConfStore.execSu(pkgs.joinToString(" ; ") { "am force-stop $it" })
                    }
                    refreshScopeCard()
                    Hints.show(context, "已重启作用域并顺带重新注入，重新打开目标 App 即生效")
                }
            }
            AbScopeMenuAction.SOFT_REBOOT -> scope.launch {
                val ok = withContext(Dispatchers.IO) { ConfStore.execSu("setprop ctl.restart zygote") }
                Hints.show(context, if (ok) "正在软重启…" else "软重启失败：需要 Root 权限")
            }
            AbScopeMenuAction.REBOOT_DEVICE -> scope.launch {
                val ok = withContext(Dispatchers.IO) { ConfStore.execSu("reboot") }
                if (!ok) Hints.show(context, "重启失败：需要 Root 权限")
            }
            AbScopeMenuAction.RESET_DEFAULTS -> {
                onStateChange { AbState() }
                Hints.show(context, "已恢复全部默认设置")
            }
            AbScopeMenuAction.UNINSTALL -> {
                try {
                    context.startActivity(
                        Intent(Intent.ACTION_DELETE, Uri.parse("package:" + context.packageName))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                } catch (t: Throwable) {
                    Hints.show(context, "无法打开卸载界面")
                }
            }
        }
    }

    // ===================== UI / 功能分离边界 =====================
    // 本文件到此为止只有业务状态与动作，不含任何界面渲染。
    // 界面全部在 ui/ 包：AntiburnUi 按 UiMode 枚举分发到 coui/（COUI-Kit）
    // 或 miuix/（Miuix 上游组件库）；以后大改 UI 只改 ui/ 包即可，
    // 无需触碰这里的配置读写、保存、root、上传、自检等逻辑。
    AntiburnUi(
        state = AbUiState(
            config = state,
            status = status,
            rootOk = rootOk,
            saving = saving,
            restarting = restarting,
            loaded = loaded,
            showUploadConsent = showUploadConsent,
            updateVersion = updateInfo?.versionName,
            scopeGranted = scopeGranted,
            scopeMissing = scopeMissing,
            scopeStatusLine = scopeStatusLine,
            showRootGuide = showRootGuide,
            lspVersion = lspVersion,
            rootManager = rootManager,
            uiMode = uiMode,
            colorMode = colorMode,
            enableBlur = enableBlur,
            enableFloatingBottomBar = enableFloatingBottomBar,
            pageScale = pageScale,
        ),
        actions = AbUiActions(
            onConfigChange = onStateChange,
            onUploadLogs = { uploadLogs() },
            onAgreeUpload = {
                LogUploader.setConsent(context, true)
                showUploadConsent = false
                doUpload()
            },
            onDenyUpload = {
                LogUploader.setConsent(context, false)
                showUploadConsent = false
            },
            onOpenUrl = openUrl,
            onEnableAll = onEnableAll,
            onExportLogs = { exportLogs() },
            onUpdateGithub = {
                openUrl(UPDATE_GITHUB_URL)
                updateInfo = null
            },
            onUpdateCloud = {
                openUrl(UPDATE_M139_URL)
                updateInfo = null
            },
            onUpdateLater = {
                updateInfo?.let { UpdateChecker.snooze(context, it.versionCode) }
                updateInfo = null
            },
            onApplyScope = { applyScope() },
            onScopeMenuAction = { onScopeMenu(it) },
            onRetryRootDetect = { retryRootDetect() },
            onContinueRootGuide = { continueFromRootGuide() },
            onExitRootGuide = { exitFromRootGuide() },
            onCaptureTree = { pinyin -> captureTree(pinyin) },
            onStopCaptureTree = { stopCaptureTree() },
            onUiModeChange = { mode: UiMode ->
                UiModeStore.set(context, mode)
                uiMode = mode
            },
            onColorModeChange = { mode: ColorMode ->
                ThemeStore.setColorMode(context, mode)
                colorMode = mode
            },
            onEnableBlurChange = { enable: Boolean ->
                ThemeStore.setEnableBlur(context, enable)
                enableBlur = enable
            },
            onEnableFloatingBottomBarChange = { enable: Boolean ->
                ThemeStore.setEnableFloatingBottomBar(context, enable)
                enableFloatingBottomBar = enable
            },
            onPageScaleChange = { scale: Float ->
                ThemeStore.setPageScale(context, scale)
                pageScale = scale
            },
        ),
    )
}

// 更新渠道（原定义在旧 UI 区块，随 UI 层下移后保留在此供动作回调引用）
private const val UPDATE_GITHUB_URL = "https://github.com/wumisc/antiburn/releases/latest"
private const val UPDATE_M139_URL = "https://yun.139.com/shareweb/#/w/i/2yA8YcA86Vitd"
