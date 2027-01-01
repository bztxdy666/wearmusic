package com.bztxdy.wearmusic.lyrics

import android.content.Context
import java.io.File

/**
 * 歌词候选缓存：把在线识别（LRCLIB / 网易云）拿到的一首歌的全部候选版本保存到手表本地
 * （`lyrics_cache/entries/song_<id>.cache`）。下次再放这首歌时直接读缓存秒开，断网也能看、能切换版本。
 */
class LyricsCacheStore(context: Context) {

    private val appContext = context.applicationContext

    /** 应用专属外部目录下的 lyrics_cache（与「选定版本」缓存同一个根目录，清空时一起清掉）。 */
    val root: File
        get() = File(appContext.getExternalFilesDir(null) ?: appContext.filesDir, "lyrics_cache")

    private fun entriesDir(): File = File(root, "entries")

    private fun fileFor(songId: Long): File = File(entriesDir(), "song_$songId.cache")

    /** 读取某首歌缓存的候选版本（label 前加「缓存 · 」标记，让用户知道这是缓存来源）。 */
    fun load(songId: Long): List<LyricsCandidate> {
        val file = fileFor(songId)
        if (!file.isFile) return emptyList()
        val list = runCatching { LyricsCacheCodec.decode(file.readText(Charsets.UTF_8)) }
            .getOrDefault(emptyList())
        return list.map {
            it.copy(label = if (it.label.startsWith(CACHED_PREFIX)) it.label else CACHED_PREFIX + it.label)
        }
    }

    /** 保存（覆盖）某首歌的在线候选版本。 */
    fun save(songId: Long, candidates: List<LyricsCandidate>) {
        if (candidates.isEmpty()) return
        runCatching {
            entriesDir().mkdirs()
            fileFor(songId).writeText(LyricsCacheCodec.encode(candidates), Charsets.UTF_8)
        }
    }

    /** 已缓存多少首歌的歌词。 */
    fun count(): Int =
        entriesDir().listFiles()?.count { it.isFile && it.name.endsWith(".cache") } ?: 0

    /** 清空全部歌词缓存（含旧版「选定版本」缓存）。 */
    fun clear() {
        runCatching { root.listFiles()?.forEach { it.deleteRecursively() } }
    }

    companion object {
        const val CACHED_PREFIX = "缓存 · "
    }
}
