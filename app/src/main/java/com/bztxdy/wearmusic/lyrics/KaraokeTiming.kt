package com.bztxdy.wearmusic.lyrics

import com.bztxdy.wearmusic.data.LyricLine

/**
 * 逐字涂色（卡拉OK）的时间推算（纯 Kotlin，可单测）。
 *
 * 歌词只有逐句时间戳，没有每个字的时间：一句从开口时刻起，按「估算的演唱时长」把整句从左到右涂满。
 * 估算规则：中文等 CJK 字符约 260ms/字，英文等字符约 95ms/字，限制在 0.9–12 秒；
 * 若下一句来得更早，则在下一句开始前涂完（不会拖到下一句）。
 * 同一时间戳的多行（中英双语）作为一组，同时开始、同时涂色。
 */
object KaraokeTiming {

    /** 估算一句话唱完需要多久（毫秒）。 */
    fun estimateLineDurationMs(text: String): Long {
        var ms = 0L
        for (ch in text) {
            ms += if (ch.code >= 0x2E80) 260L else 95L
        }
        return ms.coerceIn(900L, 12_000L)
    }

    /**
     * 当前这一组歌词的涂色结束时刻。
     * @param group 当前时间戳相同的所有行（中文 + 英文翻译等）
     * @param nextDistinctStartMs 下一组歌词的开头时间，没有则为 null
     */
    fun fillEndMs(group: List<LyricLine>, nextDistinctStartMs: Long?): Long {
        val start = group.firstOrNull()?.timeMs ?: return 0L
        val estimate = group.maxOfOrNull { estimateLineDurationMs(it.text) } ?: 2_000L
        val gap = if (nextDistinctStartMs != null) (nextDistinctStartMs - start).coerceAtLeast(300L) else estimate
        return start + minOf(estimate, gap)
    }

    /** 涂色进度 0..1：[positionMs] 减去校正偏移 [offsetMs] 后相对 [startMs, endMs] 的比例。 */
    fun progress(positionMs: Long, offsetMs: Long, startMs: Long, endMs: Long): Float {
        if (endMs <= startMs) return if (positionMs - offsetMs >= startMs) 1f else 0f
        return ((positionMs - offsetMs - startMs).toFloat() / (endMs - startMs)).coerceIn(0f, 1f)
    }
}
