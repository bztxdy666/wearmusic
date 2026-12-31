package com.bztxdy.wearmusic.lyrics

import android.content.Context
import com.bztxdy.wearmusic.data.Lyrics
import com.bztxdy.wearmusic.data.LyricsSource
import com.bztxdy.wearmusic.data.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/** 一个候选歌词版本。[score] 越大越可信，列表按 score 降序。 */
data class LyricsCandidate(
    val key: String,
    val source: LyricsSource,
    val label: String,
    val lyrics: Lyrics,
    val score: Int = 0,
)

/** 一次加载的结果：当前选中的版本 + 这首歌的全部候选版本。 */
data class LyricsLoadResult(
    val selected: LyricsCandidate,
    val candidates: List<LyricsCandidate>,
)

/**
 * 歌词识别与加载，按以下顺序依次尝试：
 *
 * 1. 本地歌词：`lyrics/` 目录下用户自己的 `.lrc` / `.txt`，同名/歌手-歌名/歌名匹配（离线可用，优先级最高）。
 * 2. 内嵌歌词：音频自带歌词标签（MP3 ID3v2 USLT、FLAC Vorbis LYRICS），离线零请求。
 * 3. 上次选定的版本缓存（离线可用）。
 * 4. 在线识别：LRCLIB `/api/search` + 网易云音乐搜索，**保留所有达到可信门槛的候选**（最多 [MAX_VERSIONS] 个），
 *    按分数排序后默认取第一名，用户可以在歌词页「换版本」切换；歌手是「未知艺术家 / 未命名艺术家」等占位值时只按歌名+时长匹配。
 */
class LyricsRepository(context: Context) {

    private val appContext = context.applicationContext
    private val choiceStore = appContext.getSharedPreferences("lyrics_choice", Context.MODE_PRIVATE)

    /** 当前进程内每首歌的候选版本列表（换版本时直接取，不再联网）。 */
    private val candidatesBySong = mutableMapOf<Long, List<LyricsCandidate>>()

    private val searchDirs: List<File>
        get() = buildList {
            appContext.getExternalFilesDir(null)?.let { add(File(it, "lyrics")) }
            add(File(appContext.filesDir, "lyrics"))
        }
    private val cacheDir: File
        get() = File(appContext.getExternalFilesDir(null) ?: appContext.filesDir, "lyrics_cache")

    /** 本地歌词目录（优先外部专属目录）。 */
    val localLyricsDirPath: String get() = searchDirs.first().absolutePath

    suspend fun loadLyrics(song: Song, forceRefresh: Boolean = false): LyricsLoadResult? =
        withContext(Dispatchers.IO) {
            // 1) 本地歌词（可能匹配到多个文件）
            val local = findLocalCandidates(song)
            if (local.isNotEmpty()) {
                candidatesBySong[song.id] = local
                return@withContext LyricsLoadResult(local.first(), local)
            }
            // 2) 音频内嵌歌词
            readEmbedded(song)?.let { lyrics ->
                val only = LyricsCandidate(KEY_EMBEDDED, LyricsSource.EMBEDDED, "音频内嵌歌词", lyrics, Int.MAX_VALUE)
                candidatesBySong[song.id] = listOf(only)
                return@withContext LyricsLoadResult(only, listOf(only))
            }
            // 3) 上次选定的版本缓存（离线可用）
            if (!forceRefresh) {
                readChosen(song)?.let { chosen ->
                    candidatesBySong[song.id] = listOf(chosen)
                    return@withContext LyricsLoadResult(chosen, listOf(chosen))
                }
            }
            // 4) 在线识别：列出所有可信候选
            val online = fetchOnlineCandidates(song)
            if (online.isEmpty()) return@withContext null
            candidatesBySong[song.id] = online
            val savedKey = choiceStore.getString(choiceKey(song), null)
            val selected = online.firstOrNull { it.key == savedKey } ?: online.first()
            saveChosen(song, selected)
            LyricsLoadResult(selected, online)
        }

    /** 用户选择了另一个歌词版本：记住选择并写入缓存。 */
    suspend fun selectCandidate(song: Song, key: String): LyricsLoadResult? = withContext(Dispatchers.IO) {
        val list = candidatesBySong[song.id] ?: return@withContext null
        val chosen = list.firstOrNull { it.key == key } ?: return@withContext null
        choiceStore.edit().putString(choiceKey(song), chosen.key).apply()
        saveChosen(song, chosen)
        LyricsLoadResult(chosen, list)
    }

    // ---------------- 1) 本地 lyrics 目录 ----------------

    private fun findLocalCandidates(song: Song): List<LyricsCandidate> {
        val seen = mutableSetOf<String>()
        val out = mutableListOf<LyricsCandidate>()
        for (dir in searchDirs) {
            val files = dir.listFiles { file -> file.isFile && isLyricsFile(file) } ?: continue
            val matched = files
                .map { it.name to LyricsMatcher.score(it.name, song.title, song.artist, song.fileName) }
                .filter { it.second > 0 }
                .sortedByDescending { it.second }
            for ((name, score) in matched) {
                if (!seen.add(name)) continue
                val bytes = runCatching { File(dir, name).readBytes() }.getOrNull() ?: continue
                val lyrics = LrcParser.parse(LyricsText.decode(bytes), LyricsSource.LOCAL_FILE) ?: continue
                out += LyricsCandidate("local:$name", LyricsSource.LOCAL_FILE, "本地 · $name", lyrics, score)
                if (out.size >= MAX_LOCAL_VERSIONS) return out
            }
        }
        return out
    }

