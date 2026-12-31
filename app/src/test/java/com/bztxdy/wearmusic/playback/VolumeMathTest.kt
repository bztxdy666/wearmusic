package com.bztxdy.wearmusic.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class VolumeMathTest {

    @Test
    fun clampsIndexIntoRange() {
        assertEquals(0, VolumeMath.clamp(-3, 15))
        assertEquals(15, VolumeMath.clamp(20, 15))
        assertEquals(7, VolumeMath.clamp(7, 15))
    }

    @Test
    fun stepStopsAtBounds() {
        assertEquals(15, VolumeMath.step(15, 1, 15))
        assertEquals(0, VolumeMath.step(0, -1, 15))
        assertEquals(6, VolumeMath.step(5, 1, 15))
        assertEquals(4, VolumeMath.step(5, -1, 15))
    }

    @Test
    fun fractionToIndex() {
        assertEquals(0, VolumeMath.fromFraction(0f, 15))
        assertEquals(8, VolumeMath.fromFraction(0.5f, 15))
        assertEquals(15, VolumeMath.fromFraction(1f, 15))
        assertEquals(15, VolumeMath.fromFraction(2f, 15))
        assertEquals(0, VolumeMath.fromFraction(0.5f, 0))
    }

    @Test
    fun percentAndFractionOfState() {
        val state = VolumeUiState(current = 9, max = 15)
        assertEquals(0.6f, state.fraction, 0.001f)
        assertEquals(60, state.percent)
        assertEquals(0, VolumeUiState(current = 0, max = 0).percent)
    }
}
