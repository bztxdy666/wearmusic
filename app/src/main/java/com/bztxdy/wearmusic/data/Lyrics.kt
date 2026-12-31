package com.bztxdy.wearmusic.data

/** 歌词来源：本地 lyrics 目录文件、音频内嵌歌词标签、或在线歌词库（LRCLIB / 网易云）识别。 */
enum class LyricsSource { LOCAL_FILE, EMBEDDED, LRCLIB, NETEASE }

/**
 * 一行歌词。[timeMs] 为 null 表示纯文本歌词（没有时间轴）。
 */
data class LyricLine(
    val timeMs: Long?,
    val text: String,
)

/**
 * 一首歌的歌词。[synced] 为 true 时每行都带时间戳，可逐句高亮并拖动定位。
 */
data class Lyrics(
    val lines: List<LyricLine>,
    val synced: Boolean,
    val source: LyricsSource,
) {
    /**
     * 返回 [positionMs] 时刻应该高亮的行下标。
     * 非同步歌词、或还没到第一行时间时返回 -1。
     */
    fun indexAt(positionMs: Long): Int {
        if (!synced || lines.isEmpty()) return -1
        var result = -1
        for (i in lines.indices) {
            val time = lines[i].timeMs ?: continue
            if (time <= positionMs) result = i else break
        }
        return result
    }
}

/** 供界面展示的歌词版本条目（同一首歌可能有多个匹配结果，可由用户切换）。 */
data class LyricsVersion(
    val key: String,
    val label: String,
)
