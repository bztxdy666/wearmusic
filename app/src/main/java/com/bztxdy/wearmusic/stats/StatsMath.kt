package com.bztxdy.wearmusic.stats

import java.time.LocalDate

/**
 * 听歌统计的纯计算（可单测）：
 * - 每天听歌时长
 * - 本周总时长 / 本周日均（本周总时长 ÷ 本周已过天数，含今天）
 * - 近 7 天总时长 / 近 7 天日均（近 7 天总时长 ÷ 7）
 */
object StatsMath {

    fun dateKey(date: LocalDate): String = date.toString()

    /** 本周一。 */
    fun weekStart(date: LocalDate): LocalDate = date.minusDays((date.dayOfWeek.value - 1).toLong())

    /** 本周一到周日共 7 天的 key。 */
    fun weekKeys(date: LocalDate): List<String> {
        val monday = weekStart(date)
        return (0..6).map { dateKey(monday.plusDays(it.toLong())) }
    }

    fun todayMs(daily: Map<String, Long>, date: LocalDate): Long = daily[dateKey(date)] ?: 0L

    fun weekTotalMs(daily: Map<String, Long>, date: LocalDate): Long =
        weekKeys(date).sumOf { daily[it] ?: 0L }

    /** 本周日均：本周总时长 ÷ 本周已过天数（周一=1 … 周日=7）。 */
    fun weekDailyAverageMs(daily: Map<String, Long>, date: LocalDate): Long {
        val elapsedDays = date.dayOfWeek.value.coerceIn(1, 7)
        return weekTotalMs(daily, date) / elapsedDays
    }

    fun recent7TotalMs(daily: Map<String, Long>, date: LocalDate): Long =
        (0..6).sumOf { daily[dateKey(date.minusDays(it.toLong()))] ?: 0L }

    /** 近 7 天（含今天）日均：总时长 ÷ 7。 */
    fun recent7AverageMs(daily: Map<String, Long>, date: LocalDate): Long =
        recent7TotalMs(daily, date) / 7

    /** 时长展示：秒 / 分秒 / 小时分。 */
    fun formatListenDuration(ms: Long): String {
        if (ms <= 0L) return "0 分钟"
        val totalSec = ms / 1000L
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        return when {
            hours > 0L -> "${hours} 小时 ${minutes} 分"
            minutes > 0L -> "${minutes} 分 ${seconds} 秒"
            else -> "${seconds} 秒"
        }
    }
}
