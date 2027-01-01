package com.bztxdy.wearmusic.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.bztxdy.wearmusic.playback.PlayerUiState
import com.bztxdy.wearmusic.playback.SleepTimer
import com.bztxdy.wearmusic.playback.VolumeMath
import com.bztxdy.wearmusic.playback.VolumeUiState
import com.bztxdy.wearmusic.ui.components.AlbumArt
import com.bztxdy.wearmusic.ui.components.CircleIconButton
import com.bztxdy.wearmusic.ui.components.PillButton
import com.bztxdy.wearmusic.ui.theme.Muted
import com.bztxdy.wearmusic.ui.theme.OnPrimary
import com.bztxdy.wearmusic.ui.theme.Panel
import com.bztxdy.wearmusic.ui.theme.PanelHigh
import com.bztxdy.wearmusic.ui.theme.Primary
import com.bztxdy.wearmusic.ui.theme.PrimaryBright
import com.bztxdy.wearmusic.ui.theme.PrimaryContainer
import com.bztxdy.wearmusic.ui.theme.Scrim
import com.bztxdy.wearmusic.ui.theme.Track
import com.bztxdy.wearmusic.util.formatDuration
import kotlinx.coroutines.delay

/**
 * 播放页：一屏紧凑布局不翻页（封面+环形进度 / 歌名歌手 / 进度条可拖动 / 主控制 / 随机·快退快进·循环），
 * 音量与定时按钮在封面两侧；左滑进入歌词页（右滑返回用系统默认手势）。
 */
