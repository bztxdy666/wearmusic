package com.bztxdy.wearmusic.lyrics

import java.nio.charset.Charset

/**
 * 歌词文件文本解码：兼容 UTF-8（含 BOM）、UTF-16 LE/BE（带 BOM，Windows 记事本常见）、GBK（中文 LRC 常见）。
 */
object LyricsText {

    fun decode(bytes: ByteArray): String {
        if (bytes.size >= 2) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            if (b0 == 0xFF && b1 == 0xFE) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            if (b0 == 0xFE && b1 == 0xFF) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        val start = if (bytes.size >= 3 &&
            (bytes[0].toInt() and 0xFF) == 0xEF &&
            (bytes[1].toInt() and 0xFF) == 0xBB &&
            (bytes[2].toInt() and 0xFF) == 0xBF
        ) 3 else 0
        val utf8 = String(bytes, start, bytes.size - start, Charsets.UTF_8)
        if ('\uFFFD' !in utf8) return utf8
        // 不是合法 UTF-8：按 GBK 再试一次
        return runCatching { String(bytes, Charset.forName("GBK")) }.getOrDefault(utf8)
    }
}
