package com.android.antiburn

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.drawCouiBackdrop
import com.itos.coui.button.Button
import com.itos.coui.layout.CouiPageColors
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.layout.Item
import com.itos.coui.layout.Scaffold
import com.itos.coui.menu.ProvideCouiMenuBackdrop
import com.itos.coui.menu.rememberCouiWindowBackdrop
import com.itos.coui.switch.Switch
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.LocalCouiDarkTheme

/**
 * v3.8.1「快捷设置」面板内容：用 COUI-Kit 的 Compose 组件画，跑在<b>本 App 进程</b>的
 * [QuickPanelActivity] 里，与 AntiburnUi 共用同一套已验证的 COUI 接线。
 *
 * <p><b>v3.8.2</b>：从宿主进程的 ComposeView + Dialog 挪回 App 进程，根治快手闪退。
 * <b>v3.8.3</b>：圆润度改用 COUI 弹窗级示例（45dp 连续圆角）、背景透明、开关读
 * [AbConf.load] 落盘的 [AbState] 并写 [AbConf.applyDiff]，与应用设置同源。
 * <b>v3.8.4</b>：贴底、只留顶部圆角、系统跨窗口模糊、整体白色系。
 * <b>v3.8.5</b>：贴底对齐下沉到 COUI Scaffold 的 content 内，修掉面板跑到最上面。</p>
 *
 * <p><b>v3.8.6</b> 两项调整：
 * <ol>
 *   <li>模糊换成 COUI 组件库的 [drawCouiBackdrop]：按面板 shape 裁剪，对
 *       [rememberCouiWindowBackdrop] 采集的窗口 backdrop 应用 CouiBackdropEffectScope.blur
 *       （Compose BlurEffect 高斯模糊），再叠一层半透明白色材质；撤掉系统
 *       FLAG_BLUR_BEHIND / setBackgroundBlurRadius。采集层单独铺在面板下方，
 *       不把面板自己的内容也采样进去。</li>
 *   <li>固定顶栏：「防止烧屏 · 快捷设置」标题 + 「完成」按钮放在外层 Column，
 *       不进 verticalScroll；摘要 / Group 开关列表 / 底部提示才在滚动区里。</li>
 * </ol>
 *
 * <p>界面不模仿任何第三方模块截图，只按组件库自己的范式搭：Group / Item /
 * Divider / Switch / Button / CouiText 的标准组合。</p>
 */
@Composable
fun QuickSettingsPanel(onDone: () -> Unit) {
    val dark = false
    MaterialTheme(colorScheme = UiPalette.scheme(dark)) {
        CompositionLocalProvider(LocalCouiDarkTheme provides dark) {
            // LocalCouiMenuBackdrop 是库内 internal，外部拿不到；用官方公开入口
            // rememberCouiWindowBackdrop() 自己持有 CouiBackdrop，再显式 Provide 给组件树。
            val backdrop = rememberCouiWindowBackdrop()
            if (backdrop != null) {
                ProvideCouiMenuBackdrop(backdrop) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            // 点面板以外的空白直接收起（无涟漪），全屏透明窗口不吞掉点击。
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onDone,
                            ),
                    ) {
                        // COUI 模糊的采集层：只铺窗口背景，避免把面板自身内容也采进 backdrop。
                        Box(Modifier.fillMaxSize().couiBackdrop(backdrop))
                        QuickPanelBody(onDone, backdrop)
                    }
                }
            } else {
                // GraphicsLayer 不可用时库返回 null，退回纯半透明白底，面板仍可用。
                QuickPanelBody(onDone, null)
            }
        }
    }
}

@Composable
private fun QuickPanelBody(onDone: () -> Unit, backdrop: CouiBackdrop?) {
    val colors: CouiPageColors = CouiPageDefaults.themeColors(false)
    // containerColor 必须透明：Scaffold 默认会铺一层不透明底色，把模糊后的界面整片挡住。
    // COUI Scaffold 用 SubcomposeLayout 把 content 撑满，外层 Box 的对齐吞不掉它；
    // 且默认 windowInsets 会把底部导航栏区域让出来，贴边面板会在手势条上方留缝。
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        windowInsets = WindowInsets(0, 0, 0, 0),
    ) { _ ->
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            QuickPanelContent(colors, onDone, backdrop)
        }
    }
}

