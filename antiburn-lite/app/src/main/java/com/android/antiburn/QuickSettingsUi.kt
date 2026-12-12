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
import com.itos.coui.button.Button
import com.itos.coui.layout.CouiPageColors
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.layout.Item
import com.itos.coui.layout.Scaffold
import com.itos.coui.menu.ProvideCouiMenuBackdrop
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
 * <b>v3.8.4</b> 四点调整：
 * <ol>
 *   <li>贴底：根 Box 铺满整屏并 [Alignment.BottomCenter]，窗口属性在 setContent 之后设置
 *       （见 [QuickPanelActivity]），面板从屏幕底部升起；</li>
 *   <li>只留上方两角圆角，底部直角 —— 底部既然贴边，圆角没有意义；半径仍是 COUI
 *       弹窗级的 45dp，与 [com.itos.coui.dialog.CouiDialogDefaults.getCornerRadius] 同源；</li>
 *   <li>背景模糊：Activity 开系统跨窗口模糊（[android.view.Window.setBackgroundBlurRadius]），
 *       面板底色半透明白，把后面虚化后的快手画面透出来；</li>
 *   <li>整体用白的：dark=false，MaterialTheme / LocalCouiDarkTheme / COUI 组件配色
 *       全部切浅色，面板底 [Color.White] 的半透明版本。</li>
 * </ol>
 *
 * <p><b>v3.8.5</b>：修复 v3.8.4 面板跑到最上面 —— COUI 的 Scaffold 用 SubcomposeLayout
 * 把 content 撑满整屏，外层 Box 的 BottomCenter 对它完全无效，Content 从顶部开始排。
 * 真正的贴底对齐改放在 Scaffold 的 content 里，再垫一层 fillMaxSize 的 Box。</p>
 *
 * <p>界面不模仿任何第三方模块截图，只按组件库自己的范式搭：Group / Item /
 * Divider / Switch / Button / CouiText 的标准组合。</p>
 */
@Composable
fun QuickSettingsPanel(onDone: () -> Unit) {
    val dark = false
    MaterialTheme(colorScheme = UiPalette.scheme(dark)) {
        CompositionLocalProvider(LocalCouiDarkTheme provides dark) {
            ProvideCouiMenuBackdrop { windowModifier ->
                Box(
                    modifier = Modifier
                        .then(windowModifier)
                        .fillMaxSize()
                        // 点面板以外的空白直接收起（无涟漪），全屏透明窗口不吞掉点击。
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDone,
                        ),
                ) {
                    QuickPanelBody(onDone)
                }
            }
        }
    }
}

@Composable
private fun QuickPanelBody(onDone: () -> Unit) {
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
            QuickPanelContent(colors, onDone)
        }
    }
}

@Composable
private fun QuickPanelContent(colors: CouiPageColors, onDone: () -> Unit) {
    // 与应用设置读的是同一份 AbState（AbConf.load），不是 Config 静态字段。
    var state by remember { mutableStateOf(AbConf.load()) }
    val rows = remember { quickRows() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 560.dp)
            // 只有上方两角圆润，底部直角贴屏幕边。半径沿用 COUI 弹窗级 45dp。
            .clip(RoundedCornerShape(topStart = PANEL_CORNER, topEnd = PANEL_CORNER))
            // 半透明白：系统把窗口后面的画面模糊掉，这层白把模糊结果托成毛玻璃面板。
            .background(Color.White.copy(alpha = 0.86f))
            // 消费面板内部空白点击，避免穿透到外层 Box 的「点空白收起」。
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .navigationBarsPadding()
            .padding(horizontal = CouiPageDefaults.horizontalMargin, vertical = 20.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(CouiPageDefaults.groupSpacing),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CouiText(
                text = "防止烧屏 · 快捷设置",
                kind = CouiTextKind.ItemTitle,
                color = colors.title,
                modifier = Modifier.weight(1f),
            )
            Button(text = "完成", onClick = onDone)
        }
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

private val PANEL_CORNER = 45.dp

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
