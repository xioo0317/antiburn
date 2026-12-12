package com.android.antiburn

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent

/**
 * v3.8.2「快捷设置」面板宿主 Activity：被快手进程用显式 Intent 拉起，覆盖在快手上，
 * 视觉上就是「在应用内弹出一个设置浮层」，但窗口与 Compose 组合都跑在<b>本 App 进程</b>。
 *
 * <p>这是 v3.8.1 闪退的根治：宿主进程（快手）里不再创建 Dialog / ComposeView，
 * 不再反射装 ViewTree*Owner、不再初始化 COUI。本进程有 AbApplication 的
 * Coui.initialize + ConfStore.init，Compose 环境与 MainActivity 完全一致，
 * COUI 组件需要的主题属性 / composition local 一样不缺。</p>
 *
 * <p>窗口用透明底部浮层主题（见 themes.xml 的 Theme.AntiburnLite.QuickPanel），
 * 不加 FLAG_ACTIVITY_NEW_TASK，让面板跟随调用者 task：按返回键 / 点「完成」直接回快手。
 * exported=true 是必须的 —— 调用方是另一个 uid 的快手进程。</p>
 */
class QuickPanelActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.apply {
            setGravity(Gravity.BOTTOM)
            setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
            )
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            // v3.8.3：从 0.45 降到 0.18 —— 背景要透出后面的界面，
            // 只留一层很淡的遮罩把面板托起来（面板自身用 COUI 弹窗级圆角 + 半透明底）。
            setDimAmount(0.18f)
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        }
        setContent {
            QuickSettingsPanel { finish() }
        }
        XposedInit.diagForce("QSET panel created")
    }
}
