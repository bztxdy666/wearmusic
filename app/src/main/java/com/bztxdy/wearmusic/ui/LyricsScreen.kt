package com.bztxdy.wearmusic.ui

import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.bztxdy.wearmusic.data.Lyrics
import com.bztxdy.wearmusic.data.LyricsSource
import com.bztxdy.wearmusic.data.LyricsVersion
import com.bztxdy.wearmusic.lyrics.KaraokeTiming
import com.bztxdy.wearmusic.lyrics.LyricsSync
import com.bztxdy.wearmusic.lyrics.PublicLyricsAccess
import com.bztxdy.wearmusic.playback.PlayerUiState
import com.bztxdy.wearmusic.ui.components.CircleIconButton
import com.bztxdy.wearmusic.ui.components.PillButton
import com.bztxdy.wearmusic.ui.theme.Muted
import com.bztxdy.wearmusic.ui.theme.OnPrimary
import com.bztxdy.wearmusic.ui.theme.Panel
import com.bztxdy.wearmusic.ui.theme.PanelHigh
import com.bztxdy.wearmusic.ui.theme.Primary
import com.bztxdy.wearmusic.ui.theme.PrimaryContainer
import com.bztxdy.wearmusic.ui.theme.Scrim
import com.bztxdy.wearmusic.ui.theme.Tertiary
import kotlinx.coroutines.delay
import kotlin.math.floor

/** 歌词列表前面固定有「标题栏 + 来源标签」两项，用于计算自动滚动目标。 */
private const val LYRICS_HEADER_ITEMS = 2

/** 对齐模式下「点选句子」时自动跳到该句开口前这么久，方便直接预听。 */
private const val ALIGN_PREROLL_MS = 3_000L

/**
 * 歌词页：像卡拉OK一样逐字涂色的歌词 + 自动滚动居中。
 * - 当前句（含同一时间戳的中英双语行）不加任何背景框，用「紫色由左至右涂满」表现进度；已唱完的句子变淡
 * - 点按任意一句可跳到该时间点
 * - 来源行右侧「换版本 N」：在本地 / 内嵌 / LRCLIB / 网易云候选版本间切换并记住；自己的本地 .lrc 永远排最前
 * - 右上角「对准」进入逐句对齐（底部一条紧凑胶囊，不挡歌词）；「校正」手动 ±0.1 / ±0.5 秒微调
 */
