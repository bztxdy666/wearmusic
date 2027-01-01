package com.bztxdy.wearmusic.lyrics

import com.bztxdy.wearmusic.data.Lyrics
import com.bztxdy.wearmusic.data.LyricsSource
import java.util.Base64
import java.util.Locale

/**
 * 歌词候选缓存的序列化格式（纯 Kotlin，便于单测）。
 *
 * 每首歌一个文本文件：第一行是格式头，之后每行一个候选版本，字段用 `|` 分隔：
 * `base64(key)|source|score|base64(label)|base64(歌词原文)`
 * 歌词原文统一写成 LRC 文本（带时间戳的逐句行），读回时再用 [LrcParser] 解析。
 */
object LyricsCacheCodec {

    private const val HEADER = "WM-LYRICS-CACHE-1"

    private fun b64(value: String): String =
        Base64.getEncoder().encodeToString(value.toByteArray(Charsets.UTF_8))

    private fun unb64(value: String): String =
        String(Base64.getDecoder().decode(value), Charsets.UTF_8)

    /** 把歌词重新写成 LRC 文本（纯文本歌词就一行一句）。 */
    fun lyricsToText(lyrics: Lyrics): String =
        if (lyrics.synced) {
            lyrics.lines.joinToString("\n") { line ->
                "[${formatTag(line.timeMs ?: 0L)}]${line.text}"
            }
        } else {
            lyrics.lines.joinToString("\n") { it.text }
        }

    fun encode(candidates: List<LyricsCandidate>): String = buildString {
        append(HEADER).append('\n')
        for (c in candidates) {
            append(b64(c.key)).append('|')
            append(c.source.name).append('|')
            append(c.score).append('|')
            append(b64(c.label)).append('|')
            append(b64(lyricsToText(c.lyrics))).append('\n')
        }
    }

    fun decode(content: String): List<LyricsCandidate> {
        val lines = content.lineSequence().filter { it.isNotBlank() }.toList()
        if (lines.firstOrNull() != HEADER) return emptyList()
        val out = mutableListOf<LyricsCandidate>()
        for (line in lines.drop(1)) {
            val parts = line.split('|')
            if (parts.size != 5) continue
            val key = runCatching { unb64(parts[0]) }.getOrNull() ?: continue
            val source = runCatching { LyricsSource.valueOf(parts[1]) }.getOrNull() ?: continue
            val score = parts[2].toIntOrNull() ?: 0
            val label = runCatching { unb64(parts[3]) }.getOrNull() ?: continue
            val text = runCatching { unb64(parts[4]) }.getOrNull() ?: continue
            val lyrics = LrcParser.parse(text, source) ?: continue
            out += LyricsCandidate(key, source, label, lyrics, score)
        }
        return out
    }

    private fun formatTag(ms: Long): String {
        val total = ms.coerceAtLeast(0L)
        val minutes = total / 60_000L
        val seconds = (total % 60_000L) / 1000L
        val centis = (total % 1000L) / 10L
        return String.format(Locale.US, "%02d:%02d.%02d", minutes, seconds, centis)
    }
}
