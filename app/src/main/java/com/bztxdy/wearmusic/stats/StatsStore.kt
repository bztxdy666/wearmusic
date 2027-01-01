package com.bztxdy.wearmusic.stats

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.time.LocalDate

/** 每首歌的听歌记录。 */
data class SongListenStat(
    val mediaId: String,
    val title: String,
    val artist: String,
    val playCount: Int,
    val listenMs: Long,
)

/** 全部听歌统计快照。 */
data class ListenStats(
    val dailyMs: Map<String, Long> = emptyMap(),
    val songs: List<SongListenStat> = emptyList(),
)

/**
 * 听歌统计存储（SharedPreferences + JSON，进程内单例）。
 * - 每天累计收听时长（按日期 yyyy-MM-dd）
 * - 每首歌的播放次数与累计时长
 * 由后台播放服务在播放时持续写入，界面通过 [stats] 实时刷新。
 */
class StatsStore private constructor(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val lock = Any()
    private val _stats = MutableStateFlow(load())
    val stats: StateFlow<ListenStats> = _stats.asStateFlow()

    /** 一首歌开始播放（切歌、循环重播、手动回到开头）：播放次数 +1。 */
    fun recordPlayStart(mediaId: String, title: String, artist: String) {
        synchronized(lock) {
            val current = _stats.value
            val songs = current.songs.toMutableList()
            val idx = songs.indexOfFirst { it.mediaId == mediaId }
            if (idx >= 0) {
                val old = songs[idx]
                songs[idx] = old.copy(
                    title = title.ifBlank { old.title },
                    artist = artist.ifBlank { old.artist },
                    playCount = old.playCount + 1,
                )
            } else {
                songs += SongListenStat(mediaId, title, artist, playCount = 1, listenMs = 0L)
            }
            update(current.copy(songs = songs))
        }
    }

    /** 累计收听时长：加到今天的总时长和这首歌的时长里。 */
    fun addListening(mediaId: String, title: String, artist: String, elapsedMs: Long) {
        if (elapsedMs <= 0L) return
        synchronized(lock) {
            val current = _stats.value
            val today = StatsMath.dateKey(LocalDate.now())
            val daily = current.dailyMs.toMutableMap()
            daily[today] = (daily[today] ?: 0L) + elapsedMs
            // 只保留最近 120 天，避免无限增长
            val trimmed = if (daily.size > MAX_DAYS) {
                val cutoff = LocalDate.now().minusDays(MAX_DAYS.toLong())
                daily.filterKeys { it >= StatsMath.dateKey(cutoff) }
            } else {
                daily
            }
            val songs = current.songs.toMutableList()
            val idx = songs.indexOfFirst { it.mediaId == mediaId }
            if (idx >= 0) {
                val old = songs[idx]
                songs[idx] = old.copy(
                    title = title.ifBlank { old.title },
                    artist = artist.ifBlank { old.artist },
                    listenMs = old.listenMs + elapsedMs,
                )
            } else {
                songs += SongListenStat(mediaId, title, artist, playCount = 0, listenMs = elapsedMs)
            }
            update(current.copy(dailyMs = trimmed, songs = songs))
        }
    }

    private fun update(next: ListenStats) {
        _stats.value = next
        save(next)
    }

    private fun load(): ListenStats = runCatching {
        val dailyJson = JSONObject(prefs.getString(KEY_DAILY, "{}") ?: "{}")
        val daily = buildMap {
            val keys = dailyJson.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                put(k, dailyJson.optLong(k, 0L))
            }
        }
        val songsJson = JSONObject(prefs.getString(KEY_SONGS, "{}") ?: "{}")
        val songs = mutableListOf<SongListenStat>()
        val songKeys = songsJson.keys()
        while (songKeys.hasNext()) {
            val id = songKeys.next()
            val o = songsJson.optJSONObject(id) ?: continue
            songs += SongListenStat(
                mediaId = id,
                title = o.optString("t", ""),
                artist = o.optString("a", ""),
                playCount = o.optInt("c", 0),
                listenMs = o.optLong("ms", 0L),
            )
        }
        ListenStats(dailyMs = daily, songs = songs)
    }.getOrElse { ListenStats() }

    private fun save(stats: ListenStats) {
        runCatching {
            val dailyJson = JSONObject()
            for ((k, v) in stats.dailyMs) dailyJson.put(k, v)
            val songsJson = JSONObject()
            for (s in stats.songs) {
                songsJson.put(
                    s.mediaId,
                    JSONObject()
                        .put("t", s.title)
                        .put("a", s.artist)
                        .put("c", s.playCount)
                        .put("ms", s.listenMs),
                )
            }
            prefs.edit()
                .putString(KEY_DAILY, dailyJson.toString())
                .putString(KEY_SONGS, songsJson.toString())
                .apply()
        }
    }

    companion object {
        private const val PREFS_NAME = "listen_stats"
        private const val KEY_DAILY = "daily_ms"
        private const val KEY_SONGS = "songs"
        private const val MAX_DAYS = 120

        @Volatile
        private var instance: StatsStore? = null

        fun get(context: Context): StatsStore =
            instance ?: synchronized(this) {
                instance ?: StatsStore(context).also { instance = it }
            }
    }
}
