package com.ub.bazar.reminders

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.ub.bazar.data.ReminderEntity
import com.ub.bazar.data.ReminderRepository
import com.ub.bazar.domain.ReminderDecision
import com.ub.bazar.domain.ReminderPlan
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Keeps WorkManager in step with the reminders table. WorkManager persists its queue across reboots;
 * [syncAll] is also run at app start, after boot and after a time or zone change as a safety net.
 */
class ReminderScheduler(private val context: Context, private val repo: ReminderRepository) {

    private val work get() = WorkManager.getInstance(context)

    private fun name(id: String) = "reminder-$id"

    private fun enqueue(id: String, delayMs: Long) {
        val req = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delayMs.coerceAtLeast(0), TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(ReminderWorker.KEY_ID to id))
            .build()
        work.enqueueUniqueWork(name(id), ExistingWorkPolicy.REPLACE, req)
    }

    fun cancel(id: String) {
        work.cancelUniqueWork(name(id))
    }

    /** Applies the plan for one stored reminder. */
    suspend fun apply(r: ReminderEntity, nowMs: Long = System.currentTimeMillis()) {
        when (val d = ReminderPlan.decide(r, nowMs, ZoneId.systemDefault())) {
            is ReminderDecision.Schedule -> enqueue(r.id, d.atMs - nowMs)
            ReminderDecision.FireNow -> enqueue(r.id, 0)
            ReminderDecision.Skip -> {
                cancel(r.id)
                if (r.enabled) repo.save(r.copy(enabled = false, triggerAt = 0)) // stale one-shot
            }
        }
    }

    suspend fun syncAll() {
        val now = System.currentTimeMillis()
        repo.enabled().forEach { apply(it, now) }
    }

    suspend fun addQuick(delayMinutes: Int): Boolean {
        val r = ReminderPlan.quick("quick", delayMinutes, System.currentTimeMillis()) ?: return false
        repo.save(r); apply(r); return true
    }

    suspend fun addScheduled(label: String, atMs: Long): Boolean {
        val r = ReminderPlan.scheduled(UUID.randomUUID().toString(), label, atMs, System.currentTimeMillis()) ?: return false
        repo.save(r); apply(r); return true
    }

    suspend fun addRecurring(label: String, hour: Int, minute: Int, daysMask: Int): Boolean {
        val r = ReminderPlan.recurring(UUID.randomUUID().toString(), label, hour, minute, daysMask, System.currentTimeMillis(), ZoneId.systemDefault())
            ?: return false
        repo.save(r); apply(r); return true
    }

    suspend fun setEnabled(r: ReminderEntity, enabled: Boolean): Boolean {
        if (!enabled) {
            repo.save(r.copy(enabled = false)); cancel(r.id); return true
        }
        val now = System.currentTimeMillis()
        val updated = when (r.type) {
            com.ub.bazar.data.ReminderType.RECURRING ->
                ReminderPlan.recurring(r.id, r.label, r.hour, r.minute, r.daysMask, now, ZoneId.systemDefault())?.copy(createdAt = r.createdAt)
            else -> if (r.triggerAt > now) r.copy(enabled = true) else null
        } ?: return false // an expired one-time reminder cannot be switched back on
        repo.save(updated); apply(updated, now); return true
    }

    suspend fun delete(id: String) {
        cancel(id); repo.delete(id)
    }

    suspend fun cancelAll() {
        repo.enabled().forEach { cancel(it.id) }
    }
}
