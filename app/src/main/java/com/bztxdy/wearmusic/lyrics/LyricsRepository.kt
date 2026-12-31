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

/**
 * 歌词识别与加载，按以下顺序依次尝试，命中即返回：
 *
 * 1. 本地歌词：`Android/data/com.bztxdy.wearmusic/files/lyrics/`（或内部 `files/lyrics/`）下用户自己的
 *    `.lrc` / `.txt`，按音频文件名、「歌手 - 歌名」、歌名匹配（离线可用，优先级最高）。
 * 2. 内嵌歌词：音频文件自带歌词标签（MP3 ID3v2 USLT、FLAC Vorbis LYRICS），离线零请求。
 * 3. 本地缓存：之前在线识别成功的结果保存在 `lyrics_cache/`，之后离线也能显示。
 * 4. 在线识别：先 LRCLIB，再网易云音乐。**歌手是「未知艺术家 / 未命名艺术家」等占位值时只按歌名+时长匹配**，
 *    歌名必须对得上、时长越接近越优先，避免贴错翻唱/伴奏的歌词。
 */
class LyricsRepository(context: Context) {

    private val appContext = context.applicationContext

    private val searchDirs: List<File>
        get() = buildList {
            appContext.getExternalFilesDir(null)?.let { add(File(it, "lyrics")) }
            add(File(appContext.filesDir, "lyrics"))
        }
    private val cacheDir: File
        get() = File(appContext.getExternalFilesDir(null) ?: appContext.filesDir, "lyrics_cache")

    /** 本地歌词目录（优先外部专属目录），界面上用于提示用户把 .lrc 放到这里。 */
    val localLyricsDirPath: String get() = searchDirs.first().absolutePath

    suspend fun loadLyrics(song: Song, forceRefresh: Boolean = false): Lyrics? =
        withContext(Dispatchers.IO) {
            findLocal(song)?.let { return@withContext it }
            readEmbedded(song)?.let { return@withContext it }
            if (!forceRefresh) readCache(song)?.let { return@withContext it }

            val outcome = fetchOnline(song)
            val online = outcome.lyrics
            if (online != null) {
                saveCache(song, online)
                return@withContext online
            }
            if (outcome.allFailed) throw IOException("网络不可用")
            null
        }

    // ---------------- 1) 本地 lyrics 目录 ----------------

    private fun findLocal(song: Song): Lyrics? {
        for (dir in searchDirs) {
            val files = dir.listFiles { file -> file.isFile && isLyricsFile(file) } ?: continue
            if (files.isEmpty()) continue
            val bestName = LyricsMatcher.pickBest(
                fileNames = files.map { it.name },
                title = song.title,
                artist = song.artist,
                fileName = song.fileName,
            ) ?: continue
            val text = runCatching { File(dir, bestName).readText(Charsets.UTF_8) }.getOrNull()
                ?: continue
            LrcParser.parse(text, LyricsSource.LOCAL_FILE)?.let { return it }
        }
        return null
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

    // ---------------- 3) 在线结果缓存 ----------------

    private fun cachePrefix(song: Song): String = "cache_${song.id}_"

    private fun readCache(song: Song): Lyrics? {
        val prefix = cachePrefix(song)
        val file = cacheDir.listFiles()
            ?.firstOrNull { it.isFile && it.name.startsWith(prefix) && it.name.endsWith(".lrc") }
            ?: return null
        val text = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return null
        val sourceName = file.name.removePrefix(prefix).removeSuffix(".lrc").uppercase(Locale.US)
        val source = runCatching { LyricsSource.valueOf(sourceName) }.getOrDefault(LyricsSource.LRCLIB)
        return LrcParser.parse(text, source)
    }

    private fun saveCache(song: Song, lyrics: Lyrics) {
        runCatching {
            cacheDir.mkdirs()
            val prefix = cachePrefix(song)
            cacheDir.listFiles()
                ?.filter { it.isFile && it.name.startsWith(prefix) }
                ?.forEach { it.delete() }
            val text = if (lyrics.synced) {
                lyrics.lines.joinToString("\n") { line ->
                    "[${formatTag(line.timeMs ?: 0L)}]${line.text}"
                }
            } else {
                lyrics.lines.joinToString("\n") { it.text }
            }
            File(cacheDir, "$prefix${lyrics.source.name.lowercase(Locale.US)}.lrc")
                .writeText(text, Charsets.UTF_8)
        }
    }

    private fun formatTag(ms: Long): String {
        val total = ms.coerceAtLeast(0L)
        val minutes = total / 60_000L
        val seconds = (total % 60_000L) / 1000L
        val centis = (total % 1000L) / 10L
        return String.format(Locale.US, "%02d:%02d.%02d", minutes, seconds, centis)
    }

    // ---------------- 4) 在线识别 ----------------

    private class OnlineOutcome(val lyrics: Lyrics?, val allFailed: Boolean)

    private fun fetchOnline(song: Song): OnlineOutcome {
        var attempts = 0
        var failures = 0
        val fetchers: List<(Song) -> Lyrics?> = listOf(::fetchLrclib, ::fetchNetease)
        for (fetcher in fetchers) {
            attempts++
            try {
                val found = fetcher(song)
                if (found != null) return OnlineOutcome(found, allFailed = false)
            } catch (e: Exception) {
                failures++
            }
        }
        return OnlineOutcome(lyrics = null, allFailed = attempts > 0 && failures == attempts)
    }

    /** 搜索关键词：歌手有效用「歌名 歌手」，歌手是占位值/空就只用歌名。 */
    private fun searchKeyword(song: Song): String {
        val title = song.title.trim()
        val artist = song.artist.trim().takeUnless { LyricsCandidateRanker.isUnknownArtist(it) }.orEmpty()
        return if (artist.isEmpty()) title else "$title $artist"
    }

    // ---- LRCLIB：/api/search（只带 q，永不返回 400） ----

    private fun fetchLrclib(song: Song): Lyrics? {
        val title = song.title.trim()
        if (title.isEmpty()) return null
        val url = "$LRCLIB_BASE/api/search?q=${encode(searchKeyword(song))}"
        val array = getJson(url) as? JSONArray ?: return null

        val items = mutableListOf<Pair<LyricsCandidateRanker.Candidate, JSONObject>>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            if (obj.optBoolean("instrumental", false)) continue
            val synced = obj.stringOrNull("syncedLyrics")
            val plain = obj.stringOrNull("plainLyrics")
            items += LyricsCandidateRanker.Candidate(
                trackName = obj.optString("trackName"),
                artistName = obj.optString("artistName"),
                durationMs = (obj.optDouble("duration", 0.0) * 1000.0).toLong(),
                hasSynced = synced != null,
                hasPlain = plain != null,
            ) to obj
        }
        val best = LyricsCandidateRanker.pickBest(
            candidates = items.map { it.first },
            title = song.title,
            artist = song.artist,
            durationMs = song.durationMs,
        ) ?: return null
        val obj = items.firstOrNull { it.first == best }?.second ?: return null
        val raw = obj.stringOrNull("syncedLyrics") ?: obj.stringOrNull("plainLyrics") ?: return null
        return LrcParser.parse(raw, LyricsSource.LRCLIB)
    }

