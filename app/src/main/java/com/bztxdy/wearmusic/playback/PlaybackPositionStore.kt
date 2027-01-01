package com.bztxdy.wearmusic.playback

import android.content.Context

/**
 * 断点续播：记住最后一首正在播放的歌以及播放位置（SharedPreferences 持久化）。
 * 应用或后台播放服务被系统回收后重新启动时，回到这首歌的暂停状态等待继续播放。
 */
class PlaybackPositionStore(context: Context) {

    data class Saved(
        val mediaId: String,
        val positionMs: Long,
        val durationMs: Long,
        val savedAtWallMs: Long,
    )

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun save(mediaId: String, positionMs: Long, durationMs: Long) {
        if (mediaId.isBlank()) return
        prefs.edit()
            .putString(KEY_MEDIA_ID, mediaId)
            .putLong(KEY_POSITION, positionMs.coerceAtLeast(0L))
            .putLong(KEY_DURATION, durationMs.coerceAtLeast(0L))
            .putLong(KEY_SAVED_AT, System.currentTimeMillis())
            .apply()
    }

    fun load(): Saved? {
        val mediaId = prefs.getString(KEY_MEDIA_ID, null) ?: return null
        if (mediaId.isBlank()) return null
        return Saved(
            mediaId = mediaId,
            positionMs = prefs.getLong(KEY_POSITION, 0L),
            durationMs = prefs.getLong(KEY_DURATION, 0L),
            savedAtWallMs = prefs.getLong(KEY_SAVED_AT, 0L),
        )
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val PREFS_NAME = "playback_position"
        private const val KEY_MEDIA_ID = "media_id"
        private const val KEY_POSITION = "position_ms"
        private const val KEY_DURATION = "duration_ms"
        private const val KEY_SAVED_AT = "saved_at_wall_ms"

        /** 距离歌曲结尾不到 3 秒（已经听完了）就从 0 开始，否则回到保存的位置。 */
        fun resumePositionMs(positionMs: Long, durationMs: Long): Long {
            if (positionMs <= 0L) return 0L
            if (durationMs > 0L && positionMs >= durationMs - 3_000L) return 0L
            return positionMs.coerceAtLeast(0L)
        }
    }
}
