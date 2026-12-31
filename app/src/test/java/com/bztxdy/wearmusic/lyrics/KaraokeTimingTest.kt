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
        // 下一组 1.5 秒后就来 → 整段 [10.0s, 11.5s] 按两行估算比例切成连续小段
        val timing = KaraokeTiming.groupTiming(group, nextDistinctStartMs = 11_500L)
        assertEquals(11_500L, timing.endMs)
        assertEquals(11_500L, timing.lineWindows.last().second)
        assertEquals(timing.lineWindows[0].second, timing.lineWindows[1].first)
    }

    @Test
    fun singleLineGroupChainsUntilNextLine() {
        // 单语：从这句开口一直涂到下一句开口（上一行涂满的瞬间下一行开始）
        val timing = KaraokeTiming.groupTiming(listOf(LyricLine(10_000L, "短句")), nextDistinctStartMs = 12_000L)
        assertEquals(12_000L, timing.endMs)
        assertEquals(10_000L to 12_000L, timing.lineWindows.single())
    }

    @Test
    fun lastLineUsesEstimateWhenNoNextLine() {
        val timing = KaraokeTiming.groupTiming(listOf(LyricLine(10_000L, "短句")), nextDistinctStartMs = null)
        assertTrue(timing.endMs > 10_000L && timing.endMs < 15_000L)
    }

    @Test
    fun longInstrumentalBreakIsCapped() {
        // 间奏 50 秒：不慢慢涂 50 秒，按估算封顶（至少 6 秒）
        val timing = KaraokeTiming.groupTiming(listOf(LyricLine(10_000L, "短句")), nextDistinctStartMs = 60_000L)
        assertEquals(16_000L, timing.endMs)
    }

    @Test
    fun bilingualGroupSpansWholeGapSequentially() {
        val group = listOf(
            LyricLine(10_000L, "故事的小黄花"),
            LyricLine(10_000L, "The little yellow flower of the story"),
        )
        val timing = KaraokeTiming.groupTiming(group, nextDistinctStartMs = 15_000L)
        assertEquals(10_000L, timing.startMs)
        assertEquals(15_000L, timing.endMs)
        val (zhStart, zhEnd) = timing.lineWindows[0]
        val (enStart, enEnd) = timing.lineWindows[1]
        assertEquals(10_000L, zhStart)
        assertEquals(zhEnd, enStart)
        assertEquals(15_000L, enEnd)
        assertTrue(zhEnd > zhStart && enEnd > enStart)
    }

    @Test
    fun activeLineIndexWalksLineByLineInsideGroup() {
        val timing = KaraokeTiming.groupTiming(
            listOf(LyricLine(10_000L, "故事的小黄花"), LyricLine(10_000L, "The little yellow flower of the story")),
            nextDistinctStartMs = 15_000L,
        )
        val windows = timing.lineWindows
        assertEquals(0, KaraokeTiming.activeLineIndex(windows, 10_000L, 0L))
        assertEquals(0, KaraokeTiming.activeLineIndex(windows, windows[0].second - 1, 0L))
        assertEquals(1, KaraokeTiming.activeLineIndex(windows, windows[0].second, 0L))
        assertEquals(1, KaraokeTiming.activeLineIndex(windows, 14_999L, 0L))
        assertEquals(1, KaraokeTiming.activeLineIndex(windows, 15_000L, 0L))
        // 偏移：歌词提前 1 秒（offset=-1000）表示同样播放位置下歌词跑得更靠后
        assertEquals(0, KaraokeTiming.activeLineIndex(windows, 10_500L, -1_000L))
        assertEquals(1, KaraokeTiming.activeLineIndex(windows, 12_600L, -1_000L))
        assertEquals(-1, KaraokeTiming.activeLineIndex(emptyList(), 10_000L, 0L))
    }
}
