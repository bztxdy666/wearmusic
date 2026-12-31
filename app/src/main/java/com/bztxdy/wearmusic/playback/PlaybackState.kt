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
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false,
)

/** MediaItem extras 中保存歌曲时长的 key（控制器侧拿不到 duration 时作为兜底）。 */
const val EXTRA_DURATION_MS = "com.bztxdy.wearmusic.EXTRA_DURATION_MS"

/** MediaItem extras 中保存专辑 id 的 key，用于在播放页加载封面。 */
const val EXTRA_ALBUM_ID = "com.bztxdy.wearmusic.EXTRA_ALBUM_ID"
