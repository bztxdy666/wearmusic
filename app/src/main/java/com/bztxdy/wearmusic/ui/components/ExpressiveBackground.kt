package com.bztxdy.wearmusic.ui.components

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import com.bztxdy.wearmusic.ui.theme.Ink
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

/** 一块模板化的流动方块：只保存不会变的参数，位置/角度每帧按时间计算。 */
private class BgBlock(
    val colorA: Color,
    val colorB: Color,
    val orbit: Float,
    val sizeFraction: Float,
    val phase: Float,
    val spin: Float,
    val alpha: Float,
    val periodSec: Float,
)

private val BG_BLOCKS = listOf(
    BgBlock(Color(0xFFB388FF), Color(0xFF5E35B1), 0.16f, 0.62f, 0.00f, 28f, 0.28f, 16f),
    BgBlock(Color(0xFF7C4DFF), Color(0xFF311B92), 0.20f, 0.72f, 0.33f, -22f, 0.26f, 23f),
    BgBlock(Color(0xFFE1BEE7), Color(0xFF8E24AA), 0.26f, 0.40f, 0.55f, 40f, 0.20f, 31f),
    BgBlock(Color(0xFF651FFF), Color(0xFF1A1040), 0.14f, 0.55f, 0.78f, -34f, 0.25f, 16f),
    BgBlock(Color(0xFFD1C4E9), Color(0xFF6A4BB8), 0.30f, 0.34f, 0.12f, 62f, 0.18f, 23f),
)

/** 背景时钟刷新间隔：慢速漂移的方块 12fps 已经完全够顺滑，比每帧重绘省电得多、也不抢 GPU。 */
private const val BG_TICK_MS = 80L

/**
 * Material 3 Expressive 风格的“流动紫色方块”背景：
 * 若干半透明圆角方块在深紫黑底上缓慢漂移、旋转、缩放并渐变发光。
 * 性能优化：单一时钟 + 低帧率（约 12fps）驱动，方块参数全部预计算；
 * 时钟状态只在绘制阶段读取，不触发上层重组，页面切换/滚动手势更跟手。
 */
@Composable
fun ExpressiveBackground(modifier: Modifier = Modifier) {
    val clock = produceState(initialValue = 0f) {
        val start = SystemClock.elapsedRealtime()
        while (true) {
            value = (SystemClock.elapsedRealtime() - start) / 1000f
            delay(BG_TICK_MS)
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(Ink),
    ) {
        val seconds = clock.value
        val w = size.width
        val h = size.height
        val base = minOf(w, h)

        for (b in BG_BLOCKS) {
            val t = ((seconds / b.periodSec + b.phase) % 1f) * 2f * Math.PI.toFloat()
            val cx = w * (0.5f + b.orbit * cos(t))
            val cy = h * (0.5f + b.orbit * sin(t * 0.9f + b.phase))
            val breathe = 1f + 0.12f * sin(t * 1.7f)
            val blockSize = base * b.sizeFraction * breathe
            val corner = blockSize * 0.30f
            val rotation = b.spin * seconds + b.phase * 360f
            rotate(degrees = rotation, pivot = Offset(cx, cy)) {
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(b.colorA, b.colorB),
                        start = Offset(cx - blockSize / 2f, cy - blockSize / 2f),
                        end = Offset(cx + blockSize / 2f, cy + blockSize / 2f),
                    ),
                    topLeft = Offset(cx - blockSize / 2f, cy - blockSize / 2f),
                    size = Size(blockSize, blockSize),
                    cornerRadius = CornerRadius(corner, corner),
                    alpha = b.alpha,
                )
            }
        }

        // 顶部一点紫色柔光，保证文字可读性的同时有 Material You 的氛围
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0x1F1A1040), Color(0x00000000), Color(0x331F1638)),
            ),
        )
    }
}