@Composable
fun PlayerScreen(
    state: PlayerUiState,
    albumId: Long,
    volume: VolumeUiState,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onBack: () -> Unit,
    onTogglePlay: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenLyrics: () -> Unit,
    onRefreshVolume: () -> Unit,
    onAdjustVolume: (Int) -> Unit,
    onSetVolume: (Int) -> Unit,
    onSetSleepTimerMinutes: (Int) -> Unit,
    onSetSleepTimerEndOfTrack: () -> Unit,
    onClearSleepTimer: () -> Unit,
    customSleepMinutes: Int?,
    onSetSleepTimerCustomMinutes: (Int) -> Unit,
    loadAlbumArt: suspend (Long, Int) -> ImageBitmap?,
) {
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val currentOnSeek by rememberUpdatedState(onSeek)
    val currentOnOpenLyrics by rememberUpdatedState(onOpenLyrics)
    val currentOnBack by rememberUpdatedState(onBack)

    var showVolumePanel by remember { mutableStateOf(false) }
    var showSleepTimerPanel by remember { mutableStateOf(false) }

    val duration = state.durationMs
    val fraction = dragFraction
        ?: if (duration > 0L) (state.positionMs.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val displayedPosition = dragFraction?.let { (it * duration).toLong() } ?: state.positionMs
    val sleepRemainingMs = rememberSleepTimerRemaining(
        state.sleepTimerMode,
        state.sleepTimerEndAtElapsedMs,
    )
    val timerActive = state.sleepTimerMode != SleepTimer.MODE_OFF
    val swipeThresholdPx = with(LocalDensity.current) { 48.dp.toPx() }
    val swipeDownThresholdPx = with(LocalDensity.current) { 40.dp.toPx() }
    val overlayOpen = showVolumePanel || showSleepTimerPanel

    BackHandler(enabled = overlayOpen) {
        if (showVolumePanel) showVolumePanel = false else showSleepTimerPanel = false
    }

    // 一屏放完不滚动：封面+音量/定时 → 歌名歌手 → 进度 → 主控制 → 随机/快退快进/循环
    // 手势：左滑 = 进入歌词页；下滑 = 返回歌曲列表（系统右滑关闭手势已用 windowSwipeToDismiss=false 关掉，
    // 右滑不再返回，也就不会和进度条抢手势）
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(overlayOpen) {
                if (overlayOpen) return@pointerInput
                var totalDx = 0f
                detectHorizontalDragGestures(
                    onDragStart = { totalDx = 0f },
                    onDragCancel = { totalDx = 0f },
                    onDragEnd = { if (totalDx < -swipeThresholdPx) currentOnOpenLyrics() },
                    onHorizontalDrag = { change, dragAmount ->
                        totalDx += dragAmount
                        change.consume()
                    },
                )
            }
            .pointerInput(overlayOpen) {
                if (overlayOpen) return@pointerInput
                var totalDy = 0f
                detectVerticalDragGestures(
                    onDragStart = { totalDy = 0f },
                    onDragCancel = { totalDy = 0f },
                    onDragEnd = { if (totalDy > swipeDownThresholdPx) currentOnBack() },
                    onVerticalDrag = { change, dragAmount ->
                        totalDy += dragAmount
                        change.consume()
                    },
                )
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // 封面 + 左右两个小按钮（音量 / 定时）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleIconButton(
                    imageVector = Icons.Rounded.VolumeUp,
                    contentDescription = "音量",
                    onClick = {
                        onRefreshVolume()
                        showVolumePanel = true
                    },
                    size = 28.dp,
                    containerColor = Panel,
                    contentColor = Primary,
                )
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Canvas(modifier = Modifier.size(58.dp)) {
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
                                    color = Primary,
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
                            size = 46.dp,
                            loadAlbumArt = loadAlbumArt,
                        )
                    }
                }
                CircleIconButton(
                    imageVector = Icons.Rounded.Timer,
                    contentDescription = "定时停止",
                    onClick = { showSleepTimerPanel = true },
                    size = 28.dp,
                    containerColor = if (timerActive) PrimaryContainer else Panel,
                    contentColor = if (timerActive) PrimaryBright else Primary,
                )
            }

            // 歌名 / 歌手 + 右侧收藏按钮
            Box(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 34.dp),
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
                        style = MaterialTheme.typography.labelSmall,
                        color = Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
                CircleIconButton(
                    imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = if (isFavorite) "取消收藏" else "收藏",
                    onClick = onToggleFavorite,
                    size = 26.dp,
                    containerColor = if (isFavorite) PrimaryContainer else Panel,
                    contentColor = if (isFavorite) PrimaryBright else Primary,
                    modifier = Modifier.align(Alignment.CenterEnd),
                )
            }

            // 进度条（可横向拖动）+ 两端时间
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = formatDuration(displayedPosition),
                    style = MaterialTheme.typography.labelSmall,
                    color = Muted,
                )
                Spacer(Modifier.width(5.dp))
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(24.dp)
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
                            .background(Primary),
                    )
                }
                Spacer(Modifier.width(5.dp))
                Text(
                    text = formatDuration(duration),
                    style = MaterialTheme.typography.labelSmall,
                    color = Muted,
                )
            }

            // 主控制：上一首 / 播放暂停 / 下一首
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CircleIconButton(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = "上一首",
                    onClick = onPrevious,
                    size = 34.dp,
                    containerColor = Panel,
                    contentColor = Color.White,
                )
                CircleIconButton(
                    imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (state.isPlaying) "暂停" else "播放",
                    onClick = onTogglePlay,
                    size = 48.dp,
                    containerColor = Primary,
                    contentColor = OnPrimary,
                )
                CircleIconButton(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "下一首",
                    onClick = onNext,
                    size = 34.dp,
                    containerColor = Panel,
                    contentColor = Color.White,
                )
            }

            // 底部一行：随机 / 后退 10 秒 / 前进 10 秒 / 循环
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val shuffleOn = state.shuffleEnabled
                val repeatOn = state.repeatMode != Player.REPEAT_MODE_OFF
                CircleIconButton(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = if (shuffleOn) "关闭随机播放" else "开启随机播放",
                    onClick = onToggleShuffle,
                    size = 28.dp,
                    containerColor = if (shuffleOn) Primary else Panel,
                    contentColor = if (shuffleOn) OnPrimary else Muted,
                )
                CircleIconButton(
                    imageVector = Icons.Rounded.Replay10,
                    contentDescription = "后退 10 秒",
                    onClick = { onSeekBy(-10_000L) },
                    size = 28.dp,
                    containerColor = Panel,
                    contentColor = Color.White,
                )
                CircleIconButton(
                    imageVector = Icons.Rounded.Forward10,
                    contentDescription = "前进 10 秒",
                    onClick = { onSeekBy(10_000L) },
                    size = 28.dp,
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
                    size = 28.dp,
                    containerColor = if (repeatOn) Primary else Panel,
                    contentColor = if (repeatOn) OnPrimary else Muted,
                )
            }
        }

        if (showVolumePanel) {
            VolumePanel(
                volume = volume,
                onAdjust = onAdjustVolume,
                onSet = onSetVolume,
                onClose = { showVolumePanel = false },
            )
        }

        if (showSleepTimerPanel) {
            SleepTimerPanel(
                mode = state.sleepTimerMode,
                remainingMs = sleepRemainingMs,
                customMinutes = customSleepMinutes,
                onSelectMinutes = { minutes ->
                    onSetSleepTimerMinutes(minutes)
                    showSleepTimerPanel = false
                },
                onSelectCustomMinutes = { minutes ->
                    onSetSleepTimerCustomMinutes(minutes)
                    showSleepTimerPanel = false
                },
                onSelectEndOfTrack = {
                    onSetSleepTimerEndOfTrack()
                    showSleepTimerPanel = false
                },
                onClear = {
                    onClearSleepTimer()
                    showSleepTimerPanel = false
                },
                onClose = { showSleepTimerPanel = false },
            )
        }
    }
}

