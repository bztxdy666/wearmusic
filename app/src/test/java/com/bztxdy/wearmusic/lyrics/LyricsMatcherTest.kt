package com.bztxdy.wearmusic.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LyricsMatcherTest {

    @Test
    fun prefersFileWithSameNameAsAudio() {
        val files = listOf("稻香.lrc", "周杰伦 - 晴天.lrc", "晴天.lrc")
        val best = LyricsMatcher.pickBest(files, title = "晴天", artist = "周杰伦", fileName = "晴天.flac")
        assertEquals("晴天.lrc", best)
    }

    @Test
    fun matchesArtistTitleFileName() {
        val files = listOf("稻香.lrc", "周杰伦 - 晴天.lrc")
        val best = LyricsMatcher.pickBest(files, title = "晴天", artist = "周杰伦", fileName = "track_01.flac")
        assertEquals("周杰伦 - 晴天.lrc", best)
    }

    @Test
    fun matchesTitleContainedInFileName() {
        val files = listOf("周杰伦 - 晴天 (Live).lrc")
        val best = LyricsMatcher.pickBest(files, title = "晴天", artist = "周杰伦", fileName = "track_02.flac")
        assertEquals("周杰伦 - 晴天 (Live).lrc", best)
    }

    @Test
    fun returnsNullWhenNothingMatches() {
        val files = listOf("稻香.lrc", "七里香.txt")
        assertNull(LyricsMatcher.pickBest(files, title = "晴天", artist = "周杰伦", fileName = "晴天.flac"))
        assertNull(LyricsMatcher.pickBest(emptyList(), title = "晴天", artist = "周杰伦", fileName = "晴天.flac"))
    }

    @Test
    fun ignoresUnknownArtistForArtistBonus() {
        val files = listOf("晴天 (伴奏).lrc")
        // 未知艺术家只按歌名包含匹配，不能因为”未知艺术家”原文命中而加分
        assertEquals(70, LyricsMatcher.score("晴天 (伴奏).lrc", "晴天", "未知艺术家", "track.flac"))
    }
}
