package com.bztxdy.wearmusic.lyrics

import com.bztxdy.wearmusic.data.LyricLine

/**
 * 逐字涂色（卡拉OK）的时间推算（纯 Kotlin，可单测）。
 *
 * 歌词只有逐句时间戳，没有每个字的时间：一句从开口时刻起，把整句从左到右涂满。
 * 估算规则：中文等 CJK 字符约 260ms/字，英文等字符约 95ms/字，限制在 0.9–12 秒。
 *
 * 涂色规则（逐句一行一行）：
 * - 每个时间戳算「一句」；同一时间戳有多行（中英双语）时，只有**演唱语言那一行**参与逐字涂色，
 *   其余行是翻译，静态显示、不抢涂色时间（不会出现「读完英文再涂中文」）。
 *   演唱行按歌名语种判定：歌名含中文 → 取组内中文行；歌名不含中文（英文歌）→ 取组内非中文行；判断不出取第一行。
 * - 主行从本句开口一直涂到下一句开口（上一句涂满的瞬间下一句接上，连续衔接）；超长间奏按估算封顶
 * - 最后一句没有下一句：按估算时长涂完
 */
object KaraokeTiming {

    /** 一个时间戳的一组歌词的涂色计划：[startMs, endMs] 是主行的涂色窗口。 */
    data class GroupPlan(
        val startMs: Long,
        val endMs: Long,
        val primaryIndex: Int,
    )

    /** 估算一句话唱完需要多久（毫秒）。 */
    fun estimateLineDurationMs(text: String): Long {
        var ms = 0L
        for (ch in text) {
            ms += if (isCjk(ch)) 260L else 95L
        }
        return ms.coerceIn(900L, 12_000L)
    }

    private fun isCjk(ch: Char): Boolean = ch.code >= 0x2E80

    /**
     * 选出同一时间戳这组歌词里真正演唱的那一行（组内下标）：
     * 按歌名语种判断——歌名含中文选含中文的行，歌名不含中文选不含中文的行；判断不出取组内第一行。
     */
    fun pickPrimaryIndex(group: List<LyricLine>, songTitle: String): Int {
        if (group.size <= 1) return 0
        val titleCjk = songTitle.any { isCjk(it) }
        val idx = group.indexOfFirst { line ->
            line.text.isNotBlank() && line.text.any { isCjk(it) } == titleCjk
        }
        return if (idx >= 0) idx else 0
    }

    /**
     * 计算当前时间戳这一组歌词的涂色计划。
     * @param group 当前时间戳相同的所有行（主行 + 翻译行，按显示顺序）
     * @param nextDistinctStartMs 下一句（下一个时间戳）的开头时间，没有则为 null
     * @param songTitle 歌名，用来判断这组里哪一行是演唱语言（主行）
     */
    fun planGroup(group: List<LyricLine>, nextDistinctStartMs: Long?, songTitle: String): GroupPlan {
        if (group.isEmpty()) return GroupPlan(0L, 0L, 0)
        val start = group.first().timeMs ?: return GroupPlan(0L, 0L, 0)
        val primary = pickPrimaryIndex(group, songTitle)
        val estimate = estimateLineDurationMs(group[primary].text)
        val window = if (nextDistinctStartMs != null) {
            // 一直涂到下一句开口，保证上一句涂满的瞬间下一句开始涂；超长间奏时按估算封顶（3 倍估算且至少 6 秒）
            val gap = (nextDistinctStartMs - start).coerceAtLeast(300L)
            minOf(gap, maxOf(estimate * 3L, 6_000L))
        } else {
            estimate
        }
        return GroupPlan(startMs = start, endMs = start + window, primaryIndex = primary)
    }

    /** 涂色进度 0..1：[positionMs] 减去校正偏移 [offsetMs] 后相对 [startMs, endMs] 的比例。 */
    fun progress(positionMs: Long, offsetMs: Long, startMs: Long, endMs: Long): Float {
        if (endMs <= startMs) return if (positionMs - offsetMs >= startMs) 1f else 0f
        return ((positionMs - offsetMs - startMs).toFloat() / (endMs - startMs)).coerceIn(0f, 1f)
    }
}