@Composable
fun LyricsScreen(
    state: LyricsUiState,
    playerState: PlayerUiState,
    offsetMs: Long,
    cachedCount: Int,
    onClearCache: () -> Unit,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onSeek: (Long) -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onResetOffset: () -> Unit,
    onAlignToLine: (Long) -> Unit,
    onSelectVersion: (String) -> Unit,
) {
    val listState = rememberScalingLazyListState()
    val context = LocalContext.current
    // 与音频同目录的 .lrc 需要「所有文件访问权限」才能读；用户授权返回后自动重新读取歌词
    var publicAccess by remember { mutableStateOf(PublicLyricsAccess.hasAccess(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val now = PublicLyricsAccess.hasAccess(context)
                if (now && !publicAccess) onRetry()
                publicAccess = now
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val requestPublicAccess: () -> Unit = {
        val opened = PublicLyricsAccess.openSettings(context)
        if (!opened) {
            Toast.makeText(
                context,
                "请用电脑执行 adb shell appops set com.bztxdy.wearmusic MANAGE_EXTERNAL_STORAGE allow",
                Toast.LENGTH_LONG,
            ).show()
        }
    }
    var showAdjuster by remember { mutableStateOf(false) }
    var alignMode by remember { mutableStateOf(false) }
    var selectedIndex by remember { mutableStateOf(-1) }
    var showVersions by remember { mutableStateOf(false) }
    val lyrics = (state as? LyricsUiState.Loaded)?.lyrics
    val synced = lyrics?.synced == true
    val allLines = lyrics?.lines.orEmpty()

    // 每 100ms 按「经过的真实时间」推算此刻播放位置并算出当前句；只在「换句」时才更新状态，
    // 这样整页不会每秒重组 10 次（之前每 100ms 更新一次顶层状态，列表和所有歌词行跟着重组，滑动/动画发卡）
    val latestPlayer by rememberUpdatedState(playerState)
    val currentLineIndex by produceState(initialValue = -1, lyrics, synced, offsetMs) {
        while (true) {
            val p = latestPlayer
            value = if (lyrics != null && synced) {
                val pos = LyricsSync.estimatedPosition(
                    positionMs = p.positionMs,
                    isPlaying = p.isPlaying,
                    updatedAtElapsedMs = p.positionUpdatedAtMs,
                    nowElapsedMs = SystemClock.elapsedRealtime(),
                    durationMs = p.durationMs,
                )
                LyricsSync.indexAt(lyrics, pos, offsetMs)
            } else {
                -1
            }
            delay(if (p.isPlaying) 100L else 400L)
        }
    }
    // 当前时间戳（同一时间戳的多行=中英双语一组，一起高亮、一起涂色）
    val currentTimeMs: Long? = if (synced && currentLineIndex >= 0) {
        allLines.getOrNull(currentLineIndex)?.timeMs
    } else {
        null
    }
    val currentGroupFirstIndex = if (currentTimeMs != null) {
        allLines.indexOfFirst { it.timeMs == currentTimeMs }
    } else {
        -1
    }
    // 当前这一组（同时间戳的多行，如中文行+英文行）：只有演唱语言那一行（主行）参与逐字涂色，
    // 翻译行静态显示；主行从本句开口一直涂到下一句开口，下一句主行接上——逐句一行一行地涂
    val groupPlan = remember(currentTimeMs, lyrics, playerState.title) {
        if (currentTimeMs == null) {
            null
        } else {
            val group = allLines.filter { it.timeMs == currentTimeMs }
            val nextDistinct = allLines.firstOrNull { it.timeMs != null && it.timeMs > currentTimeMs }?.timeMs
            KaraokeTiming.planGroup(group, nextDistinct, playerState.title)
        }
    }

    // 当前正在逐字涂色的主行下标（同一时间戳的翻译行不参与涂色）
    val activeLineIndex = if (currentGroupFirstIndex >= 0 && groupPlan != null) {
        currentGroupFirstIndex + groupPlan.primaryIndex
    } else {
        -1
    }

    val currentOnBack by rememberUpdatedState(onBack)
    val swipeBackThresholdPx = with(LocalDensity.current) { 40.dp.toPx() }

    // 切歌/切歌词版本/歌词变了：退出对齐模式并清空选中
    LaunchedEffect(lyrics) {
        alignMode = false
        selectedIndex = -1
    }
    BackHandler(enabled = showVersions) { showVersions = false }
    BackHandler(enabled = alignMode) { alignMode = false }
    BackHandler(enabled = showAdjuster) { showAdjuster = false }

    // 当前句变化时自动滚动到屏幕中央（对齐模式下不自动滚动，避免把用户选中的句子滚走）
    LaunchedEffect(activeLineIndex, lyrics, alignMode) {
        if (!alignMode && activeLineIndex >= 0) {
            listState.animateScrollToItem(activeLineIndex + LYRICS_HEADER_ITEMS)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            // 右滑返回播放页（系统右滑关闭手势已关闭，这里自己检测；弹出面板/对齐模式下不触发）
            .pointerInput(alignMode, showVersions, showAdjuster) {
                if (alignMode || showVersions || showAdjuster) return@pointerInput
                var totalDx = 0f
                detectHorizontalDragGestures(
                    onDragStart = { totalDx = 0f },
                    onDragCancel = { totalDx = 0f },
                    onDragEnd = { if (totalDx > swipeBackThresholdPx) currentOnBack() },
                    onHorizontalDrag = { change, dragAmount ->
                        totalDx += dragAmount
                        change.consume()
                    },
                )
            },
    ) {
        ScreenScaffold(scrollState = listState) { contentPadding ->
            ScalingLazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                contentPadding = contentPadding,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                item(key = "header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircleIconButton(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = if (alignMode) "退出逐句对齐" else "返回播放页",
                            onClick = { if (alignMode) alignMode = false else onBack() },
                            size = 30.dp,
                            containerColor = Panel,
                            contentColor = Color.White,
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (alignMode) "逐句对齐" else "歌词",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                            )
                            Text(
                                text = if (alignMode) {
                                    "点句=句前3秒·开唱点开始"
                                } else {
                                    listOf(playerState.title, playerState.artist)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" · ")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = Muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (synced && !alignMode) {
                            Spacer(Modifier.width(6.dp))
                            CircleIconButton(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = "歌词校正",
                                onClick = { showAdjuster = true },
                                size = 30.dp,
                                containerColor = if (offsetMs != 0L) Primary else Panel,
                                contentColor = if (offsetMs != 0L) OnPrimary else Primary,
                            )
                            Spacer(Modifier.width(4.dp))
                            CircleIconButton(
                                imageVector = Icons.Rounded.TrackChanges,
                                contentDescription = "逐句对齐",
                                onClick = {
                                    selectedIndex = currentGroupFirstIndex
                                    alignMode = true
                                },
                                size = 30.dp,
                                containerColor = Panel,
                                contentColor = Primary,
                            )
                        }
                    }
                }

                when (state) {
                    LyricsUiState.Idle, LyricsUiState.Loading -> item(key = "loading") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lyrics,
                                contentDescription = null,
                                tint = Primary,
                                modifier = Modifier.size(28.dp),
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "正在识别歌词…",
                                style = MaterialTheme.typography.bodySmall,
                                color = Muted,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    is LyricsUiState.NotFound -> item(key = "not-found") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lyrics,
                                contentDescription = null,
                                tint = Muted,
                                modifier = Modifier.size(28.dp),
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "已自动查找：本地 lyrics 目录 → 音频内嵌歌词 → 歌词缓存 → LRCLIB → 网易云音乐，都没匹配到。也可以把同名 .lrc 放到手表的 lyrics 目录（见 README）。",
                                style = MaterialTheme.typography.labelSmall,
                                color = Muted,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(12.dp))
                            PillButton(
                                text = "重新读取",
                                onClick = onRetry,
                                containerColor = Primary,
                                contentColor = OnPrimary,
                            )
                            if (!publicAccess) {
                                Spacer(Modifier.height(6.dp))
                                PillButton(
                                    text = "授权读取音乐文件夹歌词",
                                    onClick = requestPublicAccess,
                                    containerColor = PanelHigh,
                                    contentColor = Primary,
                                    horizontalPadding = 10.dp,
                                    verticalPadding = 5.dp,
                                )
                            }
                        }
                    }

                    is LyricsUiState.Loaded -> {
                        item(key = "source") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = buildString {
                                        append(sourceLabel(state.lyrics))
                                        if (offsetMs != 0L) {
                                            append(" · 校正 ").append(LyricsSync.formatOffset(offsetMs))
                                        }
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (!alignMode) {
                                    // 本地歌词 = 本地 .lrc 文件 或 音频内嵌歌词；当前用的不是本地 → 一键切回本地
                                    val localVersion = state.versions.firstOrNull {
                                        it.key.startsWith("local:") && it.label.startsWith("本地 · ")
                                    } ?: state.versions.firstOrNull {
                                        it.key.startsWith("local:") || it.key == "embedded"
                                    }
                                    if (localVersion != null && state.selectedKey != localVersion.key) {
                                        Spacer(Modifier.width(4.dp))
                                        PillButton(
                                            text = "本地",
                                            onClick = { onSelectVersion(localVersion.key) },
                                            containerColor = Primary,
                                            contentColor = OnPrimary,
                                            horizontalPadding = 8.dp,
                                            verticalPadding = 3.dp,
                                        )
                                    }
                                    // 版本按钮始终显示（哪怕只有 1 个版本），点开可看到本地/内嵌/网络全部候选
                                    Spacer(Modifier.width(4.dp))
                                    PillButton(
                                        text = "版本 ${state.versions.size}",
                                        onClick = { showVersions = true },
                                        containerColor = PanelHigh,
                                        contentColor = Primary,
                                        horizontalPadding = 8.dp,
                                        verticalPadding = 3.dp,
                                    )
                                }
                            }
                        }
                        val lines = state.lyrics.lines
                        items(count = lines.size, key = { "line-$it" }) { index ->
                            val line = lines[index]
                            val lineTime = line.timeMs
                            // 逐句一行一行：只有演唱语言的主行是「当前句」（放大 + 涂色），同时间戳的翻译行只是静态译文
                            val isCurrentLine = synced && activeLineIndex >= 0 && index == activeLineIndex
                            val isTranslationLine = synced && currentTimeMs != null &&
                                lineTime == currentTimeMs && !isCurrentLine
                            val isPastLine = synced && currentTimeMs != null && lineTime != null && lineTime < currentTimeMs
                            LyricLineItem(
                                text = line.text,
                                clickable = synced && lineTime != null,
                                isCurrent = isCurrentLine,
                                isPast = isPastLine,
                                isTranslation = isTranslationLine,
                                selected = alignMode && index == selectedIndex,
                                aligning = alignMode,
                                karaokeWindow = if (isCurrentLine && groupPlan != null) {
                                    groupPlan.startMs to groupPlan.endMs
                                } else {
                                    null
                                },
                                playerState = playerState,
                                offsetMs = offsetMs,
                                onClick = {
                                    if (alignMode) {
                                        if (lineTime != null) {
                                            selectedIndex = index
                                            // 选句后直接把音乐带到这句开口前 3 秒，方便马上预听
                                            onSeek((lineTime + offsetMs - ALIGN_PREROLL_MS).coerceAtLeast(0L))
                                        }
                                    } else {
                                        LyricsSync.seekTarget(line, offsetMs)?.let(onSeek)
                                    }
                                },
                            )
                        }
                        if (!alignMode) {
                            item(key = "retry") {
                                PillButton(
                                    text = "重新读取",
                                    onClick = onRetry,
                                    modifier = Modifier.padding(top = 6.dp),
                                    containerColor = Panel,
                                    contentColor = Primary,
                                )
                            }
                        } else {
                            // 给底部悬浮对齐按钮留一点空间，保证最后几句也能滚出来点选
                            item(key = "align-spacer") {
                                Spacer(Modifier.height(56.dp))
                            }
                        }
                    }
                }
            }
        }

        if (showAdjuster && lyrics != null) {
            LyricsOffsetPanel(
                offsetMs = offsetMs,
                currentLine = lyrics.lines.getOrNull(currentLineIndex)?.text,
                onAdjust = onAdjustOffset,
                onReset = onResetOffset,
                onClose = { showAdjuster = false },
            )
        }

        // 对齐模式：只保留屏幕底部一条紧凑的胶囊按钮条，把视野留给歌词
        if (alignMode && lyrics != null && synced) {
            val targetLine = lyrics.lines.getOrNull(selectedIndex)
            AlignControls(
                hasTarget = targetLine?.timeMs != null,
                onStart = { targetLine?.timeMs?.let(onAlignToLine) },
                onAdjust = onAdjustOffset,
            )
        }

        if (showVersions && state is LyricsUiState.Loaded) {
            VersionSheet(
                versions = state.versions,
                selectedKey = state.selectedKey,
                cachedCount = cachedCount,
                onClearCache = onClearCache,
                canGrantPublic = !publicAccess,
                onGrantPublic = {
                    showVersions = false
                    requestPublicAccess()
                },
                onSelect = { key ->
                    showVersions = false
                    onSelectVersion(key)
                },
                onClose = { showVersions = false },
            )
        }
    }
}

