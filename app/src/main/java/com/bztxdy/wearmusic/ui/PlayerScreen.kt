package com.bztxdy.wearmusic.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.bztxdy.wearmusic.playback.PlayerUiState
import com.bztxdy.wearmusic.ui.components.AlbumArt
import com.bztxdy.wearmusic.ui.components.CircleIconButton
import com.bztxdy.wearmusic.ui.theme.Mint
import com.bztxdy.wearmusic.ui.theme.Muted
import com.bztxdy.wearmusic.ui.theme.OnMint
import com.bztxdy.wearmusic.ui.theme.Panel
import com.bztxdy.wearmusic.ui.theme.Track
import com.bztxdy.wearmusic.util.formatDuration

/**
 * 播放页：封面 + 环形进度 + 进度条（可横向拖动）/ 主控制 / 随机、快进快退、循环。
 */
@Composable
fun PlayerScreen(
    state: PlayerUiState,
    albumId: Long,
    onBack: () -> Unit,
    onTogglePlay: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenLyrics: () -> Unit,
    loadAlbumArt: suspend (Long, Int) -> ImageBitmap?,
) {
    val listState = rememberScalingLazyListState()
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val currentOnSeek by rememberUpdatedState(onSeek)

    val duration = state.durationMs
    val fraction = dragFraction
        ?: if (duration > 0L) (state.positionMs.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val displayedPosition = dragFraction?.let { (it * duration).toLong() } ?: state.positionMs

    ScreenScaffold(scrollState = listState) { contentPadding ->
        ScalingLazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item(key = "top") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircleIconButton(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "返回列表",
                        onClick = onBack,
                        size = 32.dp,
                        containerColor = Panel,
                        contentColor = Color.White,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "正在播放",
                        style = MaterialTheme.typography.labelMedium,
                        color = Muted,
                        modifier = Modifier.weight(1f),
                    )
                    CircleIconButton(
                        imageVector = Icons.Rounded.Lyrics,
                        contentDescription = "查看歌词",
                        onClick = onOpenLyrics,
                        size = 32.dp,
                        containerColor = Panel,
                        contentColor = Mint,
                    )
                }
            }

            item(key = "art") {
                Box(contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.size(92.dp)) {
                        val strokeWidth = 4.dp.toPx()
                        val inset = strokeWidth / 2f
                        val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                        val topLeft = Offset(inset, inset)
                        drawArc(
                            color = Track,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                        )
                        if (fraction > 0f) {
                            drawArc(
                                color = Mint,
                                startAngle = -90f,
                                sweepAngle = 360f * fraction,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                            )
                        }
                    }
                    AlbumArt(
                        albumId = albumId,
                        size = 74.dp,
                        loadAlbumArt = loadAlbumArt,
                    )
                }
            }

            item(key = "meta") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = state.title.ifBlank { "未知歌曲" },
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = state.artist.ifBlank { "未知艺术家" },
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            item(key = "seek") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                            .pointerInput(duration) {
                                if (duration <= 0L) return@pointerInput
                                detectHorizontalDragGestures(
                                    onDragStart = { offset ->
                                        dragFraction = (offset.x / size.width).coerceIn(0f, 1f)
                                    },
                                    onDragEnd = {
                                        dragFraction?.let { f -> currentOnSeek((f * duration).toLong()) }
                                        dragFraction = null
                                    },
                                    onDragCancel = { dragFraction = null },
                                    onHorizontalDrag = { change, dragAmount ->
                                        change.consume()
                                        val base = dragFraction ?: 0f
                                        dragFraction = (base + dragAmount / size.width).coerceIn(0f, 1f)
                                    },
                                )
                            },
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Track),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction)
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Mint),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = formatDuration(displayedPosition),
                            style = MaterialTheme.typography.labelSmall,
                            color = Muted,
                        )
                        Text(
                            text = formatDuration(duration),
                            style = MaterialTheme.typography.labelSmall,
                            color = Muted,
                        )
                    }
                }
            }

            item(key = "controls") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    CircleIconButton(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "上一首",
                        onClick = onPrevious,
                        size = 40.dp,
                        containerColor = Panel,
                        contentColor = Color.White,
                    )
                    CircleIconButton(
                        imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (state.isPlaying) "暂停" else "播放",
                        onClick = onTogglePlay,
                        size = 58.dp,
                        containerColor = Mint,
                        contentColor = OnMint,
                    )
                    CircleIconButton(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "下一首",
                        onClick = onNext,
                        size = 40.dp,
                        containerColor = Panel,
                        contentColor = Color.White,
                    )
                }
            }

            item(key = "secondary") {
                val shuffleOn = state.shuffleEnabled
                val repeatOn = state.repeatMode != Player.REPEAT_MODE_OFF
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircleIconButton(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = if (shuffleOn) "关闭随机播放" else "开启随机播放",
                        onClick = onToggleShuffle,
                        size = 34.dp,
                        containerColor = if (shuffleOn) Mint else Panel,
                        contentColor = if (shuffleOn) OnMint else Muted,
                    )
                    CircleIconButton(
                        imageVector = Icons.Rounded.Replay10,
                        contentDescription = "后退 10 秒",
                        onClick = { onSeekBy(-10_000L) },
                        size = 34.dp,
                        containerColor = Panel,
                        contentColor = Color.White,
                    )
                    CircleIconButton(
                        imageVector = Icons.Rounded.Forward10,
                        contentDescription = "前进 10 秒",
                        onClick = { onSeekBy(10_000L) },
                        size = 34.dp,
                        containerColor = Panel,
                        contentColor = Color.White,
                    )
                    CircleIconButton(
                        imageVector = if (state.repeatMode == Player.REPEAT_MODE_ONE) {
                            Icons.Rounded.RepeatOne
                        } else {
                            Icons.Rounded.Repeat
                        },
                        contentDescription = repeatDescription(state.repeatMode),
                        onClick = onCycleRepeat,
                        size = 34.dp,
                        containerColor = if (repeatOn) Mint else Panel,
                        contentColor = if (repeatOn) OnMint else Muted,
                    )
                }
            }
        }
    }
}

private fun repeatDescription(mode: Int): String = when (mode) {
    Player.REPEAT_MODE_ALL -> "列表循环，点按切换为单曲循环"
    Player.REPEAT_MODE_ONE -> "单曲循环，点按关闭循环"
    else -> "循环已关闭，点按开启列表循环"
}
