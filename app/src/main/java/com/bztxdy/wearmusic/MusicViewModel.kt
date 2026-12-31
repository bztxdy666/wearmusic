package com.bztxdy.wearmusic

import android.app.Application
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bztxdy.wearmusic.data.MusicRepository
import com.bztxdy.wearmusic.data.Song
import com.bztxdy.wearmusic.lyrics.LyricsOffsetStore
import com.bztxdy.wearmusic.lyrics.LyricsRepository
import com.bztxdy.wearmusic.lyrics.LyricsSync
import com.bztxdy.wearmusic.playback.PlayerConnection
import com.bztxdy.wearmusic.playback.PlayerUiState
import com.bztxdy.wearmusic.ui.LyricsUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class MusicViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = MusicRepository(application)
    private val lyricsRepository = LyricsRepository(application)
    private val lyricsOffsetStore = LyricsOffsetStore(application)
    private val connection = PlayerConnection(application)

    val playerState: StateFlow<PlayerUiState> = connection.state

    private val _lyricsState = MutableStateFlow<LyricsUiState>(LyricsUiState.Idle)
    val lyricsState: StateFlow<LyricsUiState> = _lyricsState.asStateFlow()

    /** 当前歌曲的歌词校正偏移（毫秒，正数 = 歌词延后显示），按歌曲持久化。 */
    private val _lyricsOffsetMs = MutableStateFlow(0L)
    val lyricsOffsetMs: StateFlow<Long> = _lyricsOffsetMs.asStateFlow()

    private var lyricsJob: Job? = null
    private var lyricsRequestKey: String? = null
    private var lyricsOffsetKey: String? = null

    private val _songs = MutableStateFlow<List<Song>>(emptyList())
    val songs: StateFlow<List<Song>> = _songs.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private var refreshJob: Job? = null

    init {
        connection.connect()
    }

    /** 重新扫描本地音乐。 */
    fun refresh() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            _loading.value = true
            runCatching { repository.loadSongs() }
                .onSuccess {
                    _songs.value = it
                    _error.value = null
                }
                .onFailure {
                    _error.value = it.message ?: "扫描本地音乐失败"
                }
            _loading.value = false
        }
    }

    /** 以当前列表为播放队列，从 [song] 开始播放。 */
    fun play(song: Song) {
        val list = _songs.value
        if (list.isEmpty()) return
        val index = list.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
        connection.play(list, index)
    }

    fun togglePlayPause() = connection.togglePlayPause()

    fun next() = connection.next()

    fun previous() = connection.previous()

    fun seekTo(positionMs: Long) = connection.seekTo(positionMs)

    fun seekBy(deltaMs: Long) = connection.seekBy(deltaMs)

    fun toggleShuffle() = connection.toggleShuffle()

    fun cycleRepeat() = connection.cycleRepeat()

    suspend fun albumArt(albumId: Long, sizePx: Int): ImageBitmap? =
        repository.loadAlbumArt(albumId, sizePx)

    /**
     * 为当前播放的歌曲识别并加载歌词：本地 LRC/文本文件 → 在线缓存 → LRCLIB 在线识别。
     * 同一首歌不会重复请求；[forceRefresh] 为 true 时忽略本地与缓存，直接重新在线识别。
     */
    fun loadLyrics(forceRefresh: Boolean = false) {
        val st = connection.state.value
        val mediaId = st.currentMediaId ?: return
        // 切歌时恢复该歌曲上次保存的校正偏移
        if (lyricsOffsetKey != mediaId) {
            lyricsOffsetKey = mediaId
            _lyricsOffsetMs.value = lyricsOffsetStore.get(mediaId)
        }
        val requestKey = "$mediaId|$forceRefresh"
        if (lyricsRequestKey == requestKey) return
        val song = currentSong(st, mediaId) ?: return
        lyricsRequestKey = requestKey
        lyricsJob?.cancel()
        lyricsJob = viewModelScope.launch {
            _lyricsState.value = LyricsUiState.Loading
            val result = runCatching { lyricsRepository.loadLyrics(song, forceRefresh) }
            val lyrics = result.getOrNull()
            _lyricsState.value = when {
                result.isFailure -> LyricsUiState.NotFound(
                    "歌词识别失败：${result.exceptionOrNull()?.message ?: "网络不可用"}",
                )
                lyrics == null -> LyricsUiState.NotFound("没有找到这首歌的歌词")
                else -> LyricsUiState.Loaded(lyrics)
            }
            // 记住已完成，避免回到歌词页时重复请求（用户仍可点「重新识别」）
            lyricsRequestKey = "$mediaId|false"
        }
    }

    /** 微调当前歌曲的歌词偏移：[deltaMs] 正数延后歌词，负数提前歌词，立即生效并保存。 */
    fun adjustLyricsOffset(deltaMs: Long) {
        val mediaId = connection.state.value.currentMediaId ?: return
        val updated = LyricsSync.clamp(_lyricsOffsetMs.value + deltaMs)
        if (updated == _lyricsOffsetMs.value) return
        _lyricsOffsetMs.value = updated
        lyricsOffsetStore.set(mediaId, updated)
    }

    /** 清除当前歌曲的歌词校正偏移。 */
    fun resetLyricsOffset() {
        val mediaId = connection.state.value.currentMediaId ?: return
        if (_lyricsOffsetMs.value == 0L) return
        _lyricsOffsetMs.value = 0L
        lyricsOffsetStore.set(mediaId, 0L)
    }

    private fun currentSong(st: PlayerUiState, mediaId: String): Song? {
        _songs.value.firstOrNull { it.mediaId == mediaId }?.let { return it }
        if (st.title.isBlank()) return null
        // 列表尚未就绪时用播放器元数据兜底
        return Song(
            id = mediaId.hashCode().toLong(),
            title = st.title,
            artist = st.artist,
            album = "",
            albumId = st.albumId,
            durationMs = st.durationMs,
            uri = Uri.parse(mediaId),
            fileName = "",
        )
    }

    override fun onCleared() {
        connection.release()
        super.onCleared()
    }
}
