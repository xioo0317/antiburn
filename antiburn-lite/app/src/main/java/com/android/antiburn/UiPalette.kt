package com.android.antiburn

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * 全 App 唯一配色来源。
 *
 * v3.6.1：按参考截图（系统设置页）复刻整体配色 —— 冷调浅灰页面底 + 纯白圆角卡片，
 * 分组标题/摘要用中性灰，分割线极浅，深浅模式各一套对应明度。强调色仍沿用低饱和雾青，
 * 只用在主按钮、开关、选中态等少量位置，不抢背景与卡片的层次。
 *
 * COUI-Kit 通过 CouiMaterial3Style 在组件消费处读取这里的 ColorScheme，映射关系为：
 *   colorScheme.background -> 页面底色 / 顶栏渐变
 *   colorScheme.surface    -> Group 卡片色 / 弹窗面
 *   colorScheme.onSurface / onSurfaceVariant / outlineVariant -> 标题 / 摘要 / 分割线
 * 所以改背景与卡片只需改本文件，不必逐层改 UI 组件。
 */
object UiPalette {

    /** 唯一强调色：低饱和雾青。深底用浅雾青，浅底用深雾青，保证对比度。 */
    private val AccentDark = Color(0xFF8DBDB1)
    private val AccentLight = Color(0xFF3C6F67)

    /** 深色模式正文（近白）；浅色模式正文（近黑，对齐截图的深色标题）。 */
    private val InkDark = Color(0xFFE7E8EA)
    private val InkLight = Color(0xFF1B1D20)

    /** 参考图的分组标题 / 摘要灰：偏中性的冷灰，不用蓝灰，避免和强调色串味。 */
    private val MutedDark = Color(0xFF9DA1A7)
    private val MutedLight = Color(0xFF878B91)

    /**
     * 警示橙：只给「操作顺序错了会出事」这类提示用。
     * 刻意不复用强调色：雾青代表「可用 / 已生效」，橙色是界面里唯一的非青绿色。
     */
    private val WarnDark = Color(0xFFE8A347)
    private val WarnLight = Color(0xFF9A5B00)

    fun accent(dark: Boolean): Color = if (dark) AccentDark else AccentLight
    fun warn(dark: Boolean): Color = if (dark) WarnDark else WarnLight
    fun ink(dark: Boolean): Color = if (dark) InkDark else InkLight

    /** secondary / tertiary 全部收到同一色相，杜绝 Material3 默认给 tertiary 的粉色。 */
    fun scheme(dark: Boolean): ColorScheme = if (dark) {
        darkColorScheme(
            primary = AccentDark,
            onPrimary = Color(0xFF10231F),
            primaryContainer = Color(0xFF27463F),
            onPrimaryContainer = Color(0xFFDCEBE6),
            secondary = Color(0xFF7FAFA3),
            onSecondary = Color(0xFF10231F),
            secondaryContainer = Color(0xFF233F39),
            onSecondaryContainer = Color(0xFFDCEBE6),
            tertiary = AccentDark,
            onTertiary = Color(0xFF10231F),
            tertiaryContainer = Color(0xFF27463F),
            onTertiaryContainer = Color(0xFFDCEBE6),
            // 深色版：深灰底 + 略亮一级的纯色卡片，与浅色版保持同一层次差。
            background = Color(0xFF161719),
            onBackground = InkDark,
            surface = Color(0xFF242629),
            surfaceBright = Color(0xFF2E3135),
            surfaceDim = Color(0xFF191A1C),
            surfaceContainer = Color(0xFF202225),
            surfaceContainerHigh = Color(0xFF2A2D30),
            surfaceContainerHighest = Color(0xFF33363A),
            onSurface = InkDark,
            surfaceVariant = Color(0xFF33363A),
            onSurfaceVariant = MutedDark,
            outline = Color(0xFF6E7278),
            outlineVariant = Color(0xFF34373B),
        )
    } else {
        lightColorScheme(
            primary = AccentLight,
            onPrimary = Color.White,
            primaryContainer = Color(0xFFD9EAE6),
            onPrimaryContainer = Color(0xFF17332E),
            secondary = Color(0xFF5A8C83),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFE1EFEB),
            onSecondaryContainer = Color(0xFF17332E),
            tertiary = AccentLight,
            onTertiary = Color.White,
            tertiaryContainer = Color(0xFFD9EAE6),
            onTertiaryContainer = Color(0xFF17332E),
            // 参考图取色：页面底 #F0F1F3、卡片 #FFFFFF、搜索框/次级面 #DDDEE0。
            background = Color(0xFFF0F1F3),
            onBackground = InkLight,
            surface = Color(0xFFFFFFFF),
            surfaceBright = Color(0xFFFFFFFF),
            surfaceDim = Color(0xFFE4E5E7),
            surfaceContainer = Color(0xFFF5F6F7),
            surfaceContainerHigh = Color(0xFFEDEEF0),
            surfaceContainerHighest = Color(0xFFE7E8EA),
            onSurface = InkLight,
            surfaceVariant = Color(0xFFDDDEE0),
            onSurfaceVariant = MutedLight,
            outline = Color(0xFFB9BCC0),
            outlineVariant = Color(0xFFE7E8EA),
        )
    }

    /** 与 scheme().background 同源的柔雾渐变，供需要刷子的旧入口沿用。 */
    fun background(dark: Boolean): Brush = if (dark) {
        Brush.verticalGradient(
            listOf(Color(0xFF1B1D20), Color(0xFF161719), Color(0xFF141517)),
        )
    } else {
        Brush.verticalGradient(
            listOf(Color(0xFFF3F4F6), Color(0xFFF0F1F3), Color(0xFFECEDEF)),
        )
    }

    /** 叠在底色上的一层柔光，营造细腻的半透丝光质感（alpha 很低，不刺眼）。 */
    fun sheen(dark: Boolean): Brush = Brush.radialGradient(
        colors = if (dark) {
            listOf(Color.White.copy(alpha = 0.05f), Color.Transparent)
        } else {
            listOf(Color.White.copy(alpha = 0.9f), Color.Transparent)
        },
    )

    /** 次级容器色：浅色为白卡片，深色为略亮的深灰卡片。 */
    fun surface(dark: Boolean, alpha: Float = 0.4f): Color =
        (if (dark) Color(0xFF242629) else Color(0xFFFFFFFF)).copy(alpha = alpha)
}
