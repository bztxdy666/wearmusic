package com.bztxdy.wearmusic.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SongSearchTest {

    private fun m(query: String) = SongSearch.matches(
        title = "晴天",
        artist = "周杰伦",
        album = "叶惠美",
        fileName = "晴天.flac",
        query = query,
    )

    @Test fun emptyQueryMatchesEverything() {
        assertTrue(m(""))
        assertTrue(m("   "))
    }

    @Test fun matchesTitleArtistAlbumAndFileName() {
        assertTrue(m("晴天"))
        assertTrue(m("杰伦"))
        assertTrue(m("叶惠美"))
        assertTrue(m("flac"))
    }

    @Test fun caseInsensitiveForLatin() {
        assertTrue(
            SongSearch.matches(
                title = "Shape of You",
                artist = "Ed Sheeran",
                album = "Divide",
                fileName = "Shape of You.mp3",
                query = "shape",
            ),
        )
        assertTrue(
            SongSearch.matches(
                title = "Shape of You",
                artist = "Ed Sheeran",
                album = "Divide",
                fileName = "Shape of You.mp3",
                query = "SHEERAN",
            ),
        )
    }

    @Test fun multipleTokensMustAllMatch() {
        assertTrue(m("晴天 周杰伦"))
        assertTrue(m("周杰伦  晴天"))
        assertFalse(m("晴天 林俊杰"))
    }

    @Test fun noMatchReturnsFalse() {
        assertFalse(m("稻香"))
        assertFalse(m("zzz"))
    }

    @Test fun tokensSplitOnWhitespace() {
        assertTrue(SongSearch.tokens("  a  b ") == listOf("a", "b"))
        assertTrue(SongSearch.tokens("  ").isEmpty())
    }
    @Test fun pinyinInitialsMatch() {
        assertTrue(m("zjl"))
        assertTrue(m("ZJL"))
        assertTrue(m("qt"))
        assertTrue(m("zj"))
        // 首字母子序列（zl → zjl）也命中
        assertTrue(m("zl"))
        assertFalse(m("abc"))
    }

    @Test fun searchFieldLimitsScope() {
        assertTrue(SongSearch.matches("晴天", "周杰伦", "叶惠美", "晴天.flac", "周杰伦", SearchField.ARTIST))
        assertFalse(SongSearch.matches("晴天", "周杰伦", "叶惠美", "晴天.flac", "周杰伦", SearchField.TITLE))
        assertTrue(SongSearch.matches("晴天", "周杰伦", "叶惠美", "晴天.flac", "叶惠美", SearchField.ALBUM))
        assertFalse(SongSearch.matches("晴天", "周杰伦", "叶惠美", "晴天.flac", "叶惠美", SearchField.ARTIST))
        // 范围限定下拼音首字母也只看对应字段
        assertTrue(SongSearch.matches("晴天", "周杰伦", "叶惠美", "晴天.flac", "zjl", SearchField.ARTIST))
        assertFalse(SongSearch.matches("晴天", "周杰伦", "叶惠美", "晴天.flac", "zjl", SearchField.TITLE))
    }

    @Test fun initialsOfCombinesFields() {
        val ini = SongSearch.initialsOf("晴天", "周杰伦", "叶惠美", "晴天.flac")
        assertTrue(ini.contains("qt"))
        assertTrue(ini.contains("zjl"))
        assertTrue(ini.contains("yhm"))
    }
}
