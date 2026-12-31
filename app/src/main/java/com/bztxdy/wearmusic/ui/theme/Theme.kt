package com.bztxdy.wearmusic.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.MaterialTheme

/** 品牌主色：薄荷绿 */
val Mint = Color(0xFF6FE7C8)

/** 页面背景（纯黑，省电且适合 OLED 手表） */
val Ink = Color(0xFF000000)

/** 卡片/按钮底色 */
val Panel = Color(0xFF1B2530)

/** 次级文字、未激活图标 */
val Muted = Color(0xFF8A9BA8)

/** 进度条底轨 */
val Track = Color(0xFF26323D)

/** 播放按钮上的深色图标 */
val OnMint = Color(0xFF05221B)

@Composable
fun WearMusicTheme(content: @Composable () -> Unit) {
    MaterialTheme(content = content)
}
