package com.android.antiburn

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
 * v3.8.1「快捷设置」面板内容：用 COUI-Kit 的 Compose 组件画。
 *
 * <p><b>v3.8.2 关键修复</b>：v3.8.1 把 ComposeView 直接塞进快手进程的 Dialog，
 * 结果 {@code dialog.show()} 之后的组合帧抛异常（宿主进程没有 AbApplication 的
 * Coui.initialize、也没有 ProvideCouiMenuBackdrop / M3 主题属性），异常逃逸出
 * try/catch 直接杀掉快手主线程 —— 真机表现就是「音量上下同按，快手直接闪退」，
 * 而 antiburn.log 里只有 QSET shown、没有 FATAL（崩溃处理器只装在 App 进程）。
 *
 * <p>现在这块内容跑在<b>本 App 进程</b>的 [QuickPanelActivity] 里，与 AntiburnUi
 * 共用同一套已验证的 COUI 接线（MaterialTheme + LocalCouiDarkTheme +
 * ProvideCouiMenuBackdrop + Scaffold），宿主进程只负责按组合键发起一个显式 Intent，
 * 不再加载任何 Compose / COUI 代码。</p>
 *
 * <p>界面不模仿任何第三方模块截图，只按组件库自己的范式搭：Group / Item /
 * Divider / Switch / Button / CouiText 的标准组合。</p>
 */
@Composable
fun QuickSettingsPanel(onDone: () -> Unit) {
    val dark = true
    MaterialTheme(colorScheme = UiPalette.scheme(dark)) {
        CompositionLocalProvider(LocalCouiDarkTheme provides dark) {
            ProvideCouiMenuBackdrop { windowModifier ->
                Box(Modifier.then(windowModifier)) {
                    QuickPanelBody(onDone)
                }
            }
        }
    }
}

@Composable
private fun QuickPanelBody(onDone: () -> Unit) {
    val colors: CouiPageColors = CouiPageDefaults.themeColors(true)
    // COUI 组件（Button / Switch 的液态玻璃背景）在消费处读 LocalCouiBackdrop，
    // 这个背景源按组件库范式由 Scaffold 提供。
    Scaffold(containerColor = colors.background) { _ ->
        QuickPanelContent(colors, onDone)
    }
}

@Composable
private fun QuickPanelContent(colors: CouiPageColors, onDone: () -> Unit) {
    val rows = remember { quickRows() }
    // 改一次开关就重算一次状态数组；面板不需要 SavedStateHandle，纯本地重组即可。
    var revision by remember { mutableIntStateOf(0) }
    val states = remember(revision) { rows.map { it.read() } }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 560.dp)
            .clip(CouiPageDefaults.shape)
            .background(colors.background)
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
            text = "快手增强设置 · 开关即时生效",
            kind = CouiTextKind.ItemSummary,
            color = colors.summary,
        )
        Group(colors = colors) {
            rows.forEachIndexed { i, row ->
                if (i > 0) Divider()
                val checked = states[i]
                Item(
                    onClick = {
                        val v = !checked
                        row.write(v)             // 本进程（App 进程）静态字段顺手同步
                        writeConfig(row.key, v)  // 落盘，快手进程下次按键 / 周期 reload 生效
                        revision++
                    },
                    title = {
                        CouiText(text = row.title, kind = CouiTextKind.ItemTitle, color = colors.title)
                    },
                    summary = {
                        CouiText(text = row.summary, kind = CouiTextKind.ItemSummary, color = colors.summary)
                    },
                    trailing = { Switch(checked = checked, onCheckedChange = null, dark = true) },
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

/**
 * 面板和 Config 同在 App 进程，直接走 ConfStore 单键更新即可，不再需要 v3.8.1 的
 * ContentProvider 跨进程回写通道。写盘是同步 IO，放到独立线程不卡主线程。
 */
private fun writeConfig(key: String, on: Boolean) {
    val value = if (on) "1" else "0"
    Thread({
        try {
            ConfStore.update(key, value)
            XposedInit.diagForce("QSET write " + key + "=" + value)
        } catch (t: Throwable) {
            XposedInit.diagForce("QSET write FAILED " + key + ": " + t)
        }
    }, "ab-qset-write").start()
}

/** 面板开关项：读写 App 进程 Config 静态字段，key 用于落盘。 */
private data class QsRow(
    val title: String,
    val summary: String,
    val key: String,
    val read: () -> Boolean,
    val write: (Boolean) -> Unit,
)

private fun quickRows(): List<QsRow> = listOf(
    QsRow("快手总开关", "本进程所有区域隐藏的总闸", "enable_kuaishou",
        { Config.enableKuaishou }, { Config.enableKuaishou = it }),
    QsRow("右侧区域", "点赞 / 评论 / 收藏 / 分享互动列", "enable_ks_right",
        { Config.enableKsRight }, { Config.enableKsRight = it }),
    QsRow("顶部区域", "返回 / 搜索 / 更多 / 台标", "enable_ks_top",
        { Config.enableKsTop }, { Config.enableKsTop = it }),
    QsRow("底部区域", "标签栏 / 进度条 / 评论入口", "enable_ks_bottom",
        { Config.enableKsBottom }, { Config.enableKsBottom = it }),
    QsRow("角落按钮", "右上 / 左上角常驻按钮", "enable_ks_corner",
        { Config.enableKsCorner }, { Config.enableKsCorner = it }),
    QsRow("视频介绍", "作品描述行，按 element_caption_label 精确匹配", "enable_ks_intro",
        { Config.enableKsIntro }, { Config.enableKsIntro = it }),
    QsRow("点赞", "按 like_icon 精确匹配，看不见但点得到", "enable_ks_like",
        { Config.enableKsLike }, { Config.enableKsLike = it }),
    QsRow("底部字幕", "旧版全局字幕开关（对快手同样生效）", "enable_bottom_caption",
        { Config.enableBottomCaption }, { Config.enableBottomCaption = it }),
    QsRow("快捷设置", "关掉后音量组合键不再唤出本面板", "enable_ks_quick_settings",
        { Config.enableKsQuickSettings }, { Config.enableKsQuickSettings = it }),
)
