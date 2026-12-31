package com.bztxdy.wearmusic.playback

import androidx.media3.common.Player

/**
 * 播放器对外暴露的界面状态快照。
 */
data class PlayerUiState(
    val connected: Boolean = false,
    val isPlaying: Boolean = false,
    val playbackState: Int = Player.STATE_IDLE,
    val currentMediaId: String? = null,
    val title: String = "",
    val artist: String = "",
    val albumId: Long = 0L,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    /** [positionMs] 采样时的 SystemClock.elapsedRealtime()，用于播放中平滑推算实时位置（逐字歌词涂色）。 */
    val positionUpdatedAtMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false,
    /** 睡眠定时器模式：见 [SleepTimer.MODE_OFF] / [SleepTimer.MODE_TIME] / [SleepTimer.MODE_END_OF_TRACK] */
    val sleepTimerMode: Int = SleepTimer.MODE_OFF,
    /** 定时结束时刻（SystemClock.elapsedRealtime 时间基准），仅 [SleepTimer.MODE_TIME] 有意义 */
    val sleepTimerEndAtElapsedMs: Long = 0L,
)

/** MediaItem extras 中保存歌曲时长的 key（控制器侧拿不到 duration 时作为兜底）。 */
const val EXTRA_DURATION_MS = "com.bztxdy.wearmusic.EXTRA_DURATION_MS"

/** MediaItem extras 中保存专辑 id 的 key，用于在播放页加载封面。 */
const val EXTRA_ALBUM_ID = "com.bztxdy.wearmusic.EXTRA_ALBUM_ID"
