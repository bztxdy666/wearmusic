package com.bztxdy.wearmusic.lyrics

import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsAlignTest {

    @Test
    fun tapAlignComputesOffsetMinusReaction() {
        // 歌词原时间 60.0s，歌曲实际在 60.5s 开唱，用户 60.75s 按下（反应 0.25s）→ +0.5s
        assertEquals(
            500L,
            LyricsSync.alignedOffset(
                tapPositionMs = 60_750L,
                lineTimeMs = 60_000L,
                reactionMs = LyricsSync.TAP_REACTION_MS,
            ),
        )
    }

    @Test
    fun tapAlignSnapsToFineStep() {
        // 原始 -60ms → 吸附到 -100ms（0.1 秒步长）
        assertEquals(-100L, LyricsSync.alignedOffset(59_940L, 60_000L, reactionMs = 0L))
        // 原始 +40ms → 吸附到 0
        assertEquals(0L, LyricsSync.alignedOffset(60_040L, 60_000L, reactionMs = 0L))
    }

    @Test
    fun tapAlignClampsToMaxOffset() {
        assertEquals(LyricsSync.MAX_OFFSET_MS, LyricsSync.alignedOffset(90_000L, 0L, reactionMs = 0L))
        assertEquals(-LyricsSync.MAX_OFFSET_MS, LyricsSync.alignedOffset(0L, 90_000L, reactionMs = 0L))
    }

    @Test
    fun estimatedPositionExtrapolatesOnlyWhilePlaying() {
        // 播放中：采样在 100000ms 时刻为 5000ms，300ms 后应推算到 5300ms
        assertEquals(5_300L, LyricsSync.estimatedPosition(5_000L, true, 100_000L, 100_300L, 0L))
        // 暂停：位置不动
        assertEquals(5_000L, LyricsSync.estimatedPosition(5_000L, false, 100_000L, 100_300L, 0L))
        // 不超过总时长
        assertEquals(9_000L, LyricsSync.estimatedPosition(8_900L, true, 100_000L, 101_000L, 9_000L))
    }

    @Test
    fun tapAlignWithPausedPositionDoesNotSubtractReaction() {
        // 暂停时按在准确位置（60.5s）不加反应补偿 → +0.5s
        assertEquals(500L, LyricsSync.alignedOffset(60_500L, 60_000L, reactionMs = 0L))
    }
}