/**
 * 当前句的逐字涂色进度（0..1）：逐帧读取「估算的此刻播放位置」，让紫色从左到右平滑涂满整句。
 * 同一时间戳的多行（中英双语）共用同一个进度，一起涂色。
 */
@Composable
private fun rememberKaraokeProgress(
    active: Boolean,
    startMs: Long,
    endMs: Long,
    playerState: PlayerUiState,
    offsetMs: Long,
): Float {
    var progress by remember { mutableStateOf(0f) }
    val latestPlayer by rememberUpdatedState(playerState)
    LaunchedEffect(active, startMs, endMs, offsetMs, playerState.isPlaying) {
        if (!active) {
            progress = 0f
            return@LaunchedEffect
        }
        while (true) {
            val p = latestPlayer
            val now = SystemClock.elapsedRealtime()
            val pos = LyricsSync.estimatedPosition(
                positionMs = p.positionMs,
                isPlaying = p.isPlaying,
                updatedAtElapsedMs = p.positionUpdatedAtMs,
                nowElapsedMs = now,
                durationMs = p.durationMs,
            )
            progress = KaraokeTiming.progress(pos, offsetMs, startMs, endMs)
            if (p.isPlaying) withFrameMillis { } else delay(120L)
        }
    }
    return progress
}

/**
 * 逐句对齐的紧凑控制条：贴在屏幕底部的一条胶囊，只含「开始 / −0.1 / +0.1」三个按钮。
 */
