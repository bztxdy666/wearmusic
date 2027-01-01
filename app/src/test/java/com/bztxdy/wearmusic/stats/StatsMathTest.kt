package com.bztxdy.wearmusic.stats

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class StatsMathTest {

    // 2027-01-01 是周五
    private val friday = LocalDate.of(2027, 1, 1)

    @Test
    fun weekStartIsMonday() {
        assertEquals(LocalDate.of(2026, 12, 28), StatsMath.weekStart(friday))
    }

    @Test
    fun weekStartOfMondayIsItself() {
        val monday = LocalDate.of(2026, 12, 28)
        assertEquals(monday, StatsMath.weekStart(monday))
    }

    @Test
    fun todayMsOnlyCountsToday() {
        val daily = mapOf("2027-01-01" to 600_000L, "2026-12-31" to 999_000L)
        assertEquals(600_000L, StatsMath.todayMs(daily, friday))
    }

    @Test
    fun weekTotalSumsMondayToSundayOnly() {
        val daily = mapOf(
            "2026-12-27" to 500_000L, // 上周日，不计
            "2026-12-28" to 100_000L,
            "2026-12-29" to 200_000L,
            "2027-01-01" to 300_000L,
            "2027-01-02" to 400_000L,
            "2027-01-03" to 500_000L,
            "2027-01-04" to 600_000L, // 下周一，不计
        )
        assertEquals(1_500_000L, StatsMath.weekTotalMs(daily, friday))
    }

    @Test
    fun weekAverageDividesByElapsedDays() {
        // 周五：本周已过 5 天（周一~周五），总时长 1_000_000 → 日均 200_000
        val daily = mapOf(
            "2026-12-28" to 200_000L,
            "2026-12-29" to 200_000L,
            "2026-12-30" to 200_000L,
            "2026-12-31" to 200_000L,
            "2027-01-01" to 200_000L,
        )
        assertEquals(200_000L, StatsMath.weekDailyAverageMs(daily, friday))
    }

    @Test
    fun recent7AverageCoversSevenDays() {
        val daily = mapOf("2027-01-01" to 700_000L)
        assertEquals(700_000L, StatsMath.recent7TotalMs(daily, friday))
        assertEquals(100_000L, StatsMath.recent7AverageMs(daily, friday))
    }

    @Test
    fun formatListenDuration() {
        assertEquals("0 分钟", StatsMath.formatListenDuration(0L))
        assertEquals("45 秒", StatsMath.formatListenDuration(45_000L))
        assertEquals("3 分 20 秒", StatsMath.formatListenDuration(200_000L))
        assertEquals("1 小时 5 分", StatsMath.formatListenDuration(3_900_000L))
    }
}
