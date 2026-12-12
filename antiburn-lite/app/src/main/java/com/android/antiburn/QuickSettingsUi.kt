package com.android.antiburn

import android.app.Activity
import android.app.Dialog
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import com.itos.coui.button.Button
import com.itos.coui.layout.CouiPageColors
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.layout.Item
import com.itos.coui.layout.Scaffold
import com.itos.coui.material3.CouiMaterial3Style
import com.itos.coui.switch.Switch
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.Coui
import com.itos.coui.theme.LocalCouiDarkTheme

/**
 * v3.8.1「快捷设置」面板：用 COUI-Kit 的 Compose 组件画，跑在<b>被注入的宿主进程</b>里。
 *
 * <p>不模仿任何第三方模块的截图布局，只按组件库自己的范式搭：一个底部 Dialog 承载
 * ComposeView，里面是 CouiPageDefaults 配色 + Group / Item / Divider / Switch / Button
 * 的标准组合。参考图只提供触发方式（音量加 / 减同时按下），界面结构完全由 COUI 组件决定。</p>
 *
 * <p>宿主 Activity 不是 ComponentActivity，ComposeView 需要的三个 ViewTree*Owner 由
 * [PanelOwner] 自己提供；否则 attach 时直接抛 "ViewTreeLifecycleOwner not found"。
 * COUI 的默认样式也得在宿主进程初始化一次（App 进程里的 AbApplication 管不到这里）。</p>
 */
object QuickSettingsUi {

    /** 当前面板：热重载 / 再次唤出时先关掉旧的，避免两层 Dialog 叠在一起。 */
    private var current: Dialog? = null

    /** 由 QuickSettings.shutdownForReload() 调用（旧一代代码里执行）。 */
    @JvmStatic
    fun shutdown() {
        try {
            current?.dismiss()
        } catch (ignored: Throwable) {
        }
        current = null
    }

    @JvmStatic
    fun show(activity: Activity) {
        if (activity.isFinishing || activity.isDestroyed) {
            return
        }
        shutdown()
        // COUI-Kit 红线：整个进程只初始化一次默认样式。宿主进程没有 AbApplication，
        // 由这里补上；重复调用由库内部 synchronized 幂等处理。
        try {
            Coui.initialize(CouiMaterial3Style(true))
        } catch (ignored: Throwable) {
        }
        val dialog = Dialog(activity, android.R.style.Theme_Translucent_NoTitleBar)
        val owner = PanelOwner()
        val view = ComposeView(activity).apply {
            installOwners(this, owner)
            setContent {
                // 与 AntiburnUi 根部同一套桥接：M3 ColorScheme 由 CouiMaterial3Style 消费，
                // 独立深浅模式显式提供 LocalCouiDarkTheme。
                MaterialTheme(colorScheme = UiPalette.scheme(true)) {
                    CompositionLocalProvider(LocalCouiDarkTheme provides true) {
                        QuickPanel(activity) { dialog.dismiss() }
                    }
                }
            }
        }
        owner.resume()
        dialog.setContentView(view)
        dialog.setCanceledOnTouchOutside(true)
        dialog.setOnDismissListener {
            if (current === dialog) current = null
            owner.destroy()
        }
        dialog.window?.let { w ->
            w.setGravity(Gravity.BOTTOM)
            w.setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
            )
            w.setBackgroundDrawable(ColorDrawable(AndroidColor.TRANSPARENT))
            w.setDimAmount(0.45f)
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        }
        current = dialog
        dialog.show()
        XposedInit.diagForce("QSET shown")
    }

    /**
     * ViewTree*Owner 的三个 set() 只存在于 Android 变体里，Kotlin 编译期看到的是 KMP
     * common 元数据（直接 import 会 unresolved）。这三个类是 AndroidX 稳定 API，
     * 按类名 + 精确参数类型反射调用即可，运行时由 activity-compose 保证在 APK 里。
     */
    private fun installOwners(view: View, owner: PanelOwner) {
        fun set(className: String, iface: Class<*>) {
            Class.forName(className)
                .getMethod("set", View::class.java, iface)
                .invoke(null, view, owner)
        }
        set("androidx.lifecycle.ViewTreeLifecycleOwner", LifecycleOwner::class.java)
        set("androidx.lifecycle.ViewTreeViewModelStoreOwner", ViewModelStoreOwner::class.java)
        set("androidx.savedstate.ViewTreeSavedStateRegistryOwner", SavedStateRegistryOwner::class.java)
    }
}

/** 面板开关项：读写的是本进程 Config 静态字段，key 用于交回 App 进程落盘。 */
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

@Composable
private fun QuickPanel(activity: Activity, onDone: () -> Unit) {
    val colors: CouiPageColors = CouiPageDefaults.themeColors(true)
    // COUI 组件（Button / Switch 的液态玻璃背景）在消费处读 LocalCouiBackdrop，
    // 这个背景源按组件库范式由 Scaffold 提供，宿主进程里也必须给一层。
    Scaffold(containerColor = colors.background) { _ ->
        QuickPanelContent(activity, colors, onDone)
    }
}

@Composable
private fun QuickPanelContent(activity: Activity, colors: CouiPageColors, onDone: () -> Unit) {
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
                        row.write(v)                       // 本进程立刻生效
                        QuickSettings.writeKey(activity, row.key, v)  // 交回 App 进程落盘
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
 * 给宿主进程里的 ComposeView 造一套最小 owner：
 * LifecycleOwner + ViewModelStoreOwner + SavedStateRegistryOwner 三件套，缺一都会
 * 在 ViewTree*Owner.get() 处抛异常。生命周期跟着 Dialog 的 show / dismiss 走。
 */
private class PanelOwner : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = registry

    private val store = ViewModelStore()
    override val viewModelStore: ViewModelStore get() = store

    private val controller = SavedStateRegistryController.create(this)
    override val savedStateRegistry: SavedStateRegistry get() = controller.savedStateRegistry

    fun resume() {
        controller.performRestore(null)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    fun destroy() {
        registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
    }
}
