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
        assertEquals(1f, KaraokeTiming.progress(11_500L + 1_000L, 500L, 10_000L, 12_000L), 0.0001f)
    }

    @Test
    fun chineseSongPicksChineseLineAsPrimary() {
        val group = listOf(
            LyricLine(10_000L, "故事的小黄花"),
            LyricLine(10_000L, "The little yellow flower of the story"),
        )
        assertEquals(0, KaraokeTiming.pickPrimaryIndex(group, "晴天"))
        // 即使文件里英文行排前面，中文歌也还是由中文行来涂
        val reversed = listOf(group[1], group[0])
        assertEquals(1, KaraokeTiming.pickPrimaryIndex(reversed, "晴天"))
    }

    @Test
    fun englishSongPicksEnglishLineAsPrimary() {
        val group = listOf(
            LyricLine(10_000L, "故事的小黄花"),
            LyricLine(10_000L, "The little yellow flower of the story"),
        )
        assertEquals(1, KaraokeTiming.pickPrimaryIndex(group, "Yellow"))
        val reversed = listOf(group[1], group[0])
        assertEquals(0, KaraokeTiming.pickPrimaryIndex(reversed, "Yellow"))
    }

    @Test
    fun singleLineGroupIsPrimary() {
        val group = listOf(LyricLine(10_000L, "short line"))
        assertEquals(0, KaraokeTiming.pickPrimaryIndex(group, "晴天"))
        assertEquals(0, KaraokeTiming.pickPrimaryIndex(group, "Yellow"))
    }

    @Test
    fun primaryFillsUntilNextLine() {
        val group = listOf(
            LyricLine(10_000L, "故事的小黄花"),
            LyricLine(10_000L, "The little yellow flower of the story"),
        )
        val plan = KaraokeTiming.planGroup(group, nextDistinctStartMs = 15_000L, songTitle = "晴天")
        assertEquals(10_000L, plan.startMs)
        assertEquals(15_000L, plan.endMs)
        assertEquals(0, plan.primaryIndex)
    }

    @Test
    fun primaryWindowNeverPassesNextLine() {
        val group = listOf(LyricLine(10_000L, "短句"), LyricLine(10_000L, "a very long translation line here"))
        val plan = KaraokeTiming.planGroup(group, nextDistinctStartMs = 11_500L, songTitle = "晴天")
        assertEquals(11_500L, plan.endMs)
    }

    @Test
    fun shortGapChainsExactlyToNextLine() {
        // 上一行涂满的那一刻下一行开始
        val plan = KaraokeTiming.planGroup(listOf(LyricLine(10_000L, "short line")), 12_000L, "Yellow")
        assertEquals(10_000L, plan.startMs)
        assertEquals(12_000L, plan.endMs)
        assertEquals(1f, KaraokeTiming.progress(12_000L, 0L, plan.startMs, plan.endMs), 0.0001f)
        assertEquals(0f, KaraokeTiming.progress(10_000L, 0L, plan.startMs, plan.endMs), 0.0001f)
    }

    @Test
    fun lastLineUsesEstimateWhenNoNextLine() {
        val plan = KaraokeTiming.planGroup(listOf(LyricLine(10_000L, "短句")), null, "晴天")
        assertTrue(plan.endMs > 10_000L && plan.endMs < 15_000L)
    }

    @Test
    fun longInstrumentalBreakIsCapped() {
        // 间奏 50 秒：不慢慢涂 50 秒，按估算封顶（至少 6 秒）
        val plan = KaraokeTiming.planGroup(listOf(LyricLine(10_000L, "短句")), 60_000L, "晴天")
        assertEquals(16_000L, plan.endMs)
    }

    @Test
    fun emptyGroupIsSafe() {
        val plan = KaraokeTiming.planGroup(emptyList(), 12_000L, "晴天")
        assertEquals(0L, plan.startMs)
        assertEquals(0L, plan.endMs)
    }
}
