package com.android.antiburn.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.antiburn.ui.AbUiState
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 首页「工作中 / 未工作」运行状态卡。
 *
 * <p>本项目原来这张卡是照着 MIUI/KSU 截图用纯 Compose 自绘的（Box + background +
 * Canvas 徽章），视觉是 MIUI 风，但没用 MIUI 组件。本轮引入 Miuix 上游组件库后，
 * **Coui 主题下这张卡直接用 MIUI 组件库的 [Card]**（[CardDefaults.defaultColors] 配色、
 * squircle 圆角由组件提供），只保留卡内文字与右下「圆环对勾」的自绘徽章。
 * Miuix 主题下同样复用本组件，两套 UI 的工作卡片只有容器颜色来自各自主题。</p>
 *
 * <p>右下角徽章靠负 offset 压过卡片右/下边缘，被 Box 的 clip 裁成只露半个，
 * 与 KSU 首页卡一致；状态判定完全不变：配置已加载 && Root 已授权 && 作用域已勾齐 && 总开关打开。</p>
 */
@Composable
fun WorkingStateCard(state: AbUiState, dark: Boolean) {
    val working = state.loaded && state.rootOk && state.scopeGranted && state.config.enableStatus

    // KSU 原图取色：卡片薄荷绿 #DEFAE4、对勾绿 #36D267、正文近黑。
    val cardGreen = Color(0xFFDEFAE4)
    val checkGreen = Color(0xFF36D267)
    val ink = Color(0xFF111417)

    val cardBg = if (working) cardGreen
    else if (dark) MiuixTheme.colorScheme.surfaceVariant else Color(0xFFFFFFFF)
    val titleColor = if (working) ink else MiuixTheme.colorScheme.onSurface

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .height(108.dp),
        cornerRadius = 16.dp,
        insideMargin = PaddingValues(0.dp),
        colors = CardDefaults.defaultColors(color = cardBg, contentColor = titleColor),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(16.dp)), // 裁掉右下溢出卡片的那半个对勾章
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = if (working) "工作中" else "未工作",
                color = titleColor,
                fontWeight = FontWeight.Bold,
                fontSize = 30.sp,
                maxLines = 1,
                modifier = Modifier.padding(start = 16.dp),
            )

            if (working) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 20.dp, y = 22.dp)
                        .size(84.dp),
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = 8.dp.toPx()
                        val d = size.minDimension
                        val r = d / 2f - stroke
                        val c = Offset(d / 2f, d / 2f)
                        drawCircle(color = checkGreen, radius = r, center = c, style = Stroke(width = stroke))
                        val p = Path().apply {
                            moveTo(d * 0.31f, d * 0.52f)
                            lineTo(d * 0.46f, d * 0.68f)
                            lineTo(d * 0.72f, d * 0.36f)
                        }
                        drawPath(
                            p,
                            checkGreen,
                            style = Stroke(
                                width = stroke + 2.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                            ),
                        )
                    }
                }
            }
        }
    }
}
