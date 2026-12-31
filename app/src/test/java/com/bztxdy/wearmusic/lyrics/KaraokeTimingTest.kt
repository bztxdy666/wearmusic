package com.bztxdy.wearmusic.lyrics

import com.bztxdy.wearmusic.data.LyricLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KaraokeTimingTest {

    @Test
    fun progressIsLinearBetweenStartAndEnd() {
        assertEquals(0f, KaraokeTiming.progress(10_000L, 0L, 10_000L, 12_000L), 0.0001f)
        assertEquals(0.5f, KaraokeTiming.progress(11_000L, 0L, 10_000L, 12_000L), 0.0001f)
        assertEquals(1f, KaraokeTiming.progress(12_500L, 0L, 10_000L, 12_000L), 0.0001f)
        assertEquals(0f, KaraokeTiming.progress(9_000L, 0L, 10_000L, 12_000L), 0.0001f)
    }

    @Test
    fun progressRespectsLyricsOffset() {
        // 偏移 +500ms（歌词延后）：歌词时间 10s 的那句实际在播放位置 10.5s 开口，11.5s 涂到一半
        assertEquals(0f, KaraokeTiming.progress(10_500L, 500L, 10_000L, 12_000L), 0.0001f)
        assertEquals(0.5f, KaraokeTiming.progress(11_500L, 500L, 10_000L, 12_000L), 0.0001f)
    }

    @Test
    fun bilingualGroupFillsLineByLineSequentially() {
        val group = listOf(
            LyricLine(10_000L, "故事的小黄花"),
            LyricLine(10_000L, "The little yellow flower of the story"),
        )
        val timing = KaraokeTiming.groupTiming(group, nextDistinctStartMs = null)
        assertEquals(2, timing.lineWindows.size)
        val (zhStart, zhEnd) = timing.lineWindows[0]
        val (enStart, enEnd) = timing.lineWindows[1]
        assertEquals(10_000L, zhStart)
        // 第一行涂完的那一刻，第二行才开始
        assertEquals(zhEnd, enStart)
        assertTrue(enEnd > enStart)
        // 第一行没涂完时第二行进度为 0
        assertEquals(0f, KaraokeTiming.progress((zhStart + zhEnd) / 2, 0L, enStart, enEnd), 0.0001f)
        // 第一行涂完时第一行满、第二行刚开始
        assertEquals(1f, KaraokeTiming.progress(zhEnd, 0L, zhStart, zhEnd), 0.0001f)
        assertEquals(0f, KaraokeTiming.progress(zhEnd, 0L, enStart, enEnd), 0.0001f)
    }

    @Test
    fun groupNeverPassesNextLine() {
        val group = listOf(
            LyricLine(10_000L, "这是一句很长很长很长很长的中文歌词"),
            LyricLine(10_000L, "A very long english translation line that goes on and on"),
        )
        // 下一组 1.5 秒后就来 → 整组在 11.5s 前涂完，两行按比例压缩
        val timing = KaraokeTiming.groupTiming(group, nextDistinctStartMs = 11_500L)
        assertEquals(11_500L, timing.endMs)
        assertEquals(11_500L, timing.lineWindows.last().second)
    }

    @Test
    fun singleLineGroupUsesEstimateWhenGapIsLong() {
        val timing = KaraokeTiming.groupTiming(listOf(LyricLine(10_000L, "短句")), nextDistinctStartMs = 30_000L)
        assertTrue(timing.endMs > 10_000L && timing.endMs < 15_000L)
    }
}
