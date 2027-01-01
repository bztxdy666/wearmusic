package com.bztxdy.wearmusic.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackPositionStoreTest {

    @Test fun resumeFromSavedPosition() {
        assertEquals(61_000L, PlaybackPositionStore.resumePositionMs(61_000L, 240_000L))
    }

    @Test fun nearEndStartsFromZero() {
        assertEquals(0L, PlaybackPositionStore.resumePositionMs(238_000L, 240_000L))
        assertEquals(0L, PlaybackPositionStore.resumePositionMs(237_000L, 240_000L))
        assertEquals(236_999L, PlaybackPositionStore.resumePositionMs(236_999L, 240_000L))
    }

    @Test fun unknownDurationKeepsPosition() {
        assertEquals(50_000L, PlaybackPositionStore.resumePositionMs(50_000L, 0L))
        assertEquals(0L, PlaybackPositionStore.resumePositionMs(-5L, 0L))
        assertEquals(0L, PlaybackPositionStore.resumePositionMs(0L, 240_000L))
    }
}
