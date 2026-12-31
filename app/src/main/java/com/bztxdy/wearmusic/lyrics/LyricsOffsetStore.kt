package com.bztxdy.wearmusic.lyrics

import android.content.Context

/**
 * 按歌曲持久化歌词校正偏移（SharedPreferences），卸载前一直生效。
 */
class LyricsOffsetStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun get(songKey: String): Long = prefs.getLong(songKey, 0L)

    fun set(songKey: String, offsetMs: Long) {
        val editor = prefs.edit()
        if (offsetMs == 0L) editor.remove(songKey) else editor.putLong(songKey, offsetMs)
        editor.apply()
    }

    private companion object {
        const val PREFS_NAME = "lyrics_offsets"
    }
}
