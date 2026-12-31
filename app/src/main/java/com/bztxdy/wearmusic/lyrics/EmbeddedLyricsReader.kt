package com.bztxdy.wearmusic.lyrics

import android.content.Context
import android.net.Uri
import java.io.BufferedInputStream
import java.io.InputStream
import java.nio.charset.Charset
import java.util.Locale

/**
 * 读取音频文件自带的内嵌歌词标签（离线、零请求）：
 * - MP3 ID3v2 的 USLT（Unsynchronised lyrics/text）帧
 * - FLAC 的 Vorbis Comment 里的 LYRICS / UNSYNCEDLYRICS 字段
 *
 * 只读文件头部的标签区，不把整首音频读进内存。
 */
object EmbeddedLyricsReader {

    private const val MAX_TAG_BYTES = 2_000_000

    fun read(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { raw ->
            val input = BufferedInputStream(raw)
            val first = readUpTo(input, 4)
            when {
                first.size >= 3 && ascii(first, 0, 3) == "ID3" -> {
                    val rest = readUpTo(input, 6)
                    if (rest.size == 6) readId3(input, first + rest) else null
                }
                first.size == 4 && ascii(first, 0, 4) == "fLaC" -> readFlac(input)
                else -> null
            }
        }
    }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }

    // ---------------- ID3v2 ----------------

    private fun readId3(input: InputStream, header: ByteArray): String? {
        val major = header[3].toInt() and 0xFF
        if (major !in 2..4) return null
        val size = synchsafe(header, 6)
        if (size <= 0 || size > MAX_TAG_BYTES) return null
        val tag = readUpTo(input, size)
        if (tag.size < 10) return null

        var pos = 0
        while (pos < tag.size) {
            if (major == 2) {
                if (pos + 6 > tag.size) break
                val id = ascii(tag, pos, 3) ?: break
                if (id[0] == '\u0000') break
                val frameSize = ((tag[pos + 3].toInt() and 0xFF) shl 16) or
                    ((tag[pos + 4].toInt() and 0xFF) shl 8) or (tag[pos + 5].toInt() and 0xFF)
                pos += 6
                if (frameSize <= 0 || pos + frameSize > tag.size) break
                if (id == "ULT") {
                    decodeUslt(tag.copyOfRange(pos, pos + frameSize))?.let { return it }
                }
                pos += frameSize
            } else {
                if (pos + 10 > tag.size) break
                val id = ascii(tag, pos, 4) ?: break
                if (id[0] == '\u0000') break
                val frameSize = if (major == 4) synchsafe(tag, pos + 4) else beInt(tag, pos + 4)
                pos += 10
                if (frameSize <= 0 || pos + frameSize > tag.size) break
                if (id == "USLT") {
                    decodeUslt(tag.copyOfRange(pos, pos + frameSize))?.let { return it }
                }
                pos += frameSize
            }
        }
        return null
    }

    /** USLT 帧：1 字节编码 + 3 字节语言 + 描述（以对应编码的 0 结尾）+ 歌词正文。 */
    private fun decodeUslt(payload: ByteArray): String? {
        if (payload.size < 5) return null
        val encoding = payload[0].toInt() and 0xFF
        var start = 4
        if (encoding == 1 || encoding == 2) {
            var i = start
            while (i + 1 < payload.size) {
                if (payload[i].toInt() == 0 && payload[i + 1].toInt() == 0) {
                    start = i + 2
                    break
                }
                i += 2
            }
        } else {
            var i = start
            while (i < payload.size) {
                if (payload[i].toInt() == 0) {
                    start = i + 1
                    break
                }
                i++
            }
        }
        if (start >= payload.size) return null
        val bytes = payload.copyOfRange(start, payload.size)
        return decodeText(bytes, encoding)?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun decodeText(bytes: ByteArray, encoding: Int): String? = runCatching {
        when (encoding) {
            0 -> {
                // 很多中文 MP3 的 ID3v2.3 用 GBK 写 USLT
                val gbk = runCatching { String(bytes, Charset.forName("GBK")) }.getOrNull()
                if (gbk != null && gbk.none { it == '\uFFFD' }) gbk else String(bytes, Charsets.ISO_8859_1)
            }
            1 -> String(bytes, Charsets.UTF_16)
            2 -> String(bytes, Charsets.UTF_16BE)
            else -> String(bytes, Charsets.UTF_8)
        }.trimEnd('\u0000')
    }.getOrNull()

    // ---------------- FLAC ----------------

    private fun readFlac(input: InputStream): String? {
        var guard = 0
        while (guard++ < 64) {
            val h = readUpTo(input, 4)
            if (h.size < 4) return null
            val last = (h[0].toInt() and 0x80) != 0
            val type = h[0].toInt() and 0x7F
            val len = ((h[1].toInt() and 0xFF) shl 16) or
                ((h[2].toInt() and 0xFF) shl 8) or (h[3].toInt() and 0xFF)
            if (type == 4) {
                if (len > MAX_TAG_BYTES) return null
                return parseVorbisComment(readUpTo(input, len))
            }
            if (last || type == 127) return null
            if (!skipFully(input, len.toLong())) return null
        }
        return null
    }

    private fun parseVorbisComment(data: ByteArray): String? {
        var pos = 0
        if (pos + 4 > data.size) return null
        val vendorLen = leInt(data, pos); pos += 4
        if (vendorLen < 0 || pos + vendorLen > data.size) return null
        pos += vendorLen
        if (pos + 4 > data.size) return null
        val count = leInt(data, pos); pos += 4
        if (count < 0) return null
        val keys = setOf("LYRICS", "UNSYNCEDLYRICS", "UNSYNCED LYRICS")
        for (i in 0 until count) {
            if (pos + 4 > data.size) return null
            val len = leInt(data, pos); pos += 4
            if (len < 0 || pos + len > data.size) return null
            val entry = String(data, pos, len, Charsets.UTF_8)
            pos += len
            val key = entry.substringBefore('=', "").uppercase(Locale.US)
            if (key in keys) {
                val value = entry.substringAfter('=', "").trim()
                if (value.isNotEmpty()) return value
            }
        }
        return null
    }

    // ---------------- 字节工具 ----------------

    private fun readUpTo(input: InputStream, n: Int): ByteArray {
        val out = ByteArray(n)
        var off = 0
        while (off < n) {
            val r = input.read(out, off, n - off)
            if (r < 0) break
            off += r
        }
        return if (off == n) out else out.copyOf(off)
    }

    private fun skipFully(input: InputStream, n: Long): Boolean {
        var left = n
        while (left > 0) {
            val skipped = input.skip(left)
            if (skipped > 0) {
                left -= skipped
            } else {
                if (input.read() < 0) return false
                left--
            }
        }
        return true
    }

    private fun ascii(bytes: ByteArray, off: Int, len: Int): String? {
        if (off + len > bytes.size) return null
        return String(bytes, off, len, Charsets.ISO_8859_1)
    }

    private fun synchsafe(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0x7F) shl 21) or
            ((b[off + 1].toInt() and 0x7F) shl 14) or
            ((b[off + 2].toInt() and 0x7F) shl 7) or
            (b[off + 3].toInt() and 0x7F)

    private fun beInt(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 24) or
            ((b[off + 1].toInt() and 0xFF) shl 16) or
            ((b[off + 2].toInt() and 0xFF) shl 8) or
            (b[off + 3].toInt() and 0xFF)

    private fun leInt(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or
            ((b[off + 1].toInt() and 0xFF) shl 8) or
            ((b[off + 2].toInt() and 0xFF) shl 16) or
            ((b[off + 3].toInt() and 0xFF) shl 24)
}
