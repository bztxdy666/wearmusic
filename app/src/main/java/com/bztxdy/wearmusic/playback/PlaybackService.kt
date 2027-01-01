package com.bztxdy.wearmusic.playback

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.bztxdy.wearmusic.data.LibraryStore
import com.bztxdy.wearmusic.data.MusicRepository
import com.bztxdy.wearmusic.stats.StatsStore
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/**
 * 后台播放服务：持有 ExoPlayer 与 MediaSession。
 *
 * - 退出界面后音乐继续播放，并通过系统媒体通知/媒体面板控制
 * - 处理音频焦点（来电、其他 App 播放时自动暂停）与耳机拔出
 * - 睡眠定时器：到点或播完本曲后自动暂停（在服务里计时，退出界面依然有效）
 */
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var exoPlayer: ExoPlayer? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private var sleepTimerMode = SleepTimer.MODE_OFF
    private var sleepTimerEndAtElapsed = 0L

    // 听歌统计：每 500ms 累计一次正在播放的时长；切歌/循环重播时播放次数 +1
    private val statsStore by lazy { StatsStore.get(this) }
    private var statsLastTickAt = 0L
    private var statsTrackId: String? = null
    private var statsLastPositionMs = 0L

    // 断点续播：记住最后一首歌和播放位置；服务被系统回收重启后恢复到该位置（暂停状态）
    private val positionStore by lazy { PlaybackPositionStore(this) }
    private var lastPositionSaveAt = 0L
    private val statsTicker = object : Runnable {
        override fun run() {
            val p = exoPlayer
            if (p != null) {
                val now = SystemClock.elapsedRealtime()
                val mediaId = p.currentMediaItem?.mediaId
                val playing = p.isPlaying
                val position = p.currentPosition.coerceAtLeast(0L)
                if (playing && mediaId != null) {
                    val meta = p.currentMediaItem?.mediaMetadata
                    val title = meta?.title?.toString().orEmpty()
                    val artist = meta?.artist?.toString().orEmpty()
                    val sameTrack = statsTrackId == mediaId
                    val restarted = sameTrack && statsLastPositionMs > 3_000L && position < 1_000L
                    if (!sameTrack || restarted) {
                        statsTrackId = mediaId
                        statsStore.recordPlayStart(mediaId, title, artist)
                    }
                    val delta = if (statsLastTickAt > 0L) {
                        (now - statsLastTickAt).coerceIn(0L, 1_500L)
                    } else {
                        0L
                    }
                    if (delta > 0L) statsStore.addListening(mediaId, title, artist, delta)
                    statsLastTickAt = now
                    statsLastPositionMs = position
                    // 播放中每 3 秒保存一次播放位置，进程被杀也能续播
                    if (now - lastPositionSaveAt >= 3_000L) {
                        lastPositionSaveAt = now
                        positionStore.save(
                            mediaId = mediaId,
                            positionMs = position,
                            durationMs = p.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L,
                        )
                    }
                } else {
                    statsLastTickAt = 0L
                }
            }
            mainHandler.postDelayed(this, 500L)
        }
    }

    private val sleepExpireRunnable = Runnable {
        exoPlayer?.pause()
        clearSleepTimerState()
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!isPlaying) savePlaybackPosition()
            if (!isPlaying && sleepTimerMode == SleepTimer.MODE_END_OF_TRACK) {
                val player = exoPlayer ?: return
                val duration = player.duration
                val reachedEnd = player.playbackState == Player.STATE_ENDED ||
                    (duration != C.TIME_UNSET && duration > 0L &&
                        player.currentPosition >= duration - END_OF_TRACK_SLACK_MS)
                if (reachedEnd) clearSleepTimerState()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED &&
                sleepTimerMode == SleepTimer.MODE_END_OF_TRACK
            ) {
                clearSleepTimerState()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            // 忽略还没 prepare 的恢复阶段（避免把恢复出来的进度覆盖成 0）
            if (mediaItem != null && exoPlayer?.playbackState != Player.STATE_IDLE) savePlaybackPosition()
        }
    }

    /** 保存当前播放位置（断点续播用）。 */
    private fun savePlaybackPosition() {
        val p = exoPlayer ?: return
        if (p.mediaItemCount == 0) return
        val mediaId = p.currentMediaItem?.mediaId ?: return
        val duration = p.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
        positionStore.save(mediaId, p.currentPosition.coerceAtLeast(0L), duration)
    }

    /**
     * 断点续播：服务重新创建时（进程被系统回收后重新打开应用/媒体面板）恢复上次的歌曲队列和播放位置，
     * 恢复为暂停状态，等用户点播放继续。
     */
    private fun restoreLastPlayback() {
        val saved = positionStore.load() ?: return
        val appContext = applicationContext
        Thread {
            val songs = runCatching {
                kotlinx.coroutines.runBlocking { MusicRepository(appContext).loadSongs() }
            }.getOrDefault(emptyList())
            if (songs.isEmpty()) return@Thread
            val hidden = LibraryStore.get(appContext).hidden.value
            val queue = songs.filter { it.mediaId !in hidden }
            val index = queue.indexOfFirst { it.mediaId == saved.mediaId }
            if (index < 0) return@Thread
            val resumeMs = PlaybackPositionStore.resumePositionMs(saved.positionMs, saved.durationMs)
            mainHandler.post {
                val p = exoPlayer ?: return@post
                // 已有播放内容（例如控制器已经发过播放指令）就不覆盖
                if (p.mediaItemCount > 0) return@post
                p.setMediaItems(queue.map { it.toMediaItem() }, index, resumeMs)
                p.prepare()
            }
        }.start()
    }

    override fun onCreate() {
        super.onCreate()

        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        exoPlayer = player
        player.addListener(playerListener)

        mediaSession = MediaSession.Builder(this, player)
            .setCallback(SessionCallback())
            .build()
        publishSleepTimerState()
        mainHandler.post(statsTicker)
        restoreLastPlayback()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onDestroy() {
        savePlaybackPosition()
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.removeCallbacks(statsTicker)
        exoPlayer?.removeListener(playerListener)
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        exoPlayer = null
        super.onDestroy()
    }

    // ---------------- 睡眠定时器 ----------------

    private fun startTimedSleepTimer(minutes: Int) {
        val player = exoPlayer ?: return
        mainHandler.removeCallbacks(sleepExpireRunnable)
        player.pauseAtEndOfMediaItems = false
        val delayMs = SleepTimer.minutesToMillis(minutes)
        sleepTimerMode = SleepTimer.MODE_TIME
        sleepTimerEndAtElapsed = SystemClock.elapsedRealtime() + delayMs
        mainHandler.postDelayed(sleepExpireRunnable, delayMs)
        publishSleepTimerState()
    }

    private fun startEndOfTrackSleepTimer() {
        val player = exoPlayer ?: return
        mainHandler.removeCallbacks(sleepExpireRunnable)
        sleepTimerEndAtElapsed = 0L
        sleepTimerMode = SleepTimer.MODE_END_OF_TRACK
        // ExoPlayer 自带：在每首歌结束时暂停，配合监听在暂停后恢复默认行为
        player.pauseAtEndOfMediaItems = true
        publishSleepTimerState()
    }

    private fun clearSleepTimerState() {
        mainHandler.removeCallbacks(sleepExpireRunnable)
        sleepTimerMode = SleepTimer.MODE_OFF
        sleepTimerEndAtElapsed = 0L
        exoPlayer?.pauseAtEndOfMediaItems = false
        publishSleepTimerState()
    }

    private fun publishSleepTimerState() {
        val extras = Bundle().apply {
            putInt(SleepTimer.SESSION_EXTRA_MODE, sleepTimerMode)
            putLong(SleepTimer.SESSION_EXTRA_END_AT, sleepTimerEndAtElapsed)
        }
        mediaSession?.setSessionExtras(extras)
    }

    private inner class SessionCallback : MediaSession.Callback {

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val availableSessionCommands =
                MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                    .add(SleepTimer.COMMAND)
                    .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(availableSessionCommands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction != SleepTimer.ACTION_SET) {
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED))
            }
            when (args.getInt(SleepTimer.EXTRA_MODE, SleepTimer.MODE_OFF)) {
                SleepTimer.MODE_TIME ->
                    startTimedSleepTimer(args.getInt(SleepTimer.EXTRA_MINUTES, 0))
                SleepTimer.MODE_END_OF_TRACK -> startEndOfTrackSleepTimer()
                else -> clearSleepTimerState()
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        /**
         * 控制器只传了 mediaId 时（例如蓝牙/系统媒体面板恢复播放），
         * 用 mediaId（即 content Uri）补全可播放的本地配置。
         */
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<List<MediaItem>> {
            val resolved = mediaItems.map { item ->
                if (item.localConfiguration == null && item.mediaId.isNotEmpty()) {
                    item.buildUpon().setUri(item.mediaId).build()
                } else {
                    item
                }
            }
            return Futures.immediateFuture(resolved)
        }
    }

    private companion object {
        const val END_OF_TRACK_SLACK_MS = 1_500L
    }
}