    // ---- 网易云音乐：搜索歌曲 → 取 LRC ----

    private fun fetchNetease(song: Song): Lyrics? {
        val title = song.title.trim()
        if (title.isEmpty()) return null
        val searchUrl = "$NETEASE_BASE/api/search/get/web?s=${encode(searchKeyword(song))}&type=1&limit=10"
        val root = getJson(searchUrl, neteaseHeaders()) as? JSONObject ?: return null
        val songs = root.optJSONObject("result")?.optJSONArray("songs") ?: return null

        val items = mutableListOf<Pair<LyricsCandidateRanker.Candidate, Long>>()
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
            // 网易云搜索结果不带歌词信息，统一按「可能有同步歌词」参与排序，取到后再看实际内容
            items += LyricsCandidateRanker.Candidate(
                trackName = obj.optString("name"),
                artistName = artistName,
                durationMs = obj.optLong("duration", 0L),
                hasSynced = true,
                hasPlain = false,
            ) to id
        }
        val best = LyricsCandidateRanker.pickBest(
            candidates = items.map { it.first },
            title = song.title,
            artist = song.artist,
            durationMs = song.durationMs,
        ) ?: return null
        val id = items.firstOrNull { it.first == best }?.second ?: return null
        val lyricUrl = "$NETEASE_BASE/api/song/lyric?id=$id&lv=1&kv=1&tv=-1"
        val lyricRoot = getJson(lyricUrl, neteaseHeaders()) as? JSONObject ?: return null
        val raw = lyricRoot.optJSONObject("lrc")?.stringOrNull("lyric") ?: return null
        // 纯音乐占位歌词当作没有
        if (raw.contains("纯音乐，请欣赏") || raw.contains("此歌曲为没有填词")) return null
        return LrcParser.parse(raw, LyricsSource.NETEASE)
    }

    private fun neteaseHeaders() = mapOf(
        "User-Agent" to "Mozilla/5.0 (Linux; Android 13; Wear OS) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36",
        "Referer" to "https://music.163.com/",
        "Cookie" to "appver=8.7.01",
    )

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

    private fun JSONObject.stringOrNull(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key).takeIf { it.isNotBlank() && it != "null" }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private companion object {
        const val LRCLIB_BASE = "https://lrclib.net"
        const val NETEASE_BASE = "https://music.163.com"
        const val USER_AGENT = "WearMusic/1.6.0 (https://github.com/bztxdy666/wearmusic)"
        const val CONNECT_TIMEOUT_MS = 6_000
        const val READ_TIMEOUT_MS = 8_000
    }
}