@Composable
private fun AlignControls(
    hasTarget: Boolean,
    onStart: () -> Unit,
    onAdjust: (Long) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 4.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        if (hasTarget) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Panel.copy(alpha = 0.95f))
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PillButton(
                    text = "开始",
                    onClick = onStart,
                    containerColor = Primary,
                    contentColor = OnPrimary,
                    horizontalPadding = 16.dp,
                    verticalPadding = 6.dp,
                )
                OffsetStepButton("−0.1", size = 32.dp, onClick = { onAdjust(-LyricsSync.STEP_FINE_MS) })
                OffsetStepButton("+0.1", size = 32.dp, onClick = { onAdjust(LyricsSync.STEP_FINE_MS) })
            }
        } else {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Panel.copy(alpha = 0.95f))
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            ) {
                Text(
                    text = "点选一句要校准的歌词",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * 歌词版本列表：同一首歌匹配到的本地文件 / 内嵌 / LRCLIB / 网易云候选，点一个即可切换。
 */
@Composable
private fun VersionSheet(
    versions: List<LyricsVersion>,
    selectedKey: String,
    cachedCount: Int,
    onClearCache: () -> Unit,
    canGrantPublic: Boolean,
    onGrantPublic: () -> Unit,
    onSelect: (String) -> Unit,
    onClose: () -> Unit,
) {
    val sheetState = rememberScalingLazyListState()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Scrim),
    ) {
        ScalingLazyColumn(
            state = sheetState,
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item(key = "sheet-title") {
                Text(
                    text = "选择歌词版本",
                    style = MaterialTheme.typography.titleSmall,
                    color = Primary,
                )
            }
            items(count = versions.size, key = { "version-$it" }) { index ->
                val v = versions[index]
                val selected = v.key == selectedKey
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (selected) PrimaryContainer else PanelHigh)
                        .clickable(role = Role.Button) { onSelect(v.key) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = v.label,
                            style = if (selected) {
                                MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                            } else {
                                MaterialTheme.typography.labelMedium
                            },
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (selected) {
                            Text(
                                text = "当前使用",
                                style = MaterialTheme.typography.labelSmall,
                                color = Primary,
                            )
                        }
                    }
                }
            }
            item(key = "sheet-cache") {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(top = 6.dp),
                ) {
                    Text(
                        text = if (cachedCount > 0) {
                            "已缓存 $cachedCount 首歌词 · 断网也能看"
                        } else {
                            "识别到的歌词会自动缓存到手表"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = Muted,
                        textAlign = TextAlign.Center,
                    )
                    if (cachedCount > 0) {
                        Spacer(Modifier.height(3.dp))
                        PillButton(
                            text = "清除歌词缓存",
                            onClick = onClearCache,
                            containerColor = Panel,
                            contentColor = Color.White,
                            horizontalPadding = 10.dp,
                            verticalPadding = 5.dp,
                        )
                    }
                }
            }
            if (canGrantPublic) {
                item(key = "sheet-grant") {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(top = 6.dp),
                    ) {
                        PillButton(
                            text = "读取音乐文件夹里的歌词",
                            onClick = onGrantPublic,
                            containerColor = PanelHigh,
                            contentColor = Primary,
                            horizontalPadding = 10.dp,
                            verticalPadding = 5.dp,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = "和歌曲放一起的同名 .lrc 需要开启「所有文件访问」权限",
                            style = MaterialTheme.typography.labelSmall,
                            color = Muted,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                        )
                    }
                }
            }
            item(key = "sheet-cancel") {
                PillButton(
                    text = "取消",
                    onClick = onClose,
                    modifier = Modifier.padding(top = 4.dp),
                    containerColor = Panel,
                    contentColor = Color.White,
                )
            }
        }
    }
}

