package com.bztxdy.wearmusic.ui

import com.bztxdy.wearmusic.data.Lyrics
import com.bztxdy.wearmusic.data.LyricsVersion

/**
 * 歌词页状态。
 */
sealed interface LyricsUiState {
    data object Idle : LyricsUiState
    data object Loading : LyricsUiState

    /**
     * @param lyrics 当前使用的歌词
     * @param versions 这首歌匹配到的全部候选版本（本地 / 内嵌 / LRCLIB / 网易云），可在歌词页「换版本」
     * @param selectedKey 当前使用的版本 key（对应 [LyricsVersion.key]）
     */
    data class Loaded(
        val lyrics: Lyrics,
        val versions: List<LyricsVersion> = emptyList(),
        val selectedKey: String = "",
    ) : LyricsUiState

    data class NotFound(val message: String) : LyricsUiState
}
