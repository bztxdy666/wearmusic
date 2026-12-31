package com.bztxdy.wearmusic.util

import org.junit.Assert.assertEquals
import org.junit.Test

class TimeFormatTest {

    @Test
    fun formatsMinutesAndSeconds() {
        assertEquals("0:00", formatDuration(0L))
        assertEquals("3:07", formatDuration(187_000L))
        assertEquals("4:05", formatDuration(245_999L))
    }

    @Test
    fun formatsHours() {
        assertEquals("1:00:00", formatDuration(3_600_000L))
        assertEquals("2:03:04", formatDuration(7_384_000L))
    }

    @Test
    fun clampsNegativeValues() {
        assertEquals("0:00", formatDuration(-5_000L))
    }
}
