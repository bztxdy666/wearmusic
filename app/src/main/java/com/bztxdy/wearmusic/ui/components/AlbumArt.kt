package com.bztxdy.wearmusic.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.wear.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import com.bztxdy.wearmusic.ui.theme.Primary
import com.bztxdy.wearmusic.ui.theme.Panel

/**
 * 圆形专辑封面：加载成功显示封面，失败/无封面时显示音符占位图。
 */
@Composable
fun AlbumArt(
    albumId: Long,
    size: Dp,
    loadAlbumArt: suspend (Long, Int) -> ImageBitmap?,
    modifier: Modifier = Modifier,
) {
    val sizePx = with(LocalDensity.current) { size.roundToPx() }
    val bitmap by produceState<ImageBitmap?>(initialValue = null, albumId, sizePx) {
        value = loadAlbumArt(albumId, sizePx)
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Panel),
        contentAlignment = Alignment.Center,
    ) {
        val art = bitmap
        if (art != null) {
            Image(
                bitmap = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = Primary.copy(alpha = 0.85f),
                modifier = Modifier.size(size * 0.48f),
            )
        }
    }
}
