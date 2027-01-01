package com.bztxdy.wearmusic.util

import java.nio.charset.Charset

/**
 * 取一段文字的拼音首字母（纯 Kotlin + GBK 编码，无第三方依赖）。
 *
 * 原理：GB2312 一级汉字（3755 个常用字，GBK 字节范围 0xB0A1–0xD7F9）是按拼音顺序排列的，
 * 区位码落在固定区间 → 首字母固定。汉字转成 GBK 字节后按区位码查表即可，
 * 其余字符（英文/数字）原样转小写保留，中文标点/无法识别的字符跳过。
 *
 * 例：「周杰伦」→ "zjl"，「晴天」→ "qt"，「Shape of You」→ "shapeofyou"。
 */
object PinyinInitials {

    private const val LETTERS = "abcdefghjklmnopqrstwxyz"

    /** 各首字母在 GB2312 一级汉字里的起始区位码（顺序对应 [LETTERS]）。 */
    private val STARTS = intArrayOf(
        1601, // a
        1637, // b
        1833, // c
        2078, // d
        2274, // e
        2302, // f
        2433, // g
        2594, // h
        2787, // j
        3106, // k
        3212, // l
        3472, // m
        3635, // n
        3722, // o
        3730, // p
        3858, // q
        4027, // r
        4086, // s
        4390, // t
        4558, // w
        4684, // x
        4925, // y
        5249, // z
    )

    /** 一级汉字结束位置（之后是二级汉字，不按拼音排序，跳过）。 */
    private const val LEVEL1_END = 5600

    private val GBK: Charset = runCatching { Charset.forName("GBK") }.getOrDefault(Charsets.UTF_8)

    fun of(text: String): String {
        if (text.isEmpty()) return ""
        if (text.all { it.code < 0x80 }) {
            return buildString(text.length) {
                for (c in text) {
                    val lower = c.lowercaseChar()
                    if (lower.isLetterOrDigit()) append(lower)
                }
            }
        }
        val bytes = text.toByteArray(GBK)
        val out = StringBuilder(text.length)
        var i = 0
        while (i < bytes.size) {
            val b1 = bytes[i].toInt() and 0xFF
            if (b1 < 0x80) {
                val c = b1.toChar().lowercaseChar()
                if (c.isLetterOrDigit()) out.append(c)
                i += 1
            } else {
                if (i + 1 < bytes.size) {
                    val b2 = bytes[i + 1].toInt() and 0xFF
                    val code = (b1 - 0xA0) * 100 + (b2 - 0xA0)
                    initialOfCode(code)?.let { out.append(it) }
                }
                i += 2
            }
        }
        return out.toString()
    }

    private fun initialOfCode(code: Int): Char? {
        if (code < STARTS[0] || code >= LEVEL1_END) return null
        var lo = 0
        var hi = STARTS.size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (STARTS[mid] <= code) lo = mid else hi = mid - 1
        }
        return LETTERS[lo]
    }
}