    private fun isLyricsFile(file: File): Boolean {
        val ext = file.name.substringAfterLast('.', "").lowercase(Locale.US)
        return ext == "lrc" || ext == "txt"
    }

    // ---------------- 2) 音频内嵌歌词 ----------------

    private fun readEmbedded(song: Song): Lyrics? {
        val text = EmbeddedLyricsReader.read(appContext, song.uri) ?: return null
        return LrcParser.parse(text, LyricsSource.EMBEDDED)
    }

    // ---------------- 3) 选定版本的缓存 ----------------

    private class ChosenMeta(val key: String, val label: String, val source: LyricsSource)

    private fun choiceKey(song: Song): String = "choice:${song.uri}"

    private fun chosenFile(song: Song): File = File(cacheDir, "chosen_${song.id}.lrc")

    private fun readChosen(song: Song): LyricsCandidate? {
        val mediaKey = choiceKey(song)
        val key = choiceStore.getString(mediaKey, null) ?: return null
        val file = chosenFile(song)
        if (!file.isFile) return null
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
        val text = LyricsText.decode(bytes)
        val label = choiceStore.getString("label:$mediaKey", "已保存版本").orEmpty()
        val sourceName = choiceStore.getString("source:$mediaKey", null)
        val source = sourceName?.let { runCatching { LyricsSource.valueOf(it) }.getOrNull() }
            ?: LyricsSource.LRCLIB
        val lyrics = LrcParser.parse(text, source) ?: return null
        return LyricsCandidate(key, source, label, lyrics)
    }

    private fun saveChosen(song: Song, candidate: LyricsCandidate) {
        runCatching {
            cacheDir.mkdirs()
            val lyrics = candidate.lyrics
            val text = if (lyrics.synced) {
                lyrics.lines.joinToString("\n") { line ->
                    "[${formatTag(line.timeMs ?: 0L)}]${line.text}"
                }
            } else {
                lyrics.lines.joinToString("\n") { it.text }
            }
            chosenFile(song).writeText(text, Charsets.UTF_8)
            val mediaKey = choiceKey(song)
            choiceStore.edit()
                .putString("label:$mediaKey", candidate.label)
                .putString("source:$mediaKey", candidate.source.name)
                .apply()
        }
    }

    private fun formatTag(ms: Long): String {
        val total = ms.coerceAtLeast(0L)
        val minutes = total / 60_000L
        val seconds = (total % 60_000L) / 1000L
        val centis = (total % 1000L) / 10L
        return String.format(Locale.US, "%02d:%02d.%02d", minutes, seconds, centis)
    }

    // ---------------- 4) 在线识别（多候选） ----------------

    private fun fetchOnlineCandidates(song: Song): List<LyricsCandidate> {
        var attempts = 0
        var failures = 0
        val all = mutableListOf<LyricsCandidate>()
        val sources: List<(Song) -> List<LyricsCandidate>> = listOf(::lrclibCandidates, ::neteaseCandidates)
        for (source in sources) {
            attempts++
            try {
                all += source(song)
            } catch (e: Exception) {
                failures++
            }
        }
        if (all.isEmpty() && attempts > 0 && failures == attempts) throw IOException("网络不可用")
        return all
            .distinctBy { it.key }
            .sortedByDescending { it.score }
            .take(MAX_VERSIONS)
    }

    /** 搜索关键词：歌手有效用「歌名 歌手」，歌手是占位值/空就只用歌名。 */
    private fun searchKeyword(song: Song): String {
        val title = song.title.trim()
        val artist = song.artist.trim().takeUnless { LyricsCandidateRanker.isUnknownArtist(it) }.orEmpty()
        return if (artist.isEmpty()) title else "$title $artist"
    }

    // ---- LRCLIB：/api/search（只带 q，永不返回 400；结果里自带 syncedLyrics） ----

