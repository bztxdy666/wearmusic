package com.bztxdy.wearmusic.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class SleepTimerTest {

    @Test
    fun minutesToMillis() {
        assertEquals(900_000L, SleepTimer.minutesToMillis(15))
        assertEquals(3_600_000L, SleepTimer.minutesToMillis(60))
        // 非法分钟数按 1 分钟兜底
        assertEquals(60_000L, SleepTimer.minutesToMillis(0))
        assertEquals(60_000L, SleepTimer.minutesToMillis(-5))
    }

    @Test
    fun customMinutesAreClamped() {
        assertEquals(1, SleepTimer.clampCustomMinutes(0))
        assertEquals(1, SleepTimer.clampCustomMinutes(-10))
        assertEquals(25, SleepTimer.clampCustomMinutes(25))
        assertEquals(180, SleepTimer.clampCustomMinutes(999))
    }

    @Test
    fun remainingTimeNeverNegative() {
        assertEquals(0L, SleepTimer.remainingMs(0L, 1_000L))
        assertEquals(5_000L, SleepTimer.remainingMs(10_000L, 5_000L))
        assertEquals(0L, SleepTimer.remainingMs(10_000L, 12_000L))
    }
}
