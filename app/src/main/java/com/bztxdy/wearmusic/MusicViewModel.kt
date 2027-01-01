package com.bztxdy.wearmusic

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bztxdy.wearmusic.data.LibraryStore
import com.bztxdy.wearmusic.data.MusicRepository
import com.bztxdy.wearmusic.data.Song
import com.bztxdy.wearmusic.lyrics.LyricsOffsetStore
import com.bztxdy.wearmusic.lyrics.LyricsLoadResult
import com.bztxdy.wearmusic.lyrics.LyricsRepository
import com.bztxdy.wearmusic.lyrics.LyricsSync
import com.bztxdy.wearmusic.playback.PlayerConnection
import com.bztxdy.wearmusic.playback.PlayerUiState
import com.bztxdy.wearmusic.playback.SleepTimer
import com.bztxdy.wearmusic.playback.SleepTimerStore
import com.bztxdy.wearmusic.playback.VolumeMath
import com.bztxdy.wearmusic.playback.VolumeUiState
import com.bztxdy.wearmusic.stats.ListenStats
import com.bztxdy.wearmusic.stats.StatsStore
import com.bztxdy.wearmusic.data.LyricsSource
import com.bztxdy.wearmusic.data.LyricsVersion
import com.bztxdy.wearmusic.transfer.TransferState
import com.bztxdy.wearmusic.transfer.WirelessTransferServer
import com.bztxdy.wearmusic.ui.LyricsUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MusicViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = MusicRepository(application)
    private val libraryStore = LibraryStore.get(application)
    private val lyricsRepository = LyricsRepository(application)
    private val lyricsOffsetStore = LyricsOffsetStore(application)
    private val connection = PlayerConnection(application)
    private val sleepTimerStore = SleepTimerStore(application)
    private val audioManager = application.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    val playerState: StateFlow<PlayerUiState> = connection.state

    /** 听歌统计（今日/本周/每首歌次数），由后台播放服务持续写入。 */
    val listenStats: StateFlow<ListenStats> = StatsStore.get(application).stats

    /** 收藏歌曲（mediaId 集合）。 */
    val favorites: StateFlow<Set<String>> = libraryStore.favorites

    /** 从列表移除（隐藏）的歌曲（mediaId 集合）。 */
    val hidden: StateFlow<Set<String>> = libraryStore.hidden

    /** 最近搜索记录（最新在前）。 */
    val recentSearches: StateFlow<List<String>> = libraryStore.recentSearches

    /** 无线传歌（局域网网页上传）服务状态。 */
    private val transferServer = WirelessTransferServer(application) { refresh() }
    val transferState: StateFlow<TransferState> = transferServer.state

    /** 已缓存歌词的歌曲数量（歌词版本面板里显示、清空缓存后刷新）。 */
    private val _lyricsCacheCount = MutableStateFlow(0)
    val lyricsCacheCount: StateFlow<Int> = _lyricsCacheCount.asStateFlow()

    /** 媒体音量（STREAM_MUSIC）状态。 */
    private val _volume = MutableStateFlow(readVolume())
    val volume: StateFlow<VolumeUiState> = _volume.asStateFlow()

    /** 音量变化广播（系统音量面板、硬件旋钮等外部调节时同步 UI）。 */
    private val volumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val stream = intent?.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, -1) ?: -1
            if (stream == AudioManager.STREAM_MUSIC) refreshVolume()
        }
    }

    private val _lyricsState = MutableStateFlow<LyricsUiState>(LyricsUiState.Idle)
    val lyricsState: StateFlow<LyricsUiState> = _lyricsState.asStateFlow()

    /** 当前歌曲的歌词校正偏移（毫秒，正数 = 歌词延后显示），按歌曲持久化。 */
    private val _lyricsOffsetMs = MutableStateFlow(0L)
    val lyricsOffsetMs: StateFlow<Long> = _lyricsOffsetMs.asStateFlow()

    /** 用户自定义的定时停止时长（分钟）；未自定义过为 null。 */
    private val _customSleepMinutes = MutableStateFlow(sleepTimerStore.getCustomMinutes())
    val customSleepMinutes: StateFlow<Int?> = _customSleepMinutes.asStateFlow()

    private var lyricsJob: Job? = null
    private var lyricsRequestKey: String? = null
    private var lyricsOffsetKey: String? = null
    private var lyricsVersionKey: String = ""
    private var lyricsEnrichJob: Job? = null

    /** 扫描到的全部歌曲（含已从列表移除的，用于「恢复已移除的 N 首」）。 */
    private val _allSongs = MutableStateFlow<List<Song>>(emptyList())

    /** 界面上展示 / 作为播放队列的歌曲：全部歌曲去掉用户从列表移除的。 */
    val songs: StateFlow<List<Song>> = combine(_allSongs, libraryStore.hidden) { list, hidden ->
        if (hidden.isEmpty()) list else list.filter { it.mediaId !in hidden }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private var refreshJob: Job? = null

    init {
        connection.connect()
        viewModelScope.launch {
            val count = runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    lyricsRepository.cachedLyricsCount()
                }
            }.getOrDefault(0)
            _lyricsCacheCount.value = count
        }
        val filter = IntentFilter().apply {
            addAction(ACTION_VOLUME_CHANGED)
            addAction(ACTION_STREAM_MUTE_CHANGED)
        }
        runCatching { application.registerReceiver(volumeReceiver, filter) }
    }

    /** 重新扫描本地音乐。 */
    fun refresh() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            _loading.value = true
            runCatching { repository.loadSongs() }
                .onSuccess {
                    _allSongs.value = it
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
        val list = songs.value
        if (list.isEmpty()) return
        val index = list.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
        connection.play(list, index)
    }

    // ---------------- 收藏 / 从列表移除 / 最近搜索 ----------------

    fun toggleFavorite(mediaId: String) {
        libraryStore.toggleFavorite(mediaId)
    }

    /** 把歌曲从列表移除（只是隐藏，不删除文件）。 */
    fun removeSongFromList(song: Song) {
        libraryStore.hideSong(song.mediaId)
    }

    /** 恢复所有已移除的歌曲。 */
    fun restoreHiddenSongs() = libraryStore.restoreHidden()

    fun addRecentSearch(query: String) = libraryStore.addRecentSearch(query)

    fun clearRecentSearches() = libraryStore.clearRecentSearches()

    // ---------------- 无线传歌 ----------------

    fun startTransferServer() = transferServer.start(viewModelScope)

    fun stopTransferServer() = transferServer.stop()

    fun restartTransferServer() = transferServer.restart(viewModelScope)

    fun togglePlayPause() = connection.togglePlayPause()

    fun next() = connection.next()

    fun previous() = connection.previous()

    fun seekTo(positionMs: Long) = connection.seekTo(positionMs)

    fun seekBy(deltaMs: Long) = connection.seekBy(deltaMs)

    fun toggleShuffle() = connection.toggleShuffle()

    fun cycleRepeat() = connection.cycleRepeat()

    // ---------------- 音量 ----------------

    private fun readVolume(): VolumeUiState {
        val max = runCatching { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }
            .getOrDefault(15).coerceAtLeast(1)
        val current = runCatching { audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) }
            .getOrDefault(0)
        return VolumeUiState(current = VolumeMath.clamp(current, max), max = max)
    }

    /** 重新读取系统媒体音量（打开音量面板时调用）。 */
    fun refreshVolume() {
        _volume.value = readVolume()
    }

    /** 设置媒体音量档位。 */
    fun setVolume(index: Int) {
        val max = _volume.value.max.coerceAtLeast(1)
        val target = VolumeMath.clamp(index, max)
        runCatching {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        }
        _volume.value = _volume.value.copy(current = target)
        refreshVolume()
    }

    /** 在当前音量基础上加减若干档（旋转表圈时每次 ±1 档）。 */
    fun adjustVolume(delta: Int) {
        if (delta == 0) return
        setVolume(VolumeMath.step(_volume.value.current, delta, _volume.value.max))
    }

    // ---------------- 睡眠定时器（实际计时在 PlaybackService 中） ----------------

    /** 设置 N 分钟后自动暂停播放。 */
    fun setSleepTimerMinutes(minutes: Int) = connection.setSleepTimer(minutes)

    /** 当前歌曲播完后自动暂停播放。 */
    fun setSleepTimerEndOfTrack() = connection.setSleepTimerEndOfTrack()

    /** 关闭定时停止播放。 */
    fun clearSleepTimer() = connection.clearSleepTimer()

    /** 设置自定义定时时长：保存为可复用选项，并立即开始计时。 */
    fun setSleepTimerCustomMinutes(minutes: Int) {
        val clamped = SleepTimer.clampCustomMinutes(minutes)
        sleepTimerStore.setCustomMinutes(clamped)
        _customSleepMinutes.value = clamped
        connection.setSleepTimer(clamped)
    }

    suspend fun albumArt(albumId: Long, sizePx: Int): ImageBitmap? =
        repository.loadAlbumArt(albumId, sizePx)

    /**
     * 为当前播放的歌曲识别歌词：本地 lyrics 目录 → 音频内嵌歌词 → 本地缓存 → LRCLIB → 网易云。
     * 歌手是「未知艺术家 / 未命名艺术家」等占位值时只按歌名+时长匹配。
     * 同一首歌不会重复请求；[forceRefresh] 为 true 时跳过缓存重新在线识别。
     */
    fun loadLyrics(forceRefresh: Boolean = false) {
        val st = connection.state.value
        val mediaId = st.currentMediaId ?: return
        // 切歌时先恢复该歌曲上次保存的校正偏移（歌词版本确定后再按版本精确恢复）
        if (lyricsOffsetKey != mediaId) {
            lyricsOffsetKey = mediaId
            lyricsVersionKey = ""
            _lyricsOffsetMs.value = lyricsOffsetStore.get(mediaId)
        }
        val requestKey = "$mediaId|$forceRefresh"
        if (lyricsRequestKey == requestKey) return
        val song = currentSong(st, mediaId) ?: return
        lyricsRequestKey = requestKey
        lyricsJob?.cancel()
        lyricsEnrichJob?.cancel()
        lyricsJob = viewModelScope.launch {
            _lyricsState.value = LyricsUiState.Loading
            val result = runCatching { lyricsRepository.loadLyrics(song, forceRefresh) }
            val loaded = result.getOrNull()
            _lyricsState.value = when {
                result.isFailure -> LyricsUiState.NotFound(
                    "歌词识别失败：${result.exceptionOrNull()?.message ?: "未知错误"}",
                )
                loaded == null -> LyricsUiState.NotFound("没有找到这首歌的歌词")
                else -> applyLyricsLoaded(mediaId, loaded, useLegacyOffsetFallback = true)
            }
            // 本地歌词/内嵌歌词先显示，随后后台把网络候选补进「换版本」列表（不改变当前选中的版本）
            if (loaded != null && loaded.candidates.none { it.source == LyricsSource.LRCLIB || it.source == LyricsSource.NETEASE }) {
                lyricsEnrichJob = viewModelScope.launch {
                    val merged = runCatching { lyricsRepository.addOnlineCandidates(song) }.getOrNull()
                        ?: return@launch
                    refreshLyricsCacheCount()
                    val current = _lyricsState.value
                    if (connection.state.value.currentMediaId == mediaId &&
                        current is LyricsUiState.Loaded &&
                        current.selectedKey == loaded.selected.key
                    ) {
                        _lyricsState.value = current.copy(
                            versions = merged.map { LyricsVersion(it.key, it.label) },
                        )
                    }
                }
            }
            // 记住已完成，避免回到歌词页时重复读取（用户仍可点「重新读取」）
            lyricsRequestKey = "$mediaId|false"
            refreshLyricsCacheCount()
        }
    }

    /** 重新统计已缓存的歌词数量（轻量 IO，读完回到主线程更新）。 */
    private fun refreshLyricsCacheCount() {
        viewModelScope.launch {
            val count = runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    lyricsRepository.cachedLyricsCount()
                }
            }.getOrDefault(0)
            _lyricsCacheCount.value = count
        }
    }

    /** 清空全部歌词缓存（候选缓存 + 选定版本缓存）；当前正在显示的歌词不受影响。 */
    fun clearLyricsCache() {
        viewModelScope.launch {
            runCatching { lyricsRepository.clearLyricsCache() }
            _lyricsCacheCount.value = 0
        }
    }

    /** 用户切换了歌词版本：立即生效，偏移按「歌曲+版本」单独恢复，选择会记住。 */
    fun selectLyricsVersion(key: String) {
        val st = connection.state.value
        val mediaId = st.currentMediaId ?: return
        val song = currentSong(st, mediaId) ?: return
        viewModelScope.launch {
            val result = lyricsRepository.selectCandidate(song, key) ?: return@launch
            if (connection.state.value.currentMediaId != mediaId) return@launch
            _lyricsState.value = applyLyricsLoaded(mediaId, result, useLegacyOffsetFallback = false)
        }
    }

    private fun applyLyricsLoaded(
        mediaId: String,
        result: LyricsLoadResult,
        useLegacyOffsetFallback: Boolean,
    ): LyricsUiState.Loaded {
        lyricsVersionKey = result.selected.key
        val versionedKey = offsetStorageKey(mediaId)
        val saved = lyricsOffsetStore.get(versionedKey).takeIf { it != 0L }
            ?: if (useLegacyOffsetFallback) lyricsOffsetStore.get(mediaId) else 0L
        _lyricsOffsetMs.value = saved
        return LyricsUiState.Loaded(
            lyrics = result.selected.lyrics,
            versions = result.candidates.map { LyricsVersion(it.key, it.label) },
            selectedKey = result.selected.key,
        )
    }

    /** 偏移按「歌曲 + 歌词版本」保存：同一首歌不同歌词版本的时间轴不一样，各自记各自的校正值。 */
    private fun offsetStorageKey(mediaId: String): String =
        if (lyricsVersionKey.isEmpty()) mediaId else "$mediaId|$lyricsVersionKey"

    /**
     * 逐句对齐：用户听到 [lineTimeMs] 这句开始唱时按下「开始」，
     * 用此刻的播放位置一步算出整首歌的歌词偏移并保存；播放中按下会扣掉平均按键反应延迟。
     */
    fun alignLyricsToLine(lineTimeMs: Long) {
        val st = connection.state.value
        val mediaId = st.currentMediaId ?: return
        val position = connection.currentPositionMs() ?: st.positionMs
        val reaction = if (st.isPlaying) LyricsSync.TAP_REACTION_MS else 0L
        val offset = LyricsSync.alignedOffset(position, lineTimeMs, reaction)
        _lyricsOffsetMs.value = offset
        lyricsOffsetStore.set(offsetStorageKey(mediaId), offset)
    }

    /** 微调当前歌曲的歌词偏移：[deltaMs] 正数延后歌词，负数提前歌词，立即生效并保存。 */
    fun adjustLyricsOffset(deltaMs: Long) {
        val mediaId = connection.state.value.currentMediaId ?: return
        val updated = LyricsSync.clamp(_lyricsOffsetMs.value + deltaMs)
        if (updated == _lyricsOffsetMs.value) return
        _lyricsOffsetMs.value = updated
        lyricsOffsetStore.set(offsetStorageKey(mediaId), updated)
    }

    /** 清除当前歌曲的歌词校正偏移。 */
    fun resetLyricsOffset() {
        val mediaId = connection.state.value.currentMediaId ?: return
        if (_lyricsOffsetMs.value == 0L) return
        _lyricsOffsetMs.value = 0L
        lyricsOffsetStore.set(offsetStorageKey(mediaId), 0L)
    }

    private fun currentSong(st: PlayerUiState, mediaId: String): Song? {
        songs.value.firstOrNull { it.mediaId == mediaId }?.let { return it }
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
        runCatching { transferServer.stop() }
        runCatching { getApplication<Application>().unregisterReceiver(volumeReceiver) }
        connection.release()
        super.onCleared()
    }

    private companion object {
        const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
        const val ACTION_STREAM_MUTE_CHANGED = "android.media.STREAM_MUTE_CHANGED_ACTION"
        const val EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"
    }
}
