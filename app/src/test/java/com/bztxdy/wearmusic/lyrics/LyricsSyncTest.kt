package com.bztxdy.wearmusic.lyrics

import com.bztxdy.wearmusic.data.LyricLine
import com.bztxdy.wearmusic.data.Lyrics
import com.bztxdy.wearmusic.data.LyricsSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class LyricsSyncTest {

    private val lyrics = Lyrics(
        lines = listOf(
            LyricLine(1_000L, "第一句"),
            LyricLine(3_000L, "第二句"),
        ),
        synced = true,
        source = LyricsSource.LOCAL_FILE,
    )

    @Test
    fun positiveOffsetDelaysHighlight() {
        // 不校正时 1000ms 高亮第一句
        assertEquals(0, LyricsSync.indexAt(lyrics, 1_000L, 0L))
        // 延后 200ms：到 1200ms 才高亮
        assertEquals(-1, LyricsSync.indexAt(lyrics, 1_100L, 200L))
        assertEquals(0, LyricsSync.indexAt(lyrics, 1_200L, 200L))
        assertEquals(1, LyricsSync.indexAt(lyrics, 3_200L, 200L))
    }

    @Test
    fun negativeOffsetAdvancesHighlight() {
        // 提前 400ms：600ms 起就高亮第一句，此前仍为 -1
        assertEquals(0, LyricsSync.indexAt(lyrics, 800L, -400L))
        assertEquals(0, LyricsSync.indexAt(lyrics, 600L, -400L))
        assertEquals(-1, LyricsSync.indexAt(lyrics, 500L, -400L))
    }

    @Test
    fun seekTargetAppliesOffsetAndNeverNegative() {
        assertEquals(1_300L, LyricsSync.seekTarget(LyricLine(1_000L, "x"), 300L))
        assertEquals(0L, LyricsSync.seekTarget(LyricLine(1_000L, "x"), -5_000L))
        assertNull(LyricsSync.seekTarget(LyricLine(null, "x"), 300L))
    }

    @Test
    fun clampsOffsetToGuardLimit() {
        assertEquals(LyricsSync.MAX_OFFSET_MS, LyricsSync.clamp(99_000L))
        assertEquals(-LyricsSync.MAX_OFFSET_MS, LyricsSync.clamp(-99_000L))
        assertEquals(700L, LyricsSync.clamp(700L))
    }

    @Test
    fun formatsOffsetWithSign() {
        assertEquals("0.0s", LyricsSync.formatOffset(0L))
        assertEquals("+0.3s", LyricsSync.formatOffset(300L))
        assertEquals("-0.5s", LyricsSync.formatOffset(-500L))
    }

    @Test
    fun snappingToFineStepKeepsResidualUnderTolerance() {
        // 原始误差在 ±0.4s 以内时，取最接近的 0.1s 步长后残差不超过 0.05s
        for (errorMs in -400L..400L) {
            val residual = abs(errorMs - LyricsSync.snapToStep(errorMs))
            assertTrue("error=$errorMs residual=$residual", residual <= 50L)
        }
        assertEquals(400L, LyricsSync.snapToStep(370L))
        assertEquals(-400L, LyricsSync.snapToStep(-390L))
        assertEquals(0L, LyricsSync.snapToStep(40L))
    }
}
