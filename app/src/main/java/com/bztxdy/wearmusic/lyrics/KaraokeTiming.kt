package com.bztxdy.wearmusic.lyrics

import com.bztxdy.wearmusic.data.LyricLine

/**
 * 逐字涂色（卡拉OK）的时间推算（纯 Kotlin，可单测）。
 *
 * 歌词只有逐句时间戳，没有每个字的时间：一句从开口时刻起，按「估算的演唱时长」把整句从左到右涂满。
 * 估算规则：中文等 CJK 字符约 260ms/字，英文等字符约 95ms/字，限制在 0.9–12 秒。
 *
 * 同一时间戳的多行（中英双语）是**一行接着一行**唱：先涂完第一行，再涂第二行（顺序按文件里的行序）；
 * 整组必须在下一组歌词开始前涂完，时间不够时按各行估算时长比例压缩。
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
            minOf(total, (nextDistinctStartMs - start).coerceAtLeast(300L))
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

    /** 涂色进度 0..1：[positionMs] 减去校正偏移 [offsetMs] 后相对 [startMs, endMs] 的比例。 */
    fun progress(positionMs: Long, offsetMs: Long, startMs: Long, endMs: Long): Float {
        if (endMs <= startMs) return if (positionMs - offsetMs >= startMs) 1f else 0f
        return ((positionMs - offsetMs - startMs).toFloat() / (endMs - startMs)).coerceIn(0f, 1f)
    }
}
