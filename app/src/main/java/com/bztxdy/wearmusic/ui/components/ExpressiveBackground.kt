package com.bztxdy.wearmusic.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import com.bztxdy.wearmusic.ui.theme.Ink

/**
 * Material 3 Expressive 风格的“流动紫色方块”背景：
 * 若干半透明圆角方块在深紫黑底上缓慢漂移、旋转、缩放并渐变发光，
 * 全部用 Canvas 绘制，开销很小，适合手表。
 */
@Composable
fun ExpressiveBackground(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "expressive-bg")
    val t1 by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(16000, easing = LinearEasing), RepeatMode.Restart),
        label = "t1",
    )
    val t2 by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(23000, easing = LinearEasing), RepeatMode.Restart),
        label = "t2",
    )
    val t3 by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(31000, easing = LinearEasing), RepeatMode.Restart),
        label = "t3",
    )

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(Ink),
    ) {
        val w = size.width
        val h = size.height
        val base = minOf(w, h)

        fun phase(t: Float, offset: Float) = ((t + offset) % 1f) * 2f * Math.PI.toFloat()

        // 每个方块：中心位置绕画布缓慢公转 + 自身旋转 + 呼吸缩放
        data class Block(
            val colorA: Color,
            val colorB: Color,
            val radiusFraction: Float,
            val sizeFraction: Float,
            val phase: Float,
            val orbit: Float,
            val spin: Float,
            val alpha: Float,
            val t: Float,
        )

        val blocks = listOf(
            Block(Color(0xFFB388FF), Color(0xFF5E35B1), 0.34f, 0.62f, 0.00f, 0.16f, 28f, 0.42f, t1),
            Block(Color(0xFF7C4DFF), Color(0xFF311B92), 0.30f, 0.72f, 0.33f, 0.20f, -22f, 0.40f, t2),
            Block(Color(0xFFE1BEE7), Color(0xFF8E24AA), 0.40f, 0.40f, 0.55f, 0.26f, 40f, 0.30f, t3),
            Block(Color(0xFF651FFF), Color(0xFF1A1040), 0.38f, 0.55f, 0.78f, 0.14f, -34f, 0.38f, t1),
            Block(Color(0xFFD1C4E9), Color(0xFF6A4BB8), 0.22f, 0.34f, 0.12f, 0.30f, 62f, 0.28f, t2),
        )

        blocks.forEach { b ->
            val angle = phase(b.t, b.phase)
            val cx = w * (0.5f + b.orbit * kotlin.math.cos(angle))
            val cy = h * (0.5f + b.orbit * kotlin.math.sin(angle * 0.9f + b.phase))
            val breathe = 1f + 0.12f * kotlin.math.sin(angle * 1.7f)
            val blockSize = base * b.sizeFraction * breathe
            val corner = blockSize * 0.30f
            val rotation = b.spin * b.t * 2f + b.phase * 360f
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
                colors = listOf(Color(0x331A1040), Color(0x00000000), Color(0x55201038)),
            ),
        )
    }
}