/** 每 0.5 秒刷新一次定时剩余时间。 */
@Composable
private fun rememberSleepTimerRemaining(mode: Int, endAtElapsedMs: Long): Long {
    var remaining by remember { mutableLongStateOf(0L) }
    LaunchedEffect(mode, endAtElapsedMs) {
        if (mode != SleepTimer.MODE_TIME || endAtElapsedMs <= 0L) {
            remaining = 0L
            return@LaunchedEffect
        }
        while (true) {
            remaining = SleepTimer.remainingMs(endAtElapsedMs, SystemClock.elapsedRealtime())
            delay(500L)
        }
    }
    return remaining
}

/**
 * 音量面板（Material 3 Expressive 风格：高低起伏的紫色方块音量条）。
 * 支持：点按音量条设置、加减按钮、以及旋转表圈（含三星 Galaxy Watch 虚拟表圈）调节音量。
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun VolumePanel(
    volume: VolumeUiState,
    onAdjust: (Int) -> Unit,
    onSet: (Int) -> Unit,
    onClose: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val stepPx = with(LocalDensity.current) { 24.dp.toPx() }
    var accumulated by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Scrim)
            .focusRequester(focusRequester)
            .onRotaryScrollEvent { event ->
                val delta = if (event.verticalScrollPixels != 0f) {
                    event.verticalScrollPixels
                } else {
                    event.horizontalScrollPixels
                }
                accumulated += delta
                var steps = 0
                while (accumulated >= stepPx) {
                    accumulated -= stepPx
                    steps += 1
                }
                while (accumulated <= -stepPx) {
                    accumulated += stepPx
                    steps -= 1
                }
                if (steps != 0) onAdjust(steps)
                true
            }
            .focusable()
            .pointerInput(Unit) {
                detectTapGestures { onClose() }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "音量",
                style = MaterialTheme.typography.labelMedium,
                color = Primary,
            )
            Text(
                text = "${volume.percent}%",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
            )

            // 高低起伏的方块音量条：已选中的方块更高、颜色更亮
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(30.dp)
                    .pointerInput(volume.max) {
                        detectTapGestures { offset ->
                            val width = size.width.toFloat()
                            if (width > 0f) {
                                onSet(VolumeMath.fromFraction(offset.x / width, volume.max))
                            }
                        }
                    },
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                val max = volume.max.coerceAtLeast(1)
                for (i in 1..max) {
                    val active = i <= volume.current
                    val barHeight by animateDpAsState(
                        targetValue = if (active) 26.dp else 12.dp,
                        animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow),
                        label = "vol-bar-$i",
                    )
                    val barColor by animateColorAsState(
                        targetValue = if (active) Primary else Track,
                        label = "vol-color-$i",
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(barHeight)
                            .clip(RoundedCornerShape(4.dp))
                            .background(barColor),
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                CircleIconButton(
                    imageVector = Icons.Rounded.Remove,
                    contentDescription = "音量减",
                    onClick = { onAdjust(-1) },
                    size = 38.dp,
                    containerColor = PanelHigh,
                    contentColor = Color.White,
                )
                CircleIconButton(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "音量加",
                    onClick = { onAdjust(1) },
                    size = 38.dp,
                    containerColor = Primary,
                    contentColor = OnPrimary,
                )
            }

            Text(
                text = "转动表圈可调节音量 · 点空白处关闭",
                style = MaterialTheme.typography.labelSmall,
                color = Muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * 定时停止播放面板：15 / 30 / 60 分钟、「自定义 N 分」（自定义后会记住并作为可选项保留）、
 * 或「播完本曲」后暂停；支持关闭已有定时。
 */
