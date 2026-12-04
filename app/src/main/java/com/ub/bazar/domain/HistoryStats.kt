package com.ub.bazar.domain

import com.ub.bazar.data.ShoppingHistoryEntity
import java.time.Instant
import java.time.ZoneId

data class MonthSummary(val year: Int, val month: Int, val trips: Int, val spentPoisha: Long)

object HistoryStats {

    /** Keeps trips completed inside [fromMs, toMs] (either end may be open) and, when given, only the listed ids. */
    fun filter(
        list: List<ShoppingHistoryEntity>,
        fromMs: Long?,
        toMs: Long?,
        onlyIds: Set<String>?
    ): List<ShoppingHistoryEntity> = list.filter { h ->
        (fromMs == null || h.completedAt >= fromMs) &&
            (toMs == null || h.completedAt <= toMs) &&
            (onlyIds == null || h.sessionId in onlyIds)
    }

    /** Spending per calendar month, newest month first. */
    fun byMonth(list: List<ShoppingHistoryEntity>, zone: ZoneId): List<MonthSummary> =
        list.groupBy { h ->
            val d = Instant.ofEpochMilli(h.completedAt).atZone(zone).toLocalDate()
            d.year * 100 + d.monthValue
        }.map { (key, rows) ->
            MonthSummary(key / 100, key % 100, rows.size, rows.sumOf { it.spentPoisha })
        }.sortedByDescending { it.year * 100 + it.month }

    fun totalSpent(list: List<ShoppingHistoryEntity>): Long = list.sumOf { it.spentPoisha }

    fun averageSpent(list: List<ShoppingHistoryEntity>): Long =
        if (list.isEmpty()) 0L else Math.round(totalSpent(list).toDouble() / list.size)

    fun startOfMonth(nowMs: Long, zone: ZoneId): Long =
        Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate().withDayOfMonth(1).atStartOfDay(zone).toInstant().toEpochMilli()

    fun startOfDay(ms: Long, zone: ZoneId): Long =
        Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()

    /** Last millisecond of the day containing [ms]. */
    fun endOfDay(ms: Long, zone: ZoneId): Long =
        Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1

    fun daysAgo(nowMs: Long, days: Int, zone: ZoneId): Long =
        Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate().minusDays(days.toLong()).atStartOfDay(zone).toInstant().toEpochMilli()
}
