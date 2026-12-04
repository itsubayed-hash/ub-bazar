package com.ub.bazar.domain

import com.ub.bazar.data.ReminderEntity
import com.ub.bazar.data.ReminderType
import java.time.ZoneId

sealed interface ReminderDecision {
    /** Run at [atMs] (epoch ms). */
    data class Schedule(val atMs: Long) : ReminderDecision
    /** Its time passed while the phone was off or the app was stopped; notify now. */
    data object FireNow : ReminderDecision
    /** Nothing to do: disabled, or too old to be useful. */
    data object Skip : ReminderDecision
}

object ReminderPlan {
    /** A one-time reminder missed by more than this is dropped instead of firing at a strange time. */
    const val MAX_LATE_MS = 12L * 60 * 60 * 1000

    fun decide(r: ReminderEntity, nowMs: Long, zone: ZoneId): ReminderDecision {
        if (!r.enabled) return ReminderDecision.Skip
        if (r.type == ReminderType.RECURRING) {
            val next = ReminderTime.nextOccurrence(nowMs, zone, r.hour, r.minute, r.daysMask)
                ?: return ReminderDecision.Skip
            return ReminderDecision.Schedule(next)
        }
        if (r.triggerAt <= 0) return ReminderDecision.Skip
        if (r.triggerAt > nowMs) return ReminderDecision.Schedule(r.triggerAt)
        return if (nowMs - r.triggerAt <= MAX_LATE_MS) ReminderDecision.FireNow else ReminderDecision.Skip
    }

    /** The reminder as it should be stored right after it has fired. */
    fun afterFired(r: ReminderEntity, nowMs: Long, zone: ZoneId): ReminderEntity =
        if (r.type == ReminderType.RECURRING) {
            val next = ReminderTime.nextOccurrence(nowMs, zone, r.hour, r.minute, r.daysMask)
            if (next == null) r.copy(enabled = false, triggerAt = 0) else r.copy(triggerAt = next)
        } else {
            r.copy(enabled = false, triggerAt = 0)
        }

    fun quick(id: String, delayMinutes: Int, nowMs: Long): ReminderEntity? =
        if (!ReminderTime.isValidDelay(delayMinutes)) null
        else ReminderEntity(
            id = id, type = ReminderType.QUICK, label = "", triggerAt = ReminderTime.quickTrigger(nowMs, delayMinutes),
            hour = 0, minute = 0, daysMask = 0, delayMinutes = delayMinutes, enabled = true, createdAt = nowMs
        )

    fun scheduled(id: String, label: String, atMs: Long, nowMs: Long): ReminderEntity? =
        if (atMs <= nowMs) null
        else ReminderEntity(
            id = id, type = ReminderType.SCHEDULED, label = label.trim().take(Limits.MAX_NAME), triggerAt = atMs,
            hour = 0, minute = 0, daysMask = 0, delayMinutes = 0, enabled = true, createdAt = nowMs
        )

    fun recurring(id: String, label: String, hour: Int, minute: Int, daysMask: Int, nowMs: Long, zone: ZoneId): ReminderEntity? {
        val next = ReminderTime.nextOccurrence(nowMs, zone, hour, minute, daysMask) ?: return null
        return ReminderEntity(
            id = id, type = ReminderType.RECURRING, label = label.trim().take(Limits.MAX_NAME), triggerAt = next,
            hour = hour, minute = minute, daysMask = daysMask and ReminderTime.ALL_DAYS, delayMinutes = 0,
            enabled = true, createdAt = nowMs
        )
    }
}
