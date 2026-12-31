package com.bztxdy.wearmusic.lyrics

import android.content.Context
import com.bztxdy.wearmusic.data.Lyrics
import com.bztxdy.wearmusic.data.LyricsSource
import com.bztxdy.wearmusic.data.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * 歌词加载（纯本地，不联网）：
 *
 * 只读取用户自己放到 `lyrics/` 目录下的 `.lrc` / `.txt` 文件，按音频文件名、「歌手 - 歌名」、
 * 歌名自动匹配。查找目录依次为：
 * 1. 应用专属外部目录 `Android/data/com.bztxdy.wearmusic/files/lyrics/`（可用 adb push 放入）
 * 2. 应用内部目录 `files/lyrics/`
 */
class LyricsRepository(context: Context) {

    private val appContext = context.applicationContext

    private val searchDirs: List<File>
        get() = buildList {
            appContext.getExternalFilesDir(null)?.let { add(File(it, "lyrics")) }
            add(File(appContext.filesDir, "lyrics"))
        }

    /** 本地歌词目录（优先外部专属目录），界面上用于提示用户把 .lrc 放到这里。 */
    val localLyricsDirPath: String get() = searchDirs.first().absolutePath

    suspend fun loadLyrics(song: Song): Lyrics? = withContext(Dispatchers.IO) {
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
            LrcParser.parse(text, LyricsSource.LOCAL_FILE)?.let { return@withContext it }
        }
        null
    }

    private fun isLyricsFile(file: File): Boolean {
        val ext = file.name.substringAfterLast('.', "").lowercase(Locale.US)
        return ext == "lrc" || ext == "txt"
    }
}
