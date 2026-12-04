package com.ub.bazar.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.ub.bazar.UbBazarApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Handles the Snooze / Done buttons on a reminder notification. */
class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val notificationId = intent.getIntExtra(Notifications.EXTRA_NOTIFICATION_ID, -1)
        if (notificationId >= 0) NotificationManagerCompat.from(context).cancel(notificationId)
        if (intent.action != Notifications.ACTION_SNOOZE) return
        val app = context.applicationContext as UbBazarApp
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                app.container.scheduler.addQuick(SNOOZE_MINUTES)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val SNOOZE_MINUTES = 10
    }
}

/** Re-creates the schedule after reboot, app update, or a clock / time-zone change. */
class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as UbBazarApp
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                app.container.scheduler.syncAll()
            } finally {
                pending.finish()
            }
        }
    }
}
