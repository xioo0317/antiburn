package com.android.antiburn

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import kotlin.math.roundToInt

/**
 * v3.8.2「快捷设置」面板宿主 Activity：被快手进程用显式 Intent 拉起，覆盖在快手上，
 * 视觉上就是「在应用内弹出一个设置浮层」，但窗口与 Compose 组合都跑在<b>本 App 进程</b>。
 *
 * <p>这是 v3.8.1 闪退的根治：宿主进程（快手）里不再创建 Dialog / ComposeView，
 * 不再反射装 ViewTree*Owner、不再初始化 COUI。本进程有 AbApplication 的
 * Coui.initialize + ConfStore.init，Compose 环境与 MainActivity 完全一致，
 * COUI 组件需要的主题属性 / composition local 一样不缺。</p>
 *
 * <p>窗口用透明浮层主题（见 themes.xml 的 Theme.AntiburnLite.QuickPanel），
 * 不加 FLAG_ACTIVITY_NEW_TASK，让面板跟随调用者 task：按返回键 / 点「完成」直接回快手。
 * exported=true 是必须的 —— 调用方是另一个 uid 的快手进程。</p>
 *
 * <p><b>v3.8.4</b>：窗口属性改到 setContent <b>之后</b>设置 —— setContent 会触发
 * PhoneWindow.generateLayout()，在 windowIsTranslucent（floating 窗口）分支里会把
 * layout 重置成 WRAP_CONTENT，把此前设的 Gravity.BOTTOM / MATCH_PARENT 覆盖掉。
 * <b>v3.8.6</b> 一度撤掉系统模糊改用 COUI 组件层毛玻璃；<b>v3.8.7</b> 按反馈改回系统
 * 跨窗口模糊（SurfaceFlinger 对窗口后面整个画面做高斯模糊），并把半径从 24dp 提到
 * 48dp、贴近系统 150px 上限，强度明显更高；COUI 面板材质与固定顶栏保留。</p>
 */
class QuickPanelActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            QuickSettingsPanel { finish() }
        }
        // 必须晚于 setContent：否则会被 generateLayout() 的 floating 分支覆盖。
        val blurPx = (BLUR_RADIUS_DP * resources.displayMetrics.density).roundToInt()
            .coerceAtMost(MAX_BLUR_RADIUS_PX)
        window.apply {
            setGravity(Gravity.BOTTOM)
            setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
            )
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            // 很淡的压暗，主要层次交给高斯模糊；面板本体是 COUI 半透明白色毛玻璃。
            setDimAmount(0.10f)
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            // 系统跨窗口模糊（API 31+，minSdk 33）：FLAG_BLUR_BEHIND 设强度，
            // setBackgroundBlurRadius 是官方接替接口，两者写同一个 blurBehindRadius。
            // SurfaceFlinger 对窗口后面的快手整屏画面做高斯模糊，强度由半径决定。
            // 系统关闭「允许窗口模糊」时是 no-op，白面板与遮罩依旧正常。
            addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            val lp = attributes
            lp.setBlurBehindRadius(blurPx)
            setAttributes(lp)
            setBackgroundBlurRadius(blurPx)
        }
        val blurOn = try {
            window.windowManager.isCrossWindowBlurEnabled()
        } catch (t: Throwable) {
            false
        }
        XposedInit.diagForce("QSET panel created blur=" + blurOn + " radius=" + blurPx + "px")
    }

    private companion object {
        /** v3.8.4 是 24dp；这里加倍到 48dp，按 density 换算后贴近系统上限。 */
        const val BLUR_RADIUS_DP = 48f

        /** SurfaceFlinger 的跨窗口模糊半径上限（px），超过会被 clamp。 */
        const val MAX_BLUR_RADIUS_PX = 150
    }
}
