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
    fun fillEndNeverPassesNextLine() {
        val group = listOf(LyricLine(10_000L, "这是一句很长很长很长很长的中文歌词"))
        // 估算约 18*260=4680ms，但下一句 1.5 秒后就来了 → 在下一句前涂完
        assertEquals(11_500L, KaraokeTiming.fillEndMs(group, nextDistinctStartMs = 11_500L))
    }

    @Test
    fun fillEndUsesEstimateWhenGapIsLong() {
        val group = listOf(LyricLine(10_000L, "短句"))
        val end = KaraokeTiming.fillEndMs(group, nextDistinctStartMs = 30_000L)
        assertTrue(end > 10_000L && end < 15_000L)
    }

    @Test
    fun fillEndCoversSlowestLineInBilingualGroup() {
        val onlyZh = listOf(LyricLine(10_000L, "你好"))
        val bilingual = listOf(
            LyricLine(10_000L, "你好"),
            LyricLine(10_000L, "Hello my friend welcome to the show tonight"),
        )
        assertTrue(
            KaraokeTiming.fillEndMs(bilingual, null) > KaraokeTiming.fillEndMs(onlyZh, null),
        )
    }
}
