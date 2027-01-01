package com.bztxdy.wearmusic.lyrics

import android.content.Context
import android.os.Environment
import android.provider.MediaStore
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
    private val cacheStore = LyricsCacheStore(appContext)

    /** 已缓存歌词的歌曲数量（供版本面板显示「已缓存 N 首」）。 */
    fun cachedLyricsCount(): Int = cacheStore.count()

    /** 清空全部歌词缓存（候选缓存 + 选定版本缓存 + 记住的选择）。歌词偏移校正不受影响。 */
    suspend fun clearLyricsCache() = withContext(Dispatchers.IO) {
        cacheStore.clear()
        choiceStore.edit().clear().apply()
        candidatesBySong.clear()
    }

    /** 当前进程内每首歌的候选版本列表（换版本时直接取，不再联网）。 */
    private val candidatesBySong = mutableMapOf<Long, List<LyricsCandidate>>()

    private val searchDirs: List<File>
        get() = buildList {
            appContext.getExternalFilesDir(null)?.let { add(File(it, "lyrics")) }
            add(File(appContext.filesDir, "lyrics"))
        }

    /** 本地歌词文件：扫描应用专属目录（外部 files 根 + 内部 files 根）下最多 2 层子目录里的所有 .lrc / .txt。 */
    private fun localLyricsFiles(): List<File> {
        val roots = buildList {
            appContext.getExternalFilesDir(null)?.let { add(it) }
            add(appContext.filesDir)
        }
        val out = mutableListOf<File>()
        for (root in roots) collectLyricsFiles(root, 0, out)
        return out
    }

    /**
     * 与音频文件同目录（或常见音乐目录）里与当前歌曲匹配的 .lrc / .txt：
     * 只在拿到「所有文件访问权限」时才扫描，且只收文件名能匹配上当前歌的，避免把整个音乐目录的歌词全列出来。
     */
    private fun publicLyricsFiles(song: Song): List<File> {
        if (!PublicLyricsAccess.hasAccess(appContext)) return emptyList()
        val dirs = LinkedHashSet<File>()
        audioDirOf(song)?.let { dirs += it }
        val ext = Environment.getExternalStorageDirectory()
        for (rel in listOf("Music", "Music/lyrics", "lyrics", "Download", "Download/lyrics")) {
            dirs += File(ext, rel)
        }
        val out = mutableListOf<File>()
        for (dir in dirs) {
            val files = dir.listFiles { f -> f.isFile && isLyricsFile(f) } ?: continue
            for (f in files.sortedBy { it.name }) {
                if (LyricsMatcher.score(f.name, song.title, song.artist, song.fileName) > 0) {
                    out += f
                }
            }
        }
        return out
    }

    /** 当前音频文件所在目录（通过 MediaStore 的绝对路径 / 相对路径得到）。 */
    private fun audioDirOf(song: Song): File? {
        runCatching {
            appContext.contentResolver.query(
                song.uri,
                arrayOf(MediaStore.Audio.Media.DATA),
                null,
                null,
                null,
            )?.use { c ->
                if (c.moveToFirst()) {
                    val path = c.getString(0)
                    if (!path.isNullOrBlank()) return File(path).parentFile
                }
            }
        }
        runCatching {
            appContext.contentResolver.query(
                song.uri,
                arrayOf(MediaStore.Audio.Media.RELATIVE_PATH),
                null,
                null,
                null,
            )?.use { c ->
                if (c.moveToFirst()) {
                    val rel = c.getString(0)
                    if (!rel.isNullOrBlank()) return File(Environment.getExternalStorageDirectory(), rel)
                }
            }
        }
        return null
    }

    private fun collectLyricsFiles(dir: File, depth: Int, out: MutableList<File>) {
        val children = dir.listFiles() ?: return
        for (f in children) {
            if (f.isFile) {
                if (isLyricsFile(f)) out += f
            } else if (depth < 2 && !f.isHidden && f.name !in SKIP_DIRS) {
                collectLyricsFiles(f, depth + 1, out)
            }
        }
    }
    private val cacheDir: File
        get() = File(appContext.getExternalFilesDir(null) ?: appContext.filesDir, "lyrics_cache")

    /** 本地歌词目录（优先外部专属目录）。 */
    val localLyricsDirPath: String get() = searchDirs.first().absolutePath

    suspend fun loadLyrics(song: Song, forceRefresh: Boolean = false): LyricsLoadResult? =
        withContext(Dispatchers.IO) {
            // 本地 lyrics 目录：匹配上的在前（score > 0，降序），没匹配上的也在，供「版本」列表手动选
            val local = findLocalCandidates(song)
            val matched = local.filter { it.score > 0 }
            val others = local.filter { it.score <= 0 }
            val embedded = readEmbedded(song)?.let {
                LyricsCandidate(KEY_EMBEDDED, LyricsSource.EMBEDDED, "本地 · 音频内嵌歌词", it, score = 0)
            }
            // 本地来源合集：匹配上的本地文件 > 音频内嵌歌词 > 未匹配的本地文件
            val localAll = (matched + listOfNotNull(embedded) + others).distinctBy { it.key }
            // 歌词缓存：上次在线识别拿到的这首歌的全部候选版本（离线可用）
            val cached = cacheStore.load(song.id)
            // 「重新读取」= 重新走自动识别：清掉手动选过的版本标记
            if (forceRefresh) choiceStore.edit().remove(explicitKey(song)).apply()

            // 0) 用户明确在「版本」列表里点选过的版本：优先尊重（本地文件名不在了就作废）
            if (!forceRefresh) {
                val explicit = choiceStore.getString(explicitKey(song), null)
                if (explicit != null) {
                    val chosen = localAll.firstOrNull { it.key == explicit }
                        ?: cached.firstOrNull { it.key == explicit }
                        ?: readChosen(song)?.takeIf { it.key == explicit }
                    if (chosen != null) {
                        val list = (listOf(chosen) + localAll + cached).distinctBy { it.key }
                        candidatesBySong[song.id] = list
                        return@withContext LyricsLoadResult(chosen, list)
                    }
                    choiceStore.edit().remove(explicitKey(song)).apply()
                }
            }
            // 1) 自己匹配上的本地 .lrc 文件：永远默认本地，网络候选直接用缓存补进版本列表
            if (matched.isNotEmpty()) {
                val list = (localAll + cached).distinctBy { it.key }
                candidatesBySong[song.id] = list
                return@withContext LyricsLoadResult(matched.first(), list)
            }
            // 2) 音频内嵌歌词（歌曲文件自带的歌词标签，同样属于本地歌词，优先于网络和缓存）
            if (embedded != null) {
                val list = (localAll + cached).distinctBy { it.key }
                candidatesBySong[song.id] = list
                return@withContext LyricsLoadResult(embedded, list)
            }
            // 3) 没有本地歌词：先用歌词缓存（上次在线识别的全部版本，秒开、断网也能用、能切版本）
            if (!forceRefresh && cached.isNotEmpty()) {
                val savedKey = choiceStore.getString(choiceKey(song), null)
                val selected = cached.firstOrNull { it.key == savedKey } ?: cached.first()
                val list = (cached + others).distinctBy { it.key }
                candidatesBySong[song.id] = list
                return@withContext LyricsLoadResult(selected, list)
            }
            // 4) 在线识别（首次识别或点了「重新读取」）；网络失败时退回旧缓存
            val online = try {
                fetchOnlineCandidates(song)
            } catch (e: IOException) {
                if (cached.isNotEmpty()) {
                    val savedKey = choiceStore.getString(choiceKey(song), null)
                    val selected = cached.firstOrNull { it.key == savedKey } ?: cached.first()
                    val list = (cached + others).distinctBy { it.key }
                    candidatesBySong[song.id] = list
                    return@withContext LyricsLoadResult(selected, list)
                }
                if (others.isEmpty()) throw e
                emptyList()
            }
            // 在线识别成功：把候选版本写入歌词缓存，下次不再依赖网络
            if (online.isNotEmpty()) cacheStore.save(song.id, online)
            val list = (online + others).distinctBy { it.key }
            if (list.isEmpty()) return@withContext null
            candidatesBySong[song.id] = list
            val savedKey = choiceStore.getString(choiceKey(song), null)
            val selected = list.firstOrNull { it.key == savedKey } ?: list.first()
            saveChosen(song, selected)
            LyricsLoadResult(selected, list)
        }

    /**
     * 后台补充在线候选：本地歌词/内嵌歌词已经先显示后，把 LRCLIB / 网易云的候选追加到版本列表末尾。
     * 不会改变当前正在使用的版本；全部失败时返回 null。
     */
    suspend fun addOnlineCandidates(song: Song): List<LyricsCandidate>? = withContext(Dispatchers.IO) {
        val existing = candidatesBySong[song.id] ?: return@withContext null
        val online = runCatching { fetchOnlineCandidates(song) }.getOrNull() ?: return@withContext null
        if (online.isEmpty()) return@withContext null
        // 在线候选拿到后立刻写入歌词缓存，下次离线也能在版本列表里看到
        cacheStore.save(song.id, online)
        val merged = (existing + online).distinctBy { it.key }
        candidatesBySong[song.id] = merged
        merged
    }

    /** 用户选择了另一个歌词版本：记住选择并写入缓存。 */
    suspend fun selectCandidate(song: Song, key: String): LyricsLoadResult? = withContext(Dispatchers.IO) {
        val list = candidatesBySong[song.id] ?: return@withContext null
        val chosen = list.firstOrNull { it.key == key } ?: return@withContext null
        choiceStore.edit()
            .putString(choiceKey(song), chosen.key)
            .putString(explicitKey(song), chosen.key)
            .apply()
        saveChosen(song, chosen)
        LyricsLoadResult(chosen, list)
    }

    // ---------------- 1) 本地 lyrics 目录 ----------------

    /**
     * 扫描本地歌词目录：先列文件名能匹配上当前歌曲的（同名 / 歌手-歌名 / 歌名，按匹配分降序），
     * 再把没匹配上的文件也列出来（score = 0，排在最后），保证「你自己的本地歌词」总能出现在版本列表里手动选择。
     */
    private fun findLocalCandidates(song: Song): List<LyricsCandidate> {
        val seen = mutableSetOf<String>()
        val matched = mutableListOf<LyricsCandidate>()
        val others = mutableListOf<LyricsCandidate>()
        // 应用专属目录（全部列出，含未匹配）+ 音乐文件夹里的同名/匹配 .lrc；标准的 lyrics/ 子目录优先，保证同名匹配优先
        val files = (localLyricsFiles() + publicLyricsFiles(song)).distinctBy { it.absolutePath }.sortedWith(
            compareBy<File> {
                when {
                    it.parentFile?.name == "lyrics" -> 0
                    it.absolutePath.startsWith(appContext.getExternalFilesDir(null)?.absolutePath.orEmpty()) ||
                        it.absolutePath.startsWith(appContext.filesDir.absolutePath) -> 1
                    else -> 2
                }
            }.thenBy { it.name },
        )
        for (file in files) {
            if (!seen.add(file.name)) continue
            val score = LyricsMatcher.score(file.name, song.title, song.artist, song.fileName)
            val bytes = runCatching { file.readBytes() }.getOrNull() ?: continue
            val lyrics = LrcParser.parse(LyricsText.decode(bytes), LyricsSource.LOCAL_FILE) ?: continue
            val label = if (score > 0) "本地 · ${file.name}" else "本地(未匹配) · ${file.name}"
            val cand = LyricsCandidate(
                key = "local:${file.name}",
                source = LyricsSource.LOCAL_FILE,
                label = label,
                lyrics = lyrics,
                score = score.coerceAtLeast(0),
            )
            if (score > 0) matched += cand else others += cand
        }
        return matched.sortedByDescending { it.score }.take(MAX_LOCAL_MATCHED) +
            others.sortedBy { it.key }.take(MAX_LOCAL_OTHERS)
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

    /** 用户是否在版本列表里手动点选过这首歌的歌词（手动选择优先于自动规则）。 */
    private fun explicitKey(song: Song): String = "explicit:${song.uri}"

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
        val SKIP_DIRS = setOf("lyrics_cache", "cache", "code_cache", "no_backup", "instant")
        const val LRCLIB_BASE = "https://lrclib.net"
        const val NETEASE_BASE = "https://music.163.com"
        const val KEY_EMBEDDED = "embedded"
        const val USER_AGENT = "WearMusic/1.20.0 (https://github.com/bztxdy666/wearmusic)"
        const val CONNECT_TIMEOUT_MS = 6_000
        const val READ_TIMEOUT_MS = 8_000
        const val MAX_VERSIONS = 6
        const val MAX_LOCAL_MATCHED = 4
        const val MAX_LOCAL_OTHERS = 6
        const val NETEASE_MAX_FETCH = 3
    }
}
