package com.bztxdy.wearmusic.playback

/**
 * 媒体音量状态（STREAM_MUSIC）。
 */
data class VolumeUiState(
    val current: Int = 0,
    val max: Int = 1,
) {
    val fraction: Float get() = if (max <= 0) 0f else (current.toFloat() / max).coerceIn(0f, 1f)

    val percent: Int get() = (fraction * 100f + 0.5f).toInt().coerceIn(0, 100)
}

/** 音量步进计算（纯函数，便于测试）。 */
object VolumeMath {
    fun clamp(index: Int, max: Int): Int = index.coerceIn(0, max.coerceAtLeast(0))

    fun step(current: Int, delta: Int, max: Int): Int = clamp(current + delta, max)

    /** 根据点击进度条的位置比例计算音量档位。 */
    fun fromFraction(fraction: Float, max: Int): Int {
        if (max <= 0) return 0
        return clamp((fraction.coerceIn(0f, 1f) * max).toInt() + if (fraction > 0f) 1 else 0, max)
    }
}