/**
 * 歌词校正面板：以 0.5 秒步长微调歌词相对音乐的偏移，实时显示校正后高亮的歌词行。
 */
@Composable
private fun LyricsOffsetPanel(
    offsetMs: Long,
    currentLine: String?,
    onAdjust: (Long) -> Unit,
    onReset: () -> Unit,
    onClose: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Scrim),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "歌词校正",
                style = MaterialTheme.typography.labelMedium,
                color = Primary,
            )
            Text(
                text = LyricsSync.formatOffset(offsetMs),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
            )
            Text(
                text = currentLine ?: "等待歌词…",
                style = MaterialTheme.typography.bodySmall,
                color = Primary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OffsetStepButton("−0.5", onClick = { onAdjust(-LyricsSync.STEP_COARSE_MS) })
                OffsetStepButton("−0.1", onClick = { onAdjust(-LyricsSync.STEP_FINE_MS) })
                OffsetStepButton("+0.1", onClick = { onAdjust(LyricsSync.STEP_FINE_MS) })
                OffsetStepButton("+0.5", onClick = { onAdjust(LyricsSync.STEP_COARSE_MS) })
            }
            Text(
                text = "歌词比声音快 → 点 + 延后；比声音慢 → 点 − 提前。每步 0.1 秒，按歌曲记住。",
                style = MaterialTheme.typography.labelSmall,
                color = Muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PillButton(
                    text = "重置",
                    onClick = onReset,
                    containerColor = Panel,
                    contentColor = Color.White,
                )
                PillButton(
                    text = "完成",
                    onClick = onClose,
                    containerColor = Primary,
                    contentColor = OnPrimary,
                )
            }
        }
    }
}

