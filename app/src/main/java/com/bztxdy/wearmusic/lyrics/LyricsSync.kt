package com.bztxdy.wearmusic.lyrics

import com.bztxdy.wearmusic.data.LyricLine
import com.bztxdy.wearmusic.data.Lyrics
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * 歌词与音乐的同步偏移校正。
 *
 * [offsetMs] > 0 表示歌词整体延后显示（歌词跑得比声音快时增大），< 0 表示提前。
 * 校正以 0.1 秒为最小步长：即使原始误差达到 0.4 秒，取最接近的 0.1 秒步长后残差也不超过 0.05 秒。
 */
object LyricsSync {
    const val STEP_FINE_MS = 100L
    const val STEP_COARSE_MS = 500L
    const val MAX_OFFSET_MS = 30_000L

    /** 人听到歌词开口到手指按下按钮的平均反应延迟（毫秒），按下时从测量结果里扣掉。 */
    const val TAP_REACTION_MS = 250L

    fun clamp(offsetMs: Long): Long = offsetMs.coerceIn(-MAX_OFFSET_MS, MAX_OFFSET_MS)

    /** 应用偏移后，[positionMs] 时刻应高亮的行下标。 */
    fun indexAt(lyrics: Lyrics, positionMs: Long, offsetMs: Long): Int =
        lyrics.indexAt(positionMs - offsetMs)

    /** 点按某句歌词时实际要跳转到的播放位置（歌词时间 + 偏移）。 */
    fun seekTarget(line: LyricLine, offsetMs: Long): Long? =
        line.timeMs?.let { (it + offsetMs).coerceAtLeast(0L) }

    fun formatOffset(offsetMs: Long): String {
        if (offsetMs == 0L) return "0.0s"
        val sign = if (offsetMs > 0) "+" else "-"
        return String.format(Locale.US, "%s%.1fs", sign, abs(offsetMs) / 1000.0)
    }

    /** 把误差吸附到最接近的 0.1 秒步长，得到应设置的校正值。 */
    fun snapToStep(errorMs: Long): Long =
        (errorMs / STEP_FINE_MS.toDouble()).roundToLong() * STEP_FINE_MS

    /**
     * 「逐句对齐」：用户听到 [lineTimeMs] 这句开始唱时按下「开始」，此时播放位置为 [tapPositionMs]。
     * 正确偏移 = 按下时的播放位置 − 该句歌词时间 − 人的按键反应延迟 [reactionMs]，再吸附到 0.1 秒步长并限制范围。
     * 例：歌词时间 60.0s，歌曲真实在 60.5s 开唱，用户 60.75s 按下（延迟 0.25s）→ 得 +0.5s。
     */
    /**
     * 估算「此刻」的播放位置：状态里的 [positionMs] 是 [updatedAtElapsedMs] 采样时的值，
     * 播放中按经过的真实时间往前推，暂停时保持不动（用于让逐字歌词涂色 60fps 平滑推进）。
     */
    fun estimatedPosition(
        positionMs: Long,
        isPlaying: Boolean,
        updatedAtElapsedMs: Long,
        nowElapsedMs: Long,
        durationMs: Long,
    ): Long {
        if (!isPlaying || updatedAtElapsedMs <= 0L) return positionMs.coerceAtLeast(0L)
        val elapsed = (nowElapsedMs - updatedAtElapsedMs).coerceAtLeast(0L)
        val est = positionMs + elapsed
        return if (durationMs > 0L) est.coerceAtMost(durationMs) else est
    }

    fun alignedOffset(
        tapPositionMs: Long,
        lineTimeMs: Long,
        reactionMs: Long = TAP_REACTION_MS,
    ): Long = clamp(snapToStep(tapPositionMs - lineTimeMs - reactionMs))
}
