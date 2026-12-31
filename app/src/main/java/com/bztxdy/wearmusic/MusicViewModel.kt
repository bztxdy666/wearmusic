package com.bztxdy.wearmusic

import android.app.Application
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bztxdy.wearmusic.data.MusicRepository
import com.bztxdy.wearmusic.data.Song
import com.bztxdy.wearmusic.playback.PlayerConnection
import com.bztxdy.wearmusic.playback.PlayerUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class MusicViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = MusicRepository(application)
    private val connection = PlayerConnection(application)

    val playerState: StateFlow<PlayerUiState> = connection.state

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

    override fun onCleared() {
        connection.release()
        super.onCleared()
    }
}
