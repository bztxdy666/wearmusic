package com.bztxdy.wearmusic.lyrics

import com.bztxdy.wearmusic.data.LyricsSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {

    @Test
    fun parsesSyncedLrcAndIndexesByTime() {
        val raw = "[ti:测试歌曲]\n[ar:歌手]\n[00:01.50]第一行\n[00:05.00]第二行\n[00:12.345]第三行\n"
        val lyrics = LrcParser.parse(raw, LyricsSource.LOCAL_FILE)
        assertNotNull(lyrics)
        lyrics!!
        assertTrue(lyrics.synced)
        assertEquals(LyricsSource.LOCAL_FILE, lyrics.source)
        assertEquals(listOf(1500L, 5000L, 12345L), lyrics.lines.map { it.timeMs })
        assertEquals(listOf("第一行", "第二行", "第三行"), lyrics.lines.map { it.text })

        assertEquals(-1, lyrics.indexAt(0))
        assertEquals(0, lyrics.indexAt(1500))
        assertEquals(0, lyrics.indexAt(4999))
        assertEquals(1, lyrics.indexAt(5000))
        assertEquals(2, lyrics.indexAt(999_999))
    }

    @Test
    fun expandsMultipleTimeTagsAndStripsWordTags() {
        val raw = "[00:01.00][00:03.00]<00:01.00>重复<00:01.50>歌词\n"
        val lyrics = LrcParser.parse(raw, LyricsSource.LOCAL_FILE)!!
        assertEquals(2, lyrics.lines.size)
        assertEquals(listOf(1000L, 3000L), lyrics.lines.map { it.timeMs })
        assertEquals(listOf("重复歌词", "重复歌词"), lyrics.lines.map { it.text })
    }

    @Test
    fun appliesOffsetAndSortsByTime() {
        val raw = "[offset:500]\n[00:10.00]后一句\n[00:02.00]前一句\n"
        val lyrics = LrcParser.parse(raw, LyricsSource.LOCAL_FILE)!!
        assertEquals(listOf(1500L, 9500L), lyrics.lines.map { it.timeMs })
        assertEquals(listOf("前一句", "后一句"), lyrics.lines.map { it.text })
    }

    @Test
    fun fallsBackToPlainTextWhenNoTimestamps() {
        val raw = "[ti:测试]\n第一句\n\n第二句\n"
        val lyrics = LrcParser.parse(raw, LyricsSource.LOCAL_FILE)!!
        assertFalse(lyrics.synced)
        assertEquals(listOf("第一句", "第二句"), lyrics.lines.map { it.text })
        assertTrue(lyrics.lines.all { it.timeMs == null })
        assertEquals(-1, lyrics.indexAt(10_000))
    }

    @Test
    fun returnsNullWhenNothingUsable() {
        assertNull(LrcParser.parse("", LyricsSource.LOCAL_FILE))
        assertNull(LrcParser.parse("[ti:只有元数据]\n[ar:某人]\n[00:01.00]\n", LyricsSource.LOCAL_FILE))
    }

    @Test
    fun untaggedTranslationSharesTimestamp() {
        val raw = "[00:10.00]故事的小黄花\nThe little yellow flower of the story\n[00:15.00]从出生那年就飘着\nIt floated from the year I was born"
        val lyrics = LrcParser.parse(raw, LyricsSource.LOCAL_FILE)!!
        assertEquals(4, lyrics.lines.size)
        assertEquals(10_000L, lyrics.lines[0].timeMs)
        assertEquals(10_000L, lyrics.lines[1].timeMs)
        assertEquals("The little yellow flower of the story", lyrics.lines[1].text)
        assertEquals(15_000L, lyrics.lines[2].timeMs)
        assertEquals(15_000L, lyrics.lines[3].timeMs)
        assertEquals(true, lyrics.synced)
    }
}
