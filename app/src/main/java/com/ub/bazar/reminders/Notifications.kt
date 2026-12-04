package com.ub.bazar.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ub.bazar.MainActivity
import com.ub.bazar.R

object Notifications {
    const val CHANNEL_REMINDERS = "reminders"
    const val CHANNEL_FAMILY = "family"

    const val ACTION_SNOOZE = "com.ub.bazar.action.SNOOZE"
    const val ACTION_DISMISS = "com.ub.bazar.action.DISMISS"
    const val EXTRA_NOTIFICATION_ID = "notification_id"
    const val EXTRA_REMINDER_ID = "reminder_id"
    const val EXTRA_OPEN_TAB = "open_tab"

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDERS, context.getString(R.string.channel_reminders), NotificationManager.IMPORTANCE_HIGH)
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_FAMILY, context.getString(R.string.channel_family), NotificationManager.IMPORTANCE_DEFAULT)
        )
    }

    /** True when a notification can actually be shown (permission granted and not blocked in settings). */
    fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private fun openIntent(context: Context, requestCode: Int, tab: Int?): PendingIntent {
        val i = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (tab != null) putExtra(EXTRA_OPEN_TAB, tab)
        }
        return PendingIntent.getActivity(context, requestCode, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun actionIntent(context: Context, action: String, reminderId: String, notificationId: Int): PendingIntent {
        val i = Intent(context, ReminderActionReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_REMINDER_ID, reminderId)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
        return PendingIntent.getBroadcast(
            context, notificationId * 10 + (if (action == ACTION_SNOOZE) 1 else 2), i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Returns false when the notification could not be shown (no permission). */
    fun showReminder(context: Context, reminderId: String, label: String): Boolean {
        if (!canNotify(context)) return false
        createChannels(context)
        val id = reminderId.hashCode() and 0x7fffffff
        val text = label.ifBlank { context.getString(R.string.notif_default_text) }
        val n = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openIntent(context, id, 1))
            .addAction(0, context.getString(R.string.notif_action_snooze), actionIntent(context, ACTION_SNOOZE, reminderId, id))
            .addAction(0, context.getString(R.string.notif_action_done), actionIntent(context, ACTION_DISMISS, reminderId, id))
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(id, n)
            true
        } catch (e: SecurityException) {
            false
        }
    }

    /** Family push shown locally. Content is only what the caller passes (never the message body of a private chat). */
    fun showFamily(context: Context, key: String, title: String, text: String): Boolean {
        if (!canNotify(context)) return false
        createChannels(context)
        val id = key.hashCode() and 0x7fffffff
        val n = NotificationCompat.Builder(context, CHANNEL_FAMILY)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(openIntent(context, id, 2))
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(id, n)
            true
        } catch (e: SecurityException) {
            false
        }
    }
}
