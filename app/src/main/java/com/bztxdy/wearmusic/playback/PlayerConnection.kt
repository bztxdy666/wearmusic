package com.bztxdy.wearmusic.playback

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.bztxdy.wearmusic.data.Song
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 界面与 [PlaybackService] 之间的桥梁：
 * 通过 MediaController 发送播放指令，并把播放器状态汇聚成 [PlayerUiState]。
 */
class PlayerConnection(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var pendingPlay: Pair<List<Song>, Int>? = null
    private var positionJob: Job? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            publishState()
        }
    }

    /** 监听 session extras（睡眠定时器状态变化时服务会更新 extras）。 */
    private val sessionListener = object : MediaController.Listener {
        override fun onExtrasChanged(controller: MediaController, extras: Bundle) {
            publishState()
        }
    }

    /** 绑定播放服务。重复调用无副作用。 */
    fun connect() {
        if (controller != null || controllerFuture != null) return

        val token = SessionToken(
            appContext,
            ComponentName(appContext, PlaybackService::class.java),
        )
        val future = MediaController.Builder(appContext, token)
            .setListener(sessionListener)
            .buildAsync()
        controllerFuture = future
        future.addListener({
            try {
                val c = future.get()
                controller = c
                c.addListener(listener)
                pendingPlay?.let { (songs, index) ->
                    pendingPlay = null
                    play(songs, index)
                }
                publishState()
                startPositionUpdates()
            } catch (e: Exception) {
                // 服务连接失败（极少见）：清空状态，下次 connect() 可重试
                controllerFuture = null
                controller = null
                publishState()
            }
        }, ContextCompat.getMainExecutor(appContext))
    }

    fun play(songs: List<Song>, startIndex: Int) {
        if (songs.isEmpty()) return
        val c = controller
        if (c == null) {
            pendingPlay = songs to startIndex
            connect()
            return
        }
        val items: List<MediaItem> = songs.map { it.toMediaItem() }
        c.setMediaItems(items, startIndex.coerceIn(0, songs.lastIndex), 0L)
        c.prepare()
        c.play()
    }

    fun togglePlayPause() {
        val c = controller ?: return
        when {
            c.playbackState == Player.STATE_ENDED -> {
                c.seekTo(0L)
                c.prepare()
                c.play()
            }
            c.playbackState == Player.STATE_IDLE -> {
                c.prepare()
                c.play()
            }
            c.isPlaying -> c.pause()
            else -> c.play()
        }
    }

    fun next() {
        val c = controller ?: return
        if (c.mediaItemCount == 0) return
        if (c.repeatMode == Player.REPEAT_MODE_ONE) {
            // 单曲循环时手动下一首：绕过 repeat-one 找队列里的下一首
            val nextIndex = c.currentTimeline.getNextWindowIndex(
                c.currentMediaItemIndex,
                Player.REPEAT_MODE_OFF,
                c.shuffleModeEnabled,
            )
            if (nextIndex != C.INDEX_UNSET) c.seekTo(nextIndex, 0L)
        } else if (c.hasNextMediaItem()) {
            c.seekToNextMediaItem()
        }
    }

    fun previous() {
        val c = controller ?: return
        if (c.mediaItemCount == 0) return
        if (c.currentPosition > RESTART_THRESHOLD_MS) {
            c.seekTo(0L)
            return
        }
        if (c.repeatMode == Player.REPEAT_MODE_ONE) {
            val prevIndex = c.currentTimeline.getPreviousWindowIndex(
                c.currentMediaItemIndex,
                Player.REPEAT_MODE_OFF,
                c.shuffleModeEnabled,
            )
            if (prevIndex != C.INDEX_UNSET) c.seekTo(prevIndex, 0L) else c.seekTo(0L)
        } else if (c.hasPreviousMediaItem()) {
            c.seekToPreviousMediaItem()
        } else {
            c.seekTo(0L)
        }
    }

    /** 当前真实播放位置（毫秒）；未连接返回 null。用于歌词对齐这种需要即时位置的操作。 */
    fun currentPositionMs(): Long? = controller?.currentPosition?.coerceAtLeast(0L)

    fun seekTo(positionMs: Long) {
        val c = controller ?: return
        val duration = c.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: return
        val target = positionMs.coerceIn(0L, duration)
        c.seekTo(target)
        _state.value = _state.value.copy(positionMs = target, positionUpdatedAtMs = SystemClock.elapsedRealtime())
    }

    fun seekBy(deltaMs: Long) {
        val c = controller ?: return
        seekTo((c.currentPosition + deltaMs).coerceAtLeast(0L))
    }

    fun toggleShuffle() {
        val c = controller ?: return
        c.shuffleModeEnabled = !c.shuffleModeEnabled
    }

    fun cycleRepeat() {
        val c = controller ?: return
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    /** 设置 N 分钟后自动暂停播放。 */
    fun setSleepTimer(minutes: Int) {
        val c = controller ?: return
        val args = Bundle().apply {
            putInt(SleepTimer.EXTRA_MODE, SleepTimer.MODE_TIME)
            putInt(SleepTimer.EXTRA_MINUTES, minutes)
        }
        c.sendCustomCommand(SleepTimer.COMMAND, args)
    }

    /** 设置当前歌曲播完后自动暂停播放。 */
    fun setSleepTimerEndOfTrack() {
        val c = controller ?: return
        val args = Bundle().apply { putInt(SleepTimer.EXTRA_MODE, SleepTimer.MODE_END_OF_TRACK) }
        c.sendCustomCommand(SleepTimer.COMMAND, args)
    }

    /** 关闭睡眠定时器。 */
    fun clearSleepTimer() {
        val c = controller ?: return
        val args = Bundle().apply { putInt(SleepTimer.EXTRA_MODE, SleepTimer.MODE_OFF) }
        c.sendCustomCommand(SleepTimer.COMMAND, args)
    }

    fun release() {
        positionJob?.cancel()
        controller?.removeListener(listener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        controller = null
        scope.cancel()
    }

    private fun startPositionUpdates() {
        if (positionJob?.isActive == true) return
        positionJob = scope.launch {
            while (isActive) {
                val c = controller
                if (c != null) {
                    val current = _state.value
                    val position = c.currentPosition.coerceAtLeast(0L)
                    val duration = c.duration.takeIf { it != C.TIME_UNSET && it > 0L }
                        ?: current.durationMs
                    val extras = c.sessionExtras
                    val sleepMode = extras.getInt(SleepTimer.SESSION_EXTRA_MODE, SleepTimer.MODE_OFF)
                    val sleepEndAt = extras.getLong(SleepTimer.SESSION_EXTRA_END_AT, 0L)
                    if (position != current.positionMs ||
                        duration != current.durationMs ||
                        c.isPlaying != current.isPlaying ||
                        sleepMode != current.sleepTimerMode ||
                        sleepEndAt != current.sleepTimerEndAtElapsedMs
                    ) {
                        _state.value = current.copy(
                            positionMs = position,
                            positionUpdatedAtMs = SystemClock.elapsedRealtime(),
                            durationMs = duration,
                            isPlaying = c.isPlaying,
                            sleepTimerMode = sleepMode,
                            sleepTimerEndAtElapsedMs = sleepEndAt,
                        )
                    }
                }
                delay(if (controller?.isPlaying == true) 500L else 1000L)
            }
        }
    }

    private fun publishState() {
        val c = controller
        if (c == null) {
            _state.value = _state.value.copy(connected = false)
            return
        }
        val item = c.currentMediaItem
        val metadata = item?.mediaMetadata
        val duration = c.duration.takeIf { it != C.TIME_UNSET && it > 0L }
            ?: metadata?.extras?.getLong(EXTRA_DURATION_MS, 0L)
            ?: 0L
        val albumId = metadata?.extras?.getLong(EXTRA_ALBUM_ID, 0L) ?: 0L
        val extras = c.sessionExtras
        _state.value = PlayerUiState(
            connected = true,
            isPlaying = c.isPlaying,
            playbackState = c.playbackState,
            currentMediaId = item?.mediaId,
            title = metadata?.title?.toString().orEmpty(),
            artist = metadata?.artist?.toString().orEmpty(),
            albumId = albumId,
            durationMs = duration,
            positionMs = c.currentPosition.coerceAtLeast(0L),
            positionUpdatedAtMs = SystemClock.elapsedRealtime(),
            shuffleEnabled = c.shuffleModeEnabled,
            repeatMode = c.repeatMode,
            hasNext = c.hasNextMediaItem(),
            hasPrevious = c.hasPreviousMediaItem(),
            sleepTimerMode = extras.getInt(SleepTimer.SESSION_EXTRA_MODE, SleepTimer.MODE_OFF),
            sleepTimerEndAtElapsedMs = extras.getLong(SleepTimer.SESSION_EXTRA_END_AT, 0L),
        )
    }

    private companion object {
        const val RESTART_THRESHOLD_MS = 3_000L
    }
}
