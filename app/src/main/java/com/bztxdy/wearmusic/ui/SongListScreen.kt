package com.bztxdy.wearmusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.bztxdy.wearmusic.data.Song
import com.bztxdy.wearmusic.playback.PlayerUiState
import com.bztxdy.wearmusic.ui.components.AlbumArt
import com.bztxdy.wearmusic.ui.components.CircleIconButton
import com.bztxdy.wearmusic.ui.components.PillButton
import com.bztxdy.wearmusic.ui.theme.Primary
import com.bztxdy.wearmusic.ui.theme.Muted
import com.bztxdy.wearmusic.ui.theme.OnPrimary
import com.bztxdy.wearmusic.ui.theme.Panel
import com.bztxdy.wearmusic.ui.theme.PanelHigh

/**
 * 首页：本地歌曲列表 + 正在播放条 + 空状态引导。
 */
@Composable
fun SongListScreen(
    songs: List<Song>,
    loading: Boolean,
    error: String?,
    playerState: PlayerUiState,
    onSongClick: (Song) -> Unit,
    onRefresh: () -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenSearch: () -> Unit,
    onExit: () -> Unit,
    loadAlbumArt: suspend (Long, Int) -> ImageBitmap?,
) {
    val listState = rememberScalingLazyListState()
    val currentOnExit by rememberUpdatedState(onExit)
    val exitSwipePx = with(LocalDensity.current) { 56.dp.toPx() }

    ScaffoldGestureBox(thresholdPx = exitSwipePx, currentOnExit = currentOnExit) {
    ScreenScaffold(scrollState = listState) { contentPadding ->
        ScalingLazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item(key = "header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "本地音乐",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                        )
                        Text(
                            text = when {
                                loading && songs.isEmpty() -> "正在扫描…"
                                songs.isNotEmpty() -> "共 ${songs.size} 首 · 点按播放"
                                else -> "手表上还没有音乐"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Muted,
                        )
                    }
                    CircleIconButton(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "搜索本地歌曲",
                        onClick = onOpenSearch,
                        size = 32.dp,
                        containerColor = PanelHigh,
                        contentColor = Primary,
                    )
                    Spacer(Modifier.width(6.dp))
                    CircleIconButton(
                        imageVector = Icons.Rounded.BarChart,
                        contentDescription = "听歌统计",
                        onClick = onOpenStats,
                        size = 32.dp,
                        containerColor = PanelHigh,
                        contentColor = Primary,
                    )
                }
            }

            if (playerState.currentMediaId != null) {
                item(key = "now_playing") {
                    NowPlayingChip(
                        title = playerState.title.ifBlank { "正在播放" },
                        isPlaying = playerState.isPlaying,
                        onClick = onOpenPlayer,
                    )
                }
            }

            if (error != null) {
                item(key = "error") {
                    Text(
                        text = "扫描失败：$error",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFFF8A80),
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                    )
                }
            }

            if (songs.isEmpty() && !loading) {
                item(key = "empty") {
                    EmptyMusicHint(onRefresh = onRefresh)
                }
            }

            items(
                count = songs.size,
                key = { index -> "song-${songs[index].id}" },
            ) { index ->
                val song = songs[index]
                SongItem(
                    song = song,
                    isCurrent = song.mediaId == playerState.currentMediaId,
                    isPlaying = playerState.isPlaying,
                    onClick = { onSongClick(song) },
                    loadAlbumArt = loadAlbumArt,
                )
            }

            if (songs.isNotEmpty()) {
                item(key = "refresh") {
                    PillButton(
                        text = if (loading) "扫描中…" else "重新扫描",
                        onClick = onRefresh,
                        enabled = !loading,
                        containerColor = Panel,
                        contentColor = Primary,
                    )
                }
            }
        }
    }
    }
}

/** 首页右滑退出应用的手势容器（系统右滑关闭手势已关闭，这里补回「右滑退出」的手表习惯）。 */
@Composable
private fun ScaffoldGestureBox(
    thresholdPx: Float,
    currentOnExit: () -> Unit,
    content: @Composable () -> Unit,
) {
    androidx.compose.foundation.layout.Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(thresholdPx) {
                var totalDx = 0f
                detectHorizontalDragGestures(
                    onDragStart = { totalDx = 0f },
                    onDragCancel = { totalDx = 0f },
                    onDragEnd = { if (totalDx > thresholdPx) currentOnExit() },
                    onHorizontalDrag = { change, dragAmount ->
                        totalDx += dragAmount
                        change.consume()
                    },
                )
            },
    ) {
        content()
    }
}

@Composable
private fun NowPlayingChip(
    title: String,
    isPlaying: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(Primary)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (isPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.PlayArrow,
            contentDescription = "打开播放页",
            tint = OnPrimary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = OnPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun SongItem(
    song: Song,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    loadAlbumArt: suspend (Long, Int) -> ImageBitmap?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(if (isCurrent) Primary.copy(alpha = 0.20f) else Panel)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AlbumArt(albumId = song.albumId, size = 36.dp, loadAlbumArt = loadAlbumArt)
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isCurrent) Primary else Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = song.artist,
                style = MaterialTheme.typography.labelSmall,
                color = Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (isCurrent) {
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.Pause,
                contentDescription = if (isPlaying) "正在播放" else "已暂停",
                tint = Primary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun EmptyMusicHint(onRefresh: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Rounded.LibraryMusic,
            contentDescription = null,
            tint = Muted,
            modifier = Modifier.size(32.dp),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "没有找到本地音乐",
            style = MaterialTheme.typography.titleSmall,
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "用 adb 把 mp3/flac 等音频放到手表的 /sdcard/Music/ 目录，触发媒体扫描后点下方按钮重新扫描。",
            style = MaterialTheme.typography.bodySmall,
            color = Muted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        PillButton(
            text = "重新扫描",
            onClick = onRefresh,
            containerColor = Primary,
            contentColor = OnPrimary,
        )
    }
}
