package com.bztxdy.wearmusic.ui

/**
 * 歌词页状态。
 */
sealed interface LyricsUiState {
    data object Idle : LyricsUiState
    data object Loading : LyricsUiState
    data class Loaded(val lyrics: com.bztxdy.wearmusic.data.Lyrics) : LyricsUiState
    data class NotFound(val message: String) : LyricsUiState
}
