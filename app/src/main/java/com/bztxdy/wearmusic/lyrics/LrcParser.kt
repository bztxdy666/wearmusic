package com.bztxdy.wearmusic.lyrics

import com.bztxdy.wearmusic.data.LyricLine
import com.bztxdy.wearmusic.data.Lyrics
import com.bztxdy.wearmusic.data.LyricsSource

/**
 * 解析标准 LRC 歌词与纯文本歌词。
 *
 * 支持：
 * - `[mm:ss]`、`[mm:ss.xx]`、`[mm:ss.xxx]`、`[mm:ss:xx]` 时间标签
 * - 一行多个时间标签（副歌复用）
 * - `[offset:±毫秒]` 全局偏移（正值表示歌词提前显示）
 * - 增强 LRC 的行内逐字时间标签 `<mm:ss.xx>`（解析时去掉，只保留文字）
 * - 没有任何时间标签时按纯文本歌词处理，跳过 `[ti:]`、`[ar:]` 等元数据行
 */
object LrcParser {

    private val TIME_TAG = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val META_TAG = Regex("""^\[([a-zA-Z#]+):(.*)]$""")
    private val WORD_TAG = Regex("""<\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?>""")

    fun parse(raw: String, source: LyricsSource): Lyrics? {
        val text = raw.removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
        if (text.isBlank()) return null

        var offsetMs = 0L
        var lastTimedMs: Long? = null
        val timed = mutableListOf<LyricLine>()
        val plain = mutableListOf<LyricLine>()

        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            val timeTags = TIME_TAG.findAll(line).toList()
            if (timeTags.isNotEmpty()) {
                val content = WORD_TAG.replace(TIME_TAG.replace(line, ""), "").trim()
                if (content.isEmpty()) continue
                for (tag in timeTags) {
                    timed += LyricLine(timeMs = timeOf(tag), text = content)
                }
                lastTimedMs = timeOf(timeTags.last())
                continue
            }

            val meta = META_TAG.matchEntire(line)
            if (meta != null) {
                if (meta.groupValues[1].equals("offset", ignoreCase = true)) {
                    offsetMs = meta.groupValues[2].trim().toLongOrNull() ?: 0L
                }
                continue
            }
            // 没有时间戳的普通行：如果前面已经出现过带时间戳的歌词（如中文行下的英文翻译行），
            // 视为上一行的翻译，共用上一行的时间戳（这样双语两行会被当成一组，逐行涂色）
            val prevTime = lastTimedMs
            if (prevTime != null) {
                timed += LyricLine(timeMs = prevTime, text = line)
            } else {
                plain += LyricLine(timeMs = null, text = line)
            }
        }

        if (timed.isNotEmpty()) {
            val adjusted = if (offsetMs != 0L) {
                timed.map { line ->
                    line.copy(timeMs = ((line.timeMs ?: 0L) - offsetMs).coerceAtLeast(0L))
                }
            } else {
                timed
            }
            return Lyrics(
                lines = adjusted.sortedBy { it.timeMs },
                synced = true,
                source = source,
            )
        }
        if (plain.isNotEmpty()) {
            return Lyrics(lines = plain, synced = false, source = source)
        }
        return null
    }

    private fun timeOf(tag: MatchResult): Long {
        val minutes = tag.groupValues[1].toLong()
        val seconds = tag.groupValues[2].toLong()
        val fraction = tag.groupValues[3]
        val millis = when (fraction.length) {
            0 -> 0L
            1 -> fraction.toLong() * 100L
            2 -> fraction.toLong() * 10L
            else -> fraction.take(3).toLong()
        }
        return ((minutes * 60L + seconds) * 1000L + millis).coerceAtLeast(0L)
    }
}
