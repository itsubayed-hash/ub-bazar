package com.ub.bazar.reminders

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.ub.bazar.UbBazarApp
import com.ub.bazar.domain.ReminderPlan
import java.time.ZoneId

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val id = inputData.getString(KEY_ID) ?: return Result.failure()
        val app = applicationContext as UbBazarApp
        val repo = app.container.reminders
        val r = repo.get(id) ?: return Result.success()
        if (!r.enabled) return Result.success()

        val now = System.currentTimeMillis()
        // If the work ran far too early (clock change), put it back instead of firing.
        if (r.triggerAt > now + EARLY_TOLERANCE_MS) {
            app.container.scheduler.apply(r, now)
            return Result.success()
        }
        Notifications.showReminder(applicationContext, r.id, r.label)
        // Saved before the next one is scheduled, so a reminder can never fire twice.
        val next = ReminderPlan.afterFired(r, now, ZoneId.systemDefault())
        repo.save(next)
        if (next.enabled) app.container.scheduler.apply(next, now)
        return Result.success()
    }

    companion object {
        const val KEY_ID = "reminder_id"
        private const val EARLY_TOLERANCE_MS = 60_000L
    }
}