@Composable
private fun QuickPanelContent(colors: CouiPageColors, onDone: () -> Unit, backdrop: CouiBackdrop?) {
    // 与应用设置读的是同一份 AbState（AbConf.load），不是 Config 静态字段。
    var state by remember { mutableStateOf(AbConf.load()) }
    val rows = remember { quickRows() }

    // COUI 的模糊：drawCouiBackdrop 按 shape 裁剪、用 BlurEffect 模糊 backdrop，
    // 再叠一层半透明白色材质（onDrawSurface）。拿不到 backdrop 时退回普通白底。
    val panelBack: Modifier = if (backdrop != null) {
        Modifier.drawCouiBackdrop(
            backdrop = backdrop,
            shape = { PANEL_SHAPE },
            effects = { blur(COUI_BLUR_RADIUS.toPx()) },
            onDrawSurface = { drawRect(Color.White.copy(alpha = 0.82f)) },
        )
    } else {
        Modifier.background(Color.White.copy(alpha = 0.82f))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 560.dp)
            .clip(PANEL_SHAPE)
            .then(panelBack)
            // 消费面板内部空白点击，避免穿透到外层 Box 的「点空白收起」。
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .navigationBarsPadding()
            .padding(horizontal = CouiPageDefaults.horizontalMargin, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(CouiPageDefaults.groupSpacing),
    ) {
        // 固定顶栏：标题 + 完成，永远不参与下面的滚动。
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CouiText(
                text = "防止烧屏 · 快捷设置",
                kind = CouiTextKind.ItemTitle,
                color = colors.title,
                modifier = Modifier.weight(1f),
            )
            Button(text = "完成", onClick = onDone)
        }
        // 只有这一块跟着滚动：摘要 / 开关组 / 底部提示。
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(CouiPageDefaults.groupSpacing),
        ) {
            CouiText(
                text = "快手增强设置 · 与应用设置同步",
                kind = CouiTextKind.ItemSummary,
                color = colors.summary,
            )
            Group(colors = colors) {
                rows.forEachIndexed { i, row ->
                    if (i > 0) Divider()
                    val checked = row.read(state)
                    Item(
                        onClick = {
                            val v = !checked
                            state = row.apply(state, v)   // 本地立即翻转
                            writeConfig(row.key, v)       // 异步落盘，与应用设置同一条通道
                        },
                        title = {
                            CouiText(text = row.title, kind = CouiTextKind.ItemTitle, color = colors.title)
                        },
                        summary = {
                            CouiText(text = row.summary, kind = CouiTextKind.ItemSummary, color = colors.summary)
                        },
                        trailing = { Switch(checked = checked, onCheckedChange = null, dark = false) },
                    )
                }
            }
            CouiText(
                text = "音量加 / 减同时按下可唤出设置",
                kind = CouiTextKind.ItemSummary,
                color = colors.summary,
            )
        }
    }
}

/** 只有上方两角圆润，底部直角贴屏幕边；半径沿用 COUI 弹窗级 45dp。 */
private val PANEL_SHAPE = RoundedCornerShape(topStart = 45.dp, topEnd = 45.dp)

/** COUI backdrop 模糊半径（走 CouiBackdropEffectScope.blur 的 BlurEffect）。 */
private val COUI_BLUR_RADIUS = 24.dp

/**
 * 面板和 ConfStore 同在 App 进程，走与应用设置完全相同的 [AbConf.applyDiff]
 * （会带上 app_ver，Hook 侧能读到），不再需要 v3.8.1 的 Provider 跨进程回写通道。
 * 写盘是同步 IO，放到独立线程不卡主线程。
 */
private fun writeConfig(key: String, on: Boolean) {
    val value = if (on) "1" else "0"
    Thread({
        try {
            val r = AbConf.applyDiff(mapOf(key to value))
            XposedInit.diagForce("QSET write " + key + "=" + value + " r=" + r)
        } catch (t: Throwable) {
            XposedInit.diagForce("QSET write FAILED " + key + ": " + t)
        }
    }, "ab-qset-write").start()
}

/** 面板开关项：读 / 写落盘的 AbState，key 与 conf 里的键一一对应。 */
private data class QsRow(
    val title: String,
    val summary: String,
    val key: String,
    val read: (AbState) -> Boolean,
    val apply: (AbState, Boolean) -> AbState,
)

private fun quickRows(): List<QsRow> = listOf(
    QsRow("快手总开关", "本进程所有区域隐藏的总闸", "enable_kuaishou",
        { it.enableKuaishou }, { s, v -> s.copy(enableKuaishou = v) }),
    QsRow("右侧区域", "点赞 / 评论 / 收藏 / 分享互动列", "enable_ks_right",
        { it.enableKsRight }, { s, v -> s.copy(enableKsRight = v) }),
    QsRow("顶部区域", "返回 / 搜索 / 更多 / 台标", "enable_ks_top",
        { it.enableKsTop }, { s, v -> s.copy(enableKsTop = v) }),
    QsRow("底部区域", "标签栏 / 进度条 / 评论入口", "enable_ks_bottom",
        { it.enableKsBottom }, { s, v -> s.copy(enableKsBottom = v) }),
    QsRow("角落按钮", "右上 / 左上角常驻按钮", "enable_ks_corner",
        { it.enableKsCorner }, { s, v -> s.copy(enableKsCorner = v) }),
    QsRow("视频介绍", "作品描述行，按 element_caption_label 精确匹配", "enable_ks_intro",
        { it.enableKsIntro }, { s, v -> s.copy(enableKsIntro = v) }),
    QsRow("点赞", "按 like_icon 精确匹配，看不见但点得到", "enable_ks_like",
        { it.enableKsLike }, { s, v -> s.copy(enableKsLike = v) }),
    QsRow("底部字幕", "旧版全局字幕开关（对快手同样生效）", "enable_bottom_caption",
        { it.enableBottomCaption }, { s, v -> s.copy(enableBottomCaption = v) }),
    QsRow("快捷设置", "关掉后音量组合键不再唤出本面板", "enable_ks_quick_settings",
        { it.enableKsQuickSettings }, { s, v -> s.copy(enableKsQuickSettings = v) }),
)