    private fun lrclibCandidates(song: Song): List<LyricsCandidate> {
        val title = song.title.trim()
        if (title.isEmpty()) return emptyList()
        val url = "$LRCLIB_BASE/api/search?q=${encode(searchKeyword(song))}"
        val array = getJson(url) as? JSONArray ?: return emptyList()
        val out = mutableListOf<LyricsCandidate>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            if (obj.optBoolean("instrumental", false)) continue
            val synced = obj.stringOrNull("syncedLyrics")
            val plain = obj.stringOrNull("plainLyrics")
            val artistName = obj.optString("artistName")
            val durationMs = (obj.optDouble("duration", 0.0) * 1000.0).toLong()
            val cand = LyricsCandidateRanker.Candidate(
                trackName = obj.optString("trackName"),
                artistName = artistName,
                durationMs = durationMs,
                hasSynced = synced != null,
                hasPlain = plain != null,
            )
            val score = LyricsCandidateRanker.score(cand, song.title, song.artist, song.durationMs)
            if (score < LyricsCandidateRanker.MIN_SCORE) continue
            val raw = synced ?: plain ?: continue
            val lyrics = LrcParser.parse(raw, LyricsSource.LRCLIB) ?: continue
            val id = obj.optLong("id", 0L)
            out += LyricsCandidate(
                key = "lrclib:$id",
                source = LyricsSource.LRCLIB,
                label = buildLabel("LRCLIB", artistName, durationMs),
                lyrics = lyrics,
                score = score,
            )
        }
        return out
    }

    // ---- 网易云音乐：搜索歌曲 → 取前几名候选的 LRC ----

    private fun neteaseCandidates(song: Song): List<LyricsCandidate> {
        val title = song.title.trim()
        if (title.isEmpty()) return emptyList()
        val searchUrl = "$NETEASE_BASE/api/search/get/web?s=${encode(searchKeyword(song))}&type=1&limit=10"
        val root = getJson(searchUrl, neteaseHeaders()) as? JSONObject ?: return emptyList()
        val songs = root.optJSONObject("result")?.optJSONArray("songs") ?: return emptyList()

        data class Scored(val id: Long, val artist: String, val durationMs: Long, val score: Int)

        val scored = mutableListOf<Scored>()
        for (i in 0 until songs.length()) {
            val obj = songs.optJSONObject(i) ?: continue
            val id = obj.optLong("id", 0L)
            if (id <= 0L) continue
            val artists = obj.optJSONArray("artists")
            val artistName = if (artists != null) {
                (0 until artists.length()).mapNotNull { artists.optJSONObject(it)?.optString("name") }
                    .joinToString("/")
            } else {
                ""
            }
            val durationMs = obj.optLong("duration", 0L)
            // 网易云搜索结果不带歌词信息，统一按「可能有同步歌词」参与排序，取到后再看实际内容
            val score = LyricsCandidateRanker.score(
                LyricsCandidateRanker.Candidate(
                    trackName = obj.optString("name"),
                    artistName = artistName,
                    durationMs = durationMs,
                    hasSynced = true,
                    hasPlain = false,
                ),
                song.title,
                song.artist,
                song.durationMs,
            )
            if (score < LyricsCandidateRanker.MIN_SCORE) continue
            scored += Scored(id, artistName, durationMs, score)
        }

        val out = mutableListOf<LyricsCandidate>()
        for (item in scored.sortedByDescending { it.score }.take(NETEASE_MAX_FETCH)) {
            val lyricUrl = "$NETEASE_BASE/api/song/lyric?id=${item.id}&lv=1&kv=1&tv=-1"
            val lyricRoot = runCatching { getJson(lyricUrl, neteaseHeaders()) }.getOrNull() as? JSONObject ?: continue
            val raw = lyricRoot.optJSONObject("lrc")?.stringOrNull("lyric") ?: continue
            // 纯音乐占位歌词当作没有
            if (raw.contains("纯音乐，请欣赏") || raw.contains("此歌曲为没有填词")) continue
            val lyrics = LrcParser.parse(raw, LyricsSource.NETEASE) ?: continue
            out += LyricsCandidate(
                key = "netease:${item.id}",
                source = LyricsSource.NETEASE,
                label = buildLabel("网易云", item.artist, item.durationMs),
                lyrics = lyrics,
                score = item.score,
            )
        }
        return out
    }

    private fun buildLabel(source: String, artist: String, durationMs: Long): String {
        val who = artist.trim().takeUnless { LyricsCandidateRanker.isUnknownArtist(it) } ?: "未知歌手"
        val parts = mutableListOf(source, who)
        if (durationMs > 0) {
            val total = durationMs / 1000L
            parts += String.format(Locale.US, "%d:%02d", total / 60L, total % 60L)
        }
        return parts.joinToString(" · ")
    }

    private fun neteaseHeaders() = mapOf(
        "User-Agent" to "Mozilla/5.0 (Linux; Android 13; Wear OS) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36",
        "Referer" to "https://music.163.com/",
        "Cookie" to "appver=8.7.01",
    )

    private fun JSONObject.stringOrNull(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key).takeIf { it.isNotBlank() && it != "null" }
    }

    private fun getJson(url: String, extraHeaders: Map<String, String> = emptyMap()): Any? {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/json")
            extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IOException("歌词服务返回 $code")
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (body.isBlank()) return null
            return JSONTokener(body).nextValue()
        } finally {
            connection.disconnect()
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private companion object {
        const val LRCLIB_BASE = "https://lrclib.net"
        const val NETEASE_BASE = "https://music.163.com"
        const val KEY_EMBEDDED = "embedded"
        const val USER_AGENT = "WearMusic/1.8.0 (https://github.com/bztxdy666/wearmusic)"
        const val CONNECT_TIMEOUT_MS = 6_000
        const val READ_TIMEOUT_MS = 8_000
        const val MAX_VERSIONS = 6
        const val MAX_LOCAL_VERSIONS = 3
        const val NETEASE_MAX_FETCH = 3
    }
}
