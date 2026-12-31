package com.bztxdy.wearmusic.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.MaterialTheme

/**
 * Material 3 Expressive / Material You 紫色主题（深色）。
 */
/** 主色：薰衣草紫 */
val Primary = Color(0xFFD0BCFF)

/** 高亮紫（渐变/发光用） */
val PrimaryBright = Color(0xFFE9DDFF)

/** 紫色容器（选中态、强调块） */
val PrimaryContainer = Color(0xFF4F378B)

/** 更深的紫色容器 */
val PrimaryContainerSoft = Color(0xFF33285A)

/** 主色上的深色内容 */
val OnPrimary = Color(0xFF2B1B4D)

/** 第三色：粉色点缀 */
val Tertiary = Color(0xFFF2B8C6)

/** 页面背景：深紫黑（适合 OLED 手表） */
val Ink = Color(0xFF0B0712)

/** 卡片/按钮底色 */
val Panel = Color(0xFF241B36)

/** 高一层级的容器底色 */
val PanelHigh = Color(0xFF31264A)

/** 次级文字、未激活图标 */
val Muted = Color(0xFFB7ABC9)

/** 进度条底轨 */
val Track = Color(0xFF3B3058)

/** 弹层遮罩 */
val Scrim = Color(0xEE0B0712)

@Composable
fun WearMusicTheme(content: @Composable () -> Unit) {
    MaterialTheme(content = content)
}
