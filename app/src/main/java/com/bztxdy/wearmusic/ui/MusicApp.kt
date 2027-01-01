package com.bztxdy.wearmusic.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material3.AppScaffold
import com.bztxdy.wearmusic.MusicViewModel
import com.bztxdy.wearmusic.data.MusicRepository
import com.bztxdy.wearmusic.ui.components.ExpressiveBackground
import com.bztxdy.wearmusic.ui.theme.Ink

// 顺序决定过渡动画方向：ordinal 变大 = 前进（从右滑入），变小 = 返回（向右滑出）
private enum class Screen { LIST, SEARCH, STATS, TRANSFER, PLAYER, LYRICS }

/**
 * 应用根界面：权限门禁 + 列表页 / 播放页切换。
 */
@Composable
fun MusicApp(viewModel: MusicViewModel) {
    val context = LocalContext.current
    var hasPermission by remember { mutableStateOf(MusicRepository.hasAudioPermission(context)) }
    var permissionDenied by rememberSaveable { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val audioGranted = result[MusicRepository.requiredAudioPermission()]
            ?: MusicRepository.hasAudioPermission(context)
        permissionDenied = !audioGranted
        hasPermission = audioGranted
    }

    fun requestPermissions() {
        val permissions = buildList {
            add(MusicRepository.requiredAudioPermission())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        permissionLauncher.launch(permissions.toTypedArray())
    }

    // 用户可能去系统设置里授权后返回，每次回到前台都重新检查
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasPermission = MusicRepository.hasAudioPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val songs by viewModel.songs.collectAsStateWithLifecycle()
    val loading by viewModel.loading.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val playerState by viewModel.playerState.collectAsStateWithLifecycle()
    val lyricsState by viewModel.lyricsState.collectAsStateWithLifecycle()
    val lyricsOffsetMs by viewModel.lyricsOffsetMs.collectAsStateWithLifecycle()
    val volume by viewModel.volume.collectAsStateWithLifecycle()
    val customSleepMinutes by viewModel.customSleepMinutes.collectAsStateWithLifecycle()
    val listenStats by viewModel.listenStats.collectAsStateWithLifecycle()
    val lyricsCacheCount by viewModel.lyricsCacheCount.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val hidden by viewModel.hidden.collectAsStateWithLifecycle()
    val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
    val transferState by viewModel.transferState.collectAsStateWithLifecycle()

    var screen by rememberSaveable { mutableStateOf(Screen.LIST) }

    LaunchedEffect(hasPermission) {
        if (hasPermission) viewModel.refresh()
    }

    if (!hasPermission) {
        AppScaffold(containerColor = Ink) {
            Box(modifier = Modifier.fillMaxSize()) {
                ExpressiveBackground(Modifier.matchParentSize())
                PermissionScreen(
                    denied = permissionDenied,
                    onRequest = ::requestPermissions,
                )
            }
        }
        return
    }

    AppScaffold(containerColor = Ink) {
        Box(modifier = Modifier.fillMaxSize()) {
            ExpressiveBackground(Modifier.matchParentSize())
            // 歌词页/播放页压暗背景，避免紫色方块抢注意力
            val bgVeil = when (screen) {
                Screen.LYRICS -> 0.82f
                Screen.PLAYER -> 0.35f
                else -> 0.12f
            }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Ink.copy(alpha = bgVeil)),
            )
            // 页面切换过渡动画：前进从右滑入、返回向右滑出
            AnimatedContent(
                targetState = screen,
                modifier = Modifier.matchParentSize(),
                transitionSpec = {
                    val forward = targetState.ordinal > initialState.ordinal
                    if (forward) {
                        (slideInHorizontally(tween(240)) { it } + fadeIn(tween(200))) togetherWith
                            (slideOutHorizontally(tween(240)) { -it / 5 } + fadeOut(tween(200)))
                    } else {
                        (slideInHorizontally(tween(240)) { -it / 5 } + fadeIn(tween(200))) togetherWith
                            (slideOutHorizontally(tween(240)) { it } + fadeOut(tween(200)))
                    }
                },
                label = "screen-transition",
            ) { target ->
                when (target) {
                    Screen.LYRICS -> {
                        BackHandler { screen = Screen.PLAYER }
                        // 进入歌词页或切歌时自动识别歌词
                        LaunchedEffect(playerState.currentMediaId) { viewModel.loadLyrics() }
                        LyricsScreen(
                            state = lyricsState,
                            playerState = playerState,
                            offsetMs = lyricsOffsetMs,
                            cachedCount = lyricsCacheCount,
                            onClearCache = viewModel::clearLyricsCache,
                            onBack = { screen = Screen.PLAYER },
                            onRetry = { viewModel.loadLyrics(forceRefresh = true) },
                            onSeek = viewModel::seekTo,
                            onAdjustOffset = viewModel::adjustLyricsOffset,
                            onResetOffset = viewModel::resetLyricsOffset,
                            onAlignToLine = viewModel::alignLyricsToLine,
                            onSelectVersion = viewModel::selectLyricsVersion,
                        )
                    }

                    Screen.PLAYER -> {
                        BackHandler { screen = Screen.LIST }
                        PlayerScreen(
                            state = playerState,
                            albumId = playerState.albumId.takeIf { it > 0L }
                                ?: songs.firstOrNull { it.mediaId == playerState.currentMediaId }?.albumId
                                ?: 0L,
                            volume = volume,
                            isFavorite = playerState.currentMediaId?.let { it in favorites } == true,
                            onToggleFavorite = {
                                playerState.currentMediaId?.let(viewModel::toggleFavorite)
                            },
                            onBack = { screen = Screen.LIST },
                            onTogglePlay = viewModel::togglePlayPause,
                            onPrevious = viewModel::previous,
                            onNext = viewModel::next,
                            onSeek = viewModel::seekTo,
                            onSeekBy = viewModel::seekBy,
                            onToggleShuffle = viewModel::toggleShuffle,
                            onCycleRepeat = viewModel::cycleRepeat,
                            onOpenLyrics = { screen = Screen.LYRICS },
                            onRefreshVolume = viewModel::refreshVolume,
                            onAdjustVolume = viewModel::adjustVolume,
                            onSetVolume = viewModel::setVolume,
                            onSetSleepTimerMinutes = viewModel::setSleepTimerMinutes,
                            onSetSleepTimerEndOfTrack = viewModel::setSleepTimerEndOfTrack,
                            onClearSleepTimer = viewModel::clearSleepTimer,
                            customSleepMinutes = customSleepMinutes,
                            onSetSleepTimerCustomMinutes = viewModel::setSleepTimerCustomMinutes,
                            loadAlbumArt = viewModel::albumArt,
                        )
                    }

                    Screen.STATS -> {
                        StatsScreen(stats = listenStats, onBack = { screen = Screen.LIST })
                    }

                    Screen.TRANSFER -> {
                        TransferScreen(
                            state = transferState,
                            onBack = { screen = Screen.LIST },
                            onStart = viewModel::startTransferServer,
                            onStop = viewModel::stopTransferServer,
                            onRestart = viewModel::restartTransferServer,
                        )
                    }

                    Screen.SEARCH -> {
                        SearchScreen(
                            songs = songs,
                            playerState = playerState,
                            favorites = favorites,
                            recentSearches = recentSearches,
                            onAddRecentSearch = viewModel::addRecentSearch,
                            onClearRecentSearches = viewModel::clearRecentSearches,
                            onBack = { screen = Screen.LIST },
                            onSongClick = { song ->
                                viewModel.play(song)
                                screen = Screen.PLAYER
                            },
                            loadAlbumArt = viewModel::albumArt,
                        )
                    }

                    Screen.LIST -> {
                        SongListScreen(
                            songs = songs,
                            loading = loading,
                            error = error,
                            playerState = playerState,
                            favorites = favorites,
                            hiddenCount = hidden.size,
                            onSongClick = { song ->
                                viewModel.play(song)
                                screen = Screen.PLAYER
                            },
                            onRefresh = viewModel::refresh,
                            onOpenPlayer = { screen = Screen.PLAYER },
                            onOpenStats = { screen = Screen.STATS },
                            onOpenSearch = { screen = Screen.SEARCH },
                            onOpenTransfer = { screen = Screen.TRANSFER },
                            onRemoveSong = viewModel::removeSongFromList,
                            onRestoreHidden = viewModel::restoreHiddenSongs,
                            onExit = { (context as? android.app.Activity)?.finish() },
                            loadAlbumArt = viewModel::albumArt,
                        )
                    }
                }
            }
        }
    }
}
