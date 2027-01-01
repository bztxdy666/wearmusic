package com.bztxdy.wearmusic.lyrics

import com.bztxdy.wearmusic.data.LyricLine
import com.bztxdy.wearmusic.data.Lyrics
import com.bztxdy.wearmusic.data.LyricsSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsCacheCodecTest {

    private fun candidate(
        key: String,
        source: LyricsSource,
        label: String,
        lines: List<Pair<Long?, String>>,
        synced: Boolean,
        score: Int,
    ) = LyricsCandidate(
        key = key,
        source = source,
        label = label,
        lyrics = Lyrics(lines.map { LyricLine(it.first, it.second) }, synced, source),
        score = score,
    )

    @Test fun roundTripSyncedCandidates() {
        val list = listOf(
            candidate(
                key = "lrclib:123",
                source = LyricsSource.LRCLIB,
                label = "LRCLIB · 周杰伦 · 4:29",
                lines = listOf(1_000L to "故事的小黄花", 5_500L to "从出生那年就飘着"),
                synced = true,
                score = 92,
            ),
            candidate(
                key = "netease:456",
                source = LyricsSource.NETEASE,
                label = "网易云 · 周杰伦 · 4:29",
                lines = listOf(1_200L to "故事的小黄花 | 带竖线", 5_800L to "第二行 换行\n测试"),
                synced = true,
                score = 80,
            ),
        )
        val decoded = LyricsCacheCodec.decode(LyricsCacheCodec.encode(list))
        assertEquals(2, decoded.size)
        assertEquals("lrclib:123", decoded[0].key)
        assertEquals(LyricsSource.LRCLIB, decoded[0].source)
        assertEquals("LRCLIB · 周杰伦 · 4:29", decoded[0].label)
        assertEquals(92, decoded[0].score)
        assertTrue(decoded[0].lyrics.synced)
        assertEquals(2, decoded[0].lyrics.lines.size)
        assertEquals(1_000L, decoded[0].lyrics.lines[0].timeMs)
        assertEquals("故事的小黄花", decoded[0].lyrics.lines[0].text)
        assertEquals(5_500L, decoded[0].lyrics.lines[1].timeMs)

        assertEquals("netease:456", decoded[1].key)
        assertEquals(LyricsSource.NETEASE, decoded[1].source)
        assertTrue(decoded[1].lyrics.lines[0].text.contains("|"))
        assertEquals(1_200L, decoded[1].lyrics.lines[0].timeMs)
        assertEquals(5_800L, decoded[1].lyrics.lines[1].timeMs)
    }

    @Test fun roundTripPlainLyrics() {
        val plain = candidate(
            key = "lrclib:9",
            source = LyricsSource.LRCLIB,
            label = "纯文本",
            lines = listOf(null to "第一句", null to "second line"),
            synced = false,
            score = 0,
        )
        val decoded = LyricsCacheCodec.decode(LyricsCacheCodec.encode(listOf(plain)))
        assertEquals(1, decoded.size)
        assertFalse(decoded[0].lyrics.synced)
        assertEquals(listOf("第一句", "second line"), decoded[0].lyrics.lines.map { it.text })
    }

    @Test fun invalidContentReturnsEmpty() {
        assertTrue(LyricsCacheCodec.decode("").isEmpty())
        assertTrue(LyricsCacheCodec.decode("garbage|line").isEmpty())
        assertTrue(LyricsCacheCodec.decode("WM-LYRICS-CACHE-1\nbad line").isEmpty())
        assertTrue(LyricsCacheCodec.decode("WM-LYRICS-CACHE-1").isEmpty())
    }
}
