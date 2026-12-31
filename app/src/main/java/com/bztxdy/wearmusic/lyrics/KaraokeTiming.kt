package com.bztxdy.wearmusic.lyrics

import com.bztxdy.wearmusic.data.LyricLine

/**
 * 逐字涂色（卡拉OK）的时间推算（纯 Kotlin，可单测）。
 *
 * 歌词只有逐句时间戳，没有每个字的时间：一句从开口时刻起，按「估算的演唱时长」把整句从左到右涂满。
 * 估算规则：中文等 CJK 字符约 260ms/字，英文等字符约 95ms/字，限制在 0.9–12 秒。
 *
 * 涂色永远是**一行接着一行**：上一行完全涂满的那一刻，下一行立刻开始涂（单语、双语都一样，同一时刻只有一行在涂）。
 * - 单行一组：从这句开口一直涂到下一句开口（连续衔接）；遇到超长间奏才按估算时长封顶（3 倍估算且至少 6 秒）
 * - 同一时间戳的多行（中英双语）：整段 [本组开口, 下一组开口] 按各行估算时长比例切成连续小段，先涂第一行再涂第二行
 * - 最后一句没有下一句：按估算时长涂完
 */
object KaraokeTiming {

    /** 一组歌词每行的涂色时间窗：[startMs, endMs]。 */
    data class GroupTiming(
        val startMs: Long,
        val endMs: Long,
        val lineWindows: List<Pair<Long, Long>>,
    )

    /** 估算一句话唱完需要多久（毫秒）。 */
    fun estimateLineDurationMs(text: String): Long {
        var ms = 0L
        for (ch in text) {
            ms += if (ch.code >= 0x2E80) 260L else 95L
        }
        return ms.coerceIn(900L, 12_000L)
    }

    /**
     * 计算一组歌词（同一时间戳的所有行）每行的涂色时间窗。
     * @param group 当前时间戳相同的所有行（中文行 + 英文翻译行等，按显示顺序）
     * @param nextDistinctStartMs 下一组歌词的开头时间，没有则为 null
     */
    fun groupTiming(group: List<LyricLine>, nextDistinctStartMs: Long?): GroupTiming {
        if (group.isEmpty()) return GroupTiming(0L, 0L, emptyList())
        val start = group.first().timeMs ?: return GroupTiming(0L, 0L, emptyList())
        val durations = group.map { estimateLineDurationMs(it.text) }
        val total = durations.sum().coerceAtLeast(1L)
        val window = if (nextDistinctStartMs != null) {
            // 一直涂到下一句开口，保证上一行涂满的瞬间下一行开始涂；超长间奏时按估算封顶
            val gap = (nextDistinctStartMs - start).coerceAtLeast(300L)
            minOf(gap, maxOf(total * 3L, 6_000L))
        } else {
            total
        }
        val windows = mutableListOf<Pair<Long, Long>>()
        var cursor = start
        for ((i, d) in durations.withIndex()) {
            val len = if (i == durations.lastIndex) {
                (start + window - cursor).coerceAtLeast(1L)
            } else {
                (window * d / total).coerceAtLeast(1L)
            }
            windows += cursor to (cursor + len)
            cursor += len
        }
        return GroupTiming(start, start + window, windows)
    }

    /**
     * 当前正在涂色的行（组内下标）：[positionMs] 减 [offsetMs] 落在哪一行的涂色时间窗里就返回哪一行；
     * 全部涂完后返回最后一行；组内时间窗首尾相接，任何时刻只有一行在涂。
     */
    fun activeLineIndex(windows: List<Pair<Long, Long>>, positionMs: Long, offsetMs: Long): Int {
        if (windows.isEmpty()) return -1
        val pos = positionMs - offsetMs
        for (i in windows.indices) {
            if (pos < windows[i].second) return i
        }
        return windows.lastIndex
    }

    /** 涂色进度 0..1：[positionMs] 减去校正偏移 [offsetMs] 后相对 [startMs, endMs] 的比例。 */
    fun progress(positionMs: Long, offsetMs: Long, startMs: Long, endMs: Long): Float {
        if (endMs <= startMs) return if (positionMs - offsetMs >= startMs) 1f else 0f
        return ((positionMs - offsetMs - startMs).toFloat() / (endMs - startMs)).coerceIn(0f, 1f)
    }
}