@Composable
private fun SleepTimerPanel(
    mode: Int,
    remainingMs: Long,
    customMinutes: Int?,
    onSelectMinutes: (Int) -> Unit,
    onSelectCustomMinutes: (Int) -> Unit,
    onSelectEndOfTrack: () -> Unit,
    onClear: () -> Unit,
    onClose: () -> Unit,
) {
    var editingCustom by remember { mutableStateOf(false) }
    var draftMinutes by remember(customMinutes) {
        mutableIntStateOf(customMinutes ?: SleepTimer.DEFAULT_CUSTOM_MINUTES)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Scrim)
            .pointerInput(Unit) {
                detectTapGestures { onClose() }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (editingCustom) {
            // 自定义时长：±1 / ±5 分钟步进，确认后保存并作为可选项保留
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "自定义定时时长",
                    style = MaterialTheme.typography.labelMedium,
                    color = Primary,
                )
                Text(
                    text = "${draftMinutes} 分钟",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TimerOption(text = "−5", onClick = {
                        draftMinutes = SleepTimer.clampCustomMinutes(draftMinutes - 5)
                    })
                    TimerOption(text = "−1", onClick = {
                        draftMinutes = SleepTimer.clampCustomMinutes(draftMinutes - 1)
                    })
                    TimerOption(text = "+1", onClick = {
                        draftMinutes = SleepTimer.clampCustomMinutes(draftMinutes + 1)
                    })
                    TimerOption(text = "+5", onClick = {
                        draftMinutes = SleepTimer.clampCustomMinutes(draftMinutes + 5)
                    })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TimerOption(text = "取消", onClick = { editingCustom = false })
                    PillButton(
                        text = "开始定时",
                        onClick = { onSelectCustomMinutes(draftMinutes) },
                        containerColor = Primary,
                        contentColor = OnPrimary,
                        horizontalPadding = 14.dp,
                        verticalPadding = 7.dp,
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "定时停止播放",
                    style = MaterialTheme.typography.labelMedium,
                    color = Primary,
                )
                Text(
                    text = when (mode) {
                        SleepTimer.MODE_TIME -> "还剩 ${formatDuration(remainingMs)}"
                        SleepTimer.MODE_END_OF_TRACK -> "播完本曲后暂停"
                        else -> "未开启"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = if (mode == SleepTimer.MODE_OFF) Muted else Color.White,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TimerOption(text = "15 分", onClick = { onSelectMinutes(15) })
                    TimerOption(text = "30 分", onClick = { onSelectMinutes(30) })
                    TimerOption(text = "60 分", onClick = { onSelectMinutes(60) })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TimerOption(
                        text = customMinutes?.let { "自定义 $it 分" } ?: "自定义…",
                        selected = customMinutes != null,
                        onClick = { editingCustom = true },
                    )
                    TimerOption(
                        text = "播完本曲",
                        selected = mode == SleepTimer.MODE_END_OF_TRACK,
                        onClick = onSelectEndOfTrack,
                    )
                }
                if (mode != SleepTimer.MODE_OFF) {
                    TimerOption(text = "关闭定时", onClick = onClear)
                }
            }
        }
    }
}

@Composable
private fun TimerOption(
    text: String,
    onClick: () -> Unit,
    selected: Boolean = false,
) {
    PillButton(
        text = text,
        onClick = onClick,
        containerColor = if (selected) PrimaryContainer else PanelHigh,
        contentColor = if (selected) PrimaryBright else Color.White,
        horizontalPadding = 12.dp,
        verticalPadding = 7.dp,
    )
}

private fun repeatDescription(mode: Int): String = when (mode) {
    Player.REPEAT_MODE_ALL -> "列表循环，点按切换为单曲循环"
    Player.REPEAT_MODE_ONE -> "单曲循环，点按关闭循环"
    else -> "循环已关闭，点按开启列表循环"
}
