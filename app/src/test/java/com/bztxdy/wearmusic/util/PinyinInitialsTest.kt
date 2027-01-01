package com.bztxdy.wearmusic.util

import org.junit.Assert.assertEquals
import org.junit.Test

class PinyinInitialsTest {

    @Test fun chineseNames() {
        assertEquals("zjl", PinyinInitials.of("周杰伦"))
        assertEquals("qt", PinyinInitials.of("晴天"))
        assertEquals("yhm", PinyinInitials.of("叶惠美"))
    }

    @Test fun englishAndDigits() {
        assertEquals("shapeofyou", PinyinInitials.of("Shape of You"))
        assertEquals("abc123", PinyinInitials.of("ABC 123"))
    }

    @Test fun mixedTextAndPunctuation() {
        assertEquals("qt", PinyinInitials.of("《晴天》"))
        assertEquals("zjlqt", PinyinInitials.of("周杰伦 - 晴天"))
    }

    @Test fun emptyAndUnsupported() {
        assertEquals("", PinyinInitials.of(""))
        assertEquals("", PinyinInitials.of("!!! ..."))
    }
}
