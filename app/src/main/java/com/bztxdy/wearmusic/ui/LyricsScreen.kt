package com.bztxdy.wearmusic.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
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
import com.bztxdy.wearmusic.data.LyricLine
import com.bztxdy.wearmusic.data.Lyrics
import com.bztxdy.wearmusic.data.LyricsSource
import com.bztxdy.wearmusic.data.LyricsVersion
import com.bztxdy.wearmusic.lyrics.LyricsSync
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

/** 歌词列表前面固定有「标题栏 + 来源标签」两项，用于计算自动滚动目标。 */
private const val LYRICS_HEADER_ITEMS = 2

/** 对齐模式下「点选句子」时自动跳到该句开口前这么久，方便直接预听。 */
private const val ALIGN_PREROLL_MS = 3_000L

/**
 * 歌词页：逐句高亮当前歌词并自动滚动；点按任意一句可跳到该时间点。
 * - 来源行右侧「换版本」：同一首歌匹配到多个歌词版本时（本地 / 内嵌 / LRCLIB / 网易云）可手动切换并记住
 * - 右上角「对准」进入逐句对齐：点选一句（自动跳到句前 3 秒）→ 开唱时按「开始」一步算出偏移
 * - 右上角「校正」：手动 ±0.1 / ±0.5 秒微调
 */
@Composable
fun LyricsScreen(
    state: LyricsUiState,
    playerState: PlayerUiState,
    offsetMs: Long,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onSeek: (Long) -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onResetOffset: () -> Unit,
    onAlignToLine: (Long) -> Unit,
    onSelectVersion: (String) -> Unit,
) {
    val listState = rememberScalingLazyListState()
    var showAdjuster by remember { mutableStateOf(false) }
    var alignMode by remember { mutableStateOf(false) }
    var selectedIndex by remember { mutableStateOf(-1) }
    var showVersions by remember { mutableStateOf(false) }
    val lyrics = (state as? LyricsUiState.Loaded)?.lyrics
    val synced = lyrics?.synced == true
    val currentLineIndex = if (lyrics != null && synced) {
        LyricsSync.indexAt(lyrics, playerState.positionMs, offsetMs)
    } else {
        -1
    }

    // 切歌/切歌词版本/歌词变了：退出对齐模式并清空选中
    LaunchedEffect(lyrics) {
        alignMode = false
        selectedIndex = -1
    }
    BackHandler(enabled = showVersions) { showVersions = false }
    BackHandler(enabled = alignMode) { alignMode = false }
    BackHandler(enabled = showAdjuster) { showAdjuster = false }

    // 当前行变化时自动滚动到屏幕中央（对齐模式下不自动滚动，避免把用户选中的句子滚走）
    LaunchedEffect(currentLineIndex, lyrics, alignMode) {
        if (!alignMode && lyrics != null && lyrics.synced && currentLineIndex >= 0) {
            listState.animateScrollToItem(currentLineIndex + LYRICS_HEADER_ITEMS)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        ScreenScaffold(scrollState = listState) { contentPadding ->
            ScalingLazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                contentPadding = contentPadding,
                verticalArrangement = Arrangement.spacedBy(4.dp),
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
                                    selectedIndex = currentLineIndex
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
                                text = "已自动查找：本地 lyrics 目录 → 音频内嵌歌词 → LRCLIB → 网易云音乐，都没匹配到。也可以把同名 .lrc 放到手表的 lyrics 目录（见 README）。",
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
                                if (state.versions.size > 1 && !alignMode) {
                                    Spacer(Modifier.width(4.dp))
                                    PillButton(
                                        text = "换版本 ${state.versions.size}",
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
                            LyricLineItem(
                                line = line,
                                synced = state.lyrics.synced,
                                isCurrent = state.lyrics.synced && index == currentLineIndex,
                                isPast = state.lyrics.synced && currentLineIndex >= 0 && index < currentLineIndex,
                                selected = alignMode && index == selectedIndex,
                                aligning = alignMode,
                                onClick = {
                                    if (alignMode) {
                                        val time = line.timeMs
                                        if (time != null) {
                                            selectedIndex = index
                                            // 选句后直接把音乐带到这句开口前 3 秒，方便马上预听
                                            onSeek((time + offsetMs - ALIGN_PREROLL_MS).coerceAtLeast(0L))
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
 * 逐句对齐的紧凑控制条：贴在屏幕底部的一条胶囊，只含「开始 / −0.1 / +0.1」三个按钮。
 * 操作：点选一句（自动跳到句前 3 秒）→ 等唱到开口时按「开始」→ 偏移立即生效并保存；偏早按 −0.1，偏晚按 +0.1。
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
 * 歌词校正面板：以 0.1 秒步长微调歌词相对音乐的偏移，实时显示校正后高亮的歌词行。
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

@Composable
private fun LyricLineItem(
    line: LyricLine,
    synced: Boolean,
    isCurrent: Boolean,
    isPast: Boolean,
    selected: Boolean,
    aligning: Boolean,
    onClick: () -> Unit,
) {
    val clickable = synced && line.timeMs != null
    val active = synced && isCurrent
    val shape = RoundedCornerShape(18.dp)
    // 当前句：白色粗体大字 + 紫色高亮底块（带过渡动画）；对齐模式下选中的目标句带粉色描边
    val highlight by animateColorAsState(
        targetValue = if (active) PrimaryContainer.copy(alpha = 0.95f) else Color.Transparent,
        animationSpec = tween(200),
        label = "lyric-highlight",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) Tertiary else Color.Transparent,
        animationSpec = tween(150),
        label = "lyric-select-border",
    )
    val verticalPadding by animateDpAsState(
        targetValue = if (active || selected) 8.dp else 4.dp,
        animationSpec = tween(200),
        label = "lyric-padding",
    )
    val color = when {
        selected -> Color.White
        !synced -> Color.White.copy(alpha = 0.92f)
        active -> Color.White
        aligning -> Color.White.copy(alpha = 0.72f)
        isPast -> Color.White.copy(alpha = 0.28f)
        else -> Color.White.copy(alpha = 0.42f)
    }
    val textStyle = if (active || selected) {
        MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
    } else {
        MaterialTheme.typography.bodySmall
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .clip(shape)
                .background(highlight)
                .border(width = 2.dp, color = borderColor, shape = shape)
                .clickable(enabled = clickable, role = Role.Button, onClick = onClick)
                .padding(horizontal = 12.dp, vertical = verticalPadding),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = line.text,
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
