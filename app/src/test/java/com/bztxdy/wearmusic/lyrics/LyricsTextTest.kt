package com.bztxdy.wearmusic.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset

class LyricsTextTest {

    @Test
    fun decodesUtf8WithAndWithoutBom() {
        val text = "[00:01.00]晴天\n[00:01.00]Sunny day"
        assertEquals(text, LyricsText.decode(text.toByteArray(Charsets.UTF_8)))
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + text.toByteArray(Charsets.UTF_8)
        assertEquals(text, LyricsText.decode(bom))
    }

    @Test
    fun decodesUtf16LeWithBom() {
        val text = "[00:01.00]晴天\n[00:01.00]Sunny day"
        val bom = byteArrayOf(0xFF.toByte(), 0xFE.toByte())
        val decoded = LyricsText.decode(bom + text.toByteArray(Charsets.UTF_16LE))
        assertEquals(text, decoded)
    }

    @Test
    fun decodesGbkWhenNotValidUtf8() {
        val text = "[00:01.00]晴天"
        val bytes = text.toByteArray(Charset.forName("GBK"))
        assertEquals(text, LyricsText.decode(bytes))
    }

    @Test
    fun bilingualLocalLrcKeepsBothLanguagesAtSameTimestamp() {
        val raw = "[00:10.00]故事的小黄花\n[00:10.00]The little yellow flower of the story\n[00:15.00]从出生那年就飘着\n[00:15.00]Floating since the year I was born"
        val lyrics = LrcParser.parse(raw, com.bztxdy.wearmusic.data.LyricsSource.LOCAL_FILE)!!
        assertTrue(lyrics.synced)
        assertEquals(4, lyrics.lines.size)
        assertEquals("故事的小黄花", lyrics.lines[0].text)
        assertEquals("The little yellow flower of the story", lyrics.lines[1].text)
        assertEquals(lyrics.lines[0].timeMs, lyrics.lines[1].timeMs)
    }
}
