package com.ub.bazar.domain

import com.ub.bazar.data.ShoppingHistoryEntity
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class HistoryStatsTest {
    private val zone = ZoneId.of("Asia/Dhaka")

    private fun ms(y: Int, m: Int, d: Int, h: Int = 12) = ZonedDateTime.of(y, m, d, h, 0, 0, 0, zone).toInstant().toEpochMilli()

    private fun trip(id: String, at: Long, spent: Long) = ShoppingHistoryEntity(id, at, 0, spent, spent, 1, 1)

    private val list = listOf(
        trip("a", ms(2026, 12, 3), 50_000),
        trip("b", ms(2026, 12, 1, 0), 30_000),
        trip("c", ms(2026, 11, 30, 23), 20_000),
        trip("d", ms(2026, 10, 5), 10_000)
    )

    @Test
    fun monthlySummary_groupsByCalendarMonth_newestFirst() {
        val months = HistoryStats.byMonth(list, zone)
        assertEquals(listOf(MonthSummary(2026, 12, 2, 80_000), MonthSummary(2026, 11, 1, 20_000), MonthSummary(2026, 10, 1, 10_000)), months)
    }

    @Test
    fun monthBoundaries_useTheLocalTimeZone() {
        // 23:00 on 30 November in Dhaka is still November even though it is later in UTC terms elsewhere.
        assertEquals(11, HistoryStats.byMonth(listOf(trip("x", ms(2026, 11, 30, 23), 1)), zone)[0].month)
        assertEquals(12, HistoryStats.byMonth(listOf(trip("y", ms(2026, 12, 1, 0), 1)), zone)[0].month)
    }

    @Test
    fun dateFilter_isInclusiveOnBothEnds() {
        val from = HistoryStats.startOfDay(ms(2026, 12, 1), zone)
        val to = HistoryStats.endOfDay(ms(2026, 12, 3), zone)
        assertEquals(listOf("a", "b"), HistoryStats.filter(list, from, to, null).map { it.sessionId })
        assertEquals(listOf("a", "b", "c", "d"), HistoryStats.filter(list, null, null, null).map { it.sessionId })
        assertEquals(listOf("a"), HistoryStats.filter(list, HistoryStats.startOfDay(ms(2026, 12, 2), zone), null, null).map { it.sessionId })
    }

    @Test
    fun productSearchIds_narrowTheList() {
        assertEquals(listOf("b", "d"), HistoryStats.filter(list, null, null, setOf("b", "d", "zzz")).map { it.sessionId })
        assertEquals(emptyList<String>(), HistoryStats.filter(list, null, null, emptySet()).map { it.sessionId })
    }

    @Test
    fun totalsAndAverage() {
        assertEquals(110_000L, HistoryStats.totalSpent(list))
        assertEquals(27_500L, HistoryStats.averageSpent(list))
        assertEquals(0L, HistoryStats.averageSpent(emptyList()))
        assertEquals(0L, HistoryStats.totalSpent(emptyList()))
    }

    @Test
    fun thisMonthStart_andDaysAgo() {
        val now = ms(2026, 12, 15)
        assertEquals(ms(2026, 12, 1, 0), HistoryStats.startOfMonth(now, zone))
        assertEquals(ms(2026, 12, 8, 0), HistoryStats.daysAgo(now, 7, zone))
    }
}
