package com.bztxdy.wearmusic.playback

import android.os.Bundle
import androidx.media3.session.SessionCommand

/**
 * 定时停止播放（睡眠定时器）相关常量与纯计算。
 *
 * 定时器运行在 [PlaybackService] 中，退出界面后依然有效；界面通过
 * 自定义 MediaSession 命令设置，通过 session extras 读取状态。
 */
object SleepTimer {
    /** 未开启 */
    const val MODE_OFF = 0
    /** 若干分钟后暂停播放 */
    const val MODE_TIME = 1
    /** 当前歌曲播完后暂停 */
    const val MODE_END_OF_TRACK = 2

    const val ACTION_SET = "com.bztxdy.wearmusic.action.SET_SLEEP_TIMER"
    const val EXTRA_MODE = "mode"
    const val EXTRA_MINUTES = "minutes"

    const val SESSION_EXTRA_MODE = "com.bztxdy.wearmusic.SLEEP_TIMER_MODE"
    const val SESSION_EXTRA_END_AT = "com.bztxdy.wearmusic.SLEEP_TIMER_END_AT"

    /**
     * 自定义会话命令。用 lazy 延迟创建，避免本地单元测试加载 Android 的 Bundle 桩类。
     */
    val COMMAND: SessionCommand by lazy { SessionCommand(ACTION_SET, Bundle.EMPTY) }

    /** 自定义时长范围（分钟） */
    const val CUSTOM_MIN_MINUTES = 1
    const val CUSTOM_MAX_MINUTES = 180
    const val DEFAULT_CUSTOM_MINUTES = 25

    fun clampCustomMinutes(minutes: Int): Int =
        minutes.coerceIn(CUSTOM_MIN_MINUTES, CUSTOM_MAX_MINUTES)

    fun minutesToMillis(minutes: Int): Long = minutes.coerceAtLeast(1) * 60_000L

    fun remainingMs(endAtElapsedMs: Long, nowElapsedMs: Long): Long =
        if (endAtElapsedMs <= 0L) 0L else (endAtElapsedMs - nowElapsedMs).coerceAtLeast(0L)
}
