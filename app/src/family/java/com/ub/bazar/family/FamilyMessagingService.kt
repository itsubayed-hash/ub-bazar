package com.ub.bazar.family

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.ub.bazar.R
import com.ub.bazar.UbBazarApp
import com.ub.bazar.reminders.Notifications
import kotlinx.coroutines.launch

/**
 * Receives data-only pushes from the relay. The push carries only the sender's first name and a kind,
 * never message text; the text is fetched over the normal authenticated sync.
 */
class FamilyMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        val app = application as UbBazarApp
        app.appScope.launch { app.container.family.registerToken(token) }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val app = application as UbBazarApp
        val kind = message.data["kind"] ?: "message"
        val sender = (message.data["sender"] ?: "").take(30)
        val title = getString(R.string.app_name)
        val text = if (kind == "request") getString(R.string.push_request, sender) else getString(R.string.push_message, sender)
        // One notification per sender and kind; a repeated push replaces it instead of piling up.
        Notifications.showFamily(this, "family-$kind-$sender", title, text)
        app.appScope.launch { app.container.family.syncNow() }
    }
}