@Composable
private fun OffsetStepButton(label: String, size: Dp = 36.dp, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Panel)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            maxLines = 1,
        )
    }
}

/**
 * 一行歌词：没有背景框、没有边框。
 * - 当前句：底层是暗色未唱部分，上层是亮紫色已唱部分，按 [karaokeProgress] 从左到右裁切 → 逐字涂色效果
 * - 已唱过的句子变淡，未唱的句子稍亮
 */
@Composable
private fun LyricLineItem(
    text: String,
    clickable: Boolean,
    isCurrent: Boolean,
    isPast: Boolean,
    isTranslation: Boolean,
    selected: Boolean,
    aligning: Boolean,
    karaokeWindow: Pair<Long, Long>?,
    playerState: PlayerUiState,
    offsetMs: Long,
    onClick: () -> Unit,
) {
    val active = isCurrent
    val karaokeProgress = rememberKaraokeProgress(
        active = active && !aligning && karaokeWindow != null,
        startMs = karaokeWindow?.first ?: 0L,
        endMs = karaokeWindow?.second ?: 0L,
        playerState = playerState,
        offsetMs = offsetMs,
    )
    val color = when {
        selected -> Tertiary
        active -> Color.Transparent // 当前句用双层文本绘制
        aligning -> Color.White.copy(alpha = 0.72f)
        isTranslation -> Color.White.copy(alpha = 0.55f) // 同时间戳的翻译行：静态译文
        isPast -> Color.White.copy(alpha = 0.26f)
        else -> Color.White.copy(alpha = 0.46f)
    }
    val textStyle = if (active || selected) {
        MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
    } else {
        MaterialTheme.typography.bodySmall
    }
    val verticalPadding by animateDpAsState(
        targetValue = if (active || selected) 6.dp else 3.dp,
        animationSpec = tween(160),
        label = "lyric-padding",
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clickable(enabled = clickable, role = Role.Button, onClick = onClick)
            .padding(vertical = verticalPadding),
        contentAlignment = Alignment.Center,
    ) {
        if (active) {
            // 逐字点亮（不是整行一根线扫过去）：按进度算出已经唱到第几个字，已唱的字直接变成高亮色，
            // 正在唱的那一个字按比例从底色渐变到高亮色，还没唱到的字保持底色；换行时也按阅读顺序逐字变。
            val fillColor = if (selected) Tertiary else Primary
            val baseColor = Color.White.copy(alpha = 0.35f)
            val charCount = text.length
            val exact = karaokeProgress.coerceIn(0f, 1f) * charCount
            val coloredCount = floor(exact).toInt()
            val currentFrac = (exact - coloredCount).coerceIn(0f, 1f)
            val annotated = remember(text, coloredCount, currentFrac, fillColor, baseColor) {
                buildAnnotatedString {
                    for (i in text.indices) {
                        val color = when {
                            i < coloredCount -> fillColor
                            i == coloredCount && currentFrac > 0f -> lerp(baseColor, fillColor, currentFrac)
                            else -> baseColor
                        }
                        withStyle(SpanStyle(color = color)) { append(text[i]) }
                    }
                }
            }
            Text(
                text = annotated,
                style = textStyle,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            Text(
                text = text,
                style = textStyle,
                color = color,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun sourceLabel(lyrics: Lyrics): String {
    val name = when (lyrics.source) {
        LyricsSource.LOCAL_FILE -> "本地歌词"
        LyricsSource.EMBEDDED -> "音频内嵌歌词"
        LyricsSource.LRCLIB -> "LRCLIB 识别"
        LyricsSource.NETEASE -> "网易云识别"
    }
    return if (lyrics.synced) "$name · 逐句同步" else "$name · 纯文本"
}
