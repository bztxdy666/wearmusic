package com.bztxdy.wearmusic.playback

import android.content.Context

/**
 * 持久化用户自定义的定时停止时长（分钟），下次打开定时面板时作为可选项出现。
 */
class SleepTimerStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** 返回已保存的自定义分钟数；从未自定义过返回 null。 */
    fun getCustomMinutes(): Int? {
        if (!prefs.contains(KEY_CUSTOM_MINUTES)) return null
        return SleepTimer.clampCustomMinutes(prefs.getInt(KEY_CUSTOM_MINUTES, SleepTimer.DEFAULT_CUSTOM_MINUTES))
    }

    fun setCustomMinutes(minutes: Int) {
        prefs.edit().putInt(KEY_CUSTOM_MINUTES, SleepTimer.clampCustomMinutes(minutes)).apply()
    }

    private companion object {
        const val PREFS_NAME = "sleep_timer"
        const val KEY_CUSTOM_MINUTES = "custom_minutes"
    }
}
