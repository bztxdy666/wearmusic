package com.bztxdy.wearmusic.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsCandidateRankerTest {

    private fun cand(
        track: String,
        artist: String = "未知艺术家",
        durationMs: Long = 270_000L,
        synced: Boolean = true,
    ) = LyricsCandidateRanker.Candidate(track, artist, durationMs, synced, !synced)

    @Test
    fun placeholderArtistsAreTreatedAsUnknown() {
        assertTrue(LyricsCandidateRanker.isUnknownArtist(null))
        assertTrue(LyricsCandidateRanker.isUnknownArtist(""))
        assertTrue(LyricsCandidateRanker.isUnknownArtist("未知艺术家"))
        assertTrue(LyricsCandidateRanker.isUnknownArtist("未命名艺术家"))
        assertTrue(LyricsCandidateRanker.isUnknownArtist("<unknown>"))
        assertFalse(LyricsCandidateRanker.isUnknownArtist("周杰伦"))
    }

    @Test
    fun unknownArtistMatchesByTitleAndDuration() {
        val original = cand("晴天", "周杰伦", 270_000L)
        val cover = cand("晴天 (女声版)", "Lucky小爱", 286_000L)
        val best = LyricsCandidateRanker.pickBest(
            listOf(cover, original),
            title = "晴天",
            artist = "未命名艺术家",
            durationMs = 269_500L,
        )
        assertEquals(original, best)
    }

    @Test
    fun unknownArtistRejectsCandidateWithFarDuration() {
        val live = cand("晴天", "周杰伦", 420_000L)
        val best = LyricsCandidateRanker.pickBest(
            listOf(live),
            title = "晴天",
            artist = "未命名艺术家",
            durationMs = 270_000L,
        )
        assertNull(best)
    }

    @Test
    fun unknownArtistRejectsDifferentTitle() {
        val other = cand("七里香", "周杰伦", 270_000L)
        assertNull(
            LyricsCandidateRanker.pickBest(
                listOf(other),
                title = "晴天",
                artist = "未知艺术家",
                durationMs = 270_000L,
            ),
        )
    }

    @Test
    fun knownArtistPrefersSameArtist() {
        val cover = cand("晴天", "某翻唱歌手", 270_500L)
        val original = cand("晴天", "周杰伦", 271_000L)
        val best = LyricsCandidateRanker.pickBest(
            listOf(cover, original),
            title = "晴天",
            artist = "周杰伦",
            durationMs = 270_000L,
        )
        assertEquals(original, best)
    }

    @Test
    fun plainOnlyCandidateIsScoredLowerThanSynced() {
        val synced = cand("晴天", durationMs = 270_000L, synced = true)
        val plain = cand("晴天", durationMs = 270_000L, synced = false)
        val s1 = LyricsCandidateRanker.score(synced, "晴天", "未知艺术家", 270_000L)
        val s2 = LyricsCandidateRanker.score(plain, "晴天", "未知艺术家", 270_000L)
        assertTrue(s1 > s2)
    }
}
