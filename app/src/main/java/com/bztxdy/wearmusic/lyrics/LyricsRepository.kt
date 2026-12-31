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
import kotlin.math.abs

/**
 * 歌词识别与加载：
 *
 * 1. 本地歌词：应用专属目录 `Android/data/com.bztxdy.wearmusic/files/lyrics/` 下的 `.lrc` / `.txt`，
 *    按音频文件名、「歌手 - 歌名」、歌名自动匹配（离线可用，可用 adb push 放入）。
 * 2. 在线识别：本地没有时调用 LRCLIB（https://lrclib.net）按歌名/歌手/专辑/时长匹配，
 *    结果缓存到 `lyrics_cache/`，之后离线也能显示。
 */
class LyricsRepository(context: Context) {

    private val appContext = context.applicationContext

    private val baseDir: File
        get() = appContext.getExternalFilesDir(null) ?: appContext.filesDir
    private val localDir: File get() = File(baseDir, "lyrics")
    private val cacheDir: File get() = File(baseDir, "lyrics_cache")

    suspend fun loadLyrics(song: Song, forceRefresh: Boolean = false): Lyrics? =
        withContext(Dispatchers.IO) {
            if (!forceRefresh) {
                findLocal(song)?.let { return@withContext it }
                readCache(song)?.let { return@withContext it }
            }
            try {
                val online = fetchOnline(song)
                if (online != null) saveCache(song, online)
                online
            } catch (e: IOException) {
                if (forceRefresh) {
                    val fallback = readCache(song) ?: findLocal(song)
                    if (fallback != null) return@withContext fallback
                }
                throw e
            }
        }

    /** 本地歌词目录，界面上用于提示用户把 .lrc 放到这里。 */
    val localLyricsDirPath: String get() = localDir.absolutePath

    private fun findLocal(song: Song): Lyrics? {
        val dir = localDir
        val files = dir.listFiles { file ->
            if (!file.isFile) return@listFiles false
            val ext = file.name.substringAfterLast('.', "").lowercase(Locale.US)
            ext == "lrc" || ext == "txt"
        } ?: return null
        val bestName = LyricsMatcher.pickBest(
            fileNames = files.map { it.name },
            title = song.title,
            artist = song.artist,
            fileName = song.fileName,
        ) ?: return null
        val text = runCatching { File(dir, bestName).readText(Charsets.UTF_8) }.getOrNull()
            ?: return null
        return LrcParser.parse(text, LyricsSource.LOCAL_FILE)
    }

    private fun cacheFile(song: Song): File = File(cacheDir, "cache_${song.id}.lrc")

    private fun readCache(song: Song): Lyrics? {
        val file = cacheFile(song)
        if (!file.isFile) return null
        val text = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return null
        return LrcParser.parse(text, LyricsSource.ONLINE)
    }

    private fun saveCache(song: Song, lyrics: Lyrics) {
        runCatching {
            cacheDir.mkdirs()
            val text = if (lyrics.synced) {
                lyrics.lines.joinToString("\n") { line ->
                    "[${formatTag(line.timeMs ?: 0L)}]${line.text}"
                }
            } else {
                lyrics.lines.joinToString("\n") { it.text }
            }
            cacheFile(song).writeText(text, Charsets.UTF_8)
        }
    }

    private fun formatTag(ms: Long): String {
        val total = ms.coerceAtLeast(0L)
        val minutes = total / 60_000L
        val seconds = (total % 60_000L) / 1000L
        val centis = (total % 1000L) / 10L
        return String.format(Locale.US, "%02d:%02d.%02d", minutes, seconds, centis)
    }

    // ---------------- LRCLIB 在线识别 ----------------

    private fun fetchOnline(song: Song): Lyrics? {
        val title = song.title.trim()
        if (title.isEmpty()) return null
        val artist = song.artist.trim().takeUnless { it.isEmpty() || it == "未知艺术家" }.orEmpty()
        val album = song.album.trim().takeUnless { it.isEmpty() || it == "未知专辑" }.orEmpty()
        val durationSec = (song.durationMs / 1000L).takeIf { it > 0L }

        // 1) /api/get 精确匹配
        val exactParams = buildString {
            append("track_name=").append(encode(title))
            if (artist.isNotEmpty()) append("&artist_name=").append(encode(artist))
            if (album.isNotEmpty()) append("&album_name=").append(encode(album))
            if (durationSec != null) append("&duration=").append(durationSec)
        }
        val exact = getJson("$BASE_URL/api/get?$exactParams")
        if (exact is JSONObject) {
            parseLyrics(exact)?.let { return it }
        }

        // 2) /api/search 模糊匹配，优先时长最接近且带歌词的结果
        val searchParams = buildString {
            append("track_name=").append(encode(title))
            if (artist.isNotEmpty()) append("&artist_name=").append(encode(artist))
        }
        val array = getJson("$BASE_URL/api/search?$searchParams") as? JSONArray ?: return null
        val candidates = (0 until array.length())
            .mapNotNull { array.optJSONObject(it) }
            .filter { hasLyrics(it) }
        if (candidates.isEmpty()) return null
        val best = candidates.minByOrNull { candidate ->
            val d = candidate.optDouble("duration", 0.0)
            if (durationSec != null && d > 0.0) abs(d - durationSec) else 999.0
        } ?: return null
        return parseLyrics(best)
    }

    private fun getJson(url: String): Any? {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) return null
            if (code !in 200..299) throw IOException("歌词服务返回 $code")
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (body.isBlank()) return null
            return JSONTokener(body).nextValue()
        } finally {
            connection.disconnect()
        }
    }

    private fun hasLyrics(json: JSONObject): Boolean =
        !json.optBoolean("instrumental", false) &&
            (json.optString("syncedLyrics").isNotBlank() || json.optString("plainLyrics").isNotBlank())

    private fun parseLyrics(json: JSONObject): Lyrics? {
        if (json.optBoolean("instrumental", false)) return null
        val synced = json.optString("syncedLyrics").takeIf { it.isNotBlank() }
        if (synced != null) {
            LrcParser.parse(synced, LyricsSource.ONLINE)?.let { return it }
        }
        val plain = json.optString("plainLyrics").takeIf { it.isNotBlank() } ?: return null
        return LrcParser.parse(plain, LyricsSource.ONLINE)
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private companion object {
        const val BASE_URL = "https://lrclib.net"
        const val USER_AGENT = "WearMusic/1.2.0 (https://github.com/bztxdy666/wearmusic)"
        const val CONNECT_TIMEOUT_MS = 6_000
        const val READ_TIMEOUT_MS = 8_000
    }
}
